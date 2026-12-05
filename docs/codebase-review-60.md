# Ревью кодовой базы ETA — issue #60

> Точки обязательного рефакторинга с целью будущего расширения.
>
> - **Ref:** master `443fcbf` · **Branch:** `feat/60-code-review`
> - **Метод:** параллельное независимое ревью 8 модулей (`dev-reviewer` @ `ollama/glm-5.3`), read-only, с доказательствами `файл:строка`.
> - **Охват:** 531 java-файл / ~27k строк / 140 тестов. Прочитаны все модули: `shared`, `dictionary`, `student`, `teacher`, `exercise`, `generator`, `support`, `chatbot` (core + handlers + transitions + bot/view).
> - Код **не менялся** в рамках ревью (AC-4).

---

## TL;DR

Архитектурная дисциплина в проекте **высокая**: домен framework-free, JPA/адаптеры изолированы в `infrastructure`, зависимости модулей соответствуют таблице из `AGENTS.md` (частично — «на честном слове», см. `R-08`). Ни одного нарушения слоистости domain не найдено.

Главные проблемы — **не в слоях, а в системных паттернах**, которые будут стоить всё дороже при росте:

1. **Read-modify-write целых агрегатов без optimistic locking** — тихая потеря данных при любой конкуренции (P0 в `support`, P1 в `dictionary`/`student`/`teacher`/`exercise`/`chatbot`).
2. **`Map<String,Object>` как контекст стейт-машины** — ~90 ручных кастов, хардкод ключей, дублированные списки ключей в 3–5 местах на каждый флоу.
3. **God-метод `StateMachineConfig.stateMachine()`** (~220–240 строк, 35–40 параметров) — каждая фича бота правит один файл.
4. **Непоследовательная политика исключений** — `IllegalArgumentException`/`IllegalStateException` вместо `DomainException` в 4 модулях.
5. **Накопительные N+1 / полные сканы / unbounded рендер** — уже сейчас деградируют админ-флоу и поддержку.

---

## P0 — блокеры (исправить до следующего релиза)

### P0-1. `support` — потеря сообщений при конкурентной переписке (пересборка всех сообщений на каждый save)
- **Где:** `support/infrastructure/persistence/SupportThreadJpaMapper.java:24-33` (+ `SupportThreadJpa.java:45` `cascade=ALL, orphanRemoval=true`).
- **Что:** `sync()` делает `entity.getMessages().clear()` и пересоздаёт **все** `SupportMessageJpa` с **новыми** `UUID.randomUUID()` на каждый `save`. При `appendMessage` это delete всех старых строк + insert всех новых, а при конкуренции «учитель пишет ↔ админ отвечает» (штатный сценарий модуля) второй коммит стирает сообщения первого. `@Version` отсутствует.
- **Влияние:** тихая потеря сообщений поддержки; нестабильные PK ломают будущие ссылки (реакции, «прочитано», редактирование); O(n) delete/insert на каждый append.
- **Fix:** инкрементальный append (`appendMessage(threadId, message)`) или диффинг существующих строк; дать `SupportMessage` собственную идентичность; добавить `@Version` + retry по `OptimisticLockingFailureException`.

### P0-2. `chatbot` — NPE на не-текстовых апдейтах (стикер/фото/войс роняет бота)
- **Где:** `chatbot/infrastructure/bot/UpdateParser.java:45-51` (и `:27` для inline-callback).
- **Что:** `update.getMessage().getText()` = `null` для фото/стикера/войса/контакта; далее `Buttons.getReplyButtons().contains(text)` — `Set.of(...)`, а `ImmutableCollections.SetN.contains(null)` кидает NPE. Для callback: `callbackQuery.getMessage()` бывает `null` (inline-mode).
- **Влияние:** один присланный стикер = необработанное исключение; пользователь не получает ответа; усугубляется отсутствием error-маппинга в `EnglishTutorBot` (см. `R-01`).
- **Fix:** `if (text == null)` → ответ «отправьте текст»; `update.getMessage().hasText()`; guard на `callbackQuery.getMessage()`.

---

## R — обязательный бэклог рефакторинга (P1)

> Сгруппировано по сквозным темам; каждая тема — одна «точка», к которой привязаны файлы из разных модулей.

