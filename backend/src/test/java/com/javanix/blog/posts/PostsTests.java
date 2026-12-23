package com.javanix.blog.posts;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.HttpMethod.POST;

import com.javanix.blog.testkit.IntegrationTest;
import com.javanix.blog.testkit.TestUsers;
import com.javanix.blog.testkit.TestUsers.TestUser;
import com.javanix.portal.testkit.Api;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

@IntegrationTest
class PostsTests {

    @Autowired Api api;
    @Autowired TestUsers users;

    private static String create(String title) {
        return "{\"markdown\":\"# %s\",\"state\":\"draft\",\"audience\":\"private\",\"tags\":[\"One\",\"two\"]}"
                .formatted(title);
    }

    private static String save(String title, String state, String audience) {
        return "{\"markdown\":\"# %s\",\"state\":\"%s\",\"audience\":\"%s\",\"tags\":[\"secret-tag\"]}"
                .formatted(title, state, audience);
    }

    private UUID newPost(TestUser owner, String title) {
        return UUID.fromString(api.as(owner).send(POST, "/api/v1/posts", create(title)).expect(201).json("$.id"));
    }

    private String url(TestUser owner, UUID post) {
        return "/api/v1/posts/" + owner.id() + "/" + post;
    }

    private void publish(TestUser owner, UUID post, String state, String audience) {
        api.as(owner).put(url(owner, post), save("Title", state, audience)).expect(200);
    }

    @Test
    void aNewPostIsAPrivateDraftWithItsTags() {
        var a = users.create();
        var res = api.as(a).send(POST, "/api/v1/posts", create("First")).expect(201);

        assertThat(res.<String>json("$.state")).isEqualTo("draft");
        assertThat(res.<String>json("$.audience")).isEqualTo("private");
        assertThat(res.<List<String>>json("$.tags")).containsExactlyInAnyOrder("One", "two");
    }

    @Test
    void aDraftAndAPrivatePostAreInvisibleToEveryoneButTheAuthor() {
        var f = users.two();
        var draft = newPost(f.a(), "Draft");
        var published = newPost(f.a(), "Private published");
        var publicDraft = newPost(f.a(), "Public draft");
        publish(f.a(), published, "published", "private");
        publish(f.a(), publicDraft, "draft", "public");

        for (var id : List.of(draft, published, publicDraft)) {
            api.get(url(f.a(), id)).expectNotFound();
            api.as(f.b()).get(url(f.a(), id)).expectNotFound();
            api.as(f.a()).get(url(f.a(), id)).expect(200);
        }
    }

    @Test
    void aPublishedPublicPostIsReadableByAnonymousAndOtherUsersWithoutTags() {
        var f = users.two();
        var id = newPost(f.a(), "Public");
        publish(f.a(), id, "published", "public");

        var anonymous = api.get(url(f.a(), id)).expect(200);
        var other = api.as(f.b()).get(url(f.a(), id)).expect(200);

        for (var res : List.of(anonymous, other)) {
            assertThat(res.<String>json("$.markdown")).isEqualTo("# Title");
            assertThat(res.body()).doesNotContain("secret-tag").doesNotContain("\"tags\"").doesNotContain("\"state\"");
        }
    }

    @Test
    void unpublishingHidesThePostAgain() {
        var a = users.create();
        var id = newPost(a, "Toggle");
        publish(a, id, "published", "public");
        api.get(url(a, id)).expect(200);

        publish(a, id, "draft", "public");

        api.get(url(a, id)).expectNotFound();
    }

    @Test
    void anotherUserCannotChangeOrDeleteAPostAndItStaysIntact() {
        var f = users.two();
        var id = newPost(f.a(), "Mine");

        api.as(f.b()).put(url(f.a(), id), save("Hacked", "published", "public")).expectNotFound();
        api.as(f.b()).delete(url(f.a(), id)).expectNotFound();

        var mine = api.as(f.a()).get("/api/v1/me/posts/" + id).expect(200);
        assertThat(mine.<String>json("$.title")).isEqualTo("Mine");
        assertThat(mine.<String>json("$.state")).isEqualTo("draft");
    }

    @Test
    void theOwnListHoldsOnlyOwnPostsAndFiltersByTitleLiterally() {
        var f = users.two();
        newPost(f.a(), "100% real");
        newPost(f.a(), "1000 fake");
        newPost(f.b(), "100% foreign");

        var all = api.as(f.a()).get("/api/v1/posts").expect(200);
        assertThat(all.<List<String>>json("$[*].title")).containsExactlyInAnyOrder("100% real", "1000 fake");

        var filtered = api.as(f.a()).get("/api/v1/posts?title={t}", "100%").expect(200);
        assertThat(filtered.<List<String>>json("$[*].title")).containsExactly("100% real");
        var byTag = api.as(f.a()).get("/api/v1/posts?tag=ONE").expect(200);
        assertThat(byTag.<List<String>>json("$[*].title")).hasSize(2);
    }

