-- Minimal local account row keyed by the IdP subject. Profile and upstream credentials remain in the IdP.
CREATE TABLE users (
    id uuid PRIMARY KEY,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    disabled_at timestamptz
);


CREATE TABLE posts (
    author_id uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    id uuid NOT NULL,
    title text NOT NULL,
    markdown text NOT NULL DEFAULT '',
    state text NOT NULL CHECK (state IN ('draft', 'published')),
    audience text NOT NULL CHECK (audience IN ('private', 'public')),
    created_at timestamptz NOT NULL,
    updated_at timestamptz NOT NULL,
    PRIMARY KEY (author_id, id),
    CHECK (char_length(title) >= 1)
);
CREATE INDEX idx_posts_author_updated ON posts(author_id, updated_at DESC);
CREATE INDEX idx_posts_public ON posts(author_id, updated_at DESC) WHERE state = 'published' AND audience = 'public';

CREATE TABLE post_tags (
    author_id uuid NOT NULL,
    post_id uuid NOT NULL,
    tag text NOT NULL,
    tag_key text NOT NULL,
    PRIMARY KEY (author_id, post_id, tag_key),
    FOREIGN KEY (author_id, post_id) REFERENCES posts(author_id, id) ON DELETE CASCADE,
    CHECK (char_length(tag) BETWEEN 1 AND 20),
    CHECK (char_length(tag_key) BETWEEN 1 AND 20)
);

CREATE TABLE media_assets (
    author_id uuid NOT NULL,
    post_id uuid NOT NULL,
    id uuid NOT NULL,
    media_type text NOT NULL CHECK (media_type IN ('image/webp', 'image/svg+xml')),
    width integer NOT NULL CHECK (width BETWEEN 1 AND 1024),
    height integer NOT NULL CHECK (height BETWEEN 1 AND 728),
    stored_bytes bigint NOT NULL CHECK (stored_bytes > 0),
    animated boolean NOT NULL DEFAULT false,
    -- the thumbnail of a raster image is a second file next to file_key (see MediaStorage.thumbnailKey); SVG has none
    thumb_width integer CHECK (thumb_width BETWEEN 1 AND 1024),
    thumb_height integer CHECK (thumb_height BETWEEN 1 AND 728),
    thumb_bytes bigint CHECK (thumb_bytes > 0),
    file_key text NOT NULL UNIQUE,
    created_at timestamptz NOT NULL,
    PRIMARY KEY (author_id, post_id, id),
    CHECK ((thumb_width IS NULL) = (thumb_height IS NULL) AND (thumb_width IS NULL) = (thumb_bytes IS NULL)),
    FOREIGN KEY (author_id, post_id) REFERENCES posts(author_id, id) ON DELETE CASCADE
);
CREATE INDEX idx_media_assets_account_bytes ON media_assets(author_id, stored_bytes);

CREATE TABLE likes (
    user_id uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    author_id uuid NOT NULL,
    post_id uuid NOT NULL,
    created_at timestamptz NOT NULL,
    PRIMARY KEY (user_id, author_id, post_id),
    FOREIGN KEY (author_id, post_id) REFERENCES posts(author_id, id) ON DELETE CASCADE
);
CREATE INDEX idx_likes_post_count ON likes(author_id, post_id);

-- File deletion is outside PostgreSQL transactions. Keep a durable, idempotent queue row even when a post/account
-- is cascaded away so a worker can retry after filesystem failures or a process crash.
CREATE TABLE media_cleanup (
    id uuid PRIMARY KEY,
    file_key text NOT NULL UNIQUE,
    created_at timestamptz NOT NULL,
    attempts integer NOT NULL DEFAULT 0,
    next_attempt_at timestamptz NOT NULL DEFAULT now(),
    last_error_class text
);

CREATE FUNCTION enqueue_media_cleanup() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    INSERT INTO media_cleanup(id, file_key, created_at)
    VALUES (gen_random_uuid(), OLD.file_key, now())
    ON CONFLICT (file_key) DO NOTHING;
    RETURN OLD;
END;
$$;
CREATE TRIGGER media_assets_cleanup_after_delete
    AFTER DELETE ON media_assets
    FOR EACH ROW EXECUTE FUNCTION enqueue_media_cleanup();

CREATE TABLE spring_session (
    primary_id char(36) NOT NULL PRIMARY KEY,
    session_id char(36) NOT NULL UNIQUE,
    creation_time bigint NOT NULL,
    last_access_time bigint NOT NULL,
    max_inactive_interval integer NOT NULL,
    expiry_time bigint NOT NULL,
    principal_name varchar(100)
);
CREATE INDEX spring_session_ix2 ON spring_session(expiry_time);
CREATE INDEX spring_session_ix3 ON spring_session(principal_name);
CREATE TABLE spring_session_attributes (
    session_primary_id char(36) NOT NULL REFERENCES spring_session(primary_id) ON DELETE CASCADE,
    attribute_name varchar(200) NOT NULL,
    attribute_bytes bytea NOT NULL,
    PRIMARY KEY (session_primary_id, attribute_name)
);
