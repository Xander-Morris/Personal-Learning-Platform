ALTER TABLE courses
    ADD COLUMN starts_at TIMESTAMPTZ,
    ADD COLUMN ends_at   TIMESTAMPTZ;

ALTER TABLE assignments
    -- Empty when nothing is graded yet, or when the teacher hides scores.
    ADD COLUMN score        DOUBLE PRECISION,
    ADD COLUMN submitted_at TIMESTAMPTZ,
    ADD COLUMN missing      BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN excused      BOOLEAN NOT NULL DEFAULT FALSE,
    -- What the assignment and the topics looked like when they were last linked.
    ADD COLUMN linked_version VARCHAR(64);

-- Classes switched on or off by hand. Without a row, the website decides.
CREATE TABLE class_choices (
    user_id       UUID         NOT NULL REFERENCES users ON DELETE CASCADE,
    canvas_origin VARCHAR(255) NOT NULL,
    canvas_id     VARCHAR(64)  NOT NULL,
    included      BOOLEAN      NOT NULL,
    PRIMARY KEY (user_id, canvas_origin, canvas_id)
);

-- What the local model has read. One row for each file, page, syllabus, announcement or assignment.
CREATE TABLE item_readings (
    id        UUID PRIMARY KEY,
    course_id UUID        NOT NULL REFERENCES courses ON DELETE CASCADE,
    -- FILE, PAGE, SYLLABUS, ANNOUNCEMENT or ASSIGNMENT.
    kind      VARCHAR(20) NOT NULL,
    -- The ID in the table for that kind. For a syllabus, the class.
    item_id   UUID        NOT NULL,
    -- Differs from the item's present version when it has changed since.
    version   VARCHAR(64) NOT NULL,
    -- DONE, NO_TEXT, FAILED, or RETRY once a later sync allows another attempt.
    status    VARCHAR(20) NOT NULL,
    attempts  INTEGER     NOT NULL,
    UNIQUE (kind, item_id)
);
CREATE INDEX item_readings_by_course ON item_readings (course_id);

CREATE TABLE topics (
    id                  UUID PRIMARY KEY,
    course_id           UUID NOT NULL REFERENCES courses ON DELETE CASCADE,
    name                TEXT NOT NULL,
    summary             TEXT NOT NULL,
    -- Written when the topic is first opened.
    explanation         TEXT,
    explanation_version VARCHAR(64)
);
CREATE UNIQUE INDEX topics_by_name ON topics (course_id, lower(name));

CREATE TABLE topic_sources (
    topic_id   UUID  NOT NULL REFERENCES topics ON DELETE CASCADE,
    reading_id UUID  NOT NULL REFERENCES item_readings ON DELETE CASCADE,
    -- Slide or page numbers, in order.
    pages      JSONB NOT NULL,
    PRIMARY KEY (topic_id, reading_id)
);
CREATE INDEX topic_sources_by_reading ON topic_sources (reading_id);

CREATE TABLE assignment_topics (
    assignment_id UUID NOT NULL REFERENCES assignments ON DELETE CASCADE,
    topic_id      UUID NOT NULL REFERENCES topics ON DELETE CASCADE,
    PRIMARY KEY (assignment_id, topic_id)
);
CREATE INDEX assignment_topics_by_topic ON assignment_topics (topic_id);

-- Exam dates found in text. Exams that are assignments in Canvas aren't copied here.
CREATE TABLE exams (
    id         UUID PRIMARY KEY,
    reading_id UUID NOT NULL REFERENCES item_readings ON DELETE CASCADE,
    name       TEXT NOT NULL,
    exam_date  DATE NOT NULL,
    sentence   TEXT NOT NULL
);
CREATE INDEX exams_by_reading ON exams (reading_id);

CREATE TABLE tips (
    id         UUID PRIMARY KEY,
    user_id    UUID         NOT NULL REFERENCES users ON DELETE CASCADE,
    text       VARCHAR(500) NOT NULL,
    -- Empty until the model has looked for its topics.
    matched_at TIMESTAMPTZ,
    sorted_at  TIMESTAMPTZ,
    created_at TIMESTAMPTZ  NOT NULL
);
CREATE INDEX tips_by_user ON tips (user_id);

CREATE TABLE tip_topics (
    tip_id   UUID NOT NULL REFERENCES tips ON DELETE CASCADE,
    topic_id UUID NOT NULL REFERENCES topics ON DELETE CASCADE,
    PRIMARY KEY (tip_id, topic_id)
);
CREATE INDEX tip_topics_by_topic ON tip_topics (topic_id);

-- "I've done this" for an assignment, "I know this" for a topic.
CREATE TABLE dismissals (
    id            UUID PRIMARY KEY,
    user_id       UUID  NOT NULL REFERENCES users ON DELETE CASCADE,
    assignment_id UUID REFERENCES assignments ON DELETE CASCADE,
    topic_id      UUID REFERENCES topics ON DELETE CASCADE,
    -- Why the topic was shown at that moment. A new reason brings it back.
    reasons       JSONB NOT NULL,
    UNIQUE (user_id, assignment_id),
    UNIQUE (user_id, topic_id),
    CHECK (num_nonnulls(assignment_id, topic_id) = 1)
);

CREATE TABLE study_settings (
    user_id            UUID PRIMARY KEY REFERENCES users ON DELETE CASCADE,
    paused             BOOLEAN NOT NULL DEFAULT FALSE,
    canvas_card_hidden BOOLEAN NOT NULL DEFAULT FALSE
);
