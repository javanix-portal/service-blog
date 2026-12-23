package com.javanix.blog.media.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.HttpMethod.POST;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;

import com.javanix.blog.testkit.IntegrationTest;
import com.javanix.blog.testkit.TestUsers;
import com.javanix.blog.testkit.TestUsers.TestUser;
import com.javanix.portal.testkit.Api;
import jakarta.servlet.http.Cookie;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import java.util.zip.CRC32;
import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageTypeSpecifier;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;

/** Needs the libvips command line tools (vips, vipsheader, vipsthumbnail) on PATH or in BLOG_VIPS_DIRECTORY. */
@IntegrationTest
class MediaTests {

    @Autowired Api api;
    @Autowired MockMvc mvc;
    @Autowired TestUsers users;
    @Autowired JdbcTemplate jdbc;
    @Autowired MediaCleanupWorker cleanup;
    @Autowired MediaReconciler reconciler;
    @Value("${blog.media.root}") Path root;

    // ---- fixtures

    private static byte[] image(String format, int width, int height) throws Exception {
        var img = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        var g = img.createGraphics();
        g.setColor(Color.ORANGE);
        g.fillRect(0, 0, width, height);
        g.setColor(Color.BLUE);
        g.fillOval(width / 4, height / 4, width / 2, height / 2);
        g.dispose();
        var out = new ByteArrayOutputStream();
        ImageIO.write(img, format, out);
        return out.toByteArray();
    }

    private static byte[] animatedGif() throws Exception {
        var writer = ImageIO.getImageWritersByFormatName("gif").next();
        var out = new ByteArrayOutputStream();
        try (var ios = ImageIO.createImageOutputStream(out)) {
            writer.setOutput(ios);
            writer.prepareWriteSequence(null);
            for (var color : new Color[] {Color.RED, Color.GREEN, Color.BLUE}) {
                var img = new BufferedImage(40, 30, BufferedImage.TYPE_INT_RGB);
                var g = img.createGraphics();
                g.setColor(color);
                g.fillRect(0, 0, 40, 30);
                g.dispose();
                writer.writeToSequence(new IIOImage(img, null, writer.getDefaultImageMetadata(
                        ImageTypeSpecifier.createFromRenderedImage(img), null)), null);
            }
            writer.endWriteSequence();
        }
        return out.toByteArray();
    }