### R-01. Error-mapping в конвейере бота отсутствует; состояние сохраняется до отправки
- **Где:** `chatbot/infrastructure/bot/EnglishTutorBot.java:65,101` (`@SneakyThrows`, TODO на handler), шаги 0–8.
- **Что:** любое исключение (Telegram API, `UUID.fromString`, NPE из парсера) обрывает обработку без ответа; при этом `chatService.save(chat)` уже выполнен — рассинхрон состояние↔UI.
- **Fix:** try/catch с маппингом в ответ пользователю + лог; при сбое отправки — повторная отрисовка состояния. Конвейер вынести из Telegram-адаптера в application-сервис (`UpdatePipeline`) — сейчас платформонезависимая логика лежит в классе-наследнике `TelegramLongPollingBot`.

### R-02. Отсутствует optimistic locking при read-modify-write целых агрегатов
- **Где:** `dictionary/infrastructure/persistence/DictionaryJpa.java:17`; `student/infrastructure/persistence/JpaLessonRepository.java:29`; `support/.../SupportThreadJpa.java:45`; `chatbot/infrastructure/persistence/JpaChatRepository.java:26-40`; `teacher/infrastructure/persistence/JpaTeacherRepository.java:32`; `exercise/infrastructure/persistence/JpaExerciseRepository.java:25-33`.
- **Что:** все use cases — load→mutate→save без `@Version`. Два конкурентных update = lost update (тихо, без ошибки). Пока спасает один long-polling инстанс; webhook/второй инстанс/фоновые задачи = регулярная потеря данных.
- **Fix:** `@Version` на `*Jpa` + Flyway-колонки + retry по `OptimisticLockingFailureException` в use case. Для `Lesson`/`SupportThread` — точечный `INSERT` вместо полной пересборки коллекции.

### R-03. Write amplification: clear+addAll по `@ElementCollection` на каждый save
- **Где:** `dictionary/infrastructure/persistence/DictionaryJpaMapper.java:54-62`; `student/infrastructure/persistence/LessonJpaMapper.java:24`; `support/.../SupportThreadJpaMapper.java:24-33`; `exercise/infrastructure/persistence/ExerciseJpaMapper.java` (+ `JpaExerciseRepository`).
- **Что:** Hibernate не диффит `clear()+addAll()` — delete всех строк + insert заново, даже если менялось одно поле одного слова. Инкремент повторений у 1 слова = O(n) по всем переводам словаря.
- **Fix:** диффинг множеств (`retainAll`/add/remove) или отдельная сущность-коллекция; не трогать коллекцию, если она уже равна доменной.

### R-04. `Chat.context` — `Map<String,Object>` (Primitive Obsession + утечка мутабельного состояния)
- **Где:** `chatbot/domain/chat/Chat.java:20`; ~90 call-site'ов в transitions (касты `(String)`, `(PartOfSpeech)`, `(List<String>)`); `chatbot/.../StudentSupport.java:24` — хардкод `"selectedStudentId"` вместо `ContextKey.SELECTED_STUDENT_ID`.
- **Что:** агрегат не инкапсулирует ни ключи, ни типы; `ClassCastException` в рантайме вместо ошибки компиляции; переименование ключа ломает runtime молча.
- **Fix:** типизированные аксессоры `Chat.get(ContextKey, Class<T>)` / `put` / `remove` / `clear`; устранить хардкод ключей.

### R-05. Дублированные списки context-ключей (Shotgun Surgery) + недоочистка контекста
- **Где:** `GenerateCbAwaitingExerciseWordSelectionTransition.java:98-106` ≡ `SelectionBackCb...:145-151`; `StateMachineConfig.java:500-502` (CancelRule); `ImpersonateCbAdminTransition.java:39-44` (`TEACHER_BOUND_KEYS`, 19 ключей); `TopicFlowSupport.clearTopicNavigation:188-193`.
- **Что:** один и тот же список ключей флоу упражнений скопирован в 4–5 местах; добавление ключа = правка всех, пропуск = утечка контекста между сессиями/учителями (имперсонация). Отдельно: `InputAwaitingExerciseAnswerTransition.java:41-43` чистит `EXERCISE_ID/TYPE/TOPIC`, но **не** `EXERCISE_THEMATIC_TOPIC` → утечка.
- **Fix:** групповые `EnumSet`/списки ключей по флоу в `ContextKey` (`EXERCISE_FLOW_KEYS`, `WORD_FLOW_KEYS`, `ADMIN_KEYS`, `TEACHER_BOUND`), переиспользовать во всех местах.

