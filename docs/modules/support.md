# Модуль support

Ограниченный контекст обратной связи «учитель → поддержка».

## Модель

- `SupportThread` (агрегат): `SupportThreadId`, `TeacherId` (логическая ссылка на `teacher`), `SupportThreadStatus` (`OPEN`/`CLOSED`; `CLOSED` зарезервирован для механизма закрытия тредов — issue #83), `createdAt`, `lastMessageAt`, список `SupportMessage`.
- `SupportMessage` (сущность агрегата): `SupportMessageId` (стабильная identity, UUID), `SupportAuthor` (`TEACHER`/`ADMIN`), `text`, `createdAt`. Identity присваивается один раз в домене — `SupportThread.appendMessage(...)` вызывает `SupportMessageId.generate()`; при `reconstitute(...)` identity приходит из БД и не перегенерируется.
- Инвариант «один открытый тред на учителя»: домен делает get-or-create, БД страхует частичным уникальным индексом `uq_support_thread_teacher_open ON (teacher_id) WHERE status='OPEN'`.

## Публичные порты (`api/support`)

- `OpenSupportThread.open(TeacherId)` — get-or-create открытого треда.
- `AppendSupportMessage.append(AppendSupportMessageCommand)` — добавляет сообщение и обновляет `lastMessageAt`.
  При отсутствии треда бросает `SupportThreadNotFoundException`; при статусе `!= OPEN` —
  `SupportThreadClosedException` (оба — наследники `DomainException`, пакет `support.api.support`).
- `FindSupportThreads.findAll()` / `findById(SupportThreadId)` — summary-проекции треда (id, teacherId, createdAt, lastMessageAt) без чтения `support_message`; `findById` — источник `teacherId` для push-доставки ответа админа.
- `FindSupportMessages.findByThreadId(SupportThreadId)` — хронологическая история сообщений отдельной проекцией (`SupportMessageRow`), без загрузки агрегата; при отсутствии
  треда бросает `SupportThreadNotFoundException` (существование проверяется exists-запросом; чтение истории закрытого треда разрешено).

## Схема

Миграция `V2__admin_support.sql`:
- `support_thread(id, teacher_id без FK, status, created_at, last_message_at)`.
- `support_message(id, thread_id FK ON DELETE CASCADE, author, text, created_at)`.
- Сортировка списка: `COALESCE(last_message_at, created_at) DESC` — тред без сообщений не теряется и сортируется по `created_at`.

Миграция `V4__support_thread_version.sql` добавляет `support_thread.version BIGINT NOT NULL DEFAULT 0` — колонка `@Version` для оптимистической блокировки треда (issue #68). Версия живёт только в JPA-слое: `toDomain` её в домен не передаёт.

## Persistence

- Read-проекции: `SupportDataRepository.findAllSummaries()`/`findSummaryById(...)` — конструкторные проекции `SupportThreadRow` (без `JOIN FETCH messages`), `findMessagesByThreadId(...)` — проекция `SupportMessageRow`. Доменный `SupportThreadRepository` предоставляет `findAllSummaries`/`findSummaryById`/`existsById`/`findMessagesByThreadId`; `FindSupportMessagesUseCase` использует `existsById` + `findMessagesByThreadId`, а не агрегатный `findById`.
- `SupportThreadJpaMapper.sync` синхронизирует существующий `SupportThreadJpa` с доменом по identity сообщений (diff), а не очищает и пересоздаёт коллекцию: для каждого сообщения домена с уже известным `id` JPA-строка остаётся без изменений, новое сообщение добавляется с `jpa.id = message.id().value()`. `toEntity` переносит доменные id «как есть» — `UUID.randomUUID()` в маппере отсутствует.
- Агрегат append-only: `sync` намеренно НЕ удаляет JPA-строки, чьи id отсутствуют в домене. `orphanRemoval = true` остаётся безвредным (после diff строки не выпадают из коллекции).
- `SupportThreadJpa` помечен `@Version` (колонка `version`): конкурентная модификация строки `support_thread` завершается `OptimisticLockingFailureException`, а не молчаливой потерей обновления заголовка треда.
- `AppendSupportMessageUseCase` — оркестратор bounded retry (3 попытки, backoff ~50ms) без собственной `@Transactional`-аннотации; каждая попытка — отдельный транзакционный бин `AppendSupportMessageAttempt` (`findById → appendMessage → save`). При `OptimisticLockingFailureException` попытка повторяется в новой транзакции; после исчерпания исключение пробрасывается вызывающему как есть.

## Доставка

Ответ админа сохраняется транзакционно; push в чат учителя — best-effort через порт `chatbot.application.notification.BotNotifier` (адаптер `TelegramBotNotifier`). Адресат вычисляется по владельцу треда (`FindSupportThreads.findById → teacherId → TeacherDirectory.findTelegramChatId`), состояние чата учителя не читается и не пишется.
