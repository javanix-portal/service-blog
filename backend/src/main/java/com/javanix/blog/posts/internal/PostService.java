package com.javanix.blog.posts.internal;

import com.javanix.blog.BlogProperties;
import com.javanix.blog.identity.UserLock;
import com.javanix.blog.posts.PostSaved;
import com.javanix.blog.posts.internal.persistence.LikeEntity;
import com.javanix.blog.posts.internal.persistence.LikeId;
import com.javanix.blog.posts.internal.persistence.LikeRepository;
import com.javanix.blog.posts.internal.persistence.PostEntity;
import com.javanix.blog.posts.internal.persistence.OffsetPage;
import com.javanix.blog.posts.internal.persistence.PostId;
import com.javanix.blog.posts.internal.persistence.PostRow;
import com.javanix.blog.posts.internal.persistence.PostRepository;
import com.javanix.blog.posts.internal.persistence.PostTagEntity;
import com.javanix.blog.posts.internal.persistence.PostTagId;
import com.javanix.blog.posts.internal.persistence.PostTagRepository;
import com.javanix.portal.web.InvalidRequestException;
import com.javanix.portal.web.NotFoundException;
import com.javanix.portal.web.Violation;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Owns Markdown posts and personal tags. Every query is scoped by the current author UUID. */
@Service
public class PostService {

    static final int DEFAULT_LIMIT = 200;
    static final int MAX_LIMIT = 500;

    private final PostRepository posts;
    private final PostTagRepository tags;
    private final LikeRepository likes;
    private final UserLock userLock;
    private final BlogProperties.Limits limits;
    private final Clock clock;
    private final ApplicationEventPublisher events;

    public PostService(PostRepository posts, PostTagRepository tags, LikeRepository likes, UserLock userLock,
            BlogProperties properties, Clock clock, ApplicationEventPublisher events) {
        this.posts = posts;
        this.tags = tags;
        this.likes = likes;
        this.userLock = userLock;
        this.limits = properties.limits();
        this.clock = clock;
        this.events = events;
    }

    /** Owner list: id, title, state, audience, tags; never loads Markdown. Newest first. */
    @Transactional(readOnly = true)
    public List<Summary> list(UUID owner, String title, String tag, Integer limit, Integer offset) {
        String titleFilter = title == null ? "" : escapeLike(title.toLowerCase(Locale.ROOT));
        String tagFilter = tag == null ? "" : tag.toLowerCase(Locale.ROOT);
        var rows = posts.findOwnedRows(owner, titleFilter, tagFilter, page(limit, offset));
        var ids = rows.stream().map(PostRow::id).toList();
        Map<UUID, List<String>> tagsByPost = ids.isEmpty() ? Map.of()
                : tags.findForPosts(owner, ids).stream()
                        .collect(Collectors.groupingBy(t -> t.getId().getPostId(),
                                Collectors.mapping(PostTagEntity::getTag, Collectors.toList())));
        return rows.stream().map(row -> toSummary(row, tagsByPost.getOrDefault(row.id(), List.of()))).toList();
    }

    /** Every owned post with Markdown and tags, for the account export. */
    @Transactional(readOnly = true)
    public List<Post> listAll(UUID owner) {
        var found = posts.findAllOwned(owner);
        var ids = found.stream().map(post -> post.getId().getId()).toList();
        Map<UUID, List<String>> tagsByPost = ids.isEmpty() ? Map.of()
                : tags.findForPosts(owner, ids).stream()
                        .collect(Collectors.groupingBy(t -> t.getId().getPostId(),
                                Collectors.mapping(PostTagEntity::getTag, Collectors.toList())));
        return found.stream()
                .map(post -> toPost(post).withTags(tagsByPost.getOrDefault(post.getId().getId(), List.of())))
                .toList();
    }

    /** Distinct personal tags of one user whose text contains {@code query} (case-insensitive), alphabetical. */
    @Transactional(readOnly = true)
    public List<String> searchTags(UUID owner, String query, int limit) {
        String needle = query == null ? "" : escapeLike(query.toLowerCase(Locale.ROOT));
        return tags.searchTags(owner, needle, PageRequest.of(0, limit));
    }

