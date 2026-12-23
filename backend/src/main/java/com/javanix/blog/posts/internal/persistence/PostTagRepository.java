package com.javanix.blog.posts.internal.persistence;

import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PostTagRepository extends JpaRepository<PostTagEntity, PostTagId> {

    @Query("""
            select t from PostTagEntity t
            where t.id.authorId = :authorId and t.id.postId = :postId
            order by t.id.tagKey
            """)
    List<PostTagEntity> findForPost(@Param("authorId") UUID authorId, @Param("postId") UUID postId);

    @Query("""
            select t from PostTagEntity t
            where t.id.authorId = :authorId and t.id.postId in :postIds
            order by t.id.postId, t.id.tagKey
            """)
    List<PostTagEntity> findForPosts(@Param("authorId") UUID authorId, @Param("postIds") Collection<UUID> postIds);

    @Modifying
    @Query("delete from PostTagEntity t where t.id.authorId = :authorId and t.id.postId = :postId")
    int deleteForPost(@Param("authorId") UUID authorId, @Param("postId") UUID postId);

    /** Distinct tags (first spelling by tag key) of one author; the needle is lower-case with LIKE wildcards escaped. */
    @Query("""
            select min(t.tag) from PostTagEntity t
            where t.id.authorId = :authorId
              and (:needle = '' or t.id.tagKey like concat('%', :needle, '%') escape '\\')
            group by t.id.tagKey
            order by t.id.tagKey
            """)
    List<String> searchTags(@Param("authorId") UUID authorId, @Param("needle") String needle, Pageable page);
}
