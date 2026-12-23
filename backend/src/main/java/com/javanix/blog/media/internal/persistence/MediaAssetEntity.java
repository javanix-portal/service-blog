package com.javanix.blog.media.internal.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "media_assets")
public class MediaAssetEntity {

    @EmbeddedId
    private MediaAssetId id;

    @Column(name = "media_type", nullable = false, updatable = false)
    private String mediaType;

    @Column(nullable = false, updatable = false)
    private int width;

    @Column(nullable = false, updatable = false)
    private int height;

    @Column(name = "stored_bytes", nullable = false, updatable = false)
    private long storedBytes;

    @Column(nullable = false, updatable = false)
    private boolean animated;

    @Column(name = "thumb_width", updatable = false)
    private Integer thumbWidth;

    @Column(name = "thumb_height", updatable = false)
    private Integer thumbHeight;

    @Column(name = "thumb_bytes", updatable = false)
    private Long thumbBytes;

    @Column(name = "file_key", nullable = false, updatable = false)
    private String fileKey;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected MediaAssetEntity() {
    }

    public MediaAssetEntity(MediaAssetId id, String mediaType, int width, int height, long storedBytes, boolean animated,
            Integer thumbWidth, Integer thumbHeight, Long thumbBytes, String fileKey, Instant createdAt) {
        this.id = id;
        this.mediaType = mediaType;
        this.width = width;
        this.height = height;
        this.storedBytes = storedBytes;
        this.animated = animated;
        this.thumbWidth = thumbWidth;
        this.thumbHeight = thumbHeight;
        this.thumbBytes = thumbBytes;
        this.fileKey = fileKey;
        this.createdAt = createdAt;
    }

    public MediaAssetId getId() {
        return id;
    }

    public String getMediaType() {
        return mediaType;
    }

    public int getWidth() {
        return width;
    }

    public int getHeight() {
        return height;
    }

    public long getStoredBytes() {
        return storedBytes;
    }

    public boolean isAnimated() {
        return animated;
    }

    public Integer getThumbWidth() {
        return thumbWidth;
    }

    public Integer getThumbHeight() {
        return thumbHeight;
    }

    public Long getThumbBytes() {
        return thumbBytes;
    }

    public String getFileKey() {
        return fileKey;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public boolean hasThumbnail() {
        return thumbBytes != null;
    }
}
