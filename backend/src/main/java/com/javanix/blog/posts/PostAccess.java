package com.javanix.blog.posts;

import com.javanix.blog.posts.internal.persistence.PostId;
import com.javanix.blog.posts.internal.persistence.PostRepository;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** What other modules (media) may ask about a post: who owns it and whether everyone may read it. */
@Component
public class PostAccess {

    private final PostRepository posts;

    PostAccess(PostRepository posts) {
        this.posts = posts;
    }

    /** What an export needs of a post. */
    public record Source(String title, String markdown) { }

    /** The Markdown source of the author's own post, or empty when there is no such post. */
    @Transactional(readOnly = true)
    public java.util.Optional<Source> sourceOf(UUID author, UUID post) {
        return posts.findById(new PostId(author, post)).map(p -> new Source(p.getTitle(), p.getMarkdown()));
    }

    /** True when the post exists and the user is its author. */
    @Transactional(readOnly = true)
    public boolean isOwnedBy(UUID user, UUID author, UUID post) {
        return user != null && user.equals(author) && posts.existsById(new PostId(author, post));
    }

    /** True when the post is published and public, i.e. readable without a session. */
    @Transactional(readOnly = true)
    public boolean isPubliclyReadable(UUID author, UUID post) {
        return posts.findPublic(author, post).isPresent();
    }
}