### R-06. `StateMachineConfig.stateMachine()` — god-метод (~220–240 строк, 35–40 параметров)
- **Где:** `chatbot/application/config/StateMachineConfig.java:212` (+ `registerCancelTransitions` :460-517).
- **Что:** вся машина собирается в одном методе; ~60 регистраций + 27 cancel-правил; дублирующиеся `List.of(...)` для 5 admin-правил и 3 одинаковых renderer-лямбды.
- **Fix:** разбить на конфигураторы по флоу (`WordFlowConfig`, `ExerciseFlowConfig`, `AdminFlowConfig`, `CancelConfig`), каждый со своими зависимостями; `stateMachine` собирает из `List<TransitionRegistrar>`. Support-классы сделать `@Component` (сейчас wiring размазан, `Data Clump (StudentQuery, FindWords, ChatbotPaginationProperties)` повторён 4×).

### R-07. Второй уровень диспатча на payload-строках — четырьмя разными способами
- **Где:** `AccountCbTransition.java:31-36` (switch); `AdminMenuCbTransition.java:28-33`; `AdminTeachersCbTransition.java:24-29` (`startsWith`); `ActionCbStudentOptionsTransition.java:52-58` (`Map<String,BiFunction>`); `TopicConfirmCb...:28-33`; `BackCbAdminTransition.java:39-42` (`substring`).
- **Что:** Repeated Switches + магические payload-строки (`back:main`, `action:details`); новый action = правка `Callbacks` + композитного перехода + `StateMachineConfig`; способ маршрутизации отличается от экрана к экрану.
- **Fix:** расширить `TransitionKey` до `prefix:payloadPrefix` или общий `CallbackDispatcher`; типизированный `CallbackData(prefix, parts[])` с парсингом в одном месте.

### R-08. Модули общаются через `domain`-пакеты в обход `api`
- **Где:** `chatbot/.../TranslationCbAwaitingTranslationChoiceTransition.java:13` (`dictionary.domain.word.exception.WordValidationException`); `word/LessonWordSupport.java:18` (`dictionary.domain.dictionary.exception.WordAlreadyExistsException`); `InputAwaitingManualTranslationTransition.java:10`.
- **Что:** нарушает правило «модули общаются только через `api`». `ModuleVerificationTest` это **не ловит** (зелёный) — граница держится на конвенции.
- **Fix:** вынести контракты исключений в `dictionary.api` (как `StudentAlreadyExistsException` в `student.api`), либо ловить `shared.DomainException` + код ошибки.

### R-09. Непоследовательная политика исключений (IAE/ISE вместо `DomainException`)
- **Где:** `student` (`AddWordToLessonUseCase:20`, `ChangeStudentLevelUseCase:25`, `DeleteStudentUseCase:28`, `Lesson.addWord:73`); `teacher` (`CompleteOnboardingUseCase:20`, `CreateStudentWithDictionaryUseCase:34`); `support` (`AppendSupportMessageUseCase:26`, `FindSupportMessagesUseCase:22`); `exercise` (`CheckExerciseUseCase:27`).
- **Что:** конвенция `AGENTS.md` — «все исключения наследуют `shared.DomainException`», но 4 модуля кидают JRE-исключения; chatbot вынужден ловить по типам JRE.
- **Fix:** ввести `*NotFoundException`/`*NotActiveException` extends `DomainException` в `api` каждого модуля.

### R-10. N+1 / полные сканы / загрузка лишнего в read-путях
- **Где:** `teacher/.../TeacherDirectoryService.java:21` (`findById` = `findAllInfos()` + filter в памяти, вызывается в цикле по тредам); `support` `ThreadsCbAdminTransition.java:28-38` (список тредов тянет все сообщения + по запросу на учителя) и `InputAdminThreadViewTransition.java:36-51` (агрегат грузится 3×); `student/.../StudentQueryService.java:68` (поиск фильтрацией в памяти, NPE при null-fragment) и `:78` (`findStudentDetails` грузит весь `Lesson` со всеми словами ради boolean); `teacher/.../FindTeacherService.java:28` (полный агрегат ради набора id).
- **Fix:** точечные JPQL-запросы/проекции (`findInfoById`, `existsByStudentIdAndStatus`, `findByIdInAndDeletedFalseAndNameContainingIgnoreCase`), батчевая загрузка имён учителей, сводные DTO для списков.

### R-11. `dictionary` — сломанные мутаторы `WordInfo` + дыра в инвариантах при мутации
- **Где:** `dictionary/domain/word/WordInfo.java:60` (`addTranslation`/`removeTranslation` → `Set.copyOf` → `UnsupportedOperationException` на прод-пути) и `:75` (мутация валидирует меньше, чем фабрика).
- **Что:** мутаторы имеют 0 вызовов в `src/main`, но сломаны; тесты обходят фабрику и маскируют дефект. Слово можно перевести в невалидное состояние после создания.
- **Fix:** либо хранить mutable-коллекцию и оборачивать unmodifiable в геттере, либо убрать мутаторы и перейти на with-методы/фабрику; валидацию мутаций прогнать через спецификации.

