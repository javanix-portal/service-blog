package com.javanix.blog.posts;

import java.util.UUID;

/** Published inside the transaction that saved a post, with the saved Markdown source. */
public record PostSaved(UUID authorId, UUID postId, String markdown) {
}
