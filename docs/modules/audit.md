# Модуль audit

Append-only журнал аудита чувствительных write-действий администратора.

## Модель

- `AdminAuditLog` (агрегат): `AdminAuditLogId` (`@Identity`), `TeacherId actorTeacherId` (`@Association`,
  реальный админ текущего Telegram-чата, не имперсонированный учитель), `AdminAuditAction`,
  `AdminAuditTargetType`, `targetId` (UUID, полиморфная цель — TEACHER или SUPPORT_THREAD), `createdAt`,
  `metadata` (nullable сырой JSON-строкой; в v1 всегда `null`).
- Неизменяемый агрегат без мутирующих методов; статическая фабрика
  `record(id, actorTeacherId, action, targetType, targetId, createdAt, metadata)`.
- `AdminAuditAction` — ровно четыре аудируемых действия: `IMPERSONATION_START`, `IMPERSONATION_END`,
  `SUPPORT_THREAD_CLOSE`, `SUPPORT_THREAD_REPLY`.
- `AdminAuditTargetType` — `TEACHER`, `SUPPORT_THREAD`.

## Публичные порты (`api/audit`)

- `RecordAdminAudit.record(RecordAdminAuditCommand)` — write-порт записи; команда несёт
  `actorTeacherId`, `action`, `targetType`, `targetId` и nullable `metadata`.
- `FindAdminAuditLog.findAll()` — read-порт проекции: записи упорядочены `createdAt DESC, id`
  (детерминированный tie-break по `id`), UI просмотра в v1 нет (follow-up).

## Схема

Миграция `V10__admin_audit_log.sql`:
- `audit_log(id UUID PK, actor_teacher_id UUID NOT NULL, action VARCHAR(32) NOT NULL,
  target_type VARCHAR(16) NOT NULL, target_id UUID NOT NULL, created_at TIMESTAMPTZ NOT NULL,
  metadata JSONB)`.
- `actor_teacher_id`/`target_id` — логические ссылки без FK (append-only лог переживает удаление
  учителя/треда; `target_id` полиморфен). Индекс `ix_audit_log_created_at (created_at, id)`.

## Use Cases

- `RecordAdminAuditUseCase` (`@Transactional`): `AdminAuditLogId.generate()` + `Instant.now()`,
  сохраняет через `AdminAuditLogRepository`. Дефолтная пропагация `REQUIRED` вливается в
  транзакцию вызывающего `support`-use case (fail-closed в одной транзакции).
- `FindAdminAuditLogUseCase` (`@Transactional(readOnly = true)`): делегирует `findAll()`.

## Persistence

- `AdminAuditLogJpa` (`@Entity @Table("audit_log")`), enum-поля `@Enumerated(STRING)`,
  `metadata` — `@JdbcTypeCode(SqlTypes.JSON) String` nullable.
- `AdminAuditLogDataRepository.findAllOrdered()` — конструкторная проекция `AdminAuditLogRow`
  с `ORDER BY createdAt DESC, id`.
- `JpaAdminAuditLogRepository`: `save` — только `persist` (append-only, без merge), `findAll`
  маппит `AdminAuditLogRow` → `AdminAuditLogEntry` (типизированные `AdminAuditLogId`/`TeacherId`).

## Зависимости

```java
@ApplicationModule(allowedDependencies = {"shared :: shared", "teacher :: teacher"})
```

## Fail-closed

- `support`-действия (`SUPPORT_THREAD_CLOSE`/`SUPPORT_THREAD_REPLY`) пишут аудит внутри своих
  `@Transactional`-use cases — сбой записи аудита откатывает действие в той же транзакции.
- `chatbot`-имперсонация (`IMPERSONATION_START`/`IMPERSONATION_END`) пишет аудит в переходе до
  мутации `Chat` — сбой аудита прерывает переход, и `chatService.save(chat)` не вызывается
  (гарантия «сбой аудита ⇒ действие не сохранено» порядком операций, без единой транзакции).
- При `author=ADMIN` с пустым актором `AppendSupportMessageAttempt` отклоняет действие fail-loud
  (`NullPointerException`), а не молча пропускает аудит.
