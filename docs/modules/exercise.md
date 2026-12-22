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

### Каталог грамматических тем (v2, issue #166)
- `domain.topic.GrammarNode` — `sealed` узел каталога: `GrammarSection` (раздел, только навигация) и
  `GrammarTopic` (лист-тема: `cefrLevels`, `accessTier`, `published`, `enabled`; видим при
  `published ∧ enabled`). `CefrLevel` (A1…C2, порядок, `parse`, `clamp`) и `TopicSpecification`
  (методическая спецификация: цели, правила, примеры, типичные ошибки, ограничения генерации,
  `levelScope`) — без фреймворков.
- `AccessTier` (`FREE` | `PREMIUM`) — в `exercise.api.exercise`; уровень доступа темы, не путать с тарифным
  планом преподавателя (`teacher.api.teacher.SubscriptionPlan`). Модель доступа — в разделе «Доступ
  FREE/PREMIUM» ниже и в `docs/exercise-access-model.md`.
- `application.topic.GrammarTopicCatalog` — загружает индекс `exercise/topics/grammar-topics.json` и
  спецификации `exercise/topics/specs/<slug>.json` при старте (fail-fast: дубликат slug, битый
  родитель, цикл, tier у раздела, лист без CEFR, `enabled` без полной спецификации, неякорный regex,
  дубль названия листа и др. → `IllegalStateException`). Запросы `ExerciseTopics` отдают только
  **видимые** узлы: лист при `published ∧ enabled`, раздел — если в поддереве есть видимый лист; поиск —
  только по листьям. Дополнительно: `findSelectable(slug)` (лист `published ∧ enabled`, иначе пусто),
  `topicSpec(slug)`, `visibleLeaves()` (список тем для LLM-валидации «своей темы»), `allNodes()`.
  `path(slug)`/`displayTopic(ExerciseTopic)` строятся по **полному** каталогу (включая черновики), чтобы
  упражнения по снятым с публикации темам отображались названием, а не slug'ом.
- `config.properties.ExerciseTopicsProperties` — `eta.exercise.topics.path` (default
  `/exercise/topics/grammar-topics.json`); каталог спецификаций выводится из пути (`specs/` рядом).

### Состав и доступ каталога
- 9 корней, 38 подразделов, 157 тем; опубликованы 12 тем: 2 FREE (`present-simple`, `past-simple`) и
  10 PREMIUM; 145 тем — заготовки (`published=false`, `enabled=false`). Идентификаторы 42 активных тем
  v1 сохранены; 12 из 24 листьев v1 сняты с публикации (остались в дереве черновиками).
- Таксономия, иерархия, формат индекса и спецификации, перечни FREE/PREMIUM, инструкция «как добавить
  тему» и операторский запрос — в `docs/grammar-topics-catalog.md`. Состав закреплён автотестом
  `GrammarCatalogContentTest` (plain unit, без Spring-контекста); контракт 5 курируемых
  промпт-фрагментов — `FreeTopicPromptContractTest`; число фрагментов в `topics/prompts/` (ровно 12) —
  `PromptFragmentsResourcesTest`. Обоснование решения по «актуальным примерам» (MCP vs курируемые
  фрагменты) — в `docs/topic-examples-mcp-evaluation.md`.

### API (публичные интерфейсы)

| Интерфейс | Метод |
|-----------|-------|
| `GenerateExercise` | `ExerciseDto execute(GenerateExerciseCommand)` (команда несёт `teacherId`) |
| `TopicAccess` | `availableTiers(TeacherId)` (один запрос тарифа — для отметок 💎), `customTopicTier()`, `requireAccess(TeacherId, ExerciseTopic)` (сначала доступность темы, затем план) |
| `CheckExercise` | `CheckExerciseResult execute(CheckExerciseCommand)` |
| `ExerciseTopics` | read-порт каталога для chatbot (только видимые узлы): `roots()`, `children(slug)`, `search(query)` (только листья), `exists(slug)`, `find(slug)`, `parent(slug)`, `path(slug)`, `displayTopic(ExerciseTopic)` |
| `ValidateCustomTopic` | `TopicValidationResult validate(ValidateCustomTopicCommand)` |

