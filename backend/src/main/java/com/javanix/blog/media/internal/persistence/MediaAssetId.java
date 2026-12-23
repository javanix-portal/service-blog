package com.javanix.blog.media.internal.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.io.Serializable;
import java.util.Objects;
import java.util.UUID;

@Embeddable
public class MediaAssetId implements Serializable {

    @Column(name = "author_id", nullable = false) private UUID authorId;
    @Column(name = "post_id", nullable = false) private UUID postId;
    @Column(name = "id", nullable = false) private UUID id;

    protected MediaAssetId() { }

    public MediaAssetId(UUID authorId, UUID postId, UUID id) {
        this.authorId = authorId;
        this.postId = postId;
        this.id = id;
    }

    public UUID getAuthorId() {
        return authorId;
    }

    public UUID getPostId() {
        return postId;
    }

    public UUID getId() {
        return id;
    }

    @Override
    public boolean equals(Object other) {
        return this == other || other instanceof MediaAssetId that && Objects.equals(authorId, that.authorId)
                && Objects.equals(postId, that.postId) && Objects.equals(id, that.id);
    }

    @Override
    public int hashCode() {
        return Objects.hash(authorId, postId, id);
    }
}
