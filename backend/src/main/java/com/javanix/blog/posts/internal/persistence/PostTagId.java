package com.javanix.blog.posts.internal.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.io.Serializable;
import java.util.Objects;
import java.util.UUID;

@Embeddable
public class PostTagId implements Serializable {

    @Column(name = "author_id", nullable = false)
    private UUID authorId;

    @Column(name = "post_id", nullable = false)
    private UUID postId;

    @Column(name = "tag_key", nullable = false)
    private String tagKey;

    protected PostTagId() {
    }

    public PostTagId(UUID authorId, UUID postId, String tagKey) {
        this.authorId = authorId;
        this.postId = postId;
        this.tagKey = tagKey;
    }

    public UUID getAuthorId() { return authorId; }
    public UUID getPostId() { return postId; }
    public String getTagKey() { return tagKey; }

    @Override
    public boolean equals(Object other) {
        if (this == other) return true;
        if (!(other instanceof PostTagId that)) return false;
        return Objects.equals(authorId, that.authorId) && Objects.equals(postId, that.postId)
                && Objects.equals(tagKey, that.tagKey);
    }

    @Override
    public int hashCode() {
        return Objects.hash(authorId, postId, tagKey);
    }
}
