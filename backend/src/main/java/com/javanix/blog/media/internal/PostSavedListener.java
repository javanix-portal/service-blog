package com.javanix.blog.media.internal;

import com.javanix.blog.posts.PostSaved;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/** Runs in the transaction that saved the post: the post and the removal of its unused assets succeed or fail together. */
@Component
class PostSavedListener {

    private final MediaService media;

    PostSavedListener(MediaService media) {
        this.media = media;
    }

    @EventListener
    void on(PostSaved saved) {
        media.removeUnreferenced(saved.authorId(), saved.postId(), saved.markdown());
    }
}