    @Test
    void listsArePagedByLimitAndOffsetInAStableOrderAndCarryNoMarkdown() {
        var a = users.create();
        var ids = new java.util.ArrayList<String>();
        for (int i = 0; i < 5; i++) {
            var id = newPost(a, "Post " + i);
            publish(a, id, "published", "public");
            ids.add(id.toString());
        }
        var full = api.as(a).get("/api/v1/posts").expect(200);
        var order = full.<List<String>>json("$[*].id");
        assertThat(order).hasSize(5).containsExactlyInAnyOrderElementsOf(ids);
        assertThat(full.body()).doesNotContain("\"markdown\"");
        assertThat(full.<List<String>>json("$[0].tags")).isNotEmpty();
        assertThat(full.<String>json("$[0].state")).isEqualTo("published");

        var paged = new java.util.ArrayList<String>();
        for (int offset = 0; offset < 6; offset += 2) {
            paged.addAll(api.as(a).get("/api/v1/posts?limit=2&offset=" + offset).expect(200).<List<String>>json("$[*].id"));
        }
        assertThat(paged).containsExactlyElementsOf(order);
        assertThat(api.as(a).get("/api/v1/posts?limit=2&offset=4").expect(200).<List<String>>json("$[*].id")).hasSize(1);
        assertThat(api.as(a).get("/api/v1/posts?offset=5").expect(200).<List<String>>json("$")).isEmpty();

        var profile = api.get("/api/v1/authors/" + a.id()).expect(200);
        assertThat(profile.<List<String>>json("$.posts[*].id")).containsExactlyElementsOf(order);
        assertThat(profile.body()).doesNotContain("\"markdown\"").doesNotContain("\"tags\"");
        var profilePaged = new java.util.ArrayList<String>();
        for (int offset = 0; offset < 6; offset += 3) {
            profilePaged.addAll(api.get("/api/v1/authors/" + a.id() + "?limit=3&offset=" + offset).expect(200)
                    .<List<String>>json("$.posts[*].id"));
        }
        assertThat(profilePaged).containsExactlyElementsOf(order);
    }

    @Test
    void limitAndOffsetOutsideTheirRangeAreRejected() {
        var a = users.create();
        for (var query : List.of("limit=0", "limit=501", "offset=-1", "limit=x")) {
            assertThat(api.as(a).get("/api/v1/posts?" + query).raw().getStatus()).as(query).isIn(400, 422);
            assertThat(api.get("/api/v1/authors/" + a.id() + "?" + query).raw().getStatus()).as(query).isIn(400, 422);
        }
    }

    @Test
    void theAuthorPageListsOnlyPublishedPublicPosts() {
        var a = users.create();
        var pub = newPost(a, "Visible");
        var hidden = newPost(a, "Hidden");
        publish(a, pub, "published", "public");
        publish(a, hidden, "published", "private");

        var page = api.get("/api/v1/authors/" + a.id()).expect(200);

        assertThat(page.<List<String>>json("$.posts[*].id")).containsExactly(pub.toString());
        assertThat(page.body()).doesNotContain(hidden.toString());
    }

    @Test
    void deletingAPostRemovesItAndIsNotFoundTheSecondTime() {
        var a = users.create();
        var id = newPost(a, "Gone");

        api.as(a).delete(url(a, id)).expect(204);

        api.as(a).get("/api/v1/me/posts/" + id).expectNotFound();
        api.as(a).delete(url(a, id)).expectNotFound();
    }

    @Test
    void invalidInputIsRejectedAsAValidationProblemNeverAServerError() {
        var a = users.create();
        var tooBig = "x".repeat(100_001);
        var turkishDotted = "\\u0130".repeat(20); // lower-cases to 40 code points
        var cases = List.of(
                "{\"markdown\":\"\",\"tags\":[]}",
                "{\"markdown\":\"\",\"state\":\"draft\",\"tags\":[]}",
                "{\"markdown\":\"\",\"state\":\"archived\",\"audience\":\"private\",\"tags\":[]}",
                "{\"markdown\":\"a\\u0000b\",\"state\":\"draft\",\"audience\":\"private\",\"tags\":[]}",
                "{\"markdown\":\"" + tooBig + "\",\"state\":\"draft\",\"audience\":\"private\",\"tags\":[]}",
                "{\"markdown\":\"\",\"state\":\"draft\",\"audience\":\"private\",\"tags\":[\"a\\u0000\"]}",
                "{\"markdown\":\"\",\"state\":\"draft\",\"audience\":\"private\",\"tags\":[\"" + turkishDotted + "\"]}",
                "{\"markdown\":\"\",\"state\":\"draft\",\"audience\":\"private\",\"tags\":[\"" + "y".repeat(21) + "\"]}",
                "{\"markdown\":\"\",\"state\":\"draft\",\"audience\":\"private\",\"tags\":[\"1\",\"2\",\"3\",\"4\",\"5\",\"6\",\"7\",\"8\",\"9\",\"10\",\"11\"]}");

        for (var body : cases) {
            var res = api.as(a).send(POST, "/api/v1/posts", body);
            assertThat(res.raw().getStatus()).as(body.substring(0, Math.min(60, body.length()))).isIn(400, 422);
        }
        assertThat(api.as(a).get("/api/v1/posts").<List<Object>>json("$")).isEmpty();
    }

