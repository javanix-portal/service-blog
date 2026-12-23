package com.javanix.blog.posts.internal.web;

import com.javanix.blog.api.ProfilesApi;
import com.javanix.blog.api.model.PublicProfile;
import com.javanix.blog.posts.internal.PostsMapper;
import com.javanix.blog.posts.internal.PostService;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

/** Public author profile containing only published public post summaries. */
@RestController
class ProfilesController implements ProfilesApi {

    private final PostService posts;
    private final PostsMapper mapper;

    ProfilesController(PostService posts, PostsMapper mapper) {
        this.posts = posts;
        this.mapper = mapper;
    }

    @Override
    public ResponseEntity<PublicProfile> getPublicProfile(UUID authorId, Integer limit, Integer offset) {
        var summaries = posts.listPublic(authorId, limit, offset).stream()
                .map(mapper::summary)
                .toList();
        return ResponseEntity.ok(new PublicProfile(authorId, summaries));
    }
}
