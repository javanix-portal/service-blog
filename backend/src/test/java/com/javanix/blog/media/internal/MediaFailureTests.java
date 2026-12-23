package com.javanix.blog.media.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.endsWith;
import static org.mockito.Mockito.doThrow;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;

import com.javanix.blog.testkit.IntegrationTest;
import com.javanix.blog.testkit.TestUsers;
import com.javanix.portal.testkit.Api;
import jakarta.servlet.http.Cookie;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;

/** Failures in the middle of publishing an upload; a storage that fails on the thumbnail (needs libvips like MediaTests). */
@IntegrationTest
class MediaFailureTests {

    @Autowired Api api;
    @Autowired MockMvc mvc;
    @Autowired TestUsers users;
    @Autowired JdbcTemplate jdbc;
    @MockitoSpyBean MediaStorage storage;
    @Value("${blog.media.root}") Path root;

    private Set<String> mediaFiles() throws IOException {
        if (!Files.exists(root)) return Set.of();
        try (Stream<Path> walk = Files.walk(root)) {
            return walk.filter(Files::isRegularFile).map(p -> root.relativize(p).toString())
                    .filter(k -> !k.startsWith(".")).collect(Collectors.toSet());
        }
    }

    @Test
    void aFailingThumbnailPlacementTakesTheAlreadyPlacedDisplayFileOutAgain() throws Exception {
        var a = users.create();
        var post = UUID.fromString(api.as(a).send(org.springframework.http.HttpMethod.POST, "/api/v1/posts",
                "{\"markdown\":\"m\",\"state\":\"draft\",\"audience\":\"private\",\"tags\":[]}").expect(201).json("$.id"));
        var img = new BufferedImage(200, 100, BufferedImage.TYPE_INT_RGB);
        var g = img.createGraphics();
        g.setColor(Color.GREEN);
        g.fillRect(0, 0, 200, 100);
        g.dispose();
        var png = new ByteArrayOutputStream();
        ImageIO.write(img, "png", png);
        var token = mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/")).andReturn()
                .getResponse().getCookie("XSRF-TOKEN").getValue();
        doThrow(new IOException("disk full")).when(storage).place(any(), endsWith(".thumb.webp"));
        var before = mediaFiles();

        assertThatThrownBy(() -> mvc.perform(multipart("/api/v1/posts/" + a.id() + "/" + post + "/assets")
                .file(new MockMultipartFile("file", "x.png", "image/png", png.toByteArray()))
                .cookie(a.cookie(), new Cookie("XSRF-TOKEN", token)).header("X-XSRF-TOKEN", token))
                .andReturn()).hasRootCauseMessage("disk full");

        assertThat(mediaFiles()).as("no display file left without a row").isEqualTo(before);
        assertThat(jdbc.queryForObject("select count(*) from media_assets where author_id = ?", Long.class, a.id())).isZero();
    }
}
