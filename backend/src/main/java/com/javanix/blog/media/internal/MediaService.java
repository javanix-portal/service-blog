package com.javanix.blog.media.internal;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.javanix.blog.BlogProperties;
import com.javanix.blog.identity.UserLock;
import com.javanix.blog.media.internal.ImageSniffer.Kind;
import com.javanix.blog.media.internal.persistence.MediaAssetEntity;
import com.javanix.blog.media.internal.persistence.MediaAssetId;
import com.javanix.blog.media.internal.persistence.MediaAssetRepository;
import com.javanix.blog.posts.PostAccess;
import com.javanix.portal.web.InvalidRequestException;
import com.javanix.portal.web.LimitReachedException;
import com.javanix.portal.web.NotFoundException;
import com.javanix.portal.web.PayloadTooLargeException;
import com.javanix.portal.web.Violation;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Post images. An upload is owner-only and post-scoped; the bytes are sniffed, bounded, converted (libvips) or sanitized (SVG) in
 * scratch files, and only then published: files are moved into place and the row is inserted in one transaction under the
 * user's lock, so the account quota cannot be exceeded by parallel uploads and a failed commit removes its files again.
 */
@Service
public class MediaService {

    private static final Logger log = LoggerFactory.getLogger(MediaService.class);

    private final MediaAssetRepository assets;
    private final MediaStorage storage;
    private final VipsProcessor vips;
    private final PostAccess posts;
    private final UserLock userLock;
    private final BlogProperties properties;
    private final TransactionTemplate tx;
    private final Clock clock;
    private final Cache<UUID, AtomicInteger> recentUploads =
            Caffeine.newBuilder().expireAfterWrite(Duration.ofMinutes(1))
                    .maximumSize(10_000).build();

    MediaService(MediaAssetRepository assets, MediaStorage storage, VipsProcessor vips, PostAccess posts, UserLock userLock,
            BlogProperties properties, TransactionTemplate tx, Clock clock) {
        this.assets = assets;
        this.storage = storage;
        this.vips = vips;
        this.posts = posts;
        this.userLock = userLock;
        this.properties = properties;
        this.tx = tx;
        this.clock = clock;
    }

    /** A published asset as the controller shows it. */
    public record Stored(UUID id, boolean animated, List<Variant> variants) { }

    public record Variant(MediaVariant variant, String mediaType, int width, int height, long bytes) { }

    /** An opened file: its stream is closed by the caller. */
    public record Content(InputStream stream, String mediaType, long length, String etag) { }

    public Stored upload(UUID user, UUID author, UUID post, InputStream bytes) {
        if (!user.equals(author) || !posts.isOwnedBy(user, author, post)) throw new NotFoundException();
        if (recentUploads.get(user, k -> new AtomicInteger()).incrementAndGet()
                > properties.limits().uploadsPerMinute()) {
            throw new LimitReachedException();
        }
        var limits = properties.limits();
        var scratch = new ArrayList<Path>();
        try {
            Path upload = temp(scratch, ".upload");
            copyBounded(bytes, upload, limits.imageStaticBytes());
            var sniffed = ImageSniffer.sniff(upload);
            if (sniffed == null) throw invalid("the file is not a supported image (JPEG, PNG, GIF, WebP, AVIF, SVG)");
            UUID id = UUID.randomUUID();
            Prepared prepared = sniffed.raster() ? raster(scratch, upload, sniffed, id) : svg(scratch, upload, id);
            return publish(user, post, id, prepared, scratch);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } finally {
            scratch.forEach(path -> {
                try {
                    Files.deleteIfExists(path);
                } catch (IOException ignored) {
                    // scratch files live under .tmp and are never served
                }
            });
        }
    }

    private record Prepared(String mediaType, String extension, Path display, int width, int height, long bytes,
            Path thumbnail, int thumbWidth, int thumbHeight, long thumbBytes, boolean animated) { }

    private Prepared raster(List<Path> scratch, Path upload, ImageSniffer.Sniffed sniffed, UUID id) throws IOException {
        var limits = properties.limits();
        VipsProcessor.Header header;
        try {
            header = vips.header(upload);
            boolean animated = sniffed.animatedHint() || header.pages() > 1;
            // libvips holds every frame of an animation decoded, so the bound covers all frames, not one
            if ((long) header.width() * header.height() * header.pages() > limits.imageMaxPixels()) {
                throw invalid("the image has too many pixels");
            }
            if (animated && Files.size(upload) > limits.imageAnimatedBytes()) {
                throw new PayloadTooLargeException(); // an animation may be 1 MB at most
            }
            if (sniffed.kind() == Kind.PNG && sniffed.animatedHint()) {
                throw invalid("animated PNG is not supported; upload a GIF or an animated WebP, or a still PNG");
            }
            if (animated && vips.orientation(upload) > 1) {
                throw invalid("an animation with an EXIF rotation is not supported; rotate it before uploading");
            }
            vips.verifyDecodes(upload, animated);
            Path display = temp(scratch, ".webp");
            vips.toWebp(upload, display, limits.imageMaxWidth(), limits.imageMaxHeight(), animated, header);
            Path thumb = temp(scratch, ".thumb.webp");
            vips.toWebp(upload, thumb, limits.thumbnailWidth(), limits.thumbnailHeight(), false, header);
            var shown = vips.outputHeader(display);
            var small = vips.outputHeader(thumb);
            return new Prepared("image/webp", "webp", display, shown.width(), shown.height(), Files.size(display), thumb,
                    small.width(), small.height(), Files.size(thumb), animated);
        } catch (VipsProcessor.UnreadableImageException e) {
            throw invalid("the image is damaged or cannot be read");
        }
    }

