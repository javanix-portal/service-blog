package com.javanix.blog.posts.internal.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.io.Serializable;
import java.util.Objects;
import java.util.UUID;

@Embeddable
public class LikeId implements Serializable {

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "author_id", nullable = false)
    private UUID authorId;

    @Column(name = "post_id", nullable = false)
    private UUID postId;

    protected LikeId() {
    }

    public LikeId(UUID userId, UUID authorId, UUID postId) {
        this.userId = userId;
        this.authorId = authorId;
        this.postId = postId;
    }

    public UUID getUserId() { return userId; }
    public UUID getAuthorId() { return authorId; }
    public UUID getPostId() { return postId; }

    @Override
    public boolean equals(Object other) {
        if (this == other) return true;
        if (!(other instanceof LikeId that)) return false;
        return Objects.equals(userId, that.userId) && Objects.equals(authorId, that.authorId)
                && Objects.equals(postId, that.postId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(userId, authorId, postId);
    }
}
