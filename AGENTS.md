# ETA — English Tutor AI Agent

AI assistant for an English tutor. UI is a Telegram bot. Version 1.0.0 goals: teacher starts a
lesson and sends unknown words to the bot, bot links words to the student's dictionary, teacher can
send the dictionary to the student and generate exercises on a topic using dictionary words.
Core v1 flow is implemented: registration, students (with CEFR level), lessons, add-word wizard,
student details, AI exercise generation (fill-in-the-blank / multiple choice) with PDF export for
student and teacher (see `docs/TODO.md` for remaining work).

## Task tracking

- **Open issues (single source of truth):** https://github.com/ex-senla/english-tutor-ai-agent/issues
- Workflow position (AgentCraft): `.pi/agentcraft-state.md` — check and keep it in sync after any
  work on an issue; when an issue is implemented/closed on GitHub, reflect that here and in
  `docs/TODO.md`.

## GitHub automation (agent tooling)

The agent operates the GitHub repo and the org project board directly via the API (`gh` CLI is NOT
installed; use `curl`).

- **Token**: `GITHUB_PI_FLOW_TOKEN` is stored in `~/.bashrc` (`export GITHUB_PI_FLOW_TOKEN="github_pat_…"`).
  Always read it from the file — the Pi process env may hold a stale value:
  ```bash
  TOKEN=$(grep '^export GITHUB_PI_FLOW_TOKEN=' ~/.bashrc | sed 's/.*="\(.*\)"/\1/')
  ```
- **REST API** — base `https://api.github.com/repos/ex-senla/english-tutдавor-ai-agent`, header `Authorization: token $TOKEN`:
  - list issues: `GET /issues` · create issue: `POST /issues` body `{"title":…,"body":…}`
  - create PR: `POST /pulls` body `{"head":"<branch>","base":"master","title":…,"body":…}`
  - merge PR: `PUT /pulls/{n}/merge` (blocked if branch protection requires an approving review)
- **GraphQL API** — `https://api.github.com/graphql`, header `Authorization: bearer $TOKEN` — for the project board
  `ex-senla` → `projectsV2` **#1 "english-tutor-ai-agent-project"** (node `PVT_kwDOE0vDZs4BiJxT`):
  - Status field `PVTSSF_lADOE0vDZs4BiJxTzhhC09o`: `Todo` (`f75ad846`) / `In progress` (`47fc9ee4`) / `Done` (`98236657`)
  - Size field `PVTSSF_lADOE0vDZs4BiJxTzhhC1bE`: `XS/S/M/L/XL`
  - add issue to board: `addProjectV2ItemById(projectId, contentId)` → item id
  - move status: `updateProjectV2ItemFieldValue(fieldId=Status, value:{singleSelectOptionId:"<optionId>"})`
  - re-discover ids via `projectsV2(first:10){nodes{id number title}}` if the board changes
- **Veriчто по задачfied capabilities**: create issues, create/merge PRs (`contents:write`), move board statuses (`projects:write`).

## Tech Stack

- Java 26, Maven (wrapper included: `mvnw` / `mvnw.cmd`)
- Spring Boot 4.1.0 (webmvc, actuator, thymeleaf)
- Spring Modulith 2.1.0 (module boundaries are enforced)
- jMolecules DDD 2025.0.2
- Spring AI 2.0.0 — OpenAI starter against any OpenAI-compatible endpoint, configured via env:
  `AI_API_KEY`, `AI_BASE_URL`, `AI_CHAT_MODEL` (трёхслойный промпт генерации в
  `src/main/resources/exercise/prompts/`: `core.txt` + `types/gap-fill.txt`/`types/multiple-choice.txt`;
  слой темы рендерится из `topics/specs/<slug>.json`; отдельно — промпт валидации «Своей темы»
  `topic-validation-system.txt`)