### R-12. `student` — инвариант «один активный урок» не защищён; `Lesson` спроектирован как отдельный агрегат
- **Где:** `student/application/usecase/StartLessonUseCase.java:20` (не проверяет существование/deleted/активный урок); `student/domain/student/StudentRepository.java:12` (у `Lesson` свой id/репозиторий/жизненный цикл — расхождение с AGENTS.md «Student owns Lesson»).
- **Что:** `findActiveByStudentId → Optional` держится только на UI; нет partial unique index (`lesson(student_id) WHERE status='ACTIVE'`); двойной callback/гонка = два ACTIVE-урока + `IncorrectResultSizeDataAccessException`.
- **Fix:** проверки в use case внутри одной транзакции + partial unique index в миграции; либо честно зафиксировать `Lesson` как отдельный агрегат в `docs/modules/student.md`.

### R-13. `student` — протечка soft-delete в запросы
- **Где:** `StudentQueryService.java:50-93`, `ChangeStudentLevelUseCase:27`, `DeleteStudentUseCase:31`, `StudentDataRepository` (2 метода `DeletedFalse`); `StartLessonUseCase` проверку **не делает вовсе**.
- **Что:** `filter(s -> !s.isDeleted())` продублирована в ~6 местах; уже есть баг-класс: `StartLesson` создаёт урок для удалённого ученика.
- **Fix:** инкапсулировать soft-delete в репозитории (`findById` возвращает только активных, `findByIdIncludingDeleted` для мест, где реально нужно).

### R-14. `teacher` — повторная регистрация и dev-сидер в production-пути
- **Где:** `RegisterTeacherUseCase.java:31` (нет проверки `findByIdentifier` → сырой `DataIntegrityViolationException`) и `:35` (`DemoStudentsSeeder.seed` внутри `@Transactional`, сбой сидинга откатывает регистрацию).
- **Fix:** `TeacherAlreadyExistsException extends DomainException`; сеяние демо-данных вынести за транзакцию регистрации (событие + `@TransactionalEventListener`).

### R-15. `exercise` — порт `ExerciseGenerator` возвращает полный `ExerciseDto` (адаптер фабрикует выбрасываемые ID/статус); `displayTopic` считается дважды
- **Где:** `exercise/infrastructure/ai/SpringAiExerciseGenerator.java:103-112` vs `GenerateExerciseUseCase.java:58-59`.
- **Что:** двойная генерация `ExerciseId` — мина при рефакторинге; `ExerciseStatus` протекает в адаптер; правило «тема в промпте == тема в БД == тема в PDF» держится на копипасте.
- **Fix:** сузить порт до `ExerciseDraft generate(command, words)`; `displayTopic` вычислять один раз в use case.

### R-16. `exercise` — persisted `topic` = презентационная строка (потеря slug)
- **Где:** `GrammarTopicCatalog.displayCatalogTopic` (path + `" (раздел: " + … + ")"`, разделитель ` › `) → `Exercise.topic` (String).
- **Что:** slug каталога теряется безвозвратно; смена формата «ломает» историю; нельзя по упражнению восстановить тему (аналитика/регенерация).
- **Fix:** хранить структурированную тему (`ExerciseTopic`/slug + флаг custom), display-строку строить на выводе.

### R-17. `exercise` — молчаливый fail-open несуществующего `CatalogTopic`
- **Где:** `GrammarTopicCatalog.java:228-229` (`displayCatalogTopic` при `node == null` возвращает сырой slug) + отсутствие проверки `exists(slug)` в `GenerateExerciseUseCase`.
- **Что:** «защита от галлюцинаций» есть у «Своей темы», но прямой путь каталога не защищён: устаревший slug в контексте чата → упражнение сгенерировано «на тему» несуществующего slug и сохранено в БД.
- **Fix:** fail-fast в use case (`!catalog.exists(slug)` → `ExerciseGenerationException`).

### R-18. `exercise` — Telegram-знание утекает в модуль (проверка длины callback-payload)
- **Где:** `GrammarTopicCatalog.java:61-70` (хардкод префиксов `"topicnav"`, `"topic"`, `"topiccatalog"` + лимит 64 байта).
- **Что:** переименование колбэка в chatbot молча обесценивает проверку; нарушает границу модулей (магические строки, Modulith не ловит).
- **Fix:** перенести проверку в chatbot (у него `Callbacks` и `ExerciseTopics`).

