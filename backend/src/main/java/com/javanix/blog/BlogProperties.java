package com.javanix.blog;

import java.nio.file.Path;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("blog")
public record BlogProperties(Db db, Media media, Limits limits) {

    public record Db(String schema) {
    }

    /**
     * @param root          private volume root; nothing below it is served by a web server
     * @param orphanGrace   an asset the saved Markdown does not reference is removed only after this age, so a save with a
     *                      slightly older body cannot delete an image that was just uploaded for the next save
     * @param vipsDirectory directory of the libvips command line tools; empty = look them up on PATH
     * @param processTimeout upper bound for one libvips process
     * @param cleanupInterval pause between runs of the file cleanup worker
     * @param reconcileInterval pause between volume-versus-database reconciliations (report only unless reconcileFix)
     * @param reconcileFix   delete files that no row refers to; rows whose file is missing are only ever reported
     * @param reconcileMinAge a file younger than this is never an orphan (an upload places its files before it commits)
     */
    public record Media(Path root, Duration orphanGrace, String vipsDirectory, Duration processTimeout,
            Duration cleanupInterval, Duration reconcileInterval, boolean reconcileFix, Duration reconcileMinAge) {
    }

    public record Limits(int postsPerUser, int markdownBytes, int tagsPerPost, int tagCodePoints,
            long imageStaticBytes, long imageAnimatedBytes, long imageAccountBytes,
            int imageMaxWidth, int imageMaxHeight, long imageMaxPixels, int thumbnailWidth, int thumbnailHeight,
            int uploadsPerMinute) {
    }
}
