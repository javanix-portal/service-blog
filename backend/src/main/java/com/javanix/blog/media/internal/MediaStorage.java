package com.javanix.blog.media.internal;

import com.javanix.blog.BlogProperties;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.util.UUID;
import java.util.stream.Stream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * The only code that touches the media volume. Keys are generated here from an asset UUID, never taken from a request, and every
 * resolved path must stay below the root.
 */
@Component
class MediaStorage {

    private static final Logger log = LoggerFactory.getLogger(MediaStorage.class);

    private final Path root;

    MediaStorage(BlogProperties properties) {
        this.root = properties.media().root().toAbsolutePath().normalize();
    }

    static String displayKey(UUID asset, String extension) {
        return asset.toString().substring(0, 2) + "/" + asset + "." + extension;
    }

    /** The thumbnail of a raster display file ({@code ab/<id>.webp}) sits next to it; SVG has none. */
    static String thumbnailKey(String fileKey) {
        return fileKey.endsWith(".webp") ? fileKey.substring(0, fileKey.length() - ".webp".length()) + ".thumb.webp" : null;
    }

    Path resolve(String key) {
        Path path = root.resolve(key).normalize();
        if (!path.startsWith(root) || path.equals(root)) throw new IllegalArgumentException("key outside the media root");
        return path;
    }

    /** A scratch directory on the same volume, so that a finished file is moved into place atomically. */
    Path newTempFile(String suffix) throws IOException {
        Path dir = root.resolve(".tmp");
        Files.createDirectories(dir);
        return Files.createTempFile(dir, "upload-", suffix);
    }

    /**
     * Deletes scratch files (upload-*, export zips) last modified before {@code cutoff}; a crash or a killed request leaves
     * them behind. Returns how many were removed.
     */
    int sweepTemp(Instant cutoff) {
        Path dir = root.resolve(".tmp");
        if (!Files.isDirectory(dir)) return 0;
        int removed = 0;
        try (Stream<Path> files = Files.list(dir)) {
            for (Path file : (Iterable<Path>) files.filter(Files::isRegularFile)::iterator) {
                try {
                    if (Files.getLastModifiedTime(file).toInstant().isBefore(cutoff) && Files.deleteIfExists(file)) removed++;
                } catch (IOException e) {
                    log.warn("could not remove the scratch file {}: {}", file.getFileName(), e.getClass().getSimpleName());
                }
            }
        } catch (IOException e) {
            log.warn("could not list the scratch directory: {}", e.getClass().getSimpleName());
        }
        return removed;
    }

    void place(Path temp, String key) throws IOException {
        Path target = resolve(key);
        Files.createDirectories(target.getParent());
        try {
            Files.move(temp, target, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    InputStream open(String key) throws IOException {
        return Files.newInputStream(resolve(key));
    }

    long size(String key) throws IOException {
        return Files.size(resolve(key));
    }

    boolean exists(String key) {
        return Files.isRegularFile(resolve(key));
    }

    /** Idempotent: a file that is already gone is a success. */
    void delete(String key) throws IOException {
        if (key != null) Files.deleteIfExists(resolve(key));
    }
}
