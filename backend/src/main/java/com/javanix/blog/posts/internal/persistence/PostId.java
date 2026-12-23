package com.javanix.blog.posts.internal.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.io.Serializable;
import java.util.Objects;
import java.util.UUID;

@Embeddable
public class PostId implements Serializable {

    @Column(name = "author_id", nullable = false)
    private UUID authorId;

    @Column(name = "id", nullable = false)
    private UUID id;

    protected PostId() {
    }

    public PostId(UUID authorId, UUID id) {
        this.authorId = authorId;
        this.id = id;
    }

    public UUID getAuthorId() {
        return authorId;
    }

    public UUID getId() {
        return id;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) return true;
        if (!(other instanceof PostId that)) return false;
        return Objects.equals(authorId, that.authorId) && Objects.equals(id, that.id);
    }

    @Override
    public int hashCode() {
        return Objects.hash(authorId, id);
    }
}
