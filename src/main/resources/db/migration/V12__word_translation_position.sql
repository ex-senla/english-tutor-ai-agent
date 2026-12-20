-- dictionary: порядок переводов слова (#136). Таблица word_info_translation получает колонку
-- position (NOT NULL, без DEFAULT), переводы упорядочиваются внутри слова.
-- Бэкфилл существующих строк детерминированный: translation без учёта регистра по возрастанию,
-- тай-брейк — точное значение строки. Исходный порядок ввода для слов, сохранённых до #136,
-- никогда не хранился и не восстанавливается (это не регрессия, см. docs/modules/dictionary.md).
-- PRIMARY KEY (word_info_id, translation) не меняется; position в первичный ключ не входит.
ALTER TABLE word_info_translation ADD COLUMN position INT;

WITH ranked AS (
    SELECT word_info_id, translation,
           ROW_NUMBER() OVER (
               PARTITION BY word_info_id
               ORDER BY lower(translation), translation) - 1 AS pos
    FROM word_info_translation
)
UPDATE word_info_translation t SET position = r.pos
FROM ranked r
WHERE t.word_info_id = r.word_info_id AND t.translation = r.translation;

ALTER TABLE word_info_translation ALTER COLUMN position SET NOT NULL;