### Контракт темы
- `sealed interface ExerciseTopic` с `CatalogTopic(String slug)` (предустановленная тема по
  стабильному slug) и `CustomTopic(String name)` («своя тема»).
- `GenerateExerciseCommand` содержит `teacherId: TeacherId` (обязателен), `topic: ExerciseTopic`
  (вместо прежних `grammarRule`+`topic`) и опциональное nullable-поле `thematicTopic` (String;
  null/blank = «не задана»). Флагов тарифа в команде нет: план определяет сам `exercise` по `teacherId`.
- `ExerciseDto` содержит `topic: ExerciseTopic` (не строку) и nullable-поле `thematicTopic`
  (тематическая тема), которое восстанавливается и при проверке ответа (`CheckExercise`).
  Отображаемое имя темы резолвится потребителем через `ExerciseTopics.displayTopic(...)`.
- `TopicView(slug, name, nameRu, leaf, accessTier, cefrLevels)` — read-проекция узла для chatbot
  (`leaf` определяет callback-префикс: тема — `topic`, раздел — `topicnav`; у раздела `accessTier = null`).
- `TopicUnavailableException extends ExerciseGenerationException` — тема недоступна ни одному плану
  (раздел, черновик, `enabled=false`, неизвестный slug).
- `TopicAccessDeniedException extends DomainException` (не `ExerciseGenerationException`) — тема существует,
  но тарифный план преподавателя не даёт нужный `AccessTier` (`requiredTier()`).

### Доступ FREE/PREMIUM (issue #166, PR-2)
- Три независимых понятия: `published`/`enabled` (видимость), `accessTier` листа и тарифный план
  преподавателя. Подробно — `docs/exercise-access-model.md`.
- `application.access.TopicAccessPolicy` (реализует `TopicAccess`) — единственное место правила «план →
  доступные tier» (`FREE → {FREE}`, `PREMIUM → {FREE, PREMIUM}`; карта обязана покрывать каждое значение
  `SubscriptionPlan`). План читается через `teacher :: teacher` порт `FindSubscriptionPlan` (admin ⇒ PREMIUM).
  Tier «своей темы» — `eta.exercise.access.custom-topic-tier` (`ExerciseAccessProperties`, default
  `PREMIUM`, мусорное значение — ошибка биндинга на старте).
- Порядок проверки: доступность темы (`TopicUnavailableException`, для любого плана, включая PREMIUM и
  admin) → план (`TopicAccessDeniedException`).
- Метрика `eta.exercise.access.denied{tier}` (`MetricsAwareGenerateExercise`): отказ по плану не считается
  ни успешной генерацией, ни ошибкой `eta.exercise.generation`.

## Use Cases (Application)

### GenerateExerciseUseCase
- Авторитетная защита `TopicAccess.requireAccess(command.teacherId(), command.topic())` ДО поиска слов,
  LLM-вызова и write-единицы, на каждом вызове (в т. ч. регенерация с замечанием): сначала доступность
  темы — `CatalogTopic` со slug вне `GrammarTopicCatalog.findSelectable` (раздел, черновик, `enabled=false`,
  `published ∧ ¬enabled`, неизвестный) → `TopicUnavailableException`; затем план —
  `TopicAccessDeniedException`. Для `CustomTopic` проверяется только tier «своей темы». При отказе LLM не
  вызывается, упражнение не сохраняется, повторения слов не начисляются. Chatbot перехватывает оба
  исключения раньше общей `ExerciseGenerationException` без списания квоты.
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
  `CustomTopicValidator`, верификация `matchedCatalogTopic` по видимым листьям каталога
  (раздел, черновик или несуществующий slug → `null` + WARN), fail-open при сбое LLM
  (`validated=false, valid=true, canonicalName=trimmed(raw)`).

