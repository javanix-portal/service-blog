package com.javanix.blog.media.internal;

import java.util.regex.Pattern;

/** The {@code media:<asset id>} references that a post's Markdown uses for its images. */
final class MediaReferences {

    static final Pattern PATTERN = Pattern.compile(
            "media:([0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12})");

    private MediaReferences() {
    }
}