### R-19. `support` — история без лимита (сломается на 4096 символов Telegram)
- **Где:** `support/api/support/FindSupportMessages.java:7` + `chatbot/view/support/SupportView.java:31-37` (unbounded StringBuilder).
- **Что:** длинная переписка = `TelegramApiException` → в связке с R-01 пользователь не получает ничего.
- **Fix:** `findByThreadId(id, limit)` + шапка «показаны последние N»; guard в `SendMessageConverter` (`truncateText`).

### R-20. `support` — `appendMessage` без проверки статуса и валидации текста
- **Где:** `support/domain/thread/SupportThread.java:60-66`.
- **Что:** нет guard `status == OPEN` (появится `CLOSED` — можно дописывать в закрытый тред); текст не проверяется на blank/длину.
- **Fix:** `if (status != OPEN) throw SupportThreadClosedException`; валидация blank/длины.

### R-21. `generator` — двойное экранирование в teacher-PDF (реальный дефект вывода)
- **Где:** `generator/application/usecase/GenerateExercisePdfUseCase.java:94` (`escapeHtml`) + `templates/answers.html:160,175-176` (`th:text`).
- **Что:** `Tom & Jerry` → `Tom &amp;amp; Jerry` в PDF. Для exercise-документа конвенция другая (`th:utext`) — два противоположных контракта в одном use case. Тестами не покрыто.
- **Fix:** одна конвенция — «в модель кладётся сырое, экранирует только шаблон»; `bold()` оставить pre-escape+`th:utext` с комментарием.

### R-22. `chatbot` handlers — application → view зависимость + 31 класс-бойлерплейт
- **Где:** `chatbot/application/statemachine/handler/` (29 из 31 хендлеров = `return TextResponse(<константа>)`; `AwaitingExerciseThematicTopicHandler` импортирует `TopicSelectionView`, `InLessonHandler` — `LessonView`).
- **Что:** фолбэки зашивают Telegram-форму ответа в routing-слой (ломает platform-agnostic); пакет 675 строк ради данных, которые должны быть `Map<ChatState, ActionResult>`.
- **Fix:** заменить константные хендлеры на `Map<ChatState, ActionResult> defaultResponses`; `Handler` оставить только для состояний с динамикой; переименовать опечатки `Awating*` → `Awaiting*`.

---

## P2 — улучшения (по касанию)

Сводно, без полных текстов (детали — в исходных отчётах сабагентов):

- **generator:** `ExercisePdfRenderer.render(String, Map<String,Object>)` → enum `PdfTemplate` + типизированные view-модели; `ExercisePdfDocument` с `byte[]` без защитной копии; `Pattern.compile` в цикле (`containsWord`); несовместимость `@Value`-классов view с конвенцией «prefer records»; магическая строка `'FILL_IN_THE_BLANK'` в двух шаблонах; `cefrLevel` как raw `String`.
- **dictionary:** spec-sprawl (мёртвые NotNull-спеки, дублирование правил, `warnFalse` скопирован); `CheckWordUseCase` — exception-driven control flow; свойства низкой связности; `WordInfoId` сообщение `"WordId must not be null"`; `Integer`-обёртки счётчиков.
- **student:** `findStudentDetails` грузит полный агрегат ради boolean; поиск в памяти + NPE; Data Clump из трёх query-записей; `CefrLevel.code` — Speculative Generality; ре гидратация через `Student.create` вместо `restore`.
- **teacher:** `Identifiers.get` с unchecked-кастом (Speculative Generality multi-ID); `TeacherRepository` смешивает агрегат и read-модель; native-запрос дублирует схему; скрытый Repeated Switch в `valueFromString`; инвариант «имя не blank» в use case, а не в агрегате.
- **exercise:** регрессия статуса `CHECKED → ANSWERED`; `ExerciseDto.from(Exercise)` (дублирование 8-аргументной сборки); Repeated Switches по `ExerciseType` (3 точки) + хардкод `A,B,C,D` и «ровно 4 опции»; хардкод лимитов (`MAX_TOPIC_LENGTH=100` и т.п.); два разных Jackson (2 vs 3); `split(",")` контракт презентации в use case; контринтуитивный `TopicValidationResult.validated`.
- **support:** `SupportThreadStatus` — Speculative Generality (enum из одного `OPEN`); `findByTeacherId` берёт произвольный first; `OpenSupportThreadUseCase::toInfo` — Middle Man/Mysterious Name; `V2__admin_support.sql` смешивает `ALTER TABLE teacher`; `SupportAuthor` без идентичности админа; push без outbox; `new`-маппер внутри репозитория; дублирование `SupportMessage`/`SupportMessageInfo`.
- **chatbot core:** `ChatContextJson.valueOf` на чтении enum ломает forward-совместимость (→ try/catch + WARN); `ACTIVE_LESSON_ID` пишется, но не читается (мёртвый ключ); `ChatService.getOrCreate` — Middle Man + ложный лог; `isReady()` мёртвый; `noOpBotNotifier` без `@ConditionalOnMissingBean`; `Collectors.toMap` без merge-функции; непоследовательное кодирование ID в контексте.
- **chatbot bot/view:** `SendMessageConverter.convert` возвращает `Object`; дублирование inline-клавиатуры; пагинационная строка prev/next в 3 view; плоское `Callbacks` (~60 строк, дубликат `"back"`); magic string `"..."` для снятия reply-клавиатуры; `MenuView` — телескопирующие перегрузки; парсинг payload/filter в view; `BotInitializer` без `@PreDestroy`; хрупкое распознавание команд (первый entity, `@botname`).

