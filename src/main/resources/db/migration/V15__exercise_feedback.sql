-- exercise_feedback (#106): оценка сгенерированного упражнения преподавателем.
-- Одна запись на упражнение (PK exercise_id) — переоценка обновляет строку.
CREATE TABLE exercise_feedback (
    exercise_id UUID PRIMARY KEY REFERENCES exercise (id) ON DELETE CASCADE,
    teacher_id  UUID NOT NULL,
    rating      VARCHAR(8) NOT NULL,
    rated_at    TIMESTAMPTZ NOT NULL
);
CREATE INDEX ix_exercise_feedback_rating_rated_at ON exercise_feedback (rating, rated_at DESC);