    @Test
    void saveRejectsAnUnknownStateOrAudience() {
        var a = users.create();
        var id = newPost(a, "State");

        assertThat(api.as(a).put(url(a, id), save("t", "archived", "public")).raw().getStatus()).isIn(400, 422);
        assertThat(api.as(a).put(url(a, id), save("t", "draft", "friends")).raw().getStatus()).isIn(400, 422);
    }

    @Test
    void theTitleComesFromTheFirstHeadingOnCreateAndSave() {
        var a = users.create();
        var body = "{\"markdown\":\"intro\\n\\n## **Fancy** [title](http://x)\\n\\n# Later\",\"state\":\"draft\","
                + "\"audience\":\"private\",\"tags\":[]}";
        var id = UUID.fromString(api.as(a).send(POST, "/api/v1/posts", body).expect(201).json("$.id"));
        assertThat(api.as(a).get("/api/v1/me/posts/" + id).<String>json("$.title")).isEqualTo("Fancy title");

        api.as(a).put(url(a, id), "{\"markdown\":\"no heading\",\"state\":\"draft\",\"audience\":\"private\",\"tags\":[]}")
                .expect(200);
        assertThat(api.as(a).get("/api/v1/me/posts/" + id).<String>json("$.title")).isEqualTo("No Title");
    }

    @Test
    void aPostCanBeCreatedPublishedAndPublicInOneStep() {
        var a = users.create();
        var body = "{\"markdown\":\"# Now\",\"state\":\"published\",\"audience\":\"public\",\"tags\":[]}";
        var res = api.as(a).send(POST, "/api/v1/posts", body).expect(201);
        assertThat(res.<String>json("$.state")).isEqualTo("published");
        assertThat(res.<String>json("$.audience")).isEqualTo("public");

        api.get(url(a, UUID.fromString(res.json("$.id")))).expect(200);
    }

    @Test
    void myTagsAreDistinctAlphabeticalFilteredAndScopedToTheOwner() {
        var f = users.two();
        var body = "{\"markdown\":\"# t\",\"state\":\"draft\",\"audience\":\"private\",\"tags\":%s}";
        api.as(f.a()).send(POST, "/api/v1/posts", body.formatted("[\"Java\",\"beta\",\"a_b\"]")).expect(201);
        api.as(f.a()).send(POST, "/api/v1/posts", body.formatted("[\"java\",\"alpha\"]")).expect(201);
        api.as(f.b()).send(POST, "/api/v1/posts", body.formatted("[\"javascript\",\"zeta\"]")).expect(201);

        assertThat(api.as(f.a()).get("/api/v1/me/tags").<List<String>>json("$")).containsExactly("a_b", "alpha", "beta", "Java");
        assertThat(api.as(f.a()).get("/api/v1/me/tags?q=AV").<List<String>>json("$")).containsExactly("Java");
        assertThat(api.as(f.a()).get("/api/v1/me/tags?q=_").<List<String>>json("$")).containsExactly("a_b");
        assertThat(api.as(f.a()).get("/api/v1/me/tags?limit=2").<List<String>>json("$")).containsExactly("a_b", "alpha");
        assertThat(api.as(f.b()).get("/api/v1/me/tags").<List<String>>json("$")).containsExactly("javascript", "zeta");
        api.get("/api/v1/me/tags").expect(401);
    }

    @Test
    void myTagsDefaultToTenEntries() {
        var a = users.create();
        for (int post = 0; post < 2; post++) {
            var tags = new StringBuilder("[");
            for (int i = 0; i < 6; i++) tags.append(i > 0 ? "," : "").append("\"t").append(post * 6 + i + 10).append('"');
            api.as(a).send(POST, "/api/v1/posts", "{\"markdown\":\"# t\",\"state\":\"draft\",\"audience\":\"private\",\"tags\":"
                    + tags + "]}").expect(201);
        }
        assertThat(api.as(a).get("/api/v1/me/tags").<List<String>>json("$")).hasSize(10);
        assertThat(api.as(a).get("/api/v1/me/tags?limit=50").<List<String>>json("$")).hasSize(12);
    }

    @Test
    void signUpGivesTwoPrivateDraftSamples() {
        var a = users.signUp();

        var list = api.as(a).get("/api/v1/posts").expect(200);

        assertThat(list.<List<String>>json("$[*].state")).containsExactly("draft", "draft");
        assertThat(list.<List<String>>json("$[*].audience")).containsExactly("private", "private");
    }
}
