package com.javanix.blog.media.internal.persistence;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface MediaAssetRepository extends JpaRepository<MediaAssetEntity, MediaAssetId> {

    boolean existsByFileKey(String fileKey);

    List<MediaAssetEntity> findById_AuthorId(UUID authorId);

    List<MediaAssetEntity> findById_AuthorIdAndId_PostId(UUID authorId, UUID postId);

    /** Stored bytes of one account: the displayed variants and thumbnails (processed bytes, never the upload). */
    @Query("""
            select coalesce(sum(a.storedBytes + coalesce(a.thumbBytes, 0)), 0)
            from MediaAssetEntity a where a.id.authorId = :authorId
            """)
    long storedBytesOf(@Param("authorId") UUID authorId);
}
