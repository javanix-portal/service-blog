package com.javanix.blog.posts.internal.persistence;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PostRepository extends JpaRepository<PostEntity, PostId> {

    long countById_AuthorId(UUID authorId);

    /** Whole owned posts including Markdown; for exports only. Lists use {@link #findOwnedRows}. */
    @Query("""
            select p from PostEntity p
            where p.id.authorId = :authorId
            order by p.updatedAt desc, p.id.id
            """)
    List<PostEntity> findAllOwned(@Param("authorId") UUID authorId);

    /** Owner list rows without the Markdown column. */
    @Query("""
            select new com.javanix.blog.posts.internal.persistence.PostRow(
                p.id.id, p.id.authorId, p.title, p.state, p.audience, p.updatedAt)
            from PostEntity p
            where p.id.authorId = :authorId
              and (:title = '' or lower(p.title) like concat('%', :title, '%') escape '\\')
              and (:tag = '' or exists (
                    select t.id from PostTagEntity t
                    where t.id.authorId = p.id.authorId and t.id.postId = p.id.id and t.id.tagKey = :tag))
            order by p.updatedAt desc, p.id.id
            """)
    List<PostRow> findOwnedRows(@Param("authorId") UUID authorId, @Param("title") String title,
            @Param("tag") String tag, Pageable page);

    /** Public author page rows without the Markdown column. */
    @Query("""
            select new com.javanix.blog.posts.internal.persistence.PostRow(
                p.id.id, p.id.authorId, p.title, p.state, p.audience, p.updatedAt)
            from PostEntity p
            where p.id.authorId = :authorId and p.state = 'published' and p.audience = 'public'
            order by p.updatedAt desc, p.id.id
            """)
    List<PostRow> findPublicRows(@Param("authorId") UUID authorId, Pageable page);

    @Query("""
            select p from PostEntity p
            where p.id.authorId = :authorId and p.id.id = :postId
              and p.state = 'published' and p.audience = 'public'
            """)
    Optional<PostEntity> findPublic(@Param("authorId") UUID authorId, @Param("postId") UUID postId);

    @Query("""
            select p from PostEntity p
            where p.id.authorId = :authorId and p.id.id = :postId
              and (p.id.authorId = :viewerId or (p.state = 'published' and p.audience = 'public'))
            """)
    Optional<PostEntity> findVisible(@Param("viewerId") UUID viewerId, @Param("authorId") UUID authorId,
            @Param("postId") UUID postId);
}