    @Transactional(readOnly = true)
    public List<Summary> listPublic(UUID author, Integer limit, Integer offset) {
        return posts.findPublicRows(author, page(limit, offset)).stream()
                .map(row -> toSummary(row, List.of())).toList();
    }

    private static OffsetPage page(Integer limit, Integer offset) {
        if (limit != null && (limit < 1 || limit > MAX_LIMIT)) throw invalid("limit", "must be 1 to " + MAX_LIMIT);
        if (offset != null && offset < 0) throw invalid("offset", "must not be negative");
        return OffsetPage.of(limit == null ? DEFAULT_LIMIT : limit, offset == null ? 0 : offset);
    }

    private static Summary toSummary(PostRow row, List<String> tags) {
        return new Summary(row.id(), row.authorId(), row.title(), row.state(), row.audience(), row.updatedAt(), tags);
    }

    @Transactional
    public Post create(UUID owner, Save input) {
        validate(input);
        userLock.lock(owner);
        if (posts.countById_AuthorId(owner) >= limits.postsPerUser()) {
            throw invalid("posts", "account post limit reached");
        }
        Instant now = clock.instant();
        UUID id = UUID.randomUUID();
        posts.save(new PostEntity(new PostId(owner, id), PostTitles.of(input.markdown()), input.markdown(),
                input.state(), input.audience(), now, now));
        replaceTags(owner, id, input.tags());
        return getOwned(owner, id);
    }

    @Transactional(readOnly = true)
    public Post get(UUID owner, UUID id) {
        return getOwned(owner, id);
    }

    @Transactional(readOnly = true)
    public Post getVisible(UUID viewer, UUID author, UUID id) {
        var found = viewer == null ? posts.findPublic(author, id) : posts.findVisible(viewer, author, id);
        return found.map(PostService::toPost).orElseThrow(NotFoundException::new);
    }

    /**
     * Likes a published public post; liking again changes nothing. A post the user may not see as public is 404. The user's
     * row is locked first, so two concurrent requests of one user cannot both insert the same like.
     */
    @Transactional
    public long like(UUID user, UUID author, UUID id) {
        userLock.lock(user);
        posts.findPublic(author, id).orElseThrow(NotFoundException::new);
        var key = new LikeId(user, author, id);
        if (!likes.existsById(key)) likes.save(new LikeEntity(key, clock.instant()));
        return likes.countById_AuthorIdAndId_PostId(author, id);
    }

    /** Removes the user's like; there is nothing to reveal, so a missing like or post is the same 204. */
    @Transactional
    public void unlike(UUID user, UUID author, UUID id) {
        userLock.lock(user);
        likes.deleteById(new LikeId(user, author, id));
    }

    @Transactional(readOnly = true)
    public boolean isLikedBy(UUID user, UUID author, UUID id) {
        return user != null && likes.existsById(new LikeId(user, author, id));
    }

    @Transactional(readOnly = true)
    public long likeCount(UUID author, UUID id) {
        return likes.countById_AuthorIdAndId_PostId(author, id);
    }

    @Transactional(readOnly = true)
    public Map<UUID, Long> likeCounts(UUID author, Collection<UUID> postIds) {
        if (postIds.isEmpty()) return Map.of();
        return likes.countForPosts(author, postIds).stream()
                .collect(Collectors.toMap(LikeRepository.PostLikeCount::getPostId,
                        LikeRepository.PostLikeCount::getLikeCount));
    }

    @Transactional(readOnly = true)
    public List<Like> likes(UUID userId) {
        return likes.findById_UserIdOrderById_AuthorIdAscId_PostIdAsc(userId).stream()
                .map(like -> new Like(like.getId().getAuthorId(), like.getId().getPostId())).toList();
    }

    @Transactional
    public Post save(UUID owner, UUID id, Save input) {
        validate(input);
        userLock.lock(owner);
        var entity = posts.findById(new PostId(owner, id)).orElseThrow(NotFoundException::new);
        entity.update(PostTitles.of(input.markdown()), input.markdown(), input.state(), input.audience(), clock.instant());
        replaceTags(owner, id, input.tags());
        events.publishEvent(new PostSaved(owner, id, input.markdown()));
        return getOwned(owner, id);
    }

