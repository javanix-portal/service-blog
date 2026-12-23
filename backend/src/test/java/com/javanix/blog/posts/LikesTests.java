package com.javanix.blog.posts;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.HttpMethod.POST;

import com.javanix.blog.testkit.IntegrationTest;
import com.javanix.blog.testkit.TestUsers;
import com.javanix.blog.testkit.TestUsers.TestUser;
import com.javanix.portal.testkit.Api;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

@IntegrationTest
class LikesTests {

    @Autowired Api api;
    @Autowired TestUsers users;

    private UUID post(TestUser owner, String state, String audience) {
        var id = UUID.fromString(api.as(owner).send(POST, "/api/v1/posts",
                "{\"markdown\":\"m\",\"state\":\"draft\",\"audience\":\"private\",\"tags\":[]}").expect(201).json("$.id"));
        api.as(owner).put("/api/v1/posts/" + owner.id() + "/" + id,
                "{\"markdown\":\"m\",\"state\":\"%s\",\"audience\":\"%s\",\"tags\":[]}".formatted(state, audience))
                .expect(200);
        return id;
    }

    private static String like(TestUser author, UUID post) {
        return "/api/v1/posts/" + author.id() + "/" + post + "/like";
    }

    @Test
    void likingIsIdempotentAndTheCountAndTheViewerFlagFollow() {
        var f = users.two();
        var id = post(f.a(), "published", "public");

        var first = api.as(f.b()).put(like(f.a(), id), "").expect(200);
        var again = api.as(f.b()).put(like(f.a(), id), "").expect(200);

        assertThat(first.<Boolean>json("$.liked")).isTrue();
        assertThat(first.<Integer>json("$.likeCount")).isEqualTo(1);
        assertThat(again.<Integer>json("$.likeCount")).isEqualTo(1);
        var read = api.as(f.b()).get("/api/v1/posts/" + f.a().id() + "/" + id).expect(200);
        assertThat(read.<Boolean>json("$.liked")).isTrue();
        assertThat(read.<Integer>json("$.likeCount")).isEqualTo(1);
        // the anonymous reader and the author see the count, never the identity, and no liked flag of their own
        var anonymous = api.get("/api/v1/posts/" + f.a().id() + "/" + id).expect(200);
        assertThat(anonymous.<Boolean>json("$.liked")).isFalse();
        assertThat(anonymous.<Integer>json("$.likeCount")).isEqualTo(1);
        assertThat(anonymous.body()).doesNotContain(f.b().id().toString());
        assertThat(api.as(f.a()).get("/api/v1/posts/" + f.a().id() + "/" + id).<Boolean>json("$.liked")).isFalse();
    }

    @Test
    void unlikingRemovesTheLikeAndIsIdempotent() {
        var f = users.two();
        var id = post(f.a(), "published", "public");
        api.as(f.b()).put(like(f.a(), id), "").expect(200);

        api.as(f.b()).delete(like(f.a(), id)).expect(204);
        api.as(f.b()).delete(like(f.a(), id)).expect(204);

        assertThat(api.get("/api/v1/posts/" + f.a().id() + "/" + id).<Integer>json("$.likeCount")).isZero();
    }

    @Test
    void onlyAPublishedPublicPostCanBeLiked() {
        var f = users.two();
        for (var combo : new String[][] {{"draft", "private"}, {"draft", "public"}, {"published", "private"}}) {
            var id = post(f.a(), combo[0], combo[1]);
            api.as(f.b()).put(like(f.a(), id), "").expectNotFound();
        }
        api.as(f.b()).put(like(f.a(), UUID.randomUUID()), "").expectNotFound();
    }

    @Test
    void likesNeedASessionAndACsrfToken() {
        var f = users.two();
        var id = post(f.a(), "published", "public");

        api.put(like(f.a(), id), "").expectProblem(401, "unauthorized");
        api.delete(like(f.a(), id)).expectProblem(401, "unauthorized");
        api.as(f.b()).noCsrf().put(like(f.a(), id), "").expectProblem(403, "csrf");
    }

    @Test
    void concurrentLikesOfOneUserCountOnce() throws Exception {
        var f = users.two();
        var id = post(f.a(), "published", "public");
        var pool = Executors.newFixedThreadPool(6);
        try {
            var futures = IntStream.range(0, 6).mapToObj(i -> pool.submit(
                    () -> api.as(f.b()).put(like(f.a(), id), "").raw().getStatus())).toList();
            for (var future : futures) assertThat(future.get()).isEqualTo(200);
        } finally {
            pool.shutdownNow();
        }

        assertThat(api.get("/api/v1/posts/" + f.a().id() + "/" + id).<Integer>json("$.likeCount")).isEqualTo(1);
    }

    @Test
    void erasingTheLikersAccountRemovesTheirLike() {
        var f = users.two();
        var id = post(f.a(), "published", "public");
        api.as(f.b()).put(like(f.a(), id), "").expect(200);

        api.as(f.b()).delete("/api/v1/me").expect(204);

        assertThat(api.get("/api/v1/posts/" + f.a().id() + "/" + id).<Integer>json("$.likeCount")).isZero();
    }
}
