package com.javanix.blog.posts.internal.web;

import com.javanix.blog.api.LikesApi;
import com.javanix.blog.api.model.LikeState;
import com.javanix.blog.posts.internal.PostService;
import com.javanix.portal.identity.CurrentUserProvider;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

/** A signed-in user's like of a published public post. The identity of those who liked is never exposed, only the count. */
@RestController
class LikesController implements LikesApi {

    private final PostService posts;
    private final CurrentUserProvider currentUser;

    LikesController(PostService posts, CurrentUserProvider currentUser) {
        this.posts = posts;
        this.currentUser = currentUser;
    }

    @Override
    public ResponseEntity<LikeState> likePost(UUID authorId, UUID postId, String xsrfToken) {
        long count = posts.like(currentUser.current().id(), authorId, postId);
        return ResponseEntity.ok(new LikeState(true, (int) count));
    }

    @Override
    public ResponseEntity<Void> unlikePost(UUID authorId, UUID postId, String xsrfToken) {
        posts.unlike(currentUser.current().id(), authorId, postId);
        return ResponseEntity.noContent().build();
    }
}
