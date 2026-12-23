package com.javanix.blog.media.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.javanix.blog.BlogProperties;
import com.javanix.portal.web.RuleViolationException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.http.HttpStatus;

/** The process wrapper against fake tools; no libvips needed. */
class VipsProcessorTests {

    @TempDir Path dir;

    private VipsProcessor with(String vipsheaderScript, Duration timeout) throws Exception {
        Path tool = dir.resolve("vipsheader");
        Files.writeString(tool, "#!/bin/sh\n" + vipsheaderScript + "\n");
        Files.setPosixFilePermissions(tool, PosixFilePermissions.fromString("rwxr-xr-x"));
        var media = new BlogProperties.Media(dir, Duration.ofMinutes(15), dir.toString(), timeout, Duration.ofSeconds(30),
                Duration.ofHours(24), false, Duration.ofHours(1));
        return new VipsProcessor(new BlogProperties(null, media, null));
    }

    @Test
    void aToolThatWritesMoreThanThePipeHoldsIsNotBlockedAndOnlyTheHeadIsKept() throws Exception {
        // 600 KB of output after the header line: without a concurrent reader the child blocks and times out
        var vips = with("echo '5 6 1'; head -c 600000 /dev/zero | tr '\\\\0' 'x'; echo", Duration.ofSeconds(20));

        var header = vips.header(dir.resolve("any.png"));

        assertThat(header).isEqualTo(new VipsProcessor.Header(5, 6, 1));
    }

    @Test
    void aHangingToolIsKilledAndAnsweredAsUnavailableNotAsAServerError() throws Exception {
        var vips = with("sleep 30", Duration.ofMillis(300));

        assertThatThrownBy(() -> vips.header(dir.resolve("any.png")))
                .isInstanceOfSatisfying(RuleViolationException.class, e -> assertThat(e.status()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE));
    }

    @Test
    void aMissingToolIsAnsweredAsUnavailable() throws Exception {
        var media = new BlogProperties.Media(dir, Duration.ofMinutes(15), dir.resolve("nowhere").toString(),
                Duration.ofSeconds(2), Duration.ofSeconds(30), Duration.ofHours(24), false, Duration.ofHours(1));
        var vips = new VipsProcessor(new BlogProperties(null, media, null));

        assertThatThrownBy(() -> vips.header(dir.resolve("any.png")))
                .isInstanceOfSatisfying(RuleViolationException.class, e -> assertThat(e.status()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE));
    }
}