    /** A PNG whose header claims a huge size; nothing decodes it because the pixel bound rejects it from the header. */
    private static byte[] pngClaiming(int width, int height) {
        var out = new ByteArrayOutputStream();
        out.writeBytes(new byte[] {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n'});
        var ihdr = new ByteArrayOutputStream();
        ihdr.writeBytes(be(width));
        ihdr.writeBytes(be(height));
        ihdr.writeBytes(new byte[] {8, 2, 0, 0, 0});
        chunk(out, "IHDR", ihdr.toByteArray());
        chunk(out, "IEND", new byte[0]);
        return out.toByteArray();
    }

    private static void chunk(ByteArrayOutputStream out, String type, byte[] data) {
        out.writeBytes(be(data.length));
        var body = new ByteArrayOutputStream();
        body.writeBytes(type.getBytes(StandardCharsets.US_ASCII));
        body.writeBytes(data);
        out.writeBytes(body.toByteArray());
        var crc = new CRC32();
        crc.update(body.toByteArray());
        out.writeBytes(be((int) crc.getValue()));
    }

    private static byte[] be(int v) {
        return new byte[] {(byte) (v >>> 24), (byte) (v >>> 16), (byte) (v >>> 8), (byte) v};
    }

    private UUID newPost(TestUser owner, String markdown, String state, String audience) {
        var id = UUID.fromString(api.as(owner).send(POST, "/api/v1/posts",
                "{\"markdown\":\"m\",\"state\":\"draft\",\"audience\":\"private\",\"tags\":[]}").expect(201).json("$.id"));
        save(owner, id, markdown, state, audience);
        return id;
    }

    private void save(TestUser owner, UUID post, String markdown, String state, String audience) {
        api.as(owner).put("/api/v1/posts/" + owner.id() + "/" + post,
                "{\"markdown\":\"%s\",\"state\":\"%s\",\"audience\":\"%s\",\"tags\":[]}"
                        .formatted(markdown, state, audience)).expect(200);
    }

    private Api.Res upload(TestUser user, UUID author, UUID post, byte[] bytes, String name, String type) throws Exception {
        var token = mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/")).andReturn()
                .getResponse().getCookie("XSRF-TOKEN").getValue();
        var request = multipart("/api/v1/posts/" + author + "/" + post + "/assets")
                .file(new MockMultipartFile("file", name, type, bytes))
                .cookie(user.cookie(), new Cookie("XSRF-TOKEN", token)).header("X-XSRF-TOKEN", token);
        return new Api.Res(mvc.perform(request).andReturn().getResponse());
    }

    private static String assetUrl(UUID author, UUID post, String asset) {
        return "/api/v1/posts/" + author + "/" + post + "/assets/" + asset;
    }

    private long count(String fromWhere, Object... args) {
        return jdbc.queryForObject("select count(*) from " + fromWhere, Long.class, args);
    }

    private static boolean isWebp(byte[] b) {
        return b.length > 12 && new String(b, 0, 4, StandardCharsets.ISO_8859_1).equals("RIFF")
                && new String(b, 8, 4, StandardCharsets.ISO_8859_1).equals("WEBP");
    }

    // ---- upload and processing

    @Test
    void aLargeImageIsStoredAsWebpWithinTheBoxPlusAThumbnailAndReadByItsOwner() throws Exception {
        var a = users.create();
        var post = newPost(a, "m", "draft", "private");

        var res = upload(a, a.id(), post, image("png", 2000, 1500), "big.png", "image/png").expect(201);

        var id = res.<String>json("$.id");
        assertThat(res.<Boolean>json("$.animated")).isFalse();
        assertThat(res.<List<String>>json("$.variants[*].mediaType")).containsExactly("image/webp", "image/webp");
        assertThat(res.<Integer>json("$.variants[0].width")).isLessThanOrEqualTo(1024);
        assertThat(res.<Integer>json("$.variants[0].height")).isLessThanOrEqualTo(728);
        assertThat(res.<Integer>json("$.variants[1].width")).isLessThanOrEqualTo(320);
        assertThat(res.<Integer>json("$.variants[1].height")).isLessThanOrEqualTo(240);
        var display = api.as(a).get(assetUrl(a.id(), post, id)).expect(200);
        assertThat(display.header("Content-Type")).isEqualTo("image/webp");
        assertThat(display.header("X-Content-Type-Options")).isEqualTo("nosniff");
        assertThat(isWebp(display.raw().getContentAsByteArray())).isTrue();
        var thumb = api.as(a).get(assetUrl(a.id(), post, id) + "?variant=thumbnail").expect(200);
        assertThat(isWebp(thumb.raw().getContentAsByteArray())).isTrue();
        assertThat(thumb.raw().getContentAsByteArray().length).isLessThan(display.raw().getContentAsByteArray().length);
        assertThat(count("media_assets where id = ?", UUID.fromString(id))).isEqualTo(1);
    }

    @Test
    void jpegAndStaticGifAreAccepted() throws Exception {
        var a = users.create();
        var post = newPost(a, "m", "draft", "private");

        upload(a, a.id(), post, image("jpg", 300, 200), "p.jpg", "image/jpeg").expect(201);
        upload(a, a.id(), post, image("gif", 300, 200), "p.gif", "image/gif").expect(201);
    }

    @Test
    void anAnimatedGifStaysAnimated() throws Exception {
        var a = users.create();
        var post = newPost(a, "m", "draft", "private");

        var res = upload(a, a.id(), post, animatedGif(), "a.gif", "image/gif").expect(201);

        assertThat(res.<Boolean>json("$.animated")).isTrue();
        var bytes = api.as(a).get(assetUrl(a.id(), post, res.json("$.id"))).expect(200).raw().getContentAsByteArray();
        assertThat(isWebp(bytes)).isTrue();
        assertThat(new String(bytes, 12, 4, StandardCharsets.ISO_8859_1)).isEqualTo("VP8X");
        assertThat(bytes[20] & 0x02).as("animation flag of the WebP header").isNotZero();
    }

    @Test
    void aSmallAnimationIsNotEnlarged() throws Exception {
        var a = users.create();
        var post = newPost(a, "m", "draft", "private");

        var res = upload(a, a.id(), post, animatedGif(), "a.gif", "image/gif").expect(201);

        var bytes = api.as(a).get(assetUrl(a.id(), post, res.json("$.id"))).expect(200).raw().getContentAsByteArray();
        // VP8X canvas size: 24-bit little-endian width-1 at byte 24 and height-1 at byte 27
        int width = 1 + ((bytes[24] & 0xff) | (bytes[25] & 0xff) << 8 | (bytes[26] & 0xff) << 16);
        int height = 1 + ((bytes[27] & 0xff) | (bytes[28] & 0xff) << 8 | (bytes[29] & 0xff) << 16);
        assertThat(width).isEqualTo(40);
        assertThat(height).isEqualTo(30);
    }

    @Test
    void theTypeComesFromTheBytesNotFromTheNameOrTheDeclaredType() throws Exception {
        var a = users.create();
        var post = newPost(a, "m", "draft", "private");

        var res = upload(a, a.id(), post, "not an image at all, just text".getBytes(StandardCharsets.UTF_8), "x.png", "image/png");
        var script = upload(a, a.id(), post, "<html><script>alert(1)</script></html>".getBytes(StandardCharsets.UTF_8), "x.svg",
                "image/svg+xml");

        assertThat(res.raw().getStatus()).isEqualTo(400);
        assertThat(script.raw().getStatus()).isEqualTo(400);
        assertThat(count("media_assets where author_id = ?", a.id())).isZero();
    }

    @Test
    void aDamagedImageAndAPixelBombAreRejectedBeforeAnythingIsStored() throws Exception {
        var a = users.create();
        var post = newPost(a, "m", "draft", "private");
        var truncated = java.util.Arrays.copyOf(image("png", 400, 300), 200);

        assertThat(upload(a, a.id(), post, truncated, "t.png", "image/png").raw().getStatus()).isEqualTo(400);
        assertThat(upload(a, a.id(), post, pngClaiming(10_000, 10_000), "bomb.png", "image/png").raw().getStatus()).isEqualTo(400);

        assertThat(count("media_assets where author_id = ?", a.id())).isZero();
    }

    @Test
    void aStaticUploadOverTenMegabytesIsRejected() throws Exception {
        var a = users.create();
        var post = newPost(a, "m", "draft", "private");
        var big = new byte[10 * 1024 * 1024 + 1];
        System.arraycopy(image("png", 10, 10), 0, big, 0, 40);

        assertThat(upload(a, a.id(), post, big, "big.png", "image/png").raw().getStatus()).isEqualTo(413);
        assertThat(count("media_assets where author_id = ?", a.id())).isZero();
    }

    @Test
    void uploadIsOwnerOnlyAndPostScoped() throws Exception {
        var f = users.two();
        var post = newPost(f.a(), "m", "published", "public");

        upload(f.b(), f.a().id(), post, image("png", 20, 20), "x.png", "image/png").expectNotFound();
        upload(f.a(), f.a().id(), UUID.randomUUID(), image("png", 20, 20), "x.png", "image/png").expectNotFound();
        assertThat(api.send(POST, "/api/v1/posts/" + f.a().id() + "/" + post + "/assets", "").raw().getStatus()).isEqualTo(401);

        assertThat(count("media_assets where post_id = ?", post)).isZero();
    }

    @Test
    void theAccountQuotaCountsProcessedBytesAndRejectsTheOverflow() throws Exception {
        var a = users.create();
        var post = newPost(a, "m", "draft", "private");
        jdbc.update("""
                insert into media_assets(author_id, post_id, id, media_type, width, height, stored_bytes, animated, file_key, created_at)
                values (?,?,?, 'image/webp', 10, 10, ?, false, ?, now())""", a.id(), post, UUID.randomUUID(),
                100L * 1024 * 1024 - 10, "quota-" + UUID.randomUUID());

        var res = upload(a, a.id(), post, image("png", 600, 400), "x.png", "image/png");

        res.expectProblem(422, "limit_reached");
        assertThat(count("media_assets where author_id = ?", a.id())).isEqualTo(1);
    }

    @Test
    void uploadsAreLimitedPerUserAndMinute() throws Exception {
        var f = users.two();
        var post = newPost(f.a(), "m", "draft", "private");
        var other = newPost(f.b(), "m", "draft", "private");
        var tiny = "<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 4 4\"><rect width=\"4\" height=\"4\"/></svg>"
                .getBytes(StandardCharsets.UTF_8);

        for (int i = 0; i < 20; i++) upload(f.a(), f.a().id(), post, tiny, "t.svg", "image/svg+xml").expect(201);

        upload(f.a(), f.a().id(), post, tiny, "t.svg", "image/svg+xml").expectProblem(422, "limit_reached");
        upload(f.b(), f.b().id(), other, tiny, "t.svg", "image/svg+xml").expect(201);
    }

    // ---- SVG

    private static final String DIRTY_SVG = """
            <svg xmlns="http://www.w3.org/2000/svg" xmlns:xlink="http://www.w3.org/1999/xlink" viewBox="0 0 2000 1000" onload="alert(1)">
              <script>alert(1)</script>
              <style>rect { fill: url(http://evil.example/x) }</style>
              <foreignObject><div xmlns="http://www.w3.org/1999/xhtml">hi</div></foreignObject>
              <image href="http://evil.example/track.png" width="10" height="10"/>
              <a xlink:href="javascript:alert(1)"><rect width="50" height="50" fill="red" onclick="alert(2)" style="background:url(x)"/></a>
              <rect id="ok" x="10" y="10" width="100" height="100" fill="#00f"/>
              <use xlink:href="#ok"/>
              <use xlink:href="http://evil.example/sprite.svg#a"/>
            </svg>""";

    @Test
    void anSvgIsSanitizedAndServedAsAnInertImage() throws Exception {
        var a = users.create();
        var post = newPost(a, "m", "draft", "private");

        var res = upload(a, a.id(), post, DIRTY_SVG.getBytes(StandardCharsets.UTF_8), "d.svg", "image/svg+xml").expect(201);

        assertThat(res.<List<String>>json("$.variants[*].mediaType")).containsExactly("image/svg+xml");
        assertThat(res.<Integer>json("$.variants[0].width")).isEqualTo(1024);
        assertThat(res.<Integer>json("$.variants[0].height")).isEqualTo(512);
        var read = api.as(a).get(assetUrl(a.id(), post, res.json("$.id"))).expect(200);
        assertThat(read.header("Content-Type")).startsWith("image/svg+xml");
        assertThat(read.header("Content-Security-Policy")).contains("default-src 'none'").contains("sandbox");
        var svg = read.body();
        assertThat(svg).contains("<rect").contains("fill=\"#00f\"").contains("href=\"#ok\"");
        assertThat(svg.toLowerCase()).doesNotContain("script", "onload", "onclick", "foreignobject", "evil.example", "javascript:",
                "<style", "<image", "background");
        assertThat(api.as(a).get(assetUrl(a.id(), post, res.<String>json("$.id")) + "?variant=thumbnail").raw().getStatus())
                .as("an SVG has no thumbnail").isEqualTo(404);
    }

    @Test
    void anSvgWithADoctypeOrWithoutASizeIsRejected() throws Exception {
        var a = users.create();
        var post = newPost(a, "m", "draft", "private");
        var entity = "<?xml version=\"1.0\"?><!DOCTYPE svg [<!ENTITY x \"boom\">]><svg xmlns=\"http://www.w3.org/2000/svg\" width=\"5\" height=\"5\">&x;</svg>";
        var noSize = "<svg xmlns=\"http://www.w3.org/2000/svg\"><rect width=\"5\" height=\"5\"/></svg>";

        assertThat(upload(a, a.id(), post, entity.getBytes(StandardCharsets.UTF_8), "e.svg", "image/svg+xml").raw().getStatus())
                .isEqualTo(400);
        assertThat(upload(a, a.id(), post, noSize.getBytes(StandardCharsets.UTF_8), "n.svg", "image/svg+xml").raw().getStatus())
                .isEqualTo(400);
    }

    // ---- authorized reads

    @Test
    void anAssetIsReadableByTheOwnerAlwaysAndByOthersOnlyOfAPublishedPublicPost() throws Exception {
        var f = users.two();
        var post = newPost(f.a(), "m", "draft", "private");
        var id = upload(f.a(), f.a().id(), post, image("png", 50, 50), "x.png", "image/png").<String>json("$.id");
        var url = assetUrl(f.a().id(), post, id);

        for (var state : new String[][] {{"draft", "private"}, {"draft", "public"}, {"published", "private"}}) {
            save(f.a(), post, "m", state[0], state[1]);
            api.as(f.a()).get(url).expect(200);
            api.get(url).expectNotFound();
            api.as(f.b()).get(url).expectNotFound();
            api.get(url + "?variant=thumbnail").expectNotFound();
        }
        save(f.a(), post, "m", "published", "public");

        assertThat(isWebp(api.get(url).expect(200).raw().getContentAsByteArray())).isTrue();
        api.as(f.b()).get(url).expect(200);
        api.get(url + "?variant=thumbnail").expect(200);
        // back to private: the very next request is 404 again, nothing was cached on the server side
        save(f.a(), post, "m", "published", "private");
        api.get(url).expectNotFound();
    }

    @Test
    void anAssetIsOnlyFoundUnderItsOwnPostAndAuthor() throws Exception {
        var f = users.two();
        var one = newPost(f.a(), "m", "published", "public");
        var two = newPost(f.a(), "m", "published", "public");
        var id = upload(f.a(), f.a().id(), one, image("png", 50, 50), "x.png", "image/png").<String>json("$.id");

        api.get(assetUrl(f.a().id(), one, id)).expect(200);
        api.get(assetUrl(f.a().id(), two, id)).expectNotFound();
        api.get(assetUrl(f.b().id(), one, id)).expectNotFound();
        api.get(assetUrl(f.a().id(), one, UUID.randomUUID().toString())).expectNotFound();
    }

    // ---- ZIP export

    private org.springframework.mock.web.MockHttpServletResponse exportZip(TestUser user, UUID author, UUID post) throws Exception {
        return download(user, "/api/v1/posts/" + author + "/" + post + "/export.zip");
    }

    private org.springframework.mock.web.MockHttpServletResponse download(TestUser user, String path) throws Exception {
        var request = org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(path);
        if (user != null) request.cookie(user.cookie());
        var result = mvc.perform(request).andReturn();
        if (result.getRequest().isAsyncStarted()) {
            result = mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch(result)).andReturn();
        }
        return result.getResponse();
    }

    private static java.util.Map<String, byte[]> unzip(byte[] zip) throws Exception {
        var entries = new java.util.LinkedHashMap<String, byte[]>();
        try (var in = new java.util.zip.ZipInputStream(new java.io.ByteArrayInputStream(zip))) {
            for (var e = in.getNextEntry(); e != null; e = in.getNextEntry()) entries.put(e.getName(), in.readAllBytes());
        }
        return entries;
    }

    @Test
    void theOwnerExportsAPostAsZipWithItsMarkdownAndOnlyTheReferencedImages() throws Exception {
        var a = users.create();
        var post = newPost(a, "m", "draft", "private");
        var used = upload(a, a.id(), post, image("png", 120, 80), "u.png", "image/png").<String>json("$.id");
        var svg = upload(a, a.id(), post, "<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 10 10\"><rect width=\"10\" height=\"10\"/></svg>"
                .getBytes(StandardCharsets.UTF_8), "s.svg", "image/svg+xml").<String>json("$.id");
        var unused = upload(a, a.id(), post, image("png", 20, 20), "n.png", "image/png").<String>json("$.id");
        var missing = UUID.randomUUID();
        save(a, post, "# T\\n![a](media:" + used + ") ![b](media:" + svg + ") ![a again](media:" + used + ") ![c](media:" + missing + ")",
                "draft", "private");

        var res = exportZip(a, a.id(), post);

        assertThat(res.getStatus()).isEqualTo(200);
        assertThat(res.getContentType()).isEqualTo("application/zip");
        assertThat(res.getHeader("Content-Disposition")).contains("attachment").contains("post-" + post + ".zip");
        var entries = unzip(res.getContentAsByteArray());
        assertThat(entries.keySet()).containsExactlyInAnyOrder("post.md", "media/" + used + ".webp", "media/" + svg + ".svg");
        var markdown = new String(entries.get("post.md"), StandardCharsets.UTF_8);
        assertThat(markdown).contains("![a](media/" + used + ".webp)").contains("![a again](media/" + used + ".webp)")
                .contains("![b](media/" + svg + ".svg)").contains("media:" + missing).doesNotContain("media:" + used);
        assertThat(entries.get("media/" + used + ".webp"))
                .isEqualTo(api.as(a).get(assetUrl(a.id(), post, used)).raw().getContentAsByteArray());
        assertThat(entries).doesNotContainKey("media/" + unused + ".webp");
    }

    @Test
    void theAccountExportZipCarriesTheJsonAndEveryImageOfTheAccountOnly() throws Exception {
        var f = users.two();
        var one = newPost(f.a(), "one", "draft", "private");
        var two = newPost(f.a(), "two", "published", "public");
        var first = upload(f.a(), f.a().id(), one, image("png", 60, 40), "a.png", "image/png").<String>json("$.id");
        var second = upload(f.a(), f.a().id(), two, image("jpeg", 70, 50), "b.jpg", "image/jpeg").<String>json("$.id");
        var other = newPost(f.b(), "other", "draft", "private");
        var foreign = upload(f.b(), f.b().id(), other, image("png", 30, 30), "c.png", "image/png").<String>json("$.id");

        var res = download(f.a(), "/api/v1/me/export.zip");

        assertThat(res.getStatus()).isEqualTo(200);
        assertThat(res.getContentType()).isEqualTo("application/zip");
        var entries = unzip(res.getContentAsByteArray());
        assertThat(entries.keySet()).containsExactlyInAnyOrder("account.json", "media/" + one + "/" + first + ".webp",
                "media/" + two + "/" + second + ".webp");
        assertThat(new String(entries.get("account.json"), StandardCharsets.UTF_8)).contains(one.toString()).doesNotContain(foreign);
        assertThat(entries.get("media/" + one + "/" + first + ".webp"))
                .isEqualTo(api.as(f.a()).get(assetUrl(f.a().id(), one, first)).raw().getContentAsByteArray());
        assertThat(download(null, "/api/v1/me/export.zip").getStatus()).isEqualTo(401);
    }

    @Test
    void anUnknownVariantIsABadRequest() throws Exception {
        var a = users.create();
        var post = newPost(a, "m", "draft", "private");
        var id = upload(a, a.id(), post, image("png", 50, 50), "a.png", "image/png").<String>json("$.id");

        api.as(a).get(assetUrl(a.id(), post, id) + "?variant=original").expect(400);
    }

    @Test
    void theExportIsOwnerOnly() throws Exception {
        var f = users.two();
        var post = newPost(f.a(), "m", "published", "public");

        assertThat(exportZip(f.b(), f.a().id(), post).getStatus()).isEqualTo(404);
        assertThat(exportZip(null, f.a().id(), post).getStatus()).isEqualTo(401);
        assertThat(exportZip(f.a(), f.a().id(), UUID.randomUUID()).getStatus()).isEqualTo(404);
        assertThat(exportZip(f.a(), f.a().id(), post).getStatus()).isEqualTo(200);
    }

    // ---- cleanup

    private String key(String assetId) {
        return jdbc.queryForObject("select file_key from media_assets where id = ?", String.class, UUID.fromString(assetId));
    }

    @Test
    void savingRemovesAssetsTheMarkdownNoLongerReferencesOnlyAfterTheGracePeriod() throws Exception {
        var a = users.create();
        var post = newPost(a, "m", "draft", "private");
        var kept = upload(a, a.id(), post, image("png", 30, 30), "k.png", "image/png").<String>json("$.id");
        var unused = upload(a, a.id(), post, image("png", 30, 30), "u.png", "image/png").<String>json("$.id");
        var fresh = upload(a, a.id(), post, image("png", 30, 30), "f.png", "image/png").<String>json("$.id");
        jdbc.update("update media_assets set created_at = now() - interval '1 hour' where id in (?, ?)",
                UUID.fromString(kept), UUID.fromString(unused));

        save(a, post, "![x](media:" + kept + ")", "draft", "private");

        assertThat(count("media_assets where id = ?", UUID.fromString(kept))).as("referenced").isEqualTo(1);
        assertThat(count("media_assets where id = ?", UUID.fromString(fresh))).as("inside the grace period").isEqualTo(1);
        assertThat(count("media_assets where id = ?", UUID.fromString(unused))).as("old and unreferenced").isZero();
    }

    @Test
    void theCleanupWorkerDeletesTheFilesOfADeletedPostAndThenTheQueueRow() throws Exception {
        var a = users.create();
        var post = newPost(a, "m", "draft", "private");
        var id = upload(a, a.id(), post, image("png", 80, 60), "x.png", "image/png").<String>json("$.id");
        var key = key(id);
        var display = root.resolve(key);
        var thumb = root.resolve(key.replace(".webp", ".thumb.webp"));
        assertThat(display).exists();
        assertThat(thumb).exists();

        api.as(a).delete("/api/v1/posts/" + a.id() + "/" + post).expect(204);
        assertThat(count("media_cleanup where file_key = ?", key)).as("queued by the trigger").isEqualTo(1);
        assertThat(display).as("still there until the worker runs").exists();
        cleanup.runOnce();

        assertThat(display).doesNotExist();
        assertThat(thumb).doesNotExist();
        assertThat(count("media_cleanup where file_key = ?", key)).isZero();
    }

    @Test
    void accountErasureQueuesAndCleansEveryFile() throws Exception {
        var a = users.create();
        var one = newPost(a, "m", "draft", "private");
        var two = newPost(a, "m", "draft", "private");
        var keys = List.of(
                key(upload(a, a.id(), one, image("png", 40, 40), "1.png", "image/png").json("$.id")),
                key(upload(a, a.id(), two, image("png", 40, 40), "2.png", "image/png").json("$.id")));

        api.as(a).delete("/api/v1/me").expect(204);
        cleanup.runOnce();

        for (var key : keys) {
            assertThat(root.resolve(key)).doesNotExist();
            assertThat(count("media_cleanup where file_key = ?", key)).isZero();
        }
    }

    @Test
    void aFailingCleanupStaysQueuedWithAttemptsAndAnErrorClass() throws Exception {
        var bad = "../outside-" + UUID.randomUUID() + ".webp";
        jdbc.update("insert into media_cleanup(id, file_key, created_at) values (?,?, now())", UUID.randomUUID(), bad);

        cleanup.runOnce();

        var row = jdbc.queryForMap("select attempts, last_error_class, next_attempt_at > now() as later from media_cleanup where file_key = ?", bad);
        assertThat(((Number) row.get("attempts")).intValue()).isEqualTo(1);
        assertThat(row.get("last_error_class")).isEqualTo("IllegalArgumentException");
        assertThat(row.get("later")).isEqualTo(true);
        jdbc.update("delete from media_cleanup where file_key = ?", bad);
    }

    @Test
    void noFileIsLeftBehindByARejectedUpload() throws Exception {
        var a = users.create();
        var post = newPost(a, "m", "draft", "private");
        var before = Files.exists(root.resolve(".tmp")) ? Files.list(root.resolve(".tmp")).count() : 0;

        upload(a, a.id(), post, "garbage".getBytes(StandardCharsets.UTF_8), "g.png", "image/png");
        upload(a, a.id(), post, pngClaiming(10_000, 10_000), "bomb.png", "image/png");

        var after = Files.exists(root.resolve(".tmp")) ? Files.list(root.resolve(".tmp")).count() : 0;
        assertThat(after).isEqualTo(before);
    }

    // ---- reconciliation of the volume with the database

    private Path stray(String name, boolean old) throws Exception {
        var file = root.resolve("zz").resolve(name);
        Files.createDirectories(file.getParent());
        Files.writeString(file, "stray");
        if (old) Files.setLastModifiedTime(file, java.nio.file.attribute.FileTime.from(java.time.Instant.now().minusSeconds(7200)));
        return file;
    }

    @Test
    void reconciliationReportsOrphanFilesAndOnlyFixModeDeletesThemButNeverAFreshOrAReferencedOne() throws Exception {
        var a = users.create();
        var post = newPost(a, "m", "draft", "private");
        var id = upload(a, a.id(), post, image("png", 60, 40), "x.png", "image/png").<String>json("$.id");
        var key = key(id);
        var orphan = stray("orphan-" + UUID.randomUUID() + ".webp", true);
        var orphanThumb = stray("orphan-" + UUID.randomUUID() + ".thumb.webp", true);
        var fresh = stray("fresh-" + UUID.randomUUID() + ".webp", false);
        var queuedKey = "zz/queued-" + UUID.randomUUID() + ".webp";
        var queued = stray(Path.of(queuedKey).getFileName().toString(), true);
        jdbc.update("insert into media_cleanup(id, file_key, created_at) values (?,?, now())", UUID.randomUUID(), queuedKey);
        Files.createDirectories(root.resolve(".tmp"));
        var scratch = Files.createTempFile(root.resolve(".tmp"), "upload-", ".webp");
        Files.setLastModifiedTime(scratch, java.nio.file.attribute.FileTime.from(java.time.Instant.now().minusSeconds(7200)));

        var report = reconciler.run(false);

        assertThat(report.orphanFiles()).isGreaterThanOrEqualTo(2);
        assertThat(report.removedFiles()).isZero();
        assertThat(orphan).exists();
        assertThat(reconciler.run(true).removedFiles()).isGreaterThanOrEqualTo(2);
        assertThat(orphan).doesNotExist();
        assertThat(orphanThumb).doesNotExist();
        assertThat(fresh).as("younger than the minimum age").exists();
        assertThat(queued).as("the cleanup worker owns it").exists();
        assertThat(scratch).as("a stale scratch file is swept, whatever the fix mode").doesNotExist();
        assertThat(root.resolve(key)).as("referenced").exists();
        assertThat(root.resolve(key.replace(".webp", ".thumb.webp"))).as("thumbnail of a referenced file").exists();
        Files.deleteIfExists(fresh);
        Files.deleteIfExists(queued);
        jdbc.update("delete from media_cleanup where file_key = ?", queuedKey);
    }

    @Test
    void reconciliationReportsRowsWhoseFileIsMissingAndKeepsThem() throws Exception {
        var a = users.create();
        var post = newPost(a, "m", "draft", "private");
        var id = upload(a, a.id(), post, image("png", 60, 40), "x.png", "image/png").<String>json("$.id");
        Files.delete(root.resolve(key(id).replace(".webp", ".thumb.webp")));

        var report = reconciler.run(true);

        assertThat(report.missingFiles()).isGreaterThanOrEqualTo(1);
        assertThat(report.missingSample()).contains(id);
        assertThat(count("media_assets where id = ?", UUID.fromString(id))).as("user data is never deleted by a check").isEqualTo(1);
    }

    @Test
    void onlyStaleScratchFilesAreSweptAndNeverTheMediaFiles() throws Exception {
        var dir = Files.createDirectories(root.resolve(".tmp"));
        var stale = Files.createTempFile(dir, "upload-", ".zip");
        Files.setLastModifiedTime(stale, java.nio.file.attribute.FileTime.from(java.time.Instant.now().minusSeconds(2 * 3600)));
        var fresh = Files.createTempFile(dir, "upload-", ".webp");

        reconciler.run(false);

        assertThat(stale).doesNotExist();
        assertThat(fresh).as("a running request may still own it").exists();
        Files.deleteIfExists(fresh);
    }

    // ---- limits and hardening

    private static byte[] manyFrameGif(int frames, int size) throws Exception {
        var writer = ImageIO.getImageWritersByFormatName("gif").next();
        var out = new ByteArrayOutputStream();
        try (var ios = ImageIO.createImageOutputStream(out)) {
            writer.setOutput(ios);
            writer.prepareWriteSequence(null);
            var img = new BufferedImage(size, size, BufferedImage.TYPE_INT_RGB);
            for (int i = 0; i < frames; i++) {
                var g = img.createGraphics();
                g.setColor(i % 2 == 0 ? Color.RED : Color.BLUE);
                g.fillRect(0, 0, size, size);
                g.dispose();
                writer.writeToSequence(new IIOImage(img, null, writer.getDefaultImageMetadata(
                        ImageTypeSpecifier.createFromRenderedImage(img), null)), null);
            }
            writer.endWriteSequence();
        }
        return out.toByteArray();
    }

    @Test
    void theInPixelBoundCoversAllFramesOfAnAnimation() throws Exception {
        var a = users.create();
        var post = newPost(a, "m", "draft", "private");
        var gif = manyFrameGif(250, 500); // 62.5 million pixels over all frames, 250 thousand in each

        assertThat(gif.length).as("small on the wire, big once decoded").isLessThan(1024 * 1024);
        assertThat(upload(a, a.id(), post, gif, "bomb.gif", "image/gif").raw().getStatus()).isEqualTo(400);
        assertThat(count("media_assets where author_id = ?", a.id())).isZero();
    }

    // an animated WebP of 3 frames whose EXIF orientation is 6
    private static final String ROTATED_ANIMATION = "UklGRnQBAABXRUJQVlA4WAoAAAAKAAAAJwAAEwAAQU5JTQYAAAAAAAAAAABBTk1GYgAAAAAAAAAAACcAABMAAGQAAAJWUDggSgAAANADAJ0BKigAFAA+bTaXSKQjIiElaACADYlnAND6gH4AArRcgxcMAAD+8JtD/+QXLC65Gv/8gP+QH/ID/+QH/5a0L0/y0YcUAAAAQU5NRlYAAAAAAAAAAAAnAAATAABkAAAAVlA4ID4AAAA0AwCdASooABQAPm0ukUiCVgAA2JZwB2APwABNzqFsGSIAAP7wsDf//kFywuuRr//5sCua5+lv+x58/sd4AEFOTUZYAAAAAAAAAAAAJwAAEwAAZAAAAFZQOCBAAAAA9AIAnQEqKAAUAD5tLpFIglYAANiWcAdgAExPoWwZIgAA/vkd2//+QH/+QH/+QH/8gP/+IXeyHP/yGWn/IYAAAEVYSUYgAAAARXhpZgAATU0AKgAAAAgAAQESAAMAAAABAAYAAAAAAAA=";

    @Test
    void anAnimationWithAnExifRotationIsRejectedInsteadOfBeingStoredUnrotated() throws Exception {
        var a = users.create();
        var post = newPost(a, "m", "draft", "private");

        assertThat(upload(a, a.id(), post, java.util.Base64.getDecoder().decode(ROTATED_ANIMATION), "r.webp", "image/webp")
                .raw().getStatus()).isEqualTo(400);
    }

    @Test
    void aSmallAnimationKeepsItsFrames() throws Exception {
        var a = users.create();
        var post = newPost(a, "m", "draft", "private");

        var id = upload(a, a.id(), post, animatedGif(), "a.gif", "image/gif").expect(201).<String>json("$.id");

        var file = root.resolve(key(id));
        var out = new ProcessBuilder("vipsheader", "-f", "n-pages", file.toString()).redirectErrorStream(true).start();
        assertThat(new String(out.getInputStream().readAllBytes(), StandardCharsets.UTF_8).strip()).isEqualTo("3");
    }

    @Test
    void anSvgUseBombIsRejected() throws Exception {
        var a = users.create();
        var post = newPost(a, "m", "draft", "private");
        var nested = new StringBuilder("<svg xmlns=\"http://www.w3.org/2000/svg\" xmlns:xlink=\"http://www.w3.org/1999/xlink\" "
                + "viewBox=\"0 0 10 10\"><defs><rect id=\"l0\" width=\"1\" height=\"1\"/>");
        for (int i = 1; i <= 9; i++) {
            nested.append("<g id=\"l").append(i).append("\">");
            for (int k = 0; k < 10; k++) nested.append("<use xlink:href=\"#l").append(i - 1).append("\"/>");
            nested.append("</g>");
        }
        nested.append("</defs><use xlink:href=\"#l9\"/></svg>");
        var many = new StringBuilder("<svg xmlns=\"http://www.w3.org/2000/svg\" xmlns:xlink=\"http://www.w3.org/1999/xlink\" "
                + "viewBox=\"0 0 10 10\"><rect id=\"r\" width=\"1\" height=\"1\"/>");
        many.append("<use xlink:href=\"#r\"/>".repeat(51)).append("</svg>");

        assertThat(upload(a, a.id(), post, nested.toString().getBytes(StandardCharsets.UTF_8), "n.svg", "image/svg+xml")
                .raw().getStatus()).isEqualTo(400);
        assertThat(upload(a, a.id(), post, many.toString().getBytes(StandardCharsets.UTF_8), "m.svg", "image/svg+xml")
                .raw().getStatus()).isEqualTo(400);
    }

    // ---- export of a damaged volume

    @Test
    void aMissingFileIsListedInMissingTxtInsteadOfBecomingAnEmptyEntry() throws Exception {
        var a = users.create();
        var post = newPost(a, "m", "draft", "private");
        var kept = upload(a, a.id(), post, image("png", 60, 40), "k.png", "image/png").<String>json("$.id");
        var lost = upload(a, a.id(), post, image("png", 60, 40), "l.png", "image/png").<String>json("$.id");
        save(a, post, "![k](media:" + kept + ") ![l](media:" + lost + ")", "draft", "private");
        Files.delete(root.resolve(key(lost)));

        var post1 = unzip(exportZip(a, a.id(), post).getContentAsByteArray());
        var account = unzip(download(a, "/api/v1/me/export.zip").getContentAsByteArray());

        assertThat(post1.keySet()).containsExactlyInAnyOrder("post.md", "media/" + kept + ".webp", "MISSING.txt");
        assertThat(new String(post1.get("MISSING.txt"), StandardCharsets.UTF_8)).contains(lost).doesNotContain(kept);
        assertThat(account.keySet()).contains("account.json", "MISSING.txt", "media/" + post + "/" + kept + ".webp")
                .doesNotContain("media/" + post + "/" + lost + ".webp");
    }

    // ---- concurrency

    @Test
    void twoParallelUploadsThatTogetherExceedTheQuotaLetExactlyOneIn() throws Exception {
        var measure = users.create();
        var measurePost = newPost(measure, "m", "draft", "private");
        var png = image("png", 600, 400);
        var probe = upload(measure, measure.id(), measurePost, png, "p.png", "image/png").expect(201);
        long one = probe.<List<Number>>json("$.variants[*].bytes").stream().mapToLong(Number::longValue).sum();

        var a = users.create();
        var post = newPost(a, "m", "draft", "private");
        jdbc.update("""
                insert into media_assets(author_id, post_id, id, media_type, width, height, stored_bytes, animated, file_key, created_at)
                values (?,?,?, 'image/webp', 10, 10, ?, false, ?, now())""", a.id(), post, UUID.randomUUID(),
                10L * 1024 * 1024 - one - one / 2, "quota-" + UUID.randomUUID());

        var pool = java.util.concurrent.Executors.newFixedThreadPool(2);
        var start = new java.util.concurrent.CountDownLatch(1);
        try {
            List<java.util.concurrent.Future<Integer>> results = new java.util.ArrayList<>();
            for (int i = 0; i < 2; i++) {
                results.add(pool.submit(() -> {
                    start.await();
                    return upload(a, a.id(), post, png, "q.png", "image/png").raw().getStatus();
                }));
            }
            start.countDown();
            var statuses = new java.util.ArrayList<Integer>();
            for (var r : results) statuses.add(r.get());
            assertThat(statuses).containsExactlyInAnyOrder(201, 422);
        } finally {
            pool.shutdownNow();
        }
        assertThat(count("media_assets where author_id = ?", a.id())).isEqualTo(2);
    }
}
