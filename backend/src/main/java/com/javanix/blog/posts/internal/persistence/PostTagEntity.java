package com.javanix.blog.posts.internal.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

@Entity
@Table(name = "post_tags")
public class PostTagEntity {

    @EmbeddedId
    private PostTagId id;

    @Column(nullable = false)
    private String tag;

    protected PostTagEntity() {
    }

    public PostTagEntity(PostTagId id, String tag) {
        this.id = id;
        this.tag = tag;
    }

    public PostTagId getId() { return id; }
    public String getTag() { return tag; }
}
