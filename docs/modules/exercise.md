# Exercise

Упражнения, генерируемые на основе словаря ученика.

## Составляющие

### Exercise (@Entity)
- `id` (@Identity, ExerciseId), `type` (ExerciseType), `topic` (типизированная
  `ExerciseTopic`: `CatalogTopic(slug)` либо `CustomTopic(name)`),
  `thematicTopic` (nullable-строка предметно-контекстной тематики),
  ассоциация `wordInfoIds` (`@Association`, `Set<WordInfoId>`), `content`, `expectedAnswers`,
  `items`, `status` (ExerciseStatus).
- Статическая фабрика: `Exercise.create(id, type, topic, thematicTopic, wordInfoIds)`
  (`topic` — `ExerciseTopic`, не презентационная строка).

### Каталог грамматических тем
- `domain.topic.GrammarTopic` — value object узла каталога (`slug`, `parentSlug`, `name`,
  `nameRu`, `description`, `sortOrder`, `active`, `paid`), без фреймворков.
- `application.topic.GrammarTopicCatalog` — загружает машиночитаемый ресурс
  `exercise/topics/grammar-topics.json` при старте (fail-fast: дубликат slug, битый
  `parentSlug`, цикл → `IllegalStateException`) и предоставляет запросы по активному
  v1-подмножеству (`isActive = true`): корни, дети, поиск по англ. названию (case-insensitive),
  путь от корня, наличие активных детей, `displayTopic(ExerciseTopic)`.
- `config.properties.ExerciseTopicsProperties` — `eta.exercise.topics.path` (default
  `/exercise/topics/grammar-topics.json`).

### API (публичные интерфейсы)

| Интерфейс | Метод |
|-----------|-------|
| `GenerateExercise` | `ExerciseDto execute(GenerateExerciseCommand)` |
| `CheckExercise` | `CheckExerciseResult execute(CheckExerciseCommand)` |
| `ExerciseTopics` | read-порт каталога для chatbot: `roots()`, `children(slug)`, `search(query)`, `exists(slug)`, `find(slug)`, `parent(slug)`, `path(slug)`, `displayTopic(ExerciseTopic)` |
| `ValidateCustomTopic` | `TopicValidationResult validate(ValidateCustomTopicCommand)` |

### Контракт темы
- `sealed interface ExerciseTopic` с `CatalogTopic(String slug)` (предустановленная тема по
  стабильному slug) и `CustomTopic(String name)` («своя тема»).
- `GenerateExerciseCommand` содержит `topic: ExerciseTopic` (вместо прежних `grammarRule`+`topic`)
  и опциональное nullable-поле `thematicTopic` (String; null/blank = «не задана»).
- `ExerciseDto` содержит `topic: ExerciseTopic` (не строку) и nullable-поле `thematicTopic`
  (тематическая тема), которое восстанавливается и при проверке ответа (`CheckExercise`).
  Отображаемое имя темы резолвится потребителем через `ExerciseTopics.displayTopic(...)`.
- `TopicView(slug, name, nameRu, hasActiveChildren)` — read-проекция для chatbot.

## Use Cases (Application)

### GenerateExerciseUseCase
- Fail-fast guard ДО LLM-вызова и write-единицы: `CatalogTopic` со slug, отсутствующим или
  неактивным в каталоге (`!topicCatalog.exists(slug)`) → `ExerciseGenerationException`
  («Unknown catalog topic: <slug>»). Для `CustomTopic` проверка каталога не выполняется.
- Слова для генерации берутся строго по `command.wordIds()` через
  `FindWords.findByDictionaryIdAndWordIds` (не весь словарь).
- Отображаемая тема строится ровно один раз через `GrammarTopicCatalog.displayTopic(command.topic())`
  и передаётся в порт генерации параметром (`generator.generate(command, displayTopic, words)`);
  адаптер отображаемую тему не вычисляет.
- Порт генерации возвращает `ExerciseDraft(content, expectedAnswers, items)` без
  идентичности/статуса/темы; агрегат получает `ExerciseTopic` из команды, а поля черновика
  применяются через `setContent`/`setExpectedAnswers`/`setItems`.
- `Exercise.wordInfoIds = command.wordIds()`; `command.thematicTopic()` пробрасывается в
  `Exercise.create(...)` и далее в `ExerciseDto` (null/blank сохраняются как «не задана»).
