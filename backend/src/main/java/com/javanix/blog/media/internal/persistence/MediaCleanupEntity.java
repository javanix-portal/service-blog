package com.javanix.blog.media.internal.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/** A file that no row refers to any more; the row is queued by a database trigger and removed once the file is gone. */
@Entity
@Table(name = "media_cleanup")
public class MediaCleanupEntity {

    @Id
    private UUID id;

    @Column(name = "file_key", nullable = false, updatable = false)
    private String fileKey;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(nullable = false)
    private int attempts;

    @Column(name = "next_attempt_at", nullable = false)
    private Instant nextAttemptAt;

    @Column(name = "last_error_class")
    private String lastErrorClass;

    protected MediaCleanupEntity() {
    }

    public UUID getId() {
        return id;
    }

    public String getFileKey() {
        return fileKey;
    }

    public int getAttempts() {
        return attempts;
    }

    public void failed(Throwable error, Instant now) {
        attempts++;
        lastErrorClass = error.getClass().getSimpleName();
        // 1, 2, 4 ... minutes, at most an hour
        nextAttemptAt = now.plusSeconds(Math.min(3600L, 60L << Math.min(attempts - 1, 6)));
    }
}