---

## Что уже хорошо (не трогать)

- **Домен framework-free** во всех модулях; JPA/Spring/Telegram изолированы в `infrastructure` — ни одного нарушения слоистости.
- **`Action`/`ActionResult` sealed-типы** — исчерпывающие switch дают compile-time гарантию обработки новых вариантов.
- **Транзакционная граница генерации упражнения** (`GenerateExerciseUseCase`) — LLM вне транзакции, запись атомарна: правильный паттерн.
- **Анти-галлюцинационный контур** каталога тем + fail-fast валидация JSON на старте.
- **Хендлеры/переходы тонкие**, диспетчеризация через map (нет Repeated Switches в машине); `Support`-классы (`StudentSupport`, `ActingTeacherResolver`, `AdminGuard`) — здоровые швы, не god-objects.
- **N+1 в чтении dictionary покрыт тестом** (`FindWordsQueryCountTest`), fetch-join'ы там корректны.
- **БД-инварианты дублируют доменные** там, где нужно (`uq_word_info_dictionary_word`, partial index support).

---

## Приоритеты (что делать в каком порядке)

| Волна | Что | Почему |
|-------|-----|--------|
| **P0** | P0-1 (support mapper), P0-2 (UpdateParser NPE), R-01 (error-mapping бота) | реальные потери данных / падение бота на тривиальном вводе |
| **P1·данные** | R-02 (optimistic locking), R-03 (write amplification), R-11 (WordInfo), R-12+R-13 (student инварианты/soft-delete), R-14 (teacher регистрация) | целостность данных и корректность use cases |
| **P1·расширяемость** | R-04+R-05 (контекст Chat), R-06 (god-метод конфига), R-07 (диспатч payload), R-22 (handlers) | стоимость каждой новой фичи бота |
| **P1·контракты** | R-08, R-09, R-15..R-18 (exercise порты/тема), R-21 (экранирование) | границы модулей, согласованность API |
| **P1·производительность** | R-10 (N+1), R-19 (лимит истории), R-20 (валидация append) | уже ощутимые деградации админ-флоу/поддержки |
| **P2** | по касанию | не блокируют, но копятся |

---

## Покрытие ревью

| Модуль | Файлов | Статус ревью | Ключевой результат |
|--------|--------|--------------|--------------------|
| shared + generator | 18 | needs changes | R-21 двойное экранирование (дефект PDF) |
| dictionary | 54 | needs changes | R-11 сломанные мутаторы; R-03 write amplification |
| student | 51 | needs changes | R-12/R-13 инварианты + soft-delete |
| teacher | 33 | passed with findings | R-10 полный скан; R-14 регистрация |
| exercise | 47 | needs changes | R-15..R-18 порт/тема/fail-open |
| support | 24 | needs changes | P0-1 потеря сообщений |
| chatbot core | ~20 | needs changes | R-04/R-06 контекст + god-метод |
| chatbot handlers | 32 | needs changes | R-22 application→view |
| chatbot transitions | 90 | passed (P1 list) | R-05/R-07 дублирование ключей/диспатч |
| chatbot bot+view | 24 | needs changes | P0-2 NPE; R-01 error-mapping |