- После `repository.save(exercise)` определяются реально использованные слова:
  значение встречается в `item.sentence()` ИЛИ `item.options()` (whole-word без учёта
  регистра, `Pattern.quote` + `\b`) — единый критерий с PDF-блоком used words
  (`generator.GenerateExercisePdfUseCase`).
- Использованные выбранные слова получают `currentRepetitions +1` через порт
  `IncrementWordRepetitions` (дедуп через `Set<WordInfoId>` — ровно +1 за упражнение).
  При ошибке генерации (`ExerciseGenerationException`) запись упражнения и инкременты не выполняются.

### CheckExerciseUseCase
- Проверка ответа по `CheckExerciseCommand`; при отсутствии упражнения бросает
  `ExerciseNotFoundException` (наследник `DomainException`, пакет `exercise.api.exercise`).

### ValidateCustomTopicUseCase
- Валидация свободного ввода «✍️ Своя тема»: детерминированные пре-проверки (trim, пусто,
  длина > 100 → `validated=true, valid=false`, LLM не вызывается), один вызов порта
  `CustomTopicValidator`, верификация `matchedCatalogTopic` по активному каталогу
  (несуществующий slug → `null` + WARN), fail-open при сбое LLM
  (`validated=false, valid=true, canonicalName=trimmed(raw)`).

## Зависимости
```java
@ApplicationModule(allowedDependencies = {"dictionary :: dictionary",
        "dictionary :: word", "shared :: shared"})
```

## Инфраструктура
- `SpringAiExerciseGenerator` — адаптер порта `ExerciseGenerator` на Spring AI
  (`ChatClient`), читает `ExerciseGenerationProperties`; **не зависит от каталога тем**:
  отображаемую тему получает параметром `displayTopic`, промпт-фрагмент резолвит по `slug`
  напрямую из ресурсов (плейсхолдер `{topicGuidance}`, отсутствующий/пустой фрагмент → WARN +
  базовый промпт). Возвращает `ExerciseDraft` (без `ExerciseId`/статуса/темы); user-сообщение
  «Grammar topic: …» + словарный блок; при непустой тематике добавляется строка
  «General topic: <тематика>» сразу после «Grammar topic:» (при null/blank — отсутствует);
  при ошибке AI или невалидном/пустом ответе бросает `ExerciseGenerationException`
  (исходная причина AI — в `cause`), ничего не сохраняя.
- `SpringAiTopicValidator` (`infrastructure.ai`, `@Component`) — адаптер порта
  `CustomTopicValidator`; промпт `exercise/prompts/topic-validation-system.txt`,
  user-сообщение со списком активных тем каталога (slug + name), структурированный вердикт
  `AiTopicValidationResponse{valid, canonicalName, matchedCatalogTopic, reason}`.
- Ресурсы: `exercise/topics/grammar-topics.json` (каталог), `exercise/topics/prompts/<slug>.txt`
  (фрагменты промптов), `exercise/prompts/*-system.txt` (базовые промпты типов упражнения).
- Persistence (`infrastructure.persistence`, JPA/PostgreSQL): `ExerciseJpa` (`expectedAnswers`/`items` —
  jsonb через `@JdbcTypeCode(SqlTypes.JSON)` + Jackson в `ExerciseJpaMapper`, `wordInfoIds` —
  `@ElementCollection` → `exercise_word_info`), `ExerciseDataRepository` (`JOIN FETCH wordInfoIds`) и
  `JpaExerciseRepository`. Тема хранится типизированно: дискриминатор `topic_kind`
  (`catalog`/`custom`, enum `TopicKind` + `TopicKindConverter`, V7) + значение в `topic`
  (slug или канонический текст). Легаси display-строки загружаются как `CustomTopic`.
  Запись сгенерированного упражнения + инкременты повторений — атомарно в
  retry write-единице `PersistGeneratedExerciseAttempt` (LLM-вызов вне транзакции).

## Оптимистическая блокировка и диффинг (issue #71)

- `ExerciseJpa` имеет `@Version version` (V5).
- Retry (3 × 50 мс) у `CheckExerciseUseCase` (оркестратор + `CheckExerciseAttempt`) и
  `GenerateExerciseUseCase` вокруг write-единицы `PersistGeneratedExerciseAttempt`
  (`save(exercise)` + инкременты; LLM-вызов остаётся вне транзакции и вне retry).
- `ExerciseJpaMapper.sync` диффит `wordInfoIds` (минимальный diff вместо clear+addAll).
