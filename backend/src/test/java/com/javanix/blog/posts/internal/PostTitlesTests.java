package com.javanix.blog.posts.internal;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class PostTitlesTests {

    @Test
    void takesTheTextOfTheHeading() {
        var cases = new String[][] {
                {"# Hello", "Hello"},
                {"###### Deep level", "Deep level"},
                {"## Closed ##", "Closed"},
                {"# Trailing hashes #####", "Trailing hashes"},
                {"# C#", "C#"},
                {"# **Bold** and _it_ and `code`", "Bold and it and code"},
                {"# A [link](http://x.y/z_1) here", "A link here"},
                {"# See [a](http://x/(y)) now", "See a now"},
                {"# ![pic](http://x/a_(1).png) done", "pic done"},
                {"# [a](http://x/(y) tail", "[a](http://x/(y) tail"},
                {"# [a](http://x/y) and [b](http://z/(w))", "a and b"},
                {"# snake_case_name", "snake_case_name"},
                {"#    spaced out    ", "spaced out"}};
        for (var c : cases) assertThat(PostTitles.of(c[0])).as(c[0]).isEqualTo(c[1]);
    }

    @Test
    void usesTheFirstHeadingOfAnyLevel() {
        assertThat(PostTitles.of("intro\n\n## Second level\n\n# Later")).isEqualTo("Second level");
    }

    @Test
    void ignoresHeadingsInsideFencedCodeBlocks() {
        assertThat(PostTitles.of("```sh\n# comment\n```\n# Real")).isEqualTo("Real");
        assertThat(PostTitles.of("~~~\n# comment\n~~~\ntext")).isEqualTo(PostTitles.FALLBACK);
        assertThat(PostTitles.of("````\n```\n# still code\n````\n# Real")).isEqualTo("Real");
        assertThat(PostTitles.of("```\n# never closed")).isEqualTo(PostTitles.FALLBACK);
    }

    @Test
    void fallsBackToNoTitle() {
        assertThat(PostTitles.of(null)).isEqualTo("No Title");
        assertThat(PostTitles.of("")).isEqualTo("No Title");
        assertThat(PostTitles.of("just text\n#hashtag")).isEqualTo("No Title");
        assertThat(PostTitles.of("#")).isEqualTo("No Title");
        assertThat(PostTitles.of("# \n# Second")).isEqualTo("No Title");
        assertThat(PostTitles.of("# ** **")).isEqualTo("No Title");
        assertThat(PostTitles.of("    # indented code")).isEqualTo("No Title");
    }

    @Test
    void capsTheTitleByCodePoints() {
        var title = PostTitles.of("# " + "\uD83D\uDE00".repeat(300));
        assertThat(title.codePointCount(0, title.length())).isEqualTo(PostTitles.MAX_CODE_POINTS);
    }

    @Test
    void understandsWindowsLineEndings() {
        assertThat(PostTitles.of("text\r\n# Title\r\nmore")).isEqualTo("Title");
    }
}
