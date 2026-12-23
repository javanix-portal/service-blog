package com.javanix.blog.posts.internal.persistence;

import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface LikeRepository extends JpaRepository<LikeEntity, LikeId> {

    long countById_AuthorIdAndId_PostId(UUID authorId, UUID postId);

    List<LikeEntity> findById_UserIdOrderById_AuthorIdAscId_PostIdAsc(UUID userId);

    @Query("""
            select l.id.postId as postId, count(l) as likeCount
            from LikeEntity l
            where l.id.authorId = :authorId and l.id.postId in :postIds
            group by l.id.postId
            """)
    List<PostLikeCount> countForPosts(@Param("authorId") UUID authorId, @Param("postIds") Collection<UUID> postIds);

    interface PostLikeCount {
        UUID getPostId();
        long getLikeCount();
    }
}
