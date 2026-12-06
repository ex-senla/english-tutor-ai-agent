-- interactive exercise by protected link (issue #97)
CREATE TABLE interactive_exercise (
    id                 UUID PRIMARY KEY,
    exercise_id        UUID NOT NULL,
    dictionary_id      UUID NOT NULL,
    teacher_chat_id    BIGINT NOT NULL,
    student_name       VARCHAR(255),
    token_hash         VARCHAR(64) NOT NULL,
    status             VARCHAR(16) NOT NULL,
    created_at         TIMESTAMPTZ NOT NULL,
    expires_at         TIMESTAMPTZ NOT NULL,
    started_at         TIMESTAMPTZ,
    completed_at       TIMESTAMPTZ,
    attempts_used      INT NOT NULL DEFAULT 0,
    final_item_results JSONB,
    score_percent      INT,
    passed             BOOLEAN,
    version            BIGINT NOT NULL DEFAULT 0
);

CREATE UNIQUE INDEX uq_interactive_exercise_token_hash ON interactive_exercise (token_hash);

CREATE INDEX ix_interactive_exercise_exercise_id ON interactive_exercise (exercise_id);
