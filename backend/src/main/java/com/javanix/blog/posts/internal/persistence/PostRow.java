package com.javanix.blog.posts.internal.persistence;

import java.time.Instant;
import java.util.UUID;

/** A post as the lists need it: everything but the Markdown source, which is never selected. */
public record PostRow(UUID id, UUID authorId, String title, String state, String audience, Instant updatedAt) { }
