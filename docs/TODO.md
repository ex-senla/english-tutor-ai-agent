# TODO — v1.0.0

> Open issues (single source of truth): https://github.com/ex-senla/english-tutor-ai-agent/issues

## Фичи релиза — бот

| # | Фича | Статус | Как вызвать | Заметки |
|---|------|--------|-------------|---------|
| 1 | **Регистрация учителя** | ✅ done | `/register` → ввод имени | |
| 2 | **Добавление учеников** | ✅ done | кнопка `➕ Новый студент` или `/new` | Создаётся Student + Dictionary |
| 3 | **Список учеников** | ✅ done | кнопка `👥 Мои студенты` или `/list` | Inline-кнопки, редактирование сообщения |
| 4 | **Детали ученика** | ✅ done | кнопка `📋 Details` | Имя, CEFR-уровень, статистика словаря, признак активного урока; кнопки «Изменить уровень» / «Удалить» / «Назад» |
| 5 | **Начало урока** | ✅ done | кнопка `▶ Start Lesson` | Создаёт Lesson, сохраняет в PostgreSQL (LessonJpa) |
| 6 | **Добавление слов на уроке** | ✅ done | в `IN_LESSON` просто отправьте слово → POS → AI-переводы/свой перевод | `IN_LESSON` — режим ввода; кнопка «➕ Добавить слово» и `/addword` удалены (#42) |
| 7 | **Завершение урока** | ✅ done | кнопка `🏁 Завершить урок` | EndLesson, возврат в STUDENT_OPTIONS |
| 8 | **Генерация упражнений** | ✅ done | кнопка `🎯 Exercise` | Выбор типа → выбор грамматической темы (дерево/поиск/«Своя тема») → выбор слов → генерация → ревью («✅ Одобрить» / «📝 Замечание») → интерактивная ссылка + PDF (ученик + ответы) |
| 9 | **Обработка дубляжа слова** | ✅ done | добавление слова, которое уже есть в словаре | Дубль (без учёта регистра) → inline-кнопки «🔄 Обновить переводы» / «⏭ Пропустить» (состояние `AWAITING_DEDUP`, порт `UpdateWordInDictionary`) — #105 |
| 10 | **Админка (#44)** | ✅ done | `/admin` или кнопка `🛡 Админка` (только админам) | Список учителей, ученики выбранного учителя (только просмотр, единственная кнопка «🔙 Назад»), обращения поддержки; имперсонация удалена в #149 |
| 11 | **Обратная связь (#45)** | ✅ done | `/support` или ЛК → Поддержка | Один OPEN-тред на учителя, история TEACHER/ADMIN, ответ админа с push-доставкой в чат учителя, закрытие обращения админом (кнопка «🔒 Закрыть обращение» → обновлённый список OPEN) |
| 12 | **Личный кабинет учителя (#48)** | ✅ done | `/account` или кнопка `👤 Личный кабинет` | Профиль (имя + активные ученики), Поддержка, заглушка подписок |
| 13 | **Онбординг преподавателя (#38)** | ✅ done | после регистрации (повторно — кнопка `📖 Справка` в ЛК) | Единоразовый обзор возможностей + персистентный флаг `teacher.onboarding_completed` |
| 14 | **PDF-экспорт словаря (#98)** | ✅ done | меню `📚 Словарь` → кнопка `📄 Экспорт в PDF` | PDF со титулом (имя + CEFR), сводкой, секциями статусов NEW/IN_PROGRESS/LEARNED и подгруппами по частям речи; отправка через Telegram `SendDocument` |

## Chatbot — реализация v2

| # | Компонент | Статус | Заметки |
|---|-----------|--------|---------|
| C1 | State machine: 31 состояние | ✅ done | Enum State, все 31 + `ChatFlow` (REGISTRATION/MAIN/LESSON/EXERCISE) |
| C2 | Chat entity + repository | ✅ done | ChatId, ChatState, context (jsonb) — JPA (`ChatJpa`/`JpaChatRepository`) |
| C3 | `EnglishTutorBot` | ✅ done | Обработка SendMessage / EditMessageText / DeleteMessage / ReplyKeyboardRemove |
| C4 | `ActionHandler` | ✅ done | Центральный обработчик, switch по состояниям |
| C5 | `Action` / `ActionResult` sealed types | ✅ done | Command, InputParam, Callback; TextResponse, TextWithInlineKeyboard, TextWithReplyKeyboard, EditMessageText, DeleteMessage |
| C6 | `UpdateParser` | ✅ done | Парсинг Update → Action |
| C7 | `SendMessageConverter` | ✅ done | Конвертация ActionResult → Telegram API objects |
| C8 | Reply-клавиатура | ✅ done | Главное меню — inline-клавиатура с быстрыми кнопками (#128) и нативное Telegram-меню команд; reply-клавиатура урока `🏁 Завершить урок` остаётся; устаревшие reply-кнопки меню работают и скрываются при входе в ACTIVE |
| C9 | Inline-клавиатуры + редактирование | ✅ done | EditMessageText при навигации по меню учеников |

## Инфраструктура

| # | Задача | Статус | Заметки |
|---|--------|--------|---------|
| I1 | JPA entities + репозитории | ✅ done | Все `InMemory*Repository` заменены JPA-адаптерами (`*Jpa` + `*DataRepository` + `Jpa*Repository`) |
| I2 | PostgreSQL + Flyway миграции | ✅ done | V1–V11 (16 таблиц), `ddl-auto: validate`, Testcontainers |
| I3 | Spring AI интеграция | ✅ done | Реальные LLM-вызовы: `SpringAiExerciseGenerator` (генерация), `SpringAiTopicValidator` (валидация темы), `SpringAiWordTranslator` (POS+переводы), все с fallback |
| I4 | `/debug` endpoint | ✅ done | Удалён вместе с `DebugController`/`SnapshotProvider` при переходе на JPA |
| I5 | E2E UI-тесты бота | ✅ done | #50 часть 1: in-process `BotTester` + 7 JUnit E2E-классов (регистрация, ученики, /start-сброс, урок, генерация упражнения, admin/support, smoke). Часть 2: Cucumber/BDD-слой (`features/*.feature` на русском + step definitions, тот же in-process конвейер, отчёты JSON+HTML в `target/cucumber-reports/`) |
| I6 | Релизная политика + тест-пайплайн (#46) | 🟡 in progress | `docs/release-policy.md`, `Dockerfile`, `.dockerignore`, `docker-compose.test.yml`, `.env.test.example`, `.github/workflows/test-deploy.yml`, `telegram.bot.username` env-дефолт |
| I7 | Observability (#56) | 🟡 in progress | `/actuator/prometheus` (Micrometer Prometheus), Prometheus + Grafana в `docker-compose.test.yml` (loopback 9090/3000 + SSH-туннель), конфиги `observability/` (prometheus.yml, provisioning, базовый дашборд JVM/Tomcat/HikariCP), агентская синхронизация конфигов в деплое |
| I8 | Оптимизация тестов (#61) | ✅ done | Один разделяемый Testcontainers-PostgreSQL на прогон (singleton-холдер `TestPostgres`), отказ от `@DirtiesContext`/`@Testcontainers`/`@Container`; канонические 3 PostgreSQL-конфигурации (main/bot-e2e/seeded-mocks) + 1 предсуществующий non-Postgres slice (`DictionaryModuleConfigTest`) = 4 контекста total, контейнер 1; Cucumber делит bot-e2e контекст с JUnit E2E (`E2eContextWitness`); каноническая очистка `TestDatabaseCleaner` (`REQUIRES_NEW`); гард бюджета `eta.test.expected-contexts` + spring-test-profiler + CI-шаг + структурный `TestInfrastructureGuardTest`. Было 28 контекстов/28 контейнеров → 4 контекста/1 контейнер |
| I9 | Optimistic locking + write amplification (#71) | 🟡 in progress | `@Version` на 6 корнях (`dictionary`/`student`/`lesson`/`teacher`/`exercise`/`chat`) + Flyway `V5`; retry-оркестраторы (3 × 50 мс) в dictionary/student/teacher/exercise; chat — детекция без retry; диффинг 4 collection-таблиц, включая `teacher.studentIds` (решение Q2) |
| I10 | Бизнес-метрики и алертинг (#95) | ✅ done | 4 группы метрик в Micrometer → `/actuator/prometheus` (`eta_exercise_generation_total`, `eta_llm_call_seconds`/`eta_llm_call_errors_total`, `eta_support_queue_awaiting_admin`, `eta_bot_polling_heartbeat`/`eta_bot_updates_received_total`/`eta_bot_last_update_epoch_seconds`); Prometheus rules (`observability/prometheus/alerts/eta.yml`, 5 алертов) → Alertmanager → `alertmanager-bot` → Telegram; Grafana-дашборд `eta-business.json`; compose 4→6 сервисов (`alertmanager`, `alertmanager-bot`) и секреты `ALERTING_BOT_TOKEN`/`ALERTING_CHAT_ID` |
| I11 | Учёт стоимости LLM + rate limiting (#96) | ✅ done | Счётчики `eta.llm.tokens`/`eta.llm.cost` (usage из `responseEntity`, цены `eta.llm.cost` per-model+default) через `shared :: llm`; in-memory скользящее окно лимитов на учителя (`eta.llm.rate-limit`: generate=50/translate=300/validate=30/global=5000/24h) + UX «лимит исчерпан» до LLM в 4 точках запуска |
| I12 | Аудит админ-действий (#100) | ✅ done | Новый модуль `audit` (append-only `audit_log`, миграция V10): аудируются 2 write-действия поддержки (`SUPPORT_THREAD_CLOSE`/`SUPPORT_THREAD_REPLY`, пишет `support` в той же транзакции, fail-closed) с атрибуцией админа текущего чата (`AdminGuard.actorTeacherId`); `IMPERSONATION_START`/`IMPERSONATION_END`/`TEACHER` сохранены как legacy-значения только для чтения истории (#149; #150 закрыт как superseded), зависимость `chatbot → audit` удалена; read-проекция `FindAdminAuditLog.findAll()` (`ORDER BY created_at DESC, id`); UI просмотра — follow-up |
| I13 | Перенос `AiConfig` в shared (#101) | ✅ done | Единственный `ChatClient`-бин переехал из `exercise.infrastructure.ai.AiConfig` в `shared.infrastructure.ai.AiConfig` (`@NamedInterface("ai")`, контракт неизменен: тот же `defaultSystem` + один `SimpleLoggerAdvisor`); адаптеры (`SpringAiExerciseGenerator`, `SpringAiTopicValidator`, `SpringAiWordTranslator`) не изменены; `exercise`/`dictionary` декларируют `shared :: ai`, скрытая bean-связка `dictionary → exercise` устранена; контракт пинится unit-тестом `SharedAiConfigTest` |
| I14 | Reverse proxy + HTTPS (#117) | ✅ done | `nginx:1.27` перед `app` в `docker-compose.test.yml` (80/443 — единственный публичный вход, `308`→HTTPS, только `/exercises/**` наружу, `/actuator/**` → 404, guard от encoded traversal); самоподписанный TLS (SAN=`IP`) генерируется идемпотентно entrypoint'ом в named volume; `app` → `127.0.0.1:8080:8080`; `ETA_EXERCISE_INTERACTIVE_BASE_URL=https://${ETA_PUBLIC_IP}`; CI синхронизирует `nginx/`; `release-policy.md` обновлён (firewall/SSH-туннель) |

## Технический долг

| # | Задача | Статус |
|---|--------|--------|
| D1 | `EtaApplicationTests` — восстановить | ✅ done | Smoke `@SpringBootTest` + Testcontainers |
| D2 | InMemoryDictionaryRepository → JPA | ✅ done | `JpaDictionaryRepository` |
| D3 | InMemoryStudentRepository → JPA | ✅ done | `JpaStudentRepository` (+ `findAllActiveByIds`) |
| D4 | InMemoryTeacherRepository → JPA | ✅ done | `JpaTeacherRepository` |
| D5 | InMemoryLessonRepository → JPA | ✅ done | `JpaLessonRepository` |
| D6 | InMemoryExerciseRepository → JPA | ✅ done | `JpaExerciseRepository` |
| D7 | InMemoryStateMachineRepository → persistent | ✅ done | `JpaChatRepository` (Chat = персистентный контекст стейт-машины) |
| D8 | Команды `/new` и `/list` вместо `/newstudent` и `/students` | ✅ done |
| D9 | Уровень CEFR как входной параметр генерации упражнений (сейчас захардкожен `A2` в `SpringAiExerciseGenerator`) | ✅ done |

## История (done)

- [x] Запуск приложения — Spring Modulith 1.1.10 → 2.1.0
- [x] `ModuleVerificationTest.verifyModularity` — исправлено
- [x] Миграция teacher → `api/teacher/`, `domain/teacher/`
- [x] Миграция exercise → `api/exercise/`, `domain/exercise/`
- [x] Student — factory + validation
- [x] Teacher — CreateStudentWithDictionary (оркестрация Dictionary → Student)
- [x] Lesson — Entity внутри агрегата Student
- [x] Exercise — GenerateExercise + CheckExercise API/use cases
- [x] Старый модуль chatbot удалён. Дизайн v2: chatState machine, 14 состояний
- [x] ActionHandler — полная реализация S1-S11, S12-S14 stubs
- [x] EditMessageText — редактирование сообщений при навигации (inline-меню)
- [x] ReplyKeyboardRemove — убирание reply-клавиатуры при уходе из ACTIVE
- [x] Кнопки главного меню: `➕ Новый студент`, `👥 Мои студенты` (без команд на кнопках)
- [x] Кнопки урока: `➕ Добавить слово`, `🏁 Завершить урок` (reply-клавиатура вместо команд)
- [x] Прогрессивный ввод слова: слово → часть речи → переводы (с накоплением контекста)
- [x] Итоги урока: дата, длительность, слова, ученик
- [x] Кнопка «Назад» в списке студентов
- [x] Удаление старых inline-меню (cleanupMessageId)
- [x] WARN-логи для каждой спецификации валидации слов
- [x] #27 Движение слов по статусам (NEW→IN_PROGRESS→LEARNED): инкремент currentRepetitions за реально использованные слова упражнения, `resetCount`, сброс обучения только для LEARNED, меню «Словарь» с пагинацией
- [x] #29 Выбор слов для упражнения: шаг выбора после темы (фильтр по статусу, toggle, пагинация), генерация строго по выбранным `WordInfoId`, алерт при 0 выбранных с fallback-генерацией
- [x] #32 Удаление ученика (soft delete): флаг `deleted` + `markDeleted()`, use case `DeleteStudent` с защитой активного урока, фильтрация удалённых из read-модели, флоу подтверждения в чат-боте и graceful-обработка устаревших `student:<id>`
- [x] #49 Каталог грамматических тем: `GrammarTopicCatalog` (JSON-ресурс), выбор темы (дерево/поиск/«Своя тема»), промпт-фрагменты по slug через `{topicGuidance}`, отображение пути темы в PDF
- [x] #39 LLM-валидация «Своей темы»: `ValidateCustomTopicUseCase`, анти-галлюцинации по активному каталогу, экран подтверждения, fail-open
- [x] #40 One-shot POS+переводы: `PartOfSpeech.EXPRESSION`, `WordTranslator.suggestPosAndTranslations`, экран подтверждения, fallback на ручное меню из 4 кнопок
- [x] #54 Ошибка генерации: fallback-упражнение удалено — при сбое/невалидном ответе AI генератор бросает `ExerciseGenerationException`, ничего не сохраняет в БД, бот сбрасывает чат к опциям ученика и показывает конфигурируемое сообщение
- [x] #82 N+1 / полные сканы в read-путях: точечная/batch-проекция `TeacherDirectory.findById(s)` и скалярное разрешение `TeacherId`/`studentIds`; серверный LIKE-поиск учеников и exists-проверка активного урока; summary-проекции тредов поддержки без сообщений и проекция сообщений (`existsById` + `findMessagesByThreadId`); батч имён учителей в списке тредов
- [x] #83 support: лимит истории + валидация appendMessage — `FindSupportMessages.findByThreadId(id, limit)` с хард-капом 20 и `SupportThreadHistory(messages, truncated)` (репозиторий читает `limit+1` без COUNT, `ORDER BY createdAt DESC, id DESC`); `SupportThread.appendMessage` отклоняет blank/длиннее 4096 (`SupportMessageValidationException`) и не-OPEN тред (`SupportThreadClosedException` в агрегате); шапка «показаны последние N» в `SupportView`/`AdminView` только при обрезке; защитная `truncateText` до 4096 в `SendMessageConverter` для всех текстовых выходов
- [x] #7 Обновить сценарий (baseline + нативное Telegram-меню): baseline зафиксирован в
  `openspec/changes/2026-12-06-7-ux-baseline/design.md`; reply-клавиатура главного меню заменена
  нативным Telegram-меню команд (добавлена `/account`); полный редизайн диалога — post-MVP follow-up
- [x] #57 Базовый каталог тем: финальный активный состав v1 (42 темы пинятся автотестом `ActiveTopicCatalogTest`), разметка платности (5 бесплатных / 37 платных активных), курируемые промпт-фрагменты 5 бесплатных тем (`FreeTopicPromptContractTest`), оценка MCP + follow-up #91, фиксация 2 типов упражнений в документации
- [x] #95 Бизнес-метрики и алертинг: Micrometer-метрики (генерации, LLM-вызовы, очередь support, health long-polling), Prometheus rules → Alertmanager → `alertmanager-bot` → Telegram, Grafana-дашборд `eta-business.json`, compose 4→6 сервисов и секреты `ALERTING_BOT_TOKEN`/`ALERTING_CHAT_ID`
- [x] #98 PDF-экспорт словаря ученику: порт `GenerateDictionaryPdf` (`generator.api.document`) + use case группировки статусы→POS + шаблон `dictionary.html`; кнопка «📄 Экспорт в PDF» в `STUDENT_DICTIONARY`, переход `ExportCbStudentDictionaryTransition` без мутаций чата, `SendDocument` с caption «Словарь: <имя>»; граница `chatbot → generator :: document`
- [x] #99 Закрытие support-тредов админом: `SupportThread.close()` (идемпотентный `OPEN→CLOSED`), порт/use case `CloseSupportThread`, get-or-create только по `OPEN` (`findOpenByTeacherId`), список обращений `findAllOpen()`, кнопка «🔒 Закрыть обращение» (`adm:closethread:<id>`) + `CloseCbAdminThreadViewTransition`/`AdminThreadViewCbTransition` и переход в обновлённый список OPEN
- [x] #101 Перенос `AiConfig` в общий инфра-модуль: единственный `ChatClient`-бин перенесён из `exercise.infrastructure.ai` в `shared.infrastructure.ai` (`@NamedInterface("ai")`), контракт неизменен; `exercise`/`dictionary` декларируют `shared :: ai`, скрытая bean-связка `dictionary → exercise` устранена; контракт пинится `SharedAiConfigTest`
- [x] #117 Reverse proxy + HTTPS: nginx reverse proxy перед `app` (80/443, HTTP→HTTPS 308, публично только `/exercises/**`, `/actuator/**` → 404, guard от encoded path traversal), самоподписанный TLS SAN=IP с идемпотентной генерацией в named volume, `app` на `127.0.0.1:8080`, `ETA_EXERCISE_INTERACTIVE_BASE_URL=https://<IP>`, CI-синхронизация `nginx/`, обновлён `release-policy.md`
- [x] #107 Гигиена документации: полный индекс `docs/README.md` (9 модульных доков + `docs/agentcraft/`), новый `docs/modules/generator.md` (последний модуль без design-дока), факт-правки — миграции V1–V10/16 таблиц, 31 состояние `ChatState` (+`EXERCISE_REVIEW`/`AWAITING_EXERCISE_REMARK`), 13 named interfaces, таблица зависимостей `AGENTS.md` = `package-info.java`; дедупликация `roadmap.md`; `AGENTS.md` — единственный канон архитектурных фактов; `docs/agentcraft/` выведен из `.gitignore`. Глубокая документация interactive-флоу — follow-up #120
- [x] #121 Ручные тест-кейсы для оценки готовности к опытной эксплуатации: `docs/manual-test-cases.md` — 63 кейса (32 P0/25 P1/6 P2) по 7 флоу v1 + матрица покрытия фич №1–14 + критерии готовности + инструкция фиксации; кейсы сверены с фактическим кодом бота (флоу генерации → интерактивная ссылка, PDF упражнений не подключён); follow-up: подключение `GenerateExercisePdf`, устаревший текст онбординга, UX повторного `/register`
- [x] #105 Дедупликация слов: дубль слова → inline-кнопки «🔄 Обновить переводы» / «⏭ Пропустить» (состояние `AWAITING_DEDUP`); новый порт `UpdateWordInDictionary` + `Dictionary.updateWord` (замена переводов/POS без сброса статистики)
- [x] #123 Подключение PDF упражнений к боту: «✅ Одобрить» в `EXERCISE_REVIEW` → публикация ссылки + два PDF (`GenerateExercisePdf`: упражнение для ученика + ответы для учителя) через `SendDocuments`
- [x] #124 Устаревший текст онбординга: «кнопками главного меню ниже» → «командами меню (☰ в Telegram)»; пункт про упражнения уточнён (PDF + интерактивная ссылка)
- [x] #125 UX повторного `/register` в `ACTIVE`: «Вы уже зарегистрированы. Личный кабинет — /account» (`RegisterCmdActiveTransition`) вместо «Неизвестная команда»
- [x] #120 Документация interactive-флоу: в `docs/chat-bot-state-machine.md` добавлены `EXERCISE_REVIEW`/`AWAITING_EXERCISE_REMARK`/`AWAITING_DEDUP`, флоу ревью/регенерации/дедупликации, page-модели `ExerciseSolvePageModel`/`ExerciseResultPageModel` и флоу решения интерактивного упражнения
- [x] #133 (и #132) Восстановление и завершение активного урока после `/start`: блок «▶️ Идёт урок: <имя>» в главном меню с кнопками «▶ Продолжить · имя» / «🏁 Завершить · имя» (`lesson:resume|finish:<lessonId>`), `▶ Start Lesson` при идущем уроке продолжает его, `/finishlesson` и `🏁 Завершить урок` работают во всех 31 не-`INITIAL` состоянии (golden 235), `/start` сбрасывает незавершённое слово (ветка выбранного учителя удалена в #149); read-порт `FindActiveLesson.findActiveByStudentIds` + `ActiveLessonSummary`, `ActiveLessonSupport`, cleanup для `TextWithInlineKeyboard`; e2e `ActiveLessonRecoveryE2ETest`, ручные кейсы LES-11…LES-14
- [x] #142 «Своя тема» вне каталога (напр. «Reported Speech») падала с NPE: `InputAwaitingCustomTopicTransition` больше не пишет `null` в `TOPIC_MATCHED_SLUG` (удаляет ключ при null/blank slug), узкий defence-in-depth `try/catch RuntimeException` вокруг `ValidateCustomTopic` → fail-open, обработка null/blank `canonicalName`, политика ключей подтверждения D3; unit `CustomTopicFlowTest` (+14) и bot-e2e в `ExerciseGenerationE2ETest`
- [x] #140 Дерево тем: кнопка «🔙 Назад» показывается и в корневом разделе (`currentSlug != null`) и ведёт на корневой список (`topicnav:`); из подраздела — к родителю (`topicnav:<parentSlug>`), без новых префиксов/ключей/состояний; `TopicSelectionViewTest` (9), +7 в `TopicFlowTransitionTest`, `CallbackDataTest` round-trip `topicnav:`, ручной кейс EXR-17
- [x] #149 (и #150 как superseded) Удаление имперсонации учителя из админ-панели: убраны `ImpersonateCbAdminTransition`, `ImpersonationExitCmdActiveTransition`, `Callbacks.IMPERSONATE`, `ContextKey.ACTING_TEACHER_ID`, индикатор «Работа от имени» и кнопка «👤 Войти как учитель»; экран `ADMIN_TEACHER_STUDENTS` read-only (только «🔙 Назад»); `ChatTeacherResolver` резолвит учителя только по `chatId`, `LlmRateLimitSupport.allowed(chatId, group)`, `/cancel` в `ACTIVE` — no-op, `/start` без ветки имперсонации; Flyway V11 санирует legacy-чаты (`actingTeacherId` и ACTIVE-чаты с TEACHER_BOUND/ADMIN_SESSION ключами), `audit_log` не меняется; `chatbot → audit` удалена (пишет только `support`); guard `ImpersonationRemovalGuardTest`, `FlywayV11MigrationTest`, e2e read-only/legacy; docs и ручные кейсы ADM-02…04 обновлены
- [x] #131 (+ #135, #139) Инвариант «одно активное inline-меню в чате»: `ContextKey.ACTIVE_INLINE_MENU_ID` (`activeInlineMenuId`, jsonb, вне групп очистки), `InlineMenuPolicy` (Keep/Clear/Track/TrackSent, дедупликация с `cleanupMessageId`), конвейер `EnglishTutorBot` удаляет предыдущее inline-меню (`DeleteMessage`, fail-soft WARN) до доставки нового экрана, информационные ответы и push меню сохраняют; #135 — меню выбора перевода/дубликата удаляется при возврате в `IN_LESSON`; #139 — экран ревью удаляется после «Одобрить»/«Замечание» (многосообщенческий — только сообщение с клавиатурой); `BotTester` автоинвариант ≤1 live inline-меню; `InlineMenuPolicyTest` (26), `EnglishTutorBotActiveInlineMenuTest` (16), `ActiveInlineMenuE2ETest` (36), `OutgoingCallsRecorderTest` (8); ручные кейсы STU-09/EXR-13 переформулированы, добавлены LES-15/EXR-18
- [x] #129 Контекстные ответы на команды нативного меню не с того экрана: `UnmatchedCommandResponder` (домен), ветка `Action.Command` в `StateMachine` (переход → responder → `defaultResponses`), `ContextualCommandResponder` (`view`: регистрационные состояния без изменений, `/register` → `ALREADY_REGISTERED`, иначе шаблон «Команда %s доступна из главного меню. Отправьте /start…»), `MenuCommands` — единый источник 11 команд для `BotCommands`; переходы (235)/`defaultResponses`/меню не менялись; `ContextualCommandResponderTest` (479), `ContextualCommandMatrixTest` (30×11: 228 пар), `StateMachineCommandFallbackTest`, `ContextualCommandE2ETest` (8), `StateMachineViewImportGuardTest`, `BotCommandsMenuSourceTest`; ручной кейс STU-12
- [x] #151 Активные кнопки и аудит flow: `LessonStates` (5 состояний урока), `ReplyKeyboardPolicy` (снятие reply-клавиатуры при выходе из подсостояний урока и входе/выходе `ACTIVE`, одна точка в `EnglishTutorBot`), `UnmatchedButtonResponder`/`ContextualButtonResponder` (контекстный ответ «ℹ️ Эта кнопка неактуальна…» для известных в других состояниях callback/кнопок, без мутации чата; #129-симметрия), `ScreenCatalog` + `ScreenButtonHandlerGuardTest` (68 фабрик, рефлексия, self-check), `ReplyKeyboardPolicyTest` (32×32), runtime-проверка в `BotTester` (`BotDbInspector.chatStateOrNull`), `ActiveButtonsE2ETest` (12), `BotTesterRuntimeCheckTest` (9); ручные кейсы LES-16, STU-13; эталоны 235/defaultResponses без изменений
- [x] #141 Экран поиска темы: новый текст приглашения (`Messages.TOPIC_SEARCH`: «🔍 Поиск по темам…»), кнопка «🔙 Назад к списку тем» (`Buttons.TOPIC_SEARCH_BACK`) только на экранах потока поиска (prompt/результаты/«Ничего не найдено»), дерево/подтверждение — «🔙 Назад»; `TopicSelectionView.navButton` + `searchPromptFresh`; пустой/пробельный ввод в `AWAITING_EXERCISE_TOPIC` возвращает информативный экран поиска с кнопкой (`TextWithInlineKeyboard`, замена экрана по #131); callback-формат `topicnav:`/`topicnav:<node>` и 235 переходов не менялись; `ScreenCatalog` 69 фабрик; `TopicSelectionViewTest` (20), `TopicFlowTransitionTest` (21), `InputAwaitingExerciseTopicTransitionTest` (5), `ActiveInlineMenuE2ETest` (+2); ручные кейсы EXR-03 (обновлён) и EXR-19 (новый)
- [x] #134 Индикатор ожидания «⏳ Перевожу…» (`Messages.TRANSLATING_WORD`) для `IN_LESSON` + Input (`suggestPosAndTranslations`) и `AWAITING_POS` + callback `pos:*` (`translate`); удаление индикатора при любом исходе (`try/finally` вокруг `stateMachine.applyAction` — до `UNEXPECTED_ERROR`/re-render), fail-soft WARN при сбое send/delete; существующие индикаторы и инварианты #131/#151 не изменены; `EnglishTutorBotIndicatorPipelineTest` (13), `EnglishTutorBotIndicatorTest` (19), `LessonWordE2ETest` (11), `BotErrorMappingE2ETest` (4), `ActiveInlineMenuE2ETest` (40), `ActiveButtonsE2ETest` (20); ручной кейс LES-17
- [x] #128 Быстрые inline-кнопки главного меню: `Callbacks.MAIN_MENU="mainmenu"` + payload `list|new|find|account`, композит `MainMenuCbActiveTransition` (делегирует переходам `/list`, `/new`, `/find`, `/account`; `AccountCmdActiveTransition` → `Transition<Action>`), +1 переход (236); `MenuView` всегда `TextWithInlineKeyboard` (блок активных уроков + 2 ряда быстрых кнопок: `👥 Мои студенты`/`➕ Новый студент`, `🔍 Найти ученика`/`👤 Личный кабинет`), меню — отслеживаемое активное inline-меню (#131); `MenuViewTest` (15), `MainMenuCbActiveTransitionTest` (5), `MainMenuQuickButtonsEquivalenceTest` (8), `MainMenuButtonsE2ETest` (12); ручные кейсы STU-01 (обновлён), STU-14 (новый)
