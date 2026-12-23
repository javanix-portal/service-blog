package com.javanix.blog.media.internal;

import com.javanix.portal.web.InvalidRequestException;
import com.javanix.portal.web.Violation;
import java.util.Arrays;
import java.util.List;

/** The renditions of an image: the displayed file and, for raster images, a small thumbnail. */
public enum MediaVariant {

    DISPLAY("display"),
    THUMBNAIL("thumbnail");

    private final String parameter;

    MediaVariant(String parameter) {
        this.parameter = parameter;
    }

    /** The value of the {@code variant} query parameter. */
    public String parameter() {
        return parameter;
    }

    /** @return the variant for a query value; a missing value means the displayed file; anything else is a 400 */
    public static MediaVariant fromParameter(String value) {
        if (value == null) return DISPLAY;
        return Arrays.stream(values()).filter(v -> v.parameter.equals(value)).findFirst()
                .orElseThrow(() -> new InvalidRequestException(List.of(new Violation("variant", "unknown variant"))));
    }
}
