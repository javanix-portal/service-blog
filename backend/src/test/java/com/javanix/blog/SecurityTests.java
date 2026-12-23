package com.javanix.blog;

import com.javanix.blog.testkit.IntegrationTest;
import com.javanix.blog.testkit.TestUsers;
import com.javanix.portal.testkit.Api;
import java.util.UUID;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;

@IntegrationTest
class SecurityTests {

    private static final String POST = "/api/v1/posts/" + UUID.randomUUID() + "/" + UUID.randomUUID();

    @Autowired Api api;
    @Autowired TestUsers users;

    @ParameterizedTest
    @CsvSource({"GET,/api/v1/me", "DELETE,/api/v1/me", "GET,/api/v1/me/export", "GET,/api/v1/posts",
            "POST,/api/v1/posts", "GET,/api/v1/me/posts/00000000-0000-0000-0000-000000000001"})
    void anonymousIsProblem401(String method, String path) {
        api.send(HttpMethod.valueOf(method), path, "{}").expectProblem(401, "unauthorized");
    }

    @ParameterizedTest
    @CsvSource({"PUT", "DELETE"})
    void anonymousCannotChangeAPostThroughThePublicReadPath(String method) {
        api.send(HttpMethod.valueOf(method), POST, "{}").expectProblem(401, "unauthorized");
    }

    @ParameterizedTest
    @CsvSource({"POST", "PUT", "DELETE"})
    void anonymousCannotUploadOrChangeAssets(String method) {
        api.send(HttpMethod.valueOf(method), POST + "/assets", "{}").expectProblem(401, "unauthorized");
        api.send(HttpMethod.valueOf(method), POST + "/assets/" + UUID.randomUUID(), "{}").expectProblem(401, "unauthorized");
    }

    @org.junit.jupiter.api.Test
    void anonymousReadOfAnUnknownAssetIsNotFoundNotUnauthorized() {
        // the path is public-get; the media module decides (MediaTests covers private/draft/public posts)
        api.get(POST + "/assets/" + UUID.randomUUID()).expectNotFound();
    }

    @ParameterizedTest
    @CsvSource({"POST,/api/v1/auth/logout", "DELETE,/api/v1/me", "POST,/api/v1/posts"})
    void mutationWithoutCsrfTokenIsProblem403AndChangesNothing(String method, String path) {
        var user = users.create();
        api.as(user).noCsrf().send(HttpMethod.valueOf(method), path, "{}").expectProblem(403, "csrf");
        api.as(user).get("/api/v1/me").expect(200);
    }
}
