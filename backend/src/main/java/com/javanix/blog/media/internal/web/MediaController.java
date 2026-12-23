package com.javanix.blog.media.internal.web;

import com.javanix.blog.api.MediaApi;
import com.javanix.blog.api.model.Asset;
import com.javanix.blog.api.model.AssetVariant;
import com.javanix.blog.identity.AccountExports;
import com.javanix.blog.media.internal.MediaExporter;
import com.javanix.blog.media.internal.MediaService;
import com.javanix.blog.media.internal.MediaVariant;
import com.javanix.portal.identity.CurrentUserProvider;
import com.javanix.portal.identity.NotAuthenticatedException;
import com.javanix.portal.web.InvalidRequestException;
import com.javanix.portal.web.Violation;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.springframework.core.io.InputStreamResource;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import tools.jackson.databind.json.JsonMapper;

/** HTTP adapter of the media module; every decision is in {@link MediaService}. */
@RestController
class MediaController implements MediaApi {

    private final MediaService media;
    private final MediaExporter exporter;
    private final CurrentUserProvider currentUser;
    private final AccountExports accounts;
    private final JsonMapper json;
    private final Clock clock;

    MediaController(MediaService media, MediaExporter exporter, CurrentUserProvider currentUser, AccountExports accounts,
            JsonMapper json, Clock clock) {
        this.media = media;
        this.exporter = exporter;
        this.currentUser = currentUser;
        this.accounts = accounts;
        this.json = json;
        this.clock = clock;
    }

    @Override
    public ResponseEntity<Asset> uploadPostImage(UUID authorId, UUID postId, String xsrfToken, MultipartFile file) {
        UUID user = currentUser.current().id();
        MediaService.Stored stored;
        try (var in = file.getInputStream()) {
            stored = media.upload(user, authorId, postId, in);
        } catch (IOException e) {
            throw new InvalidRequestException(List.of(new Violation("file", "the upload could not be read")));
        }
        String base = "/api/v1/posts/" + authorId + "/" + postId + "/assets/" + stored.id();
        var variants = stored.variants().stream().map(v -> new AssetVariant(
                v.variant() == MediaVariant.DISPLAY ? base : base + "?variant=" + v.variant().parameter(),
                "image/svg+xml".equals(v.mediaType()) ? AssetVariant.MediaTypeEnum.IMAGE_SVG_XML : AssetVariant.MediaTypeEnum.IMAGE_WEBP,
                v.width(), v.height(), (int) v.bytes())).toList();
        return ResponseEntity.status(HttpStatus.CREATED).body(new Asset(stored.id(), variants, stored.animated()));
    }

    @Override
    public ResponseEntity<Resource> readPostImage(UUID authorId, UUID postId, UUID assetId, String variant) {
        UUID viewer = authenticatedUser();
        var content = media.open(viewer, authorId, postId, assetId, MediaVariant.fromParameter(variant));
        var headers = new HttpHeaders();
        headers.setContentType(MediaType.parseMediaType(content.mediaType()));
        headers.setContentLength(content.length());
        headers.setETag(content.etag());
        // access is decided on every request, so nothing is shared between users or kept past a visibility change
        headers.setCacheControl(CacheControl.noCache().cachePrivate());
        headers.set("X-Content-Type-Options", "nosniff");
        // an SVG opened on its own cannot run anything or load anything
        headers.set("Content-Security-Policy", "default-src 'none'; style-src 'unsafe-inline'; sandbox");
        return ResponseEntity.ok().headers(headers).body(new InputStreamResource(content.stream()));
    }

    @Override
    public ResponseEntity<Resource> exportPostZip(UUID authorId, UUID postId) {
        return zip(exporter.exportPost(currentUser.current().id(), authorId, postId), "post-" + postId + ".zip");
    }

    @Override
    public ResponseEntity<Resource> exportMeZip() {
        var user = currentUser.current();
        var now = OffsetDateTime.now(clock);
        var account = accounts.build(user, now);
        return zip(exporter.exportAccount(user.id(), out -> json.writeValue(out, account)), "blog-account-export.zip");
    }

    private static ResponseEntity<Resource> zip(MediaExporter.Archive archive, String filename) {
        InputStream stream;
        try {
            stream = archive.stream();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        var headers = new HttpHeaders();
        headers.setContentType(MediaType.parseMediaType("application/zip"));
        headers.setContentLength(archive.length());
        headers.setContentDisposition(ContentDisposition.attachment().filename(filename).build());
        headers.setCacheControl(CacheControl.noStore());
        return ResponseEntity.ok().headers(headers).body(new InputStreamResource(stream));
    }

    private UUID authenticatedUser() {
        try {
            return currentUser.current().id();
        } catch (NotAuthenticatedException anonymous) {
            return null;
        }
    }
}
