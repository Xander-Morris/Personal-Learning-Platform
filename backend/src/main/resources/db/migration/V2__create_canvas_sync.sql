-- The Canvas site an account reads from.
CREATE TABLE canvas_connections (
    id         UUID PRIMARY KEY,
    user_id    UUID         NOT NULL UNIQUE REFERENCES users ON DELETE CASCADE,
    -- For example https://canvas.example.edu, without a path.
    origin     VARCHAR(255) NOT NULL,
    created_at TIMESTAMPTZ  NOT NULL
);

CREATE TABLE canvas_syncs (
    id            UUID PRIMARY KEY,
    user_id       UUID         NOT NULL REFERENCES users ON DELETE CASCADE,
    canvas_origin VARCHAR(255) NOT NULL,
    status        VARCHAR(20)  NOT NULL,
    -- SHA-256 of the token the extension uploads with, never the token itself.
    token_hash    VARCHAR(64)  NOT NULL UNIQUE,
    expires_at    TIMESTAMPTZ  NOT NULL,
    -- The Canvas IDs of the classes this sync may upload.
    course_ids    JSONB        NOT NULL,
    courses_done  INTEGER      NOT NULL,
    files_total   INTEGER      NOT NULL,
    files_done    INTEGER      NOT NULL,
    current_step  VARCHAR(300),
    -- What could not be imported: [{courseName, part, reason}].
    skipped       JSONB        NOT NULL,
    started_at    TIMESTAMPTZ  NOT NULL,
    finished_at   TIMESTAMPTZ
);
CREATE INDEX canvas_syncs_by_user ON canvas_syncs (user_id, started_at DESC);

CREATE TABLE courses (
    id            UUID PRIMARY KEY,
    user_id       UUID         NOT NULL REFERENCES users ON DELETE CASCADE,
    canvas_origin VARCHAR(255) NOT NULL,
    canvas_id     VARCHAR(64)  NOT NULL,
    name          TEXT         NOT NULL,
    code          TEXT         NOT NULL,
    term_name     TEXT,
    canvas_url    TEXT         NOT NULL,
    syllabus_html TEXT,
    synced_at     TIMESTAMPTZ  NOT NULL,
    UNIQUE (user_id, canvas_origin, canvas_id)
);

CREATE TABLE course_modules (
    id        UUID PRIMARY KEY,
    course_id UUID        NOT NULL REFERENCES courses ON DELETE CASCADE,
    canvas_id VARCHAR(64) NOT NULL,
    name      TEXT        NOT NULL,
    position  INTEGER     NOT NULL,
    UNIQUE (course_id, canvas_id)
);

CREATE TABLE module_items (
    id         UUID PRIMARY KEY,
    module_id  UUID        NOT NULL REFERENCES course_modules ON DELETE CASCADE,
    canvas_id  VARCHAR(64) NOT NULL,
    title      TEXT        NOT NULL,
    -- Canvas's own name for it: File, Page, Assignment, Quiz, ExternalUrl, SubHeader and so on.
    type       VARCHAR(50) NOT NULL,
    -- The Canvas ID of the file, page or assignment it points to.
    content_id VARCHAR(64),
    url        TEXT,
    position   INTEGER     NOT NULL,
    indent     INTEGER     NOT NULL,
    UNIQUE (module_id, canvas_id)
);

CREATE TABLE assignments (
    id               UUID PRIMARY KEY,
    course_id        UUID        NOT NULL REFERENCES courses ON DELETE CASCADE,
    canvas_id        VARCHAR(64) NOT NULL,
    name             TEXT        NOT NULL,
    description_html TEXT,
    due_at           TIMESTAMPTZ,
    points           DOUBLE PRECISION,
    url              TEXT        NOT NULL,
    UNIQUE (course_id, canvas_id)
);
CREATE INDEX assignments_by_due_date ON assignments (due_at);

CREATE TABLE pages (
    id         UUID PRIMARY KEY,
    course_id  UUID        NOT NULL REFERENCES courses ON DELETE CASCADE,
    canvas_id  VARCHAR(64) NOT NULL,
    title      TEXT        NOT NULL,
    body_html  TEXT,
    url        TEXT        NOT NULL,
    updated_at TIMESTAMPTZ,
    UNIQUE (course_id, canvas_id)
);

CREATE TABLE announcements (
    id        UUID PRIMARY KEY,
    course_id UUID        NOT NULL REFERENCES courses ON DELETE CASCADE,
    canvas_id VARCHAR(64) NOT NULL,
    title     TEXT        NOT NULL,
    body_html TEXT,
    posted_at TIMESTAMPTZ,
    url       TEXT        NOT NULL,
    UNIQUE (course_id, canvas_id)
);

CREATE TABLE course_files (
    id                UUID PRIMARY KEY,
    course_id         UUID        NOT NULL REFERENCES courses ON DELETE CASCADE,
    canvas_id         VARCHAR(64) NOT NULL,
    name              TEXT        NOT NULL,
    content_type      TEXT,
    size              BIGINT      NOT NULL,
    canvas_updated_at TIMESTAMPTZ,
    url               TEXT        NOT NULL,
    -- Both are empty until the contents have arrived.
    storage_key       TEXT,
    -- The Canvas version of the stored copy. It differs from canvas_updated_at when Canvas has a newer one.
    stored_updated_at TIMESTAMPTZ,
    UNIQUE (course_id, canvas_id)
);
