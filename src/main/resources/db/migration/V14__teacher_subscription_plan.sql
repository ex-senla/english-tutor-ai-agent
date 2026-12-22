-- teacher: тарифный план преподавателя (#166, PR-2). План — read-only для приложения: выдача PREMIUM
-- выполняется вручную SQL (до отдельной задачи монетизации #110), колонка не пишется агрегатом
-- Teacher (insertable=false, updatable=false). Всем существующим и новым преподавателям — FREE.
-- Без CHECK-ограничения: добавление нового плана не требует DDL; неизвестное значение приложение
-- трактует как FREE (fail-safe).
ALTER TABLE teacher ADD COLUMN subscription_plan VARCHAR(16) NOT NULL DEFAULT 'FREE';
