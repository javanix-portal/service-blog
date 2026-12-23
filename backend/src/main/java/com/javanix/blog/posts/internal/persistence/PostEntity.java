package com.javanix.blog.posts.internal.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "posts")
public class PostEntity {

    @EmbeddedId
    private PostId id;

    @Column(nullable = false)
    private String title;

    @Column(nullable = false)
    private String markdown;

    @Column(nullable = false)
    private String state;

    @Column(nullable = false)
    private String audience;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected PostEntity() {
    }

    public PostEntity(PostId id, String title, String markdown, String state, String audience,
            Instant createdAt, Instant updatedAt) {
        this.id = id;
        this.title = title;
        this.markdown = markdown;
        this.state = state;
        this.audience = audience;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    public void update(String title, String markdown, String state, String audience, Instant updatedAt) {
        this.title = title;
        this.markdown = markdown;
        this.state = state;
        this.audience = audience;
        this.updatedAt = updatedAt;
    }

    public PostId getId() { return id; }
    public String getTitle() { return title; }
    public String getMarkdown() { return markdown; }
    public String getState() { return state; }
    public String getAudience() { return audience; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
