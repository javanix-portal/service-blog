package com.javanix.blog.media.internal;

import com.javanix.blog.media.internal.persistence.MediaCleanupRepository;
import java.io.IOException;
import java.time.Clock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Deletes the files of removed assets. A database trigger queues a row for every deleted asset (also when a post or an account
 * is cascaded away), so a crash or a filesystem error never loses the file: the row stays and is retried with a growing delay.
 * One replica runs this (the volume is ReadWriteOnce), and a row is deleted only after its files are gone.
 */
@Component
class MediaCleanupWorker {

    private static final Logger log = LoggerFactory.getLogger(MediaCleanupWorker.class);

    private final MediaCleanupRepository queue;
    private final MediaStorage storage;
    private final TransactionTemplate tx;
    private final Clock clock;

    MediaCleanupWorker(MediaCleanupRepository queue, MediaStorage storage, TransactionTemplate tx, Clock clock) {
        this.queue = queue;
        this.storage = storage;
        this.tx = tx;
        this.clock = clock;
    }

    @Scheduled(fixedDelayString = "${blog.media.cleanup-interval}", initialDelayString = "${blog.media.cleanup-interval}")
    void scheduled() {
        try {
            runOnce();
        } catch (RuntimeException e) {
            log.warn("media cleanup run failed: {}", e.getClass().getSimpleName());
        }
    }

    /** @return the number of queue rows handled (done or failed) */
    int runOnce() {
        return tx.execute(status -> {
            var due = queue.findTop50ByNextAttemptAtLessThanEqualOrderByNextAttemptAt(clock.instant());
            for (var row : due) {
                try {
                    storage.delete(row.getFileKey());
                    storage.delete(MediaStorage.thumbnailKey(row.getFileKey()));
                    queue.delete(row);
                } catch (IOException | RuntimeException e) {
                    row.failed(e, clock.instant());
                    log.warn("media file cleanup failed (attempt {}): {}", row.getAttempts(), e.getClass().getSimpleName());
                }
            }
            return due.size();
        });
    }
}
