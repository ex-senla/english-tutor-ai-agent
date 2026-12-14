-- chatbot: имперсонация удалена (#149). Чаты, в которых сохранён режим работы от имени
-- другого учителя (actingTeacherId), сбрасываются в главное меню собственного учителя с пустым
-- контекстом. Дополнительно санируются ACTIVE-чаты, оставшиеся после старого выхода из
-- имперсонации по /cancel: в них нет actingTeacherId, но сохранились ключи TEACHER_BOUND_KEYS /
-- ADMIN_SESSION_KEYS (включая supportThreadId). Остальные чаты не затрагиваются.
-- Строки audit_log не изменяются.
-- Оператор jsonb-вопроса не используется (совместимость с JDBC-скриптами в тестах).
UPDATE chat
   SET state   = 'ACTIVE',
       context = '{}'::jsonb,
       version = version + 1
 WHERE context -> 'actingTeacherId' IS NOT NULL
    OR (state = 'ACTIVE' AND (
           context -> 'selectedStudentId' IS NOT NULL
        OR context -> 'selectedStudentName' IS NOT NULL
        OR context -> 'activeLessonId' IS NOT NULL
        OR context -> 'pendingStudentName' IS NOT NULL
        OR context -> 'dictionaryPage' IS NOT NULL
        OR context -> 'wordValue' IS NOT NULL
        OR context -> 'wordPos' IS NOT NULL
        OR context -> 'wordTranslations' IS NOT NULL
        OR context -> 'wordSelection' IS NOT NULL
        OR context -> 'wordFilter' IS NOT NULL
        OR context -> 'selectionPage' IS NOT NULL
        OR context -> 'topicSearchQuery' IS NOT NULL
        OR context -> 'topicPage' IS NOT NULL
        OR context -> 'topicNode' IS NOT NULL
        OR context -> 'topicCanonicalName' IS NOT NULL
        OR context -> 'topicMatchedSlug' IS NOT NULL
        OR context -> 'exerciseId' IS NOT NULL
        OR context -> 'exerciseType' IS NOT NULL
        OR context -> 'exerciseTopic' IS NOT NULL
        OR context -> 'exerciseThematicTopic' IS NOT NULL
        OR context -> 'adminSelectedTeacherId' IS NOT NULL
        OR context -> 'adminSelectedTeacherName' IS NOT NULL
        OR context -> 'supportThreadId' IS NOT NULL
    ));