    @Transactional
    public void delete(UUID owner, UUID id) {
        userLock.lock(owner);
        var entity = posts.findById(new PostId(owner, id)).orElseThrow(NotFoundException::new);
        posts.delete(entity);
    }

    /** The title filter is a literal substring: LIKE wildcards in it are escaped (the query declares the backslash escape). */
    private static String escapeLike(String value) {
        return value.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }

    private Post getOwned(UUID owner, UUID id) {
        var entity = posts.findById(new PostId(owner, id)).orElseThrow(NotFoundException::new);
        return toPost(entity).withTags(
                tags.findForPost(owner, id).stream().map(PostTagEntity::getTag).toList());
    }

    private void replaceTags(UUID owner, UUID post, List<String> input) {
        tags.deleteForPost(owner, post);
        tags.saveAll(canonicalTags(input).stream()
                .map(tag -> new PostTagEntity(new PostTagId(owner, post, tag.toLowerCase(Locale.ROOT)), tag))
                .toList());
    }

    private void validate(Save input) {
        String markdown = input.markdown();
        if (input.state() == null || !List.of("draft", "published").contains(input.state())) {
            throw invalid("state", "must be draft or published");
        }
        if (input.audience() == null || !List.of("private", "public").contains(input.audience())) {
            throw invalid("audience", "must be private or public");
        }
        if (markdown == null) throw invalid("markdown", "must be provided");
        if (markdown.indexOf('\0') >= 0) throw invalid("markdown", "must not contain NUL characters");
        if (markdown.getBytes(StandardCharsets.UTF_8).length > limits.markdownBytes()) {
            throw invalid("markdown", "exceeds the UTF-8 byte limit of " + limits.markdownBytes());
        }
        canonicalTags(input.tags());
    }

    private List<String> canonicalTags(List<String> values) {
        if (values == null) throw invalid("tags", "must be provided");
        if (values.size() > limits.tagsPerPost()) throw invalid("tags", "too many tags");
        var result = new ArrayList<String>();
        var keys = new java.util.HashSet<String>();
        for (String tag : values) {
            if (tag == null || tag.isBlank() || tag.indexOf('\0') >= 0
                    || tag.codePointCount(0, tag.length()) > limits.tagCodePoints()) {
                throw invalid("tags", "each tag must contain 1 to " + limits.tagCodePoints() + " characters");
            }
            // the key is the lower-cased tag and may be longer than the tag itself (e.g. U+0130); it has the same column bound
            String key = tag.toLowerCase(Locale.ROOT);
            if (key.codePointCount(0, key.length()) > limits.tagCodePoints()) {
                throw invalid("tags", "each tag must contain 1 to " + limits.tagCodePoints() + " characters");
            }
            if (keys.add(key)) result.add(tag);
        }
        return result;
    }

    private static Post toPost(PostEntity entity) {
        var id = entity.getId();
        return new Post(id.getId(), id.getAuthorId(), entity.getTitle(), entity.getMarkdown(), entity.getState(),
                entity.getAudience(), entity.getCreatedAt(), entity.getUpdatedAt(), List.of());
    }

    private static InvalidRequestException invalid(String field, String message) {
        return new InvalidRequestException(List.of(new Violation(field, message)));
    }

    public record Save(String markdown, String state, String audience, List<String> tags) { }
    /** A list entry: no Markdown. State and audience are meaningful for the owner's list only. */
    public record Summary(UUID id, UUID authorId, String title, String state, String audience, Instant updatedAt,
            List<String> tags) { }
    public record Like(UUID authorId, UUID postId) { }
    public record Post(UUID id, UUID authorId, String title, String markdown, String state, String audience,
            Instant createdAt, Instant updatedAt, List<String> tags) {
        public Post withTags(List<String> values) {
            return new Post(id, authorId, title, markdown, state, audience, createdAt, updatedAt, values);
        }
    }
}
