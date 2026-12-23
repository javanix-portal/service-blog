package com.javanix.blog.posts.internal;

import com.javanix.portal.identity.UserCreatedEvent;
import java.util.List;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

@Component
class SamplePostsListener {

    private static final List<PostService.Save> SAMPLES = List.of(
            new PostService.Save("""
                    # A small system, clearly described

                    Good technical writing starts with the boundary: what the system owns, what it depends on, and where a request goes.

                    ## Keep the example concrete

                    A short code sample can make the idea easier to follow:

                    ```java
                    public Post save(UUID authorId, Draft draft) {
                        requireOwner(authorId, draft.postId());
                        return posts.update(draft);
                    }
                    ```

                    Use headings, lists, and fenced code blocks to make longer notes easy to scan.
                    """, "draft", "private", List.of("architecture", "writing")),
            new PostService.Save("""
                    # Three days on the coast

                    We left before sunrise with a paper map and a thermos of coffee. By noon, the road had traded the hills for a long stretch of quiet coastline.

                    ## A simple itinerary

                    - **Day one:** follow the shoreline and stop in the small harbor.
                    - **Day two:** take the inland trail to the old lighthouse.
                    - **Day three:** leave room for a slow breakfast and an unplanned detour.

                    > The best part of the trip was having enough time to take the longer path.

                    A travel post can hold the route, the small details, and the notes you will want later.
                    """, "draft", "private", List.of("travel", "journal")));

    private final PostService posts;

    SamplePostsListener(PostService posts) {
        this.posts = posts;
    }

    @EventListener
    void createSamples(UserCreatedEvent event) {
        SAMPLES.forEach(sample -> posts.create(event.userId(), sample));
    }
}