## Зависимости
```java
@ApplicationModule(allowedDependencies = {"dictionary :: dictionary",
        "dictionary :: word", "shared :: shared", "shared :: llm", "shared :: ai", "teacher :: teacher"})
```
Зависимость `teacher :: teacher` (PR-2 серии #166) нужна для порта `FindSubscriptionPlan` и типа `TeacherId`
в `GenerateExerciseCommand`; цикла нет: `teacher` не зависит от `exercise`.

## Инфраструктура
- `SpringAiExerciseGenerator` — адаптер порта `ExerciseGenerator` на Spring AI
  (`ChatClient`, бин поставляется конфигурацией `shared :: ai`), читает `ExerciseGenerationProperties`; **не зависит от каталога тем**:
  отображаемую тему получает параметром `displayTopic`, промпт-фрагмент резолвит по `slug`
  напрямую из ресурсов (плейсхолдер `{topicGuidance}`, отсутствующий/пустой фрагмент → WARN +
  базовый промпт). Возвращает `ExerciseDraft` (без `ExerciseId`/статуса/темы); user-сообщение
  «Grammar topic: …» + словарный блок; при непустой тематике добавляется строка
  «General topic: <тематика>» сразу после «Grammar topic:» (при null/blank — отсутствует);
  при ошибке AI или невалидном/пустом ответе бросает `ExerciseGenerationException`
  (исходная причина AI — в `cause`), ничего не сохраняя.
- `SpringAiTopicValidator` (`infrastructure.ai`, `@Component`) — адаптер порта
  `CustomTopicValidator`; промпт `exercise/prompts/topic-validation-system.txt`,
  user-сообщение со списком видимых листьев каталога (slug + name), структурированный вердикт
  `AiTopicValidationResponse{valid, canonicalName, matchedCatalogTopic, reason}`.
- Учёт токенов/стоимости (#96): оба адаптера (`SpringAiExerciseGenerator`,
  `SpringAiTopicValidator`) используют `.call().responseEntity(...)` вместо `.entity(...)`
  (один вызов LLM, та же подготовка промпта), извлекают usage/model из
  `ChatResponseMetadata` и пишут их через `shared :: llm` (`LlmUsageRecorder`); метрики
  `eta.llm.call`/`eta.llm.call.errors` (#95) не трогаются.
- Ресурсы: `exercise/topics/grammar-topics.json` (индекс каталога), `exercise/topics/specs/<slug>.json`
  (спецификации тем), `exercise/topics/prompts/<slug>.txt` (12 фрагментов промптов опубликованных тем —
  до PR-3 серии #166), `exercise/prompts/*-system.txt` (базовые промпты типов упражнения).
- Persistence (`infrastructure.persistence`, JPA/PostgreSQL): `ExerciseJpa` (`expectedAnswers`/`items` —
  jsonb через `@JdbcTypeCode(SqlTypes.JSON)` + Jackson в `ExerciseJpaMapper`, `wordInfoIds` —
  `@ElementCollection` → `exercise_word_info`), `ExerciseDataRepository` (`JOIN FETCH wordInfoIds`) и
  `JpaExerciseRepository`. Тема хранится типизированно: дискриминатор `topic_kind`
  (`catalog`/`custom`, enum `TopicKind` + `TopicKindConverter`, V7) + значение в `topic`
  (slug или канонический текст). Легаси display-строки загружаются как `CustomTopic`.
  Запись сгенерированного упражнения + инкременты повторений — атомарно в
  retry write-единице `PersistGeneratedExercise` (LLM-вызов вне транзакции).

## Оптимистическая блокировка и диффинг (issue #71)

- `ExerciseJpa` имеет `@Version version` (V5).
- Retry (3 × 50 мс) у `CheckExerciseUseCase` (оркестратор + `CheckExerciseAttempt`) и
  `GenerateExerciseUseCase` вокруг write-единицы `PersistGeneratedExercise`
  (`save(exercise)` + инкременты; LLM-вызов остаётся вне транзакции и вне retry).
- `ExerciseJpaMapper.sync` диффит `wordInfoIds` (минимальный diff вместо clear+addAll).
