CREATE TABLE audit_log (
    id               UUID PRIMARY KEY,
    actor_teacher_id UUID NOT NULL,
    action           VARCHAR(32) NOT NULL,
    target_type      VARCHAR(16) NOT NULL,
    target_id        UUID NOT NULL,
    created_at       TIMESTAMPTZ NOT NULL,
    metadata         JSONB
);

CREATE INDEX ix_audit_log_created_at ON audit_log (created_at, id);
