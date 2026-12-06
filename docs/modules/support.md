# Модуль support

Ограниченный контекст обратной связи «учитель → поддержка».

## Модель

- `SupportThread` (агрегат): `SupportThreadId`, `TeacherId` (логическая ссылка на `teacher`), `SupportThreadStatus` (`OPEN`/`CLOSED`; `CLOSED` зарезервирован для механизма закрытия тредов — issue #83), `createdAt`, `lastMessageAt`, список `SupportMessage`.
- `SupportMessage` (сущность агрегата): `SupportMessageId` (стабильная identity, UUID), `SupportAuthor` (`TEACHER`/`ADMIN`), `text`, `createdAt`. Identity присваивается один раз в домене — `SupportThread.appendMessage(...)` вызывает `SupportMessageId.generate()`; при `reconstitute(...)` identity приходит из БД и не перегенерируется.
- Инварианты `appendMessage` (issue #83): текст не-blank (`String.isBlank`) и ≤ `AppendSupportMessage.MAX_MESSAGE_TEXT_LENGTH` (4096), иначе `SupportMessageValidationException`; статус треда должен быть `OPEN`, иначе `SupportThreadClosedException`. Порядок проверок: null-проверки → blank → длина → статус; отклонённое сообщение не сохраняется и не трогает `lastMessageAt`.
- Инвариант «один открытый тред на учителя»: домен делает get-or-create, БД страхует частичным уникальным индексом `uq_support_thread_teacher_open ON (teacher_id) WHERE status='OPEN'`.

## Публичные порты (`api/support`)

- `OpenSupportThread.open(TeacherId)` — get-or-create открытого треда.
- `AppendSupportMessage.append(AppendSupportMessageCommand)` — добавляет сообщение и обновляет `lastMessageAt`.
  При отсутствии треда бросает `SupportThreadNotFoundException`; при статусе `!= OPEN` —
  `SupportThreadClosedException`; при blank/длинном тексте — `SupportMessageValidationException`
  (все — наследники `DomainException`, пакет `support.api.support`).
- `FindSupportThreads.findAll()` / `findById(SupportThreadId)` — summary-проекции треда (id, teacherId, createdAt, lastMessageAt) без чтения `support_message`; `findById` — источник `teacherId` для push-доставки ответа админа.
- `FindSupportMessages.findByThreadId(SupportThreadId, int limit)` — до `MAX_HISTORY_SIZE` (20) самых свежих сообщений в хронологическом порядке, возвращаемых как `SupportThreadHistory(messages, truncated)`; use case клампит `limit` в `1..20`, репозиторий читает `limit + 1` строк (`ORDER BY createdAt DESC, id DESC`) и вычисляет `truncated` без `COUNT`. При отсутствии треда бросает `SupportThreadNotFoundException` (существование проверяется exists-запросом; чтение истории закрытого треда разрешено).

## Схема

Миграция `V2__admin_support.sql`:
- `support_thread(id, teacher_id без FK, status, created_at, last_message_at)`.
- `support_message(id, thread_id FK ON DELETE CASCADE, author, text, created_at)`.
- Сортировка списка: `COALESCE(last_message_at, created_at) DESC` — тред без сообщений не теряется и сортируется по `created_at`.

Миграция `V4__support_thread_version.sql` добавляет `support_thread.version BIGINT NOT NULL DEFAULT 0` — колонка `@Version` для оптимистической блокировки треда (issue #68). Версия живёт только в JPA-слое: `toDomain` её в домен не передаёт.

## Persistence

- Read-проекции: `SupportDataRepository.findAllSummaries()`/`findSummaryById(...)` — конструкторные проекции `SupportThreadRow` (без `JOIN FETCH messages`), `findMessagesByThreadId(..., Limit)` — проекция `SupportMessageRow` (с `id` для детерминированного tie-break при равных `createdAt`) в порядке `createdAt DESC, id DESC` с `Limit.of(limit + 1)`. Доменный `SupportThreadRepository` предоставляет `findAllSummaries`/`findSummaryById`/`existsById`/`findMessagesByThreadId(id, limit)`; `FindSupportMessagesUseCase` использует `existsById` + `findMessagesByThreadId`, а не агрегатный `findById`.
- `SupportThreadJpaMapper.sync` синхронизирует существующий `SupportThreadJpa` с доменом по identity сообщений (diff), а не очищает и пересоздаёт коллекцию: для каждого сообщения домена с уже известным `id` JPA-строка остаётся без изменений, новое сообщение добавляется с `jpa.id = message.id().value()`. `toEntity` переносит доменные id «как есть» — `UUID.randomUUID()` в маппере отсутствует.
- Агрегат append-only: `sync` намеренно НЕ удаляет JPA-строки, чьи id отсутствуют в домене. `orphanRemoval = true` остаётся безвредным (после diff строки не выпадают из коллекции).
- `SupportThreadJpa` помечен `@Version` (колонка `version`): конкурентная модификация строки `support_thread` завершается `OptimisticLockingFailureException`, а не молчаливой потерей обновления заголовка треда.
- `AppendSupportMessageUseCase` — оркестратор bounded retry (3 попытки, backoff ~50ms) без собственной `@Transactional`-аннотации; каждая попытка — отдельный транзакционный бин `AppendSupportMessageAttempt` (`findById → appendMessage → save`). При `OptimisticLockingFailureException` попытка повторяется в новой транзакции; после исчерпания исключение пробрасывается вызывающему как есть.

## Доставка

Ответ админа сохраняется транзакционно; push в чат учителя — best-effort через порт `chatbot.application.notification.BotNotifier` (адаптер `TelegramBotNotifier`). Адресат вычисляется по владельцу треда (`FindSupportThreads.findById → teacherId → TeacherDirectory.findTelegramChatId`), состояние чата учителя не читается и не пишется.
