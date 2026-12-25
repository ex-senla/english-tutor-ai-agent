-- dictionary: дата создания слова и append-only журнал переходов статуса (#104).
-- 1) word_info.created_at TIMESTAMPTZ NOT NULL (без DEFAULT): бэкфилл — MIN(lesson.started_at)
--    по урокам, содержащим слово; для слов без уроков — момент миграции.
ALTER TABLE word_info ADD COLUMN created_at TIMESTAMPTZ;

UPDATE word_info wi
SET created_at = COALESCE(
        (SELECT MIN(l.started_at)
         FROM lesson_word_info lwi
         JOIN lesson l ON l.id = lwi.lesson_id
         WHERE lwi.word_info_id = wi.id),
        now());

ALTER TABLE word_info ALTER COLUMN created_at SET NOT NULL;

-- 2) Журнал статусов слова: приложение только добавляет строки (append-only).
CREATE TABLE word_info_status_event (
    id           BIGSERIAL PRIMARY KEY,
    word_info_id UUID        NOT NULL REFERENCES word_info (id) ON DELETE CASCADE,
    status       VARCHAR(16) NOT NULL,
    occurred_at  TIMESTAMPTZ NOT NULL
);

CREATE INDEX ix_word_info_status_event_word_time
    ON word_info_status_event (word_info_id, occurred_at DESC, id DESC);

CREATE INDEX ix_word_info_status_event_occurred_at
    ON word_info_status_event (occurred_at);

-- 3) Бэкфилл: одно событие на каждое существующее слово с его текущим вычисленным статусом
--    (правила WordInfo.getStatus()) и occurred_at = created_at.
INSERT INTO word_info_status_event (word_info_id, status, occurred_at)
SELECT wi.id,
       CASE
           WHEN wi.current_repetitions >= wi.target_repetitions THEN 'LEARNED'
           WHEN wi.current_repetitions > 0 THEN 'IN_PROGRESS'
           ELSE 'NEW'
       END,
       wi.created_at
FROM word_info wi;
