package com.javanix.blog.media.internal;

import com.javanix.blog.media.internal.persistence.MediaAssetEntity;
import com.javanix.blog.media.internal.persistence.MediaAssetRepository;
import com.javanix.blog.posts.PostAccess;
import com.javanix.portal.web.NotFoundException;
import java.io.FilterOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * ZIP exports of a post and of a whole account. An archive is written to a scratch file on the media volume (bounded by the
 * account quota plus the text) instead of the heap, so a 404 or any other failure happens before the first response byte.
 */
@Service
public class MediaExporter {

    private static final Logger log = LoggerFactory.getLogger(MediaExporter.class);

    private final MediaAssetRepository assets;
    private final MediaStorage storage;
    private final PostAccess posts;

    MediaExporter(MediaAssetRepository assets, MediaStorage storage, PostAccess posts) {
        this.assets = assets;
        this.storage = storage;
        this.posts = posts;
    }

    /** A finished archive: read it once with {@link #stream()}; closing the stream deletes the scratch file. */
    public record Archive(Path file, long length) {

        public InputStream stream() throws IOException {
            return Files.newInputStream(file, StandardOpenOption.DELETE_ON_CLOSE);
        }
    }

    /**
     * The owner's post: {@code post.md} with each {@code media:<id>} reference rewritten to the relative path of the file in
     * the archive, plus the displayed file of every referenced asset. Assets the Markdown does not reference are left out.
     */
    public Archive exportPost(UUID user, UUID author, UUID post) {
        if (!user.equals(author)) throw new NotFoundException();
        var source = posts.sourceOf(author, post).orElseThrow(NotFoundException::new);
        var owned = new HashMap<UUID, MediaAssetEntity>();
        assets.findById_AuthorIdAndId_PostId(author, post).forEach(a -> owned.put(a.getId().getId(), a));
        var files = new ArrayList<String[]>(); // {name in the archive, file key, asset id}
        var seen = new HashSet<UUID>();
        var markdown = new StringBuilder();
        var matcher = MediaReferences.PATTERN.matcher(source.markdown());
        int last = 0;
        while (matcher.find()) {
            markdown.append(source.markdown(), last, matcher.start());
            UUID id = UUID.fromString(matcher.group(1));
            var asset = owned.get(id);
            if (asset == null) {
                markdown.append(matcher.group());
            } else {
                String name = "media/" + id + extension(asset);
                if (seen.add(id)) files.add(new String[] {name, asset.getFileKey(), id.toString()});
                markdown.append(name);
            }
            last = matcher.end();
        }
        markdown.append(source.markdown(), last, source.markdown().length());
        return write(zip -> {
            var missing = new ArrayList<String>();
            entry(zip, "post.md", markdown.toString().getBytes(StandardCharsets.UTF_8));
            for (var file : files) file(zip, file[0], file[1], file[2], missing);
            reportMissing(zip, missing);
        });
    }

    /**
     * The account's data: {@code account.json} (the portal account export) and the displayed file of every image under
     * {@code media/<postId>/<assetId>.<ext>}.
     */
    public Archive exportAccount(UUID user, JsonWriter accountJson) {
        var owned = assets.findById_AuthorId(user);
        return write(zip -> {
            var missing = new ArrayList<String>();
            zip.putNextEntry(new ZipEntry("account.json"));
            // serialized straight into the archive; the zip stream stays open for the next entry
            accountJson.write(new FilterOutputStream(zip) {
                @Override public void write(byte[] b, int off, int len) throws IOException { out.write(b, off, len); }
                @Override public void close() throws IOException { flush(); }
            });
            zip.closeEntry();
            for (var asset : owned) {
                var id = asset.getId();
                file(zip, "media/" + id.getPostId() + "/" + id.getId() + extension(asset), asset.getFileKey(),
                        id.getId().toString(), missing);
            }
            reportMissing(zip, missing);
        });
    }

    /** Writes the account JSON to the stream it is given; it must not rely on the stream being closed. */
    @FunctionalInterface
    public interface JsonWriter {
        void write(OutputStream out) throws IOException;
    }

    private static String extension(MediaAssetEntity asset) {
        return asset.getFileKey().endsWith(".svg") ? ".svg" : ".webp";
    }

    private interface Body {
        void write(ZipOutputStream zip) throws IOException;
    }

    private Archive write(Body body) {
        Path zipFile = null;
        try {
            zipFile = storage.newTempFile(".zip");
            try (var zip = new ZipOutputStream(Files.newOutputStream(zipFile), StandardCharsets.UTF_8)) {
                body.write(zip);
            }
            return new Archive(zipFile, Files.size(zipFile));
        } catch (IOException | RuntimeException e) {
            deleteQuietly(zipFile);
            if (e instanceof RuntimeException runtime) throw runtime;
            throw new UncheckedIOException((IOException) e);
        }
    }

    private static void entry(ZipOutputStream zip, String name, byte[] bytes) throws IOException {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(bytes);
        zip.closeEntry();
    }

    /** A file the row points at but the volume lacks is skipped (no empty entry) and listed in {@code MISSING.txt}. */
    private void file(ZipOutputStream zip, String name, String key, String assetId, List<String> missing) throws IOException {
        try (var in = storage.open(key)) {
            zip.putNextEntry(new ZipEntry(name));
            in.transferTo(zip);
            zip.closeEntry();
        } catch (NoSuchFileException gone) {
            log.warn("export: the file of asset {} is missing", assetId);
            missing.add(assetId);
        }
    }

    private static void reportMissing(ZipOutputStream zip, List<String> missing) throws IOException {
        if (missing.isEmpty()) return;
        String text = "These images could not be included because their files are missing on the server (asset ids):\n"
                + String.join("\n", missing) + "\n";
        entry(zip, "MISSING.txt", text.getBytes(StandardCharsets.UTF_8));
    }

    private static void deleteQuietly(Path file) {
        if (file == null) return;
        try {
            Files.deleteIfExists(file);
        } catch (IOException ignored) {
            // a scratch file under .tmp
        }
    }
}
