package com.javanix.blog.identity;

import com.javanix.blog.api.model.ExportedLike;
import com.javanix.blog.api.model.MyPost;
import java.util.List;
import java.util.UUID;

/** Modules contribute only the signed-in user's owned data to the portal account export. */
public interface AccountExportContributor {

    default List<MyPost> posts(UUID userId) {
        return List.of();
    }

    default List<ExportedLike> likes(UUID userId) {
        return List.of();
    }
}
