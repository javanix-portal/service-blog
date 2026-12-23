package com.javanix.blog.posts.internal;

import com.javanix.blog.api.model.ExportedLike;
import com.javanix.blog.api.model.MyPost;
import com.javanix.blog.identity.AccountExportContributor;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Component;

/** Adds the signed-in user's owned posts and likes to the portal account export. */
@Component
class PostsAccountExportContributor implements AccountExportContributor {

    private final PostService posts;
    private final PostsMapper mapper;

    PostsAccountExportContributor(PostService posts, PostsMapper mapper) {
        this.posts = posts;
        this.mapper = mapper;
    }

    @Override
    public List<MyPost> posts(UUID userId) {
        var ownedPosts = posts.listAll(userId);
        var likeCounts = posts.likeCounts(userId, ownedPosts.stream().map(PostService.Post::id).toList());
        return ownedPosts.stream()
                .map(post -> mapper.exportedPost(post, likeCounts.getOrDefault(post.id(), 0L))).toList();
    }

    @Override
    public List<ExportedLike> likes(UUID userId) {
        return posts.likes(userId).stream().map(mapper::exportedLike).toList();
    }
}
