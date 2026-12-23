package com.javanix.blog.posts.internal;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Derives a post title from the first Markdown heading (ATX, levels 1-6), ignoring fenced code blocks. */
final class PostTitles {

    static final String FALLBACK = "No Title";
    static final int MAX_CODE_POINTS = 200;

    private static final Pattern HEADING = Pattern.compile("^ {0,3}#{1,6}(?:[ \\t]+(.*))?$");
    private static final Pattern FENCE = Pattern.compile("^ {0,3}(`{3,}|~{3,})");
    private static final Pattern CLOSING_HASHES = Pattern.compile("(?:^|[ \\t]+)#+[ \\t]*$");
    /** A link or image; its destination may hold one level of balanced parentheses. */
    private static final Pattern IMAGE_OR_LINK = Pattern.compile("!?\\[([^\\]]*)]\\((?:[^()]|\\([^()]*\\))*\\)");
    private static final Pattern CODE_SPAN = Pattern.compile("(`+)(.+?)\\1");
    private static final Pattern EMPHASIS = Pattern.compile("(\\*\\*|__|\\*|~~)");
    private static final Pattern UNDERSCORE_EMPHASIS = Pattern.compile("(?<![\\p{L}\\p{N}])_+|_+(?![\\p{L}\\p{N}])");

    private PostTitles() {
    }

    static String of(String markdown) {
        if (markdown == null) return FALLBACK;
        String fence = null;
        for (String line : markdown.split("\\R", -1)) {
            var fenceMatch = FENCE.matcher(line);
            if (fence != null) {
                if (fenceMatch.find() && fenceMatch.group(1).charAt(0) == fence.charAt(0)
                        && fenceMatch.group(1).length() >= fence.length()
                        && line.substring(fenceMatch.end()).isBlank()) {
                    fence = null;
                }
                continue;
            }
            if (fenceMatch.find()) {
                fence = fenceMatch.group(1);
                continue;
            }
            Matcher heading = HEADING.matcher(line);
            if (heading.matches()) {
                String title = plain(heading.group(1));
                // an empty heading is still the first heading: do not look further
                return title.isEmpty() ? FALLBACK : cap(title);
            }
        }
        return FALLBACK;
    }

    private static String plain(String raw) {
        if (raw == null) return "";
        String text = CLOSING_HASHES.matcher(raw.strip()).replaceFirst("");
        text = IMAGE_OR_LINK.matcher(text).replaceAll("$1");
        text = CODE_SPAN.matcher(text).replaceAll("$2");
        text = EMPHASIS.matcher(text).replaceAll("");
        text = UNDERSCORE_EMPHASIS.matcher(text).replaceAll("");
        return text.replace("\0", "").strip();
    }

    private static String cap(String title) {
        if (title.codePointCount(0, title.length()) <= MAX_CODE_POINTS) return title;
        return title.substring(0, title.offsetByCodePoints(0, MAX_CODE_POINTS)).strip();
    }
}
