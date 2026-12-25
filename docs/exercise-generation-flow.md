# Exercise Generation Flow

Поток генерации упражнения от выбора в боте до сохранения и PDF. Состояния чата и переходы — в
`docs/chat-bot-state-machine.md`; модель доступа к темам — `docs/exercise-access-model.md`; типы и
контракты — `docs/exercise-types.md`; сборка запроса к LLM — `docs/exercise-prompt-architecture.md`.

## Флоу в боте

После выбора типа упражнения преподаватель выбирает грамматическую тему: дерево каталога / 🔍 поиск /
✍️ «Своя тема» (с LLM-валидацией `ValidateCustomTopic`), затем — опциональный шаг тематики
(`AWAITING_EXERCISE_THEMATIC_TOPIC`, свободный текст до 100 символов или «⏭ Пропустить»), затем выбирает слова
и запускает генерацию (`GenerateCbAwaitingExerciseWordSelectionTransition`). После генерации — ревью
(`EXERCISE_REVIEW`): «✅ Одобрить» отправляет два PDF, «📝 Замечание» перегенерирует упражнение с замечанием
(`InputAwaitingExerciseRemarkTransition`).

Тема в контракте — `ExerciseTopic` (`CatalogTopic(slug)`, `CustomTopic(name)` или `ReviewTopic` —
режим «Повторение» с подписью «Повторение слов», issue #102). Тематика передаётся как
nullable-поле `thematicTopic` в `GenerateExerciseCommand`/`ExerciseDto`; при непустом значении запрос к LLM
содержит секцию `General topic`, а оба PDF показывают бейдж `Context: <тематика>` (имя PDF-файла строится
только из грамматической темы).

## Конвейер генерации

```
GenerateExerciseUseCase.execute(command)
  1. TopicAccess.requireAccess(teacherId, topic)       ← доступность темы, затем тарифный план; до любых затрат
  2. FindWords.findByDictionaryIdAndWordIds(...)       ← только выбранные слова
  3. PromptTopic = тема каталога (findSelectable + topicSpec) | «своя тема» (только название)
  4. ExerciseDraftService.generate(command, promptTopic, words)   ← validation-retry (max-attempts, D8)
        PromptAssembler.assemble(...)          → LlmRequest(system, user)       (слои Core + тип + тема, контекст)
        ExerciseLlmClient.complete(request)    → LlmCompletion(text)            (порт; SpringAiExerciseLlmClient)
        ExerciseTypeContract.parse(text)       → List<CandidateItem>            (не JSON → invalid_response, retry)
        ExerciseValidator.validate(...)        → ValidationReport               (нарушения → validation_failed, retry)
        ExerciseTypeContract.normalize(items)  → выравнивание позиций MC (D24)
        ExerciseTypeContract.renderContent     → ExerciseDraft(content, expectedAnswers, items)
  5. Exercise.create(...) + setContent/setExpectedAnswers/setItems
  6. PersistGeneratedExercise (повтор записи при конфликте оптимистичной блокировки, LLM не вызывается заново)
```

- Отображаемое имя темы (`ExerciseTopics.displayTopic`) в LLM **не передаётся**: в запросе — английское название
  листа каталога. Путь каталога используется только для PDF и ревью.
- **Режим «Повторение» (#102).** `ReviewTopic`: `TopicAccess` не применяется, `PromptTopic.review()`
  (без грамматической темы и слоя 3), эффективное число пунктов
  `min(sentence-count, itemCount)` где `itemCount = 2 × dueCount` (`ReviewExerciseItemCount`),
  передаётся и в `PromptContext.sentenceCount`, и в `ExerciseValidator.validate(..., requestedCount)`;
  то же правило действует при регенерации «📝 Замечанием».
- Один вызов LLM на попытку; при невалидном ответе или нарушениях валидации — повтор до `max-attempts`
  (по умолчанию 2), в повторный запрос добавляется блок нарушений. Квота `GENERATE` повторами не расходуется.
  Транспортный retry SDK отключён явно (`spring.ai.openai.max-retries=0`). Подробно — `docs/exercise-validation.md`.
- Каждый вызов порта пишет `eta.llm.call`, расход токенов и транспортные ошибки; нераспознанный ответ —
  `eta.llm.call.errors{reason=invalid_response}`, нарушения валидации — `eta.llm.call.errors{reason=validation_failed}`.

## Обработка ошибки генерации

При недоступности AI (сеть/таймаут/5xx) адаптер порта бросает `ExerciseGenerationException` (наследник
`DomainException`, причина AI — в `cause`); при невалидном или пустом ответе её бросает
`ExerciseDraftService`. Fallback-упражнение не создаётся, `GenerateExerciseUseCase` ничего не сохраняет в БД.
В chatbot `GenerateCbAwaitingExerciseWordSelectionTransition` ловит исключение локально: сбрасывает чат к
`STUDENT_OPTIONS` (удаляя ключи флоу генерации) и отвечает конфигурируемым сообщением
`eta.chatbot.exercise-generation.error-message` с клавиатурой опций ученика. Подклассы
`TopicUnavailableException` и `TopicAccessDeniedException` обрабатываются раньше и дают сообщения «тема
недоступна» и о платном доступе.

## Проверка ответа

`CheckExerciseUseCase` находит упражнение, сравнивает ответы ученика с `expectedAnswers` после нормализации
(регистр, пробелы, `’ → '`, раскрытие однозначных стяжений — `AnswerNormalizer`; `'s`/`'d` не раскрываются),
обновляет статус (`GENERATED → ANSWERED → CHECKED`) и возвращает `CheckExerciseResult`
(общий результат, по пунктам и текст обратной связи). Интерактивная страница использует тот же путь.

## Компоненты

### Exercise
| Компонент | Назначение |
|---|---|
| `GenerateExercise` | API: `execute(GenerateExerciseCommand) → ExerciseDto` |
| `CheckExercise` | API: `execute(CheckExerciseCommand) → CheckExerciseResult` |
| `GenerateExerciseCommand` | Record: `teacherId`, `type`, `topic`, `thematicTopic`, `dictionaryId`, `cefrLevel`, `wordIds`, `remark` |
| `ExerciseDto` | Record: `id`, `type`, `topic`, `thematicTopic`, `content`, `expectedAnswers`, `items`, `status` |
| `ExerciseType` | Enum: `FILL_IN_THE_BLANK`, `MULTIPLE_CHOICE` + метка, инструкция ученику, `AnswerFormat` |
| `GenerateExerciseUseCase` | Доступ → слова → `ExerciseDraftService` → сохранение |
| `ExerciseDraftService` | Сборка запроса → вызов LLM → разбор и валидация (с retry при невалидном ответе) → `ExerciseDraft` |
| `PromptAssembler`, `PromptResources`, `TopicSpecRenderer` | Сборка слоёв запроса (Core, тип, тема, контекст) |
| `ExerciseLlmClient` | Исходящий порт: `complete(LlmRequest) → LlmCompletion(text)` |
| `SpringAiExerciseLlmClient` | Адаптер порта на Spring AI `ChatClient`; метрики, usage, транспортные ошибки |
| `ExerciseTypeContract`, `ExerciseTypeContracts` | Контракт типа (файл правил, разбор, структурная проверка, сводка) и реестр |
| `ExerciseDraft` | Record: `content`, `expectedAnswers`, `items` — AI-контент без идентичности, статуса и темы |
| `WordData` | Record: `value`, `translations`, `partOfSpeech` — слово словаря для запроса |
| `CheckExerciseUseCase` | Проверка ответа и обновление статуса |

### Generator
`GenerateExercisePdfUseCase` строит из `ExerciseDto` два PDF (лист ученика и лист ответов) через
`ThymeleafPdfRenderer`; метка типа, инструкция и признак строки для письма берутся из `ExerciseType`.
Подробнее — `docs/modules/generator.md`.

## Диаграмма последовательности

```mermaid
sequenceDiagram
    participant T as Преподаватель
    participant C as chatbot (transition)
    participant G as GenerateExerciseUseCase
    participant A as TopicAccess
    participant F as FindWords
    participant D as ExerciseDraftService
    participant L as ExerciseLlmClient (Spring AI)
    participant R as ExerciseRepository

    T->>C: «Генерировать» (тип, тема, слова)
    C->>G: execute(GenerateExerciseCommand)
    G->>A: requireAccess(teacherId, topic)
    G->>F: findByDictionaryIdAndWordIds
    G->>D: generate(command, promptTopic, words)
    D->>D: PromptAssembler.assemble → LlmRequest
    D->>L: complete(request)
    L-->>D: LlmCompletion(text)
    D->>D: parse + validate (retry при невалидном ответе) → ExerciseDraft
    D-->>G: ExerciseDraft
    G->>R: save(exercise)
    G-->>C: ExerciseDto
    C-->>T: ревью упражнения
```

## Зависимости модулей

```java
// exercise/package-info.java
@ApplicationModule(allowedDependencies = {"dictionary :: dictionary", "dictionary :: word",
        "shared :: shared", "shared :: llm", "shared :: ai", "teacher :: teacher"})
```