- OpenHTMLtoPDF (`openhtmltopdf-pdfbox` 1.0.10) + Thymeleaf — renders exercise PDFs
- TelegramBots 6.9.7.1 (spring-boot-starter)
- Lombok (annotation processors configured in maven-compiler-plugin)
- Persistence: PostgreSQL + Spring Data JPA + Flyway. Schema lives in migrations
  `src/main/resources/db/migration/V1__init.sql` … `V17__word_info_next_review_at.sql` (18 таблиц;
  V17 (#102) добавляет `word_info.next_review_at DATE NOT NULL` с бэкфиллом по лестнице интервалов,
  новых таблиц нет; V16 (#104) — `word_info.created_at` и append-only журнал
  `word_info_status_event`; V15 (#106) — таблицу `exercise_feedback`; V14 — колонку
  `teacher.subscription_plan` FREE/PREMIUM), Hibernate runs in `ddl-auto: validate`.
  JPA-entities (`*Jpa`), Spring Data interfaces (`*DataRepository`) and domain↔JPA mappers live
  only in each module's `infrastructure/persistence`; domain stays framework-free.
  Integration/N+1 tests run against real PostgreSQL via Testcontainers (Docker is required).

## Build & Test

```bash
./mvnw test                 # all tests (use ./mvnw.cmd on Windows shells)
./mvnw verify               # tests + Modulith verification + Spotless (needs Docker/Testcontainers)
./mvnw spring-boot:run      # run app (needs TELEGRAM_BOT_TOKEN, AI_API_KEY, AI_BASE_URL, AI_CHAT_MODEL env vars)
./mvnw test -Dtest=CreateDictionaryUseCaseTest   # single test class
```

Tests do not require Telegram/AI credentials (the bot/LLM are disabled with dummy values and
`telegram.bot.enabled=false`).

### Test infrastructure conventions (issue #61)

- Один разделяемый Testcontainers-PostgreSQL на весь тестовый прогон (JUnit + Cucumber в одном
  surefire-JVM). Контейнер создаётся только в singleton-холдере
  `src/test/java/com/hydroyura/eta/testsupport/TestPostgres.java`; в тестах запрещены
  `@DirtiesContext`, `@Testcontainers`, `@Container` и собственный `new PostgreSQLContainer`
  (ловится структурным гард-тестом `TestInfrastructureGuardTest`).
- Канонический набор тестовых контекстов: 3 PostgreSQL/`@SpringBootTest`-конфигурации
  (`PostgresIntegrationTestBase` = main, `BotEnabledIntegrationTestBase` = bot-e2e,
  `SeededMocksIntegrationTestBase` = seeded-mocks) + 1 предсуществующий non-Postgres
  slice-контекст (`DictionaryModuleConfigTest`). Свойства промежуточных баз задаются через
  `@TestPropertySource` (наследуется и перекрывает `@SpringBootTest`-свойства по ключу), НЕ
  переобъявлением `@SpringBootTest` (свойства подкласса затеняют список суперкласса). Datasource
  поставляется общим `ApplicationContextInitializer` (`TestcontainersDatasourceInitializer`) через
  `@ContextConfiguration(initializers = ...)` — в Boot 4 у `@SpringBootTest` нет атрибута
  `initializers`.
- В bot-e2e исходящий порт `ResponseSender` перехватывается `@Bean @Primary`-моком через nested
  `@TestConfiguration` при сохранении реального `TelegramResponseSender` бином (тест
  `TelegramResponseSenderIntegrationTest` инъектирует конкретный тип и проверяет реальный бин).
- Изоляция данных — единым каноническим `TestDatabaseCleaner` (18 (17 доменных + `chat`), `DELETE FROM`
  в `@BeforeEach`, транзакция строго `PROPAGATION_REQUIRES_NEW`); собственные копии списков
  таблиц в тестах запрещены.
- Бюджет контекстов пинится Maven-property `eta.test.expected-contexts` в `pom.xml` и охраняется
  spring-test-profiler (`target/spring-test-profiler/results.json` → `contextsCreated`) + CI-шаг
  «Test context budget guard» в `.github/workflows/test-deploy.yml` (hard fail при превышении).

Local dev database: `docker compose up -d postgres` (credentials match the local defaults in
`application.yaml`; see `.env.example`). `./mvnw spring-boot:run` connects to it by default.
Demo students seeding is **dev-only and off by default** (`eta.demo-students.enabled=false`);
enable it locally via env `ETA_DEMO_STUDENTS_ENABLED=true`.

## CI/CD & Releases

- CI: GitHub Actions `.github/workflows/test-deploy.yml`. Triggers: `pull_request` → build
  (`./mvnw -B verify`, merge gate, no deploy); `push` to `master` → build + deploy to test;
  `workflow_dispatch` → manual re-deploy.
- Test environment: Docker image `ghcr.io/ex-senla/english-tutor-ai-agent:<sha>` (built from
  `Dockerfile`), pushed to GHCR, deployed over SSH to the test VPS via
  `docker compose -f docker-compose.test.yml pull && up -d` (single long-polling instance).
- Release policy (trunk-based, semver tags `vX.Y.Z` for prod, SHA tag for test, test→prod
  criteria, rollback, secrets): `docs/release-policy.md`. Prod pipeline is **not** automated
  (issue #46 covers only the test environment).

## Architecture

Modular monolith + DDD. Root package: `com.hydroyura.eta`. One Maven module; each Spring Modulith
module declares `@ApplicationModule(allowedDependencies = ...)` in its `package-info.java`.
Modules talk to each other only through `api` packages, which expose
`@NamedInterface`s (`shared`, `llm`, `ai`, `dictionary`, `word`, `student`, `lesson`, `teacher`,
`exercise`, `interactive`, `document`, `support`, `audit`).

### Module dependency rules (enforced by Modulith)

| Module | May depend on (named interfaces) | Purpose |
|---|---|---|
| `shared` | — | Cross-module contracts in `shared.api`: `Specification<T>`, `DomainException`; LLM usage/cost recorder in `shared.infrastructure.metrics` (`shared :: llm`); single `ChatClient` bean in `shared.infrastructure.ai` (`shared :: ai`) |
| `dictionary` | `shared :: shared`, `shared :: llm`, `shared :: ai` | Student dictionary, `WordInfo` aggregate (word + translations + POS + status), validation (`WordSpecifications`) |
| `student` | `dictionary :: dictionary`, `dictionary :: word`, `shared :: shared` | Student aggregate (incl. CEFR level) and separate `Lesson` aggregate linked by `studentId` |
| `teacher` | `dictionary :: dictionary`, `dictionary :: word`, `student :: student`, `student :: lesson`, `shared :: shared` | Teacher, orchestrates Student+Dictionary creation, subscription plan (`FindSubscriptionPlan`, FREE/PREMIUM; admin ⇒ PREMIUM), demo data seeder |
| `exercise` | `dictionary :: dictionary`, `dictionary :: word`, `shared :: shared`, `shared :: llm`, `shared :: ai`, `teacher :: teacher` | AI exercise generation and checking (Spring AI), FREE/PREMIUM topic access policy (`TopicAccessPolicy`) |
| `generator` | `exercise :: exercise`, `exercise :: interactive`, `dictionary :: word`, `shared :: shared` | Renders exercises and dictionary into PDF documents and HTML pages for interactive exercises |
| `support` | `shared :: shared`, `teacher :: teacher`, `audit :: audit` | Support threads and messages (teacher support channel); admin close/reply write audit |
| `chatbot` | `teacher :: teacher`, `student :: student`, `student :: lesson`, `dictionary :: dictionary`, `dictionary :: word`, `shared :: shared`, `exercise :: exercise`, `exercise :: interactive`, `generator :: document`, `support :: support` | State machine, bot commands |
| `audit` | `shared :: shared`, `teacher :: teacher` | Append-only admin action audit log (write `RecordAdminAudit`, read `FindAdminAuditLog`); the only writer is `support` |

Never introduce a dependency that is not in this table; update the table and the module's
`package-info.java` together if boundaries intentionally change.

### Layering inside each module

`api` (cross-module interfaces) → `application` (config, usecase, port) → `domain` (entities, pure
logic, no framework deps) → `infrastructure` (persistence, `ai`, `bot`, `pdf`, `rest` adapters).
`chatbot` additionally has a `view` package — Telegram presentation vocabulary: `Commands`,
`Buttons` (reply buttons), `Callbacks` (inline `prefix:payload`), `Messages`, and per-feature
subpackages (`menu`, `students`, `lesson`, `word`, `exercise`) plus `util` (`ViewUtils`).
`generator` keeps Thymeleaf templates and fonts in `src/main/resources/generator/`.

Domain layer stays framework-free. External integrations (Telegram, LLM, PDF, future DB) live only
in `infrastructure` packages — the chatbot state machine is platform-agnostic.

### Key domain concepts

- Chatbot (v2 design, see `docs/modules/chatbot.md` and `docs/chat-bot-state-machine.md`):
  - `Chat` aggregate (`chatbot.domain.chat`): `ChatId`, `ChatState`, key-value `context` for
    multi-step flows with typed `ContextKey` enum keys (`SELECTED_STUDENT_ID`, `WORD_VALUE`,
    `EXERCISE_TYPE`, `EXERCISE_TOPIC`, `EXERCISE_THEMATIC_TOPIC`, ...).
  - `ChatState` enum — 36 states, each declaring a `ChatFlow`: `INITIAL`,
    `AWAITING_REGISTRATION_NAME`, `ACTIVE`, `AWAITING_STUDENT_NAME`, `AWAITING_STUDENT_LEVEL`,
    `STUDENTS_LIST`, `STUDENT_OPTIONS`, `STUDENT_DETAILS`, `AWAITING_STUDENT_LEVEL_CHANGE`,
    `AWAITING_STUDENT_DELETE`, `IN_LESSON`, `AWAITING_POS`, `AWAITING_TRANSLATION_CHOICE`,
    `AWAITING_MANUAL_TRANSLATION`, `AWAITING_DEDUP`, `STUDENT_SEARCH`, `AWAITING_EXERCISE_TYPE`,
    `AWAITING_EXERCISE_TOPIC`, `AWAITING_CUSTOM_TOPIC`, `AWAITING_EXERCISE_TOPIC_CONFIRM`,
    `AWAITING_EXERCISE_THEMATIC_TOPIC`, `AWAITING_EXERCISE_WORD_SELECTION`, `EXERCISE_REVIEW`,
    `AWAITING_EXERCISE_REMARK`, `STUDENT_DICTIONARY`, `STUDENT_PROGRESS`,
    `STUDENT_PROGRESS_LESSON`,
    `ACCOUNT`, `SUPPORT`, `ADMIN_MENU`, `ADMIN_TEACHERS`, `ADMIN_TEACHER_STUDENTS`,
    `ADMIN_THREADS`, `ADMIN_THREAD_VIEW`, `ADMIN_FEEDBACK`.
  - `ChatFlow` enum (`chatbot.domain.chat`) — чистая метаданная состояния:
    `REGISTRATION` (2), `MAIN` (21), `LESSON` (5), `EXERCISE` (8); не читается
    маршрутизацией/рендером/переходами.
  - `Action` / `ActionResult` sealed types (`chatbot.domain.action`): inputs are `Command`,
    `Input`, `Callback`, `Button`; outputs are `TextResponse`, `TextWithInlineKeyboard`,
    `TextWithReplyKeyboard`, `EditMessageText`, `DeleteMessage`, `SendDocument`, `SendDocuments`
    (PDF delivery to Telegram).
  - `StateMachine` (application): pure routing `(Chat, Action) → ActionResult` via four transition
    tables (command / button / callback / input). Unmatched triggers fall to the state's default
    `Handler`. Persistence of `Chat` is done by the caller, not the machine.
  - `Transition<T>` (application, one package per state): orchestrates use cases of other modules
    and mutates `Chat`. Naming: `<What><Trigger><State>Transition`, triggers `Cmd`/`Inp`/`Cb`/`Btn`.
  - Telegram adapters live in `chatbot.infrastructure.bot`: `UpdateParser` (Update → `Action`),
    `SendMessageConverter` (`ActionResult` → Telegram API), `EnglishTutorBot`, `BotInitializer`.
- Exercise flow (`docs/exercise-generation-flow.md`): `GenerateExerciseUseCase` → `ExerciseDraftService`
  (`PromptAssembler`: Core + type rules + topic spec) → `ExerciseLlmClient` port → `SpringAiExerciseLlmClient`
  (ChatClient) → `ExerciseTypeContract` parse/check → `CheckExerciseUseCase`;
  `generator.GenerateExercisePdfUseCase` turns an exercise into an `ExercisePdfBundle` (student +
  teacher PDFs) via `ThymeleafPdfRenderer`.
- Grammar catalog v2 (`docs/grammar-topics-catalog.md`): `GrammarTopicCatalog` reads the index
  `exercise/topics/grammar-topics.json` + per-leaf `exercise/topics/specs/<slug>.json` (fail-fast);
  sealed `GrammarNode` (`GrammarSection`/`GrammarTopic`), `CefrLevel`, `TopicSpecification`, `AccessTier`;
  9 roots / 38 subsections / 157 topics, visibility = `published ∧ enabled`; 22 published (2 FREE:
  `present-simple`/`past-simple` + 20 PREMIUM), the rest are drafts. Topic selection is by stable `slug`.
- Access model (`docs/exercise-access-model.md`): `FindSubscriptionPlan` reads `teacher.subscription_plan`
  (admin ⇒ PREMIUM, unknown ⇒ FREE+WARN); `TopicAccessPolicy`/`TopicAccess` check availability
  (`TopicUnavailableException`) then tier (`TopicAccessDeniedException`) **before** `findWords`/LLM and before
  the `GENERATE` quota is consumed; Telegram marks PREMIUM leaves with 💎 and shows `Messages.PREMIUM_REQUIRED`.
- Exercise feedback (#106): `ExerciseFeedback` aggregate (`exercise_feedback`, Flyway V15, PK
  `exercise_id`), `RateExercise`/`MetricsAwareRateExercise` (counter `eta.exercise.feedback{rating,type}`),
  `ExerciseFeedbackQuery` (2 SQL-проекции витрины `/admin`), Telegram-кнопки оценки на `EXERCISE_REVIEW`
  (`exreview:good`/`bad`), состояние `ADMIN_FEEDBACK` и документ цикла ревизии
  `docs/exercise-content-revision.md`.
- SRS / review schedule (#102): `word_info.next_review_at` (Flyway V17, `NOT NULL`), domain rule
  `ReviewSchedule` (ladder 0→today, 1→+1, 2→+3, 3→+7, 4→+14, ≥5→+30; UTC date from `Clock`),
  `WordInfo.recordCorrectReview`/`recordIncorrectReview`/`resetLearning(LocalDate)`, read port
  `FindDueWords` (`ReviewWordProjection`), write port `RecordWordReview` (correct +1/date, incorrect —
  today; called only on final interactive submit); `ReviewTopic` ("Повторение слов") third
  `ExerciseTopic` (`topic_kind='review'`, no `TopicAccess`, prompt without grammar topic, effective
  item count `min(sentence-count, 2 × dueCount)` via `ReviewExerciseItemCount` — initial generation
  and "Замечание"); Telegram state `STUDENT_REVIEW`, menu button `🔔 К повторению сегодня (N)`
  (`eta.chatbot.review.max-words`, default 10), screen `StudentReviewView`, `ReviewFlowRegistrar`
  (`review:open|page|now|back`); 36 states (`MAIN` 21), 266 transitions, 36 default responses.
- Student progress reports (#104): `word_info.created_at` + append-only `word_info_status_event`
  (Flyway V16), `WordStatusEventRepository` (record events in `AddWordToDictionaryAttempt`/
  `RecordWordReviewAttempt`/`ResetWordLearningAttempt`) and read port `FindWordProgress`
  (`dictionary`); report read-model `FindStudentProgress`/`StudentProgressQueryService` (`student`,
  constant SQL, no N+1); Telegram states `STUDENT_PROGRESS`/`STUDENT_PROGRESS_LESSON` with presets
  `7d`/`30d`/`all` (`ProgressPeriods`), pagination, lesson details, `prback`/`/cancel`; PDF report
  `GenerateProgressPdf` (`generator :: document`, template `progress.html`) recalculated at click time.
- Learning videos (#113): 6-topic catalog (`chatbot.view.videos.VideoTopic`), Telegram `file_id` per topic
  from `eta.chatbot.videos.file-ids.<topic>` (`ETA_VIDEO_*`, empty by default; no video files in git),
  delivery `ActionResult.SendVideo` → `ResponseSender.send(SendVideo)` (no bytes, no `video_note`),
  `videos`-callback (`menu`/`back`/`<topic-id>`) in `ACTIVE`/`ACCOUNT`, entry button in the onboarding
  message, account reference and `/help` in `ACTIVE` (`HelpView.reference`, return via `mainmenu:main`);
  fail-soft WARN + `VIDEO_UNAVAILABLE` on empty `file_id` or Telegram API failure (no `UNEXPECTED_ERROR`).
- Validation & retry (`docs/exercise-validation.md`): `ExerciseValidator` (10 checks → `ViolationCode`),
  `ExerciseDraftService` validation-retry (`eta.exercise.generation.max-attempts`, default 2; retries do not
  consume `GENERATE` quota), explicit `spring.ai.openai.timeout`/`max-retries` (transport retry disabled),
  `CheckExerciseAttempt` contraction-normalized answers.
- All module exceptions extend `shared` `DomainException`.
- Use Specification pattern (from `shared`) for validation/filtering, see `WordSpecifications`.

## Docs

- `docs/modules/<module>.md` — per-module design docs (Russian; exists for all modules).
  Update the module doc when you change that module's design; keep them in Russian to match
  existing style.
- `docs/roadmap.md`, `docs/TODO.md`, `docs/chat-bot-state-machine.md`,
  `docs/exercise-generation-flow.md` — planning and flow documentation.
- `docs/grammar-topics-catalog.md`, `docs/exercise-types.md`, `docs/exercise-prompt-architecture.md`,
  `docs/exercise-validation.md`, `docs/exercise-access-model.md`, `docs/exercise-content-revision.md`,
  `docs/grammar-taxonomy-research.md` — deep references of the exercise subsystem (catalog, types,
  prompts, validation, access, content revision cycle).
- `docs/release-policy.md` — release policy: branching, merge, versioning (prod tags / test SHA),
  test→prod criteria, rollback, and the manual setup checklist (branch protection, Environment
  `test`, VPS, test bot).

## Conventions

- Tests mirror module structure under `src/test/java`; unit tests for use cases, domain and chatbot
  transitions; integration round-trip/N+1 tests against Testcontainers PostgreSQL. Module
  boundaries are verified by root `ModuleVerificationTest`; `ModuleDocumentationTest` generates
  the Modulith component docs into `target/spring-modulith-docs/`.
- Prefer records and sealed types for value objects; Lombok is available (`@Getter`,
  `@RequiredArgsConstructor`, ...).
- Commits: short lowercase imperative messages (`wordInfo add update`, `finish lesson update logic`).

## AgentCraft workflow

This repository follows the **AgentCraft** development workflow for AI-assisted software development.

## Workflow

Development follows eight stages coordinated by the Orchestrator (the leading coding agent):

1. Preparation
2. Analyst
3. Architect
4. QA Planning
5. Developer
6. Reviewer
7. QA Testing
8. Finalization and Pull Request

- Stage details and transitions: `docs/agentcraft/workflow.md`
- Orchestrator role and delegation rules: `docs/agentcraft/orchestrator.md`
- Quality-gate pass conditions: `docs/agentcraft/quality-gates.md`
- Current workflow position: `.pi/agentcraft-state.md` (maintained by the Orchestrator)

### Model assignments (project rule)

Stage 3 (Architect) MUST be delegated to the `radius/claude-sonnet-5-5` model (Claude Sonnet 5.5, via
Radius). Other stages use the session's default model. The Orchestrator passes
`model: "radius/claude-sonnet-5-5"` when launching the `architect` subagent.

## Quality gates

| Gate | What it checks |
|------|----------------|
| G1 | Repository, task, and environment are ready |
| G2 | Requirements and Acceptance Criteria are approved |
| G3 | OpenSpec artifacts are prepared |
| G4 | Test plan and technical solution are approved |
| G5 | Build and primary development checks pass |
| G6 | Independent code review passes |
| G7 | QA passes (or user-confirmed manual verification) |
| G8 | All stages complete, Pull Request ready |

## Working principles

- User approval at defined checkpoints; no implementation before requirements, design, and Test plan are approved.
- Prefer deterministic, programmatic verification over self-reported "done".
- Keep implementation, code review, and QA testing as separate responsibilities.
- Simplicity: no premature abstractions.

