package com.javanix.blog.posts.internal;

import com.javanix.blog.api.model.ExportedLike;
import com.javanix.blog.api.model.MyPost;
import com.javanix.blog.api.model.OwnerPostSummary;
import com.javanix.blog.api.model.Post;
import com.javanix.blog.api.model.PostAudience;
import com.javanix.blog.api.model.PostState;
import com.javanix.blog.api.model.PostSummary;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

/** Maps the posts module's data to generated API/export models. */
@Mapper(componentModel = "spring")
public interface PostsMapper {

    @Mapping(target = "id", source = "post.id")
    @Mapping(target = "authorId", source = "post.authorId")
    @Mapping(target = "title", source = "post.title")
    @Mapping(target = "updatedAt", source = "post.updatedAt")
    @Mapping(target = "markdown", source = "post.markdown")
    @Mapping(target = "state", source = "post.state")
    @Mapping(target = "audience", source = "post.audience")
    @Mapping(target = "tags", source = "post.tags")
    @Mapping(target = "likeCount", source = "likeCount")
    @Mapping(target = "liked", ignore = true) // a viewer flag of reads, not part of an export
    MyPost exportedPost(PostService.Post post, long likeCount);

    @Mapping(target = "id", source = "post.id")
    @Mapping(target = "authorId", source = "post.authorId")
    @Mapping(target = "title", source = "post.title")
    @Mapping(target = "updatedAt", source = "post.updatedAt")
    @Mapping(target = "markdown", source = "post.markdown")
    @Mapping(target = "likeCount", source = "likeCount")
    @Mapping(target = "liked", source = "liked")
    Post publicPost(PostService.Post post, long likeCount, boolean liked);

    @Mapping(target = "id", source = "id")
    @Mapping(target = "authorId", source = "authorId")
    @Mapping(target = "title", source = "title")
    @Mapping(target = "updatedAt", source = "updatedAt")
    @Mapping(target = "state", source = "state")
    @Mapping(target = "audience", source = "audience")
    @Mapping(target = "tags", source = "tags")
    OwnerPostSummary ownerSummary(PostService.Summary post);

    @Mapping(target = "id", source = "id")
    @Mapping(target = "authorId", source = "authorId")
    @Mapping(target = "title", source = "title")
    @Mapping(target = "updatedAt", source = "updatedAt")
    PostSummary summary(PostService.Summary post);

    @Mapping(target = "authorId", source = "authorId")
    @Mapping(target = "postId", source = "postId")
    ExportedLike exportedLike(PostService.Like like);

    default OffsetDateTime offsetDateTime(Instant value) {
        return value == null ? null : value.atOffset(ZoneOffset.UTC);
    }

    default PostState postState(String value) {
        return value == null ? null : PostState.fromValue(value);
    }

    default PostAudience postAudience(String value) {
        return value == null ? null : PostAudience.fromValue(value);
    }
}
