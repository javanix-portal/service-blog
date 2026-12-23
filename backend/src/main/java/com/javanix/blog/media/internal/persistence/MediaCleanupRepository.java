package com.javanix.blog.media.internal.persistence;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MediaCleanupRepository extends JpaRepository<MediaCleanupEntity, UUID> {

    boolean existsByFileKey(String fileKey);

    List<MediaCleanupEntity> findTop50ByNextAttemptAtLessThanEqualOrderByNextAttemptAt(Instant now);
}
