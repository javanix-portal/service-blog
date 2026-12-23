package com.javanix.blog.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.HttpMethod.POST;

import com.javanix.blog.testkit.IntegrationTest;
import com.javanix.blog.testkit.TestUsers;
import com.javanix.portal.testkit.Api;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

@IntegrationTest
class AccountTests {

    @Autowired Api api;
    @Autowired TestUsers users;
    @Autowired JdbcTemplate jdbc;

    private UUID post(TestUsers.TestUser owner, String title) {
        var body = "{\"markdown\":\"# %s\",\"state\":\"draft\",\"audience\":\"private\",\"tags\":[\"t\"]}".formatted(title);
        return UUID.fromString(api.as(owner).send(POST, "/api/v1/posts", body).expect(201).json("$.id"));
    }

    @Test
    void meIsPerUser() {
        var f = users.two();

        assertThat(api.as(f.a()).get("/api/v1/me").<String>json("$.id")).isEqualTo(f.a().id().toString());
        assertThat(api.as(f.b()).get("/api/v1/me").<String>json("$.id")).isEqualTo(f.b().id().toString());
    }

    @Test
    void existingSessionsCannotReadDeletedOrDisabledAccounts() {
        var disabled = users.create();
        api.as(disabled).get("/api/v1/me").expect(200);
        users.setDisabled(disabled.id(), true);

        api.as(disabled).get("/api/v1/me").expectProblem(401, "unauthorized");
    }

    @Test
    void exportHoldsOnlyTheCallersPosts() {
        var f = users.two();
        post(f.a(), "Mine");
        post(f.b(), "Theirs");

        var export = api.as(f.a()).get("/api/v1/me/export").expect(200);

        assertThat(export.body()).contains("Mine").doesNotContain("Theirs");
    }

    @Test
    void deletingTheAccountRemovesItsPostsTagsAndLikesButNotOthers() {
        var f = users.two();
        var mine = post(f.a(), "Mine");
        var theirs = post(f.b(), "Theirs");
        jdbc.update("insert into likes(user_id, author_id, post_id, created_at) values (?,?,?, now())",
                f.a().id(), f.b().id(), theirs);
        jdbc.update("insert into likes(user_id, author_id, post_id, created_at) values (?,?,?, now())",
                f.b().id(), f.a().id(), mine);

        api.as(f.a()).delete("/api/v1/me").expect(204);

        assertThat(count("posts where author_id = ?", f.a().id())).isZero();
        assertThat(count("post_tags where author_id = ?", f.a().id())).isZero();
        assertThat(count("likes where user_id = ? or author_id = ?", f.a().id(), f.a().id())).isZero();
        assertThat(count("posts where author_id = ?", f.b().id())).isEqualTo(1);
        assertThat(count("post_tags where author_id = ?", f.b().id())).isEqualTo(1);
        api.as(f.a()).get("/api/v1/me").expectProblem(401, "unauthorized");
    }

    private long count(String fromWhere, Object... args) {
        return jdbc.queryForObject("select count(*) from " + fromWhere, Long.class, args);
    }

    @Test
    void deletingAPostQueuesItsMediaFilesForCleanup() {
        var a = users.create();
        var post = post(a, "With media");
        var key = "test-" + UUID.randomUUID();
        jdbc.update("""
                insert into media_assets(author_id, post_id, id, media_type, width, height, stored_bytes, animated, file_key, created_at)
                values (?,?,?, 'image/webp', 10, 10, 100, false, ?, now())""", a.id(), post, UUID.randomUUID(), key);

        api.as(a).delete("/api/v1/posts/" + a.id() + "/" + post).expect(204);

        assertThat(count("media_assets where file_key = ?", key)).isZero();
        assertThat(count("media_cleanup where file_key = ?", key)).isEqualTo(1);
    }
}
