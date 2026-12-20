-- student: порядок слов урока (#138). lesson_word_info получает колонку position (NOT NULL, без
-- DEFAULT). Бэкфилл детерминированный: слова урока упорядочиваются по значению слова без учёта
-- регистра, тай-брейк — word_info_id; строки без строки в word_info — в конце по word_info_id.
-- Исходный порядок добавления для уроков, начатых до #138, никогда не хранился и не
-- восстанавливается (не регрессия, см. docs/modules/student.md).
-- PRIMARY KEY (lesson_id, word_info_id) не меняется; position в первичный ключ не входит.
ALTER TABLE lesson_word_info ADD COLUMN position INT;

WITH ranked AS (
    SELECT lwi.lesson_id, lwi.word_info_id,
           ROW_NUMBER() OVER (
               PARTITION BY lwi.lesson_id
               ORDER BY lower(wi.word_value) ASC NULLS LAST,
                        wi.word_value ASC NULLS LAST,
                        lwi.word_info_id ASC) - 1 AS pos
    FROM lesson_word_info lwi
    LEFT JOIN word_info wi ON wi.id = lwi.word_info_id
)
UPDATE lesson_word_info lwi SET position = r.pos
FROM ranked r
WHERE lwi.lesson_id = r.lesson_id AND lwi.word_info_id = r.word_info_id;

ALTER TABLE lesson_word_info ALTER COLUMN position SET NOT NULL;
