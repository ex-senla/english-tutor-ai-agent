-- chatbot: упразднено недостижимое legacy-состояние AWAITING_EXERCISE_ANSWER (#6)
-- Устаревшие строки чата переезжают в STUDENT_OPTIONS (целевое состояние всех
-- прежних путей legacy-ветки) до первой загрузки сущностей (@Enumerated(STRING)).
UPDATE chat SET state = 'STUDENT_OPTIONS' WHERE state = 'AWAITING_EXERCISE_ANSWER';
