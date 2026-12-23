package com.javanix.blog.posts.internal.web;

import com.javanix.blog.api.PostsApi;
import com.javanix.blog.api.model.MyPost;
import com.javanix.blog.api.model.OwnerPostSummary;
import com.javanix.blog.api.model.Post;
import com.javanix.blog.api.model.SavePostRequest;
import com.javanix.blog.posts.internal.PostService;
import com.javanix.blog.posts.internal.PostsMapper;
import com.javanix.portal.identity.CurrentUserProvider;
import com.javanix.portal.identity.NotAuthenticatedException;
import com.javanix.portal.web.NotFoundException;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

/** HTTP adapter for owner post workflows and the stable public post URLs; the contract is the generated {@link PostsApi}. */
@RestController
class PostsController implements PostsApi {

    private final PostService posts;
    private final PostsMapper mapper;
    private final CurrentUserProvider currentUser;

    PostsController(PostService posts, PostsMapper mapper, CurrentUserProvider currentUser) {
        this.posts = posts;
        this.mapper = mapper;
        this.currentUser = currentUser;
    }

    @Override
    public ResponseEntity<List<OwnerPostSummary>> listMyPosts(String title, String tag, Integer limit, Integer offset) {
        UUID owner = currentUser.current().id();
        return ResponseEntity.ok(posts.list(owner, title, tag, limit, offset).stream().map(mapper::ownerSummary).toList());
    }

    @Override
    public ResponseEntity<List<String>> listMyTags(String q, Integer limit) {
        UUID owner = currentUser.current().id();
        return ResponseEntity.ok(posts.searchTags(owner, q, limit == null ? 10 : limit));
    }

    @Override
    public ResponseEntity<MyPost> createPost(String xsrfToken, SavePostRequest request) {
        UUID owner = currentUser.current().id();
        var saved = posts.create(owner, toSave(request));
        return ResponseEntity.status(HttpStatus.CREATED).body(mapper.exportedPost(saved, 0));
    }

    @Override
    public ResponseEntity<MyPost> getMyPost(UUID postId) {
        UUID owner = currentUser.current().id();
        var post = posts.get(owner, postId);
        return ResponseEntity.ok(mapper.exportedPost(post, posts.likeCount(owner, postId)));
    }

    @Override
    public ResponseEntity<Post> getPost(UUID authorId, UUID postId) {
        UUID viewer = authenticatedUser();
        var post = posts.getVisible(viewer, authorId, postId);
        return ResponseEntity.ok(mapper.publicPost(post, posts.likeCount(authorId, postId),
                posts.isLikedBy(viewer, authorId, postId)));
    }

    @Override
    public ResponseEntity<MyPost> savePost(UUID authorId, UUID postId, String xsrfToken, SavePostRequest request) {
        UUID owner = requireOwner(authorId);
        var post = posts.save(owner, postId, toSave(request));
        return ResponseEntity.ok(mapper.exportedPost(post, posts.likeCount(owner, postId)));
    }

    @Override
    public ResponseEntity<Void> deletePost(UUID authorId, UUID postId, String xsrfToken) {
        posts.delete(requireOwner(authorId), postId);
        return ResponseEntity.noContent().build();
    }

    private static PostService.Save toSave(SavePostRequest request) {
        return new PostService.Save(request.getMarkdown(),
                request.getState() == null ? null : request.getState().getValue(),
                request.getAudience() == null ? null : request.getAudience().getValue(), request.getTags());
    }

    /** Another author's post is indistinguishable from a missing one. */
    private UUID requireOwner(UUID authorId) {
        UUID owner = currentUser.current().id();
        if (!owner.equals(authorId)) throw new NotFoundException();
        return owner;
    }

    private UUID authenticatedUser() {
        try {
            return currentUser.current().id();
        } catch (NotAuthenticatedException anonymous) {
            return null;
        }
    }
}