    private Prepared svg(List<Path> scratch, Path upload, UUID id) throws IOException {
        var limits = properties.limits();
        try {
            var clean = SvgSanitizer.sanitize(upload, limits.imageMaxWidth(), limits.imageMaxHeight());
            Path display = temp(scratch, ".svg");
            Files.write(display, clean.bytes());
            return new Prepared("image/svg+xml", "svg", display, clean.width(), clean.height(), clean.bytes().length, null, 0, 0,
                    0, false);
        } catch (SvgSanitizer.InvalidSvgException e) {
            throw invalid(e.getMessage());
        }
    }

    private Stored publish(UUID user, UUID post, UUID id, Prepared p, List<Path> scratch) {
        String key = MediaStorage.displayKey(id, p.extension());
        String thumbKey = MediaStorage.thumbnailKey(key);
        return tx.execute(status -> {
            userLock.lock(user);
            if (!posts.isOwnedBy(user, user, post)) throw new NotFoundException(); // deleted while the image was processed
            long quota = properties.limits().imageAccountBytes();
            if (assets.storedBytesOf(user) + p.bytes() + p.thumbBytes() > quota) throw new LimitReachedException();
            // registered before the first file is placed: a failing second place() or a failed commit takes the files out again
            // (a crash leaves them to the reconciliation)
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override public void afterCompletion(int outcome) {
                    if (outcome != STATUS_COMMITTED) deleteQuietly(key, thumbKey);
                }
            });
            try {
                storage.place(p.display(), key);
                scratch.remove(p.display());
                if (p.thumbnail() != null) {
                    storage.place(p.thumbnail(), thumbKey);
                    scratch.remove(p.thumbnail());
                }
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
            boolean thumb = p.thumbnail() != null;
            assets.save(new MediaAssetEntity(new MediaAssetId(user, post, id), p.mediaType(), p.width(), p.height(), p.bytes(),
                    p.animated(), thumb ? p.thumbWidth() : null, thumb ? p.thumbHeight() : null,
                    thumb ? p.thumbBytes() : null, key, clock.instant()));
            var variants = new ArrayList<Variant>();
            variants.add(new Variant(MediaVariant.DISPLAY, p.mediaType(), p.width(), p.height(), p.bytes()));
            if (thumb) variants.add(new Variant(MediaVariant.THUMBNAIL, "image/webp", p.thumbWidth(), p.thumbHeight(), p.thumbBytes()));
            return new Stored(id, p.animated(), variants);
        });
    }

    /**
     * Opens an asset for a viewer (null = anonymous). Access is decided from the database before any file is touched: the author
     * reads every asset of the post, everyone else only an asset of a published public post. All other cases are 404.
     */
    public Content open(UUID viewer, UUID author, UUID post, UUID asset, MediaVariant variant) {
        var entity = assets.findById(new MediaAssetId(author, post, asset)).orElseThrow(NotFoundException::new);
        boolean allowed = author.equals(viewer) || posts.isPubliclyReadable(author, post);
        if (!allowed) throw new NotFoundException();
        boolean thumbnail = variant == MediaVariant.THUMBNAIL;
        if (thumbnail && !entity.hasThumbnail()) throw new NotFoundException();
        String key = thumbnail ? MediaStorage.thumbnailKey(entity.getFileKey()) : entity.getFileKey();
        try {
            long length = storage.size(key);
            return new Content(storage.open(key), thumbnail ? "image/webp" : entity.getMediaType(), length,
                    "\"" + asset + (thumbnail ? "-t" : "") + "\"");
        } catch (IOException e) {
            log.warn("media file of asset {} cannot be opened: {}", asset, e.getClass().getSimpleName());
            throw new NotFoundException();
        }
    }

    /** The assets of a post that its Markdown no longer references are removed; their files follow through the cleanup queue. */
    public void removeUnreferenced(UUID author, UUID post, String markdown) {
        Set<UUID> referenced = new HashSet<>();
        var matcher = MediaReferences.PATTERN.matcher(markdown == null ? "" : markdown);
        while (matcher.find()) referenced.add(UUID.fromString(matcher.group(1)));
        var cutoff = clock.instant().minus(properties.media().orphanGrace());
        for (var asset : assets.findById_AuthorIdAndId_PostId(author, post)) {
            if (!referenced.contains(asset.getId().getId()) && asset.getCreatedAt().isBefore(cutoff)) assets.delete(asset);
        }
    }

    private void deleteQuietly(String... keys) {
        for (String key : keys) {
            try {
                storage.delete(key);
            } catch (IOException | RuntimeException e) {
                log.warn("could not remove {} after a failed upload: {}", key, e.getClass().getSimpleName());
            }
        }
    }

    private Path temp(List<Path> scratch, String suffix) throws IOException {
        Path path = storage.newTempFile(suffix);
        scratch.add(path);
        return path;
    }

    /** Copies at most {@code limit} bytes; one more byte is a 413 and nothing is kept. */
    private static void copyBounded(InputStream in, Path target, long limit) throws IOException {
        try (var out = Files.newOutputStream(target)) {
            byte[] buffer = new byte[16 * 1024];
            long total = 0;
            int read;
            while ((read = in.read(buffer)) != -1) {
                total += read;
                if (total > limit) throw new PayloadTooLargeException();
                out.write(buffer, 0, read);
            }
        }
    }

    private static InvalidRequestException invalid(String message) {
        return new InvalidRequestException(List.of(new Violation("file", message)));
    }
}
