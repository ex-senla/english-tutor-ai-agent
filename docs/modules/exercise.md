# Exercise

Упражнения, генерируемые на основе словаря ученика.

## Составляющие

### Exercise (@Entity)
- `id` (@Identity, ExerciseId), `type` (ExerciseType), `topic` (типизированная
  `ExerciseTopic`: `CatalogTopic(slug)`, `CustomTopic(name)`, `ReviewTopic` — тема режима
  «Повторение» (issue #102) либо `NoTopic` — «без темы» детерминированного типа `MATCHING`,
  issue #103),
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
  упражнения по снятым с публикации темам отображались названием, а не slug'ом; `displayTopic(NoTopic)`
  возвращает пустую строку без обращения к каталогу.
- `config.properties.ExerciseTopicsProperties` — `eta.exercise.topics.path` (default
  `/exercise/topics/grammar-topics.json`); каталог спецификаций выводится из пути (`specs/` рядом).

### Состав и доступ каталога
- 9 корней, 38 подразделов, 157 тем; опубликованы 22 темы: 2 FREE (`present-simple`, `past-simple`) и
  20 PREMIUM; 135 тем — заготовки (`published=false`, `enabled=false`). Идентификаторы 42 активных тем
  v1 сохранены; 5 из 24 листьев v1 сняты с публикации (остались в дереве черновиками).
- Таксономия, иерархия, формат индекса и спецификации, перечни FREE/PREMIUM, инструкция «как добавить
  тему» и операторский запрос — в `docs/grammar-topics-catalog.md`. Состав закреплён автотестом
  `GrammarCatalogContentTest` (plain unit, без Spring-контекста); текстовых промпт-фрагментов тем
  больше нет — слой темы строится из спецификации (`PromptLayersConsistencyTest`). Обоснование решения по
  «актуальным примерам» (MCP vs курируемые примеры) — в `docs/topic-examples-mcp-evaluation.md`.

### API (публичные интерфейсы)

| Интерфейс | Метод |
|-----------|-------|
| `GenerateExercise` | `ExerciseDto execute(GenerateExerciseCommand)` (команда несёт `teacherId`) |
| `TopicAccess` | `availableTiers(TeacherId)` (один запрос тарифа — для отметок 💎), `customTopicTier()`, `requireAccess(TeacherId, ExerciseTopic)` (сначала доступность темы, затем план) |
| `CheckExercise` | `CheckExerciseResult execute(CheckExerciseCommand)` |
| `ExerciseTopics` | read-порт каталога для chatbot (только видимые узлы): `roots()`, `children(slug)`, `search(query)` (только листья), `exists(slug)`, `find(slug)`, `parent(slug)`, `path(slug)`, `displayTopic(ExerciseTopic)` |
| `ValidateCustomTopic` | `TopicValidationResult validate(ValidateCustomTopicCommand)` |
| `RateExercise` | `RateExerciseResult execute(RateExerciseCommand)` — оценка упражнения (`GOOD`/`BAD`) на экране ревью; upsert, идемпотентность, `changed` |
| `ExerciseFeedbackQuery` | `ExerciseFeedbackOverview overview()` — read-порт витрины `/admin`: последние 👎 (≤ 10) + `totalBad` + полный агрегат по темам/типам (2 SQL-запроса, без N+1) |

### Контракт темы
- `sealed interface ExerciseTopic` с `CatalogTopic(String slug)` (предустановленная тема по
  стабильному slug), `CustomTopic(String name)` («своя тема»), `ReviewTopic` (тема режима
  «Повторение»: `INSTANCE`, подпись `LABEL = "Повторение слов"`, без грамматической темы и без
  проверки доступа; issue #102) и `NoTopic` (`INSTANCE` — типизированное «без темы» для
  детерминированного `MATCHING`; `TopicAccessPolicy.requireAccess` не читает план и каталог,
  `requiredTier(NoTopic)` — `IllegalStateException`; issue #103, design D4).
- `GenerateExerciseCommand` содержит `teacherId: TeacherId` (обязателен), `topic: ExerciseTopic`
  (вместо прежних `grammarRule`+`topic`), опциональное nullable-поле `thematicTopic` (String;
  null/blank = «не задана») и опциональное `Integer itemCount` (переопределение числа пунктов;
  `null` — по умолчанию `sentence-count`, значения < 1 отвергаются; issue #102, design D15).
  Флагов тарифа в команде нет: план определяет сам `exercise` по `teacherId`.
- `ExerciseDto` содержит `topic: ExerciseTopic` (не строку) и nullable-поле `thematicTopic`
  (тематическая тема), которое восстанавливается и при проверке ответа (`CheckExercise`).
  Отображаемое имя темы резолвится потребителем через `ExerciseTopics.displayTopic(...)`.
- `TopicView(slug, name, nameRu, leaf, accessTier, cefrLevels)` — read-проекция узла для chatbot
  (`leaf` определяет callback-префикс: тема — `topic`, раздел — `topicnav`; у раздела `accessTier = null`).
- `TopicUnavailableException extends ExerciseGenerationException` — тема недоступна ни одному плану
  (раздел, черновик, `enabled=false`, неизвестный slug).
- `TopicAccessDeniedException extends DomainException` (не `ExerciseGenerationException`) — тема существует,
  но тарифный план преподавателя не даёт нужный `AccessTier` (`requiredTier()`).

### Режим Gap Fill «Повторение слов» (issue #102)
- Третий вид темы `ReviewTopic` (`exercise.api.exercise`): тип `FILL_IN_THE_BLANK`
  (`ExerciseType.reviewMode()`), без грамматической и тематической темы. Персистентность:
  `TopicKind.REVIEW`, маркер `topic = "review"` (значение при чтении игнорируется).
- `TopicAccessPolicy.requireAccess(..., ReviewTopic)` возвращает управление немедленно (план не
  читается; `TopicAccessDeniedException`/`TopicUnavailableException` недостижимы); `requiredTier(
  ReviewTopic)` бросает `IllegalArgumentException`, `label = "review"`.
- `PromptTopic.review()`: `name == null`, без спецификации; `hasGrammarTopic() == false`.
  `PromptAssembler` не пишет секцию `Grammar topic` и слой 3; `ExerciseDraftService` логирует
  `topic.label()`.
- Эффективное число пунктов — `min(sentence-count, itemCount)` для режима «Повторение» и
  `sentence-count` для обычного потока (`itemCount == null`); передаётся и в
  `PromptContext.sentenceCount`, и в `ExerciseValidator.validate(..., requestedCount)`. Правило
  `itemCount = 2 × dueCount` вынесено в единый хелпер `ReviewExerciseItemCount.forCommand(topic,
  wordIds)` (chatbot) и используется как при первичной генерации «🎯 Повторить сейчас», так и при
  регенерации «📝 Замечанием».
- Подпись «Повторение слов»: `ExerciseReviewView` (строка `Тема: Повторение слов` только для
  `ReviewTopic`) и оба PDF через `ExerciseTopics.displayTopic(ReviewTopic) → ReviewTopic.LABEL`
  (имя файла содержит `повторение_слов`).
- `ChatContextJson` сериализует `ReviewTopic` тегом `review-topic`, `NoTopic` — тегом `no-topic`.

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

### Типы упражнений и контракты (issue #166, PR-3; issue #103)
- `ExerciseType` хранит представление типа: `label()`, `studentDirections()`, `AnswerFormat`
  (`WRITE_IN` | `SELECT_OPTION`) и `usesLlm()` (детерминированный тип возвращает `false`); шаблоны
  `generator` читают эти данные, а не сравнивают имена типов. Значения (5): `FILL_IN_THE_BLANK`,
  `MULTIPLE_CHOICE`, `MATCHING`, `SENTENCE_TRANSFORMATION`, `OPEN_CLOZE` (имена хранятся в БД/контексте,
  ≤ 32 символов — схема не меняется, миграция #103 не требуется).
- `application.type.ExerciseTypeContract` — поведение типа: `promptResource()` (`Optional` — у
  детерминированного типа пусто), `parse(text)` → `CandidateItem` (по умолчанию
  `UnsupportedOperationException`), `validateItem(item, itemIndex)`/`validateSet(items)` (правила типа
  в виде нарушений `Violation`), `normalize(items)` (выравнивание позиций MC), `renderContent(items)` и
  контрактные признаки для общего потока: `usesLlm()`, `validatesSentenceShape()`,
  `validatesCefrLength()`, `levelBasisSentence(String)`, `composeDeterministic(Set<WordData>)`.
  Реализации: `GapFillContract`, `MultipleChoiceContract`, `OpenClozeContract`,
  `SentenceTransformationContract`, `MatchingContract`; реестр `ExerciseTypeContracts` при старте
  требует ровно один контракт на каждое значение `ExerciseType`, а `PromptResources` грузит файлы
  правил только для контрактов с `promptResource().isPresent()` (`typeRules(MATCHING)` бросает
  `IllegalStateException`).
- `NoTopic` + `TopicKind.NONE` (`topic_kind='none'`, пустая строка `topic`): `MATCHING` не имеет темы и
  тематики, доступ не гейтится тарифом (`TopicAccessPolicy` не читает план и каталог), `displayTopic`
  возвращает `""`, бейдж темы в PDF/HTML скрыт, имя PDF-файла без сегмента темы.
- `MatchingContract` собирает пары детерминированно из `Set<WordData>` (первый перевод — эталон,
  общий пул первых переводов, исключение дублей/эквивалентов/слов без перевода, минимум 4 пары,
  `InsufficientMatchingPairsException`, детерминированный шаффл по seed'у и де-коллизия позиций).
  Подробности, сравнение типов, оценка форматов и инструкция «как добавить тип» — `docs/exercise-types.md`.

### Сборка черновика ExerciseDraftComposer (issue #103)
- `application.usecase.ExerciseDraftComposer` — единая точка `compose(command, words)`: ветка выбирается
  признаком `contract.usesLlm()`. LLM-ветка резолвит `PromptTopic` (каталог/«своя тема»/
  `PromptTopic.review()`; `NoTopic` недостижим и даёт `IllegalStateException`) и вызывает
  `ExerciseDraftService.generate(...)`. Детерминированная ветка вызывает
  `contract.composeDeterministic(words)` и проверяет набор `ExerciseValidator.validate(type, items, null,
  level, items.size())`; невалидный набор — `ExerciseGenerationException`.
- `GenerateExerciseUseCase` зависит от `ExerciseDraftComposer` (не от `ExerciseDraftService` и каталога):
  `TopicAccess.requireAccess` → `FindWords` → `Exercise.create` → `composer.compose` → setters →
  `PersistGeneratedExercise`. Резолв `PromptTopic` перенесён из use case в композер.
- `ExerciseValidator` спрашивает применимость общих проверок у контракта: `checkSentenceShape` — только
  при `validatesSentenceShape()`, `checkLevel` — только при `validatesCefrLength()` и по
  `contentWordCount(contract.levelBasisSentence(sentence))`; ветвлений по значениям типа нет.

### Промпты и порт LLM (issue #166, PR-3)
- Запрос = system (Core + правила типа + спецификация темы) + user (контекст ученика); сборка —
  `application.prompt.PromptAssembler`, ресурсы — `PromptResources`, слой темы — `TopicSpecRenderer`.
  Описание слоёв, пример запроса и правила — `docs/exercise-prompt-architecture.md`.
- Порт `application.port.ExerciseLlmClient.complete(LlmRequest) → LlmCompletion(text)`; адаптер
  `infrastructure.ai.SpringAiExerciseLlmClient`. Свойства генерации (`ExerciseGenerationProperties`):
  `sentence-count` (5), `max-attempts` (2, validation-retry) и `max-sentence-words.<уровень>` (лимит слов в
  строке `Language level`).
- Метрика `eta.llm.call.errors{reason}`: `invalid_response` (разбор JSON), `validation_failed` (валидация,
  PR-4) и `transport` (адаптер порта).

### Валидация результата и retry (issue #166, PR-4)
- `application.validation.ExerciseValidator` — общий конвейер 10 проверок (структура, количество,
  дубликаты, пустые/короткие предложения, `answerMustNotMatch` темы, длина по CEFR) + правила типа из
  контрактов; результат — `ValidationReport` со списком `Violation(code, itemIndex, message)` (коды —
  `ViolationCode`). `ExerciseDraftService` повторяет только при `invalid_response`/`validation_failed`,
  добавляя блок нарушений в повторный запрос; транспорт/доступ/каталог не повторяются. Таймауты клиента
  LLM и транспортный retry SDK заданы явно в `application.yaml` (`spring.ai.openai.timeout`/
  `max-retries`). Нормализация ответов с раскрытием стяжений — `AnswerNormalizer` (используется и в
  `CheckExerciseAttempt`). Подробно — `docs/exercise-validation.md`.

### Оценка упражнений (issue #106)
- Домен `exercise.domain.feedback`: агрегат `ExerciseFeedback` (`@Entity`, `@Identity ExerciseId`,
  `TeacherId`, `FeedbackRating`, `Instant ratedAt`; `create(...)`, `changeRating(...)`), проекции
  `ExerciseFeedbackEntry` (последние оценки рейтинга + `totalForRating` из `COUNT(*) OVER ()`) и
  `ExerciseFeedbackAggregate` (полный агрегат по теме и типу), порт `ExerciseFeedbackRepository`
  (`findByExerciseId`, `save` — семантически upsert, `findRecentByRating`, `aggregateByTopicAndType`).
- API (`exercise.api.exercise`): `FeedbackRating` (`GOOD`/`BAD`), `RateExerciseCommand`,
  `RateExerciseResult(rating, type, changed)`, `RateExercise`; read-модели витрины `FeedbackBadView`,
  `FeedbackAggregateView`, `ExerciseFeedbackOverview(recentBad, totalBad, aggregates)`,
  `ExerciseFeedbackQuery`. Тему для витрины форматирует `ExerciseTopics.displayTopic` (полный каталог,
  «своя тема» — текст, slug вне каталога v2 — как есть).
- `application.usecase.RateExerciseUseCase`: нет упражнения → `ExerciseNotFoundException`; нет оценки →
  создать (`changed=true`); та же оценка → без записи (`changed=false`, метрика не растёт); другая →
  `changeRating` (`changed=true`). Время — от `Clock` (бин `ExerciseModuleConfig`).
- `MetricsAwareRateExercise` (декоратор `@Primary` бина `RateExercise`): Counter `eta.exercise.feedback`
  с тегами `rating` (`good`/`bad`) и `type` (lowercase-имя `ExerciseType`), инкремент только при
  `changed=true`; экспорт — `eta_exercise_feedback_total` на `/actuator/prometheus`.
- `ExerciseFeedbackQueryUseCase`: 2 SQL-проекции (последние 👎 с `LIMIT 10` и `COUNT(*) OVER ()`; полный
  агрегат `GROUP BY topic_kind, topic, exercise_type`), сортировка агрегата по доле 👎 убыв., затем
  `topicDisplay`, затем типу; отображаемое имя темы — через in-memory каталог (SQL не порождает).
- Персистентность: Flyway `V15__exercise_feedback.sql` — таблица `exercise_feedback` (PK `exercise_id`,
  FK на `exercise(id) ON DELETE CASCADE`, `teacher_id`, `rating VARCHAR(8)`, `rated_at TIMESTAMPTZ`,
  индекс `ix_exercise_feedback_rating_rated_at`); `ExerciseFeedbackJpa`, `ExerciseFeedbackDataRepository`
  (native upsert `ON CONFLICT (exercise_id) DO UPDATE`, проекции `BadRow`/`AggregateRow`),
  `ExerciseFeedbackJpaMapper`, `JpaExerciseFeedbackRepository`. Упражнения без оценок валидны;
  регенерация создаёт новый `exercise_id` со своей независимой оценкой.

## Use Cases (Application)

### GenerateExerciseUseCase
- До проверки темы разрешены только Gap Fill, Multiple Choice и Matching. Open cloze и Sentence transformation
  сохранены как контракты совместимости: `ExerciseTypeUnavailableException` запрещает создание и замечание,
  но не чтение, выдачу или проверку сохранённого ID. Схема БД не меняется.
- Авторитетная защита `TopicAccess.requireAccess(command.teacherId(), command.topic())` ДО поиска слов,
  LLM-вызова и write-единицы, на каждом разрешённом вызове: сначала доступность
  темы — `CatalogTopic` со slug вне `GrammarTopicCatalog.findSelectable` (раздел, черновик, `enabled=false`,
  `published ∧ ¬enabled`, неизвестный) → `TopicUnavailableException`; затем план —
  `TopicAccessDeniedException`. Для `CustomTopic` проверяется только tier «своей темы». При отказе LLM не
  вызывается, упражнение не сохраняется, повторения слов не начисляются. Chatbot перехватывает оба
  исключения раньше общей `ExerciseGenerationException` без списания квоты.
- Слова для генерации берутся строго по `command.wordIds()` через
  `FindWords.findByDictionaryIdAndWordIds` (не весь словарь).
- Сборка черновика делегируется `ExerciseDraftComposer.compose(command, words)`: грамматическая цель
  запроса (`PromptTopic`) резолвится внутри композера: тема каталога — `findSelectable(slug)` +
  `topicSpec(slug)`, «своя тема» — только введённое название, `ReviewTopic` — `PromptTopic.review()`
  (без грамматической темы и слоя 3). Отображаемая тема каталога (`displayTopic`, путь/«раздел») в LLM
  **не передаётся** — в запрос уходит английское название листа. Для детерминированного типа
  (`MATCHING`) LLM-порт не вызывается, пункты собирает `MatchingContract.composeDeterministic`, а
  `ExerciseValidator` проверяет их с `requestedCount = items.size()` и `topicSpec = null`.
- LLM-ветка композера делегирует `ExerciseDraftService`: `PromptAssembler` собирает запрос, порт
  `ExerciseLlmClient.complete` возвращает текст, `ExerciseTypeContract` разбирает ответ, а
  `ExerciseValidator` проверяет его (с повторными попытками при невалидном ответе — design D8),
  результат — `ExerciseDraft(content, expectedAnswers, items)` без идентичности/статуса/темы; агрегат получает
  `ExerciseTopic` из команды, а поля черновика применяются через `setContent`/`setExpectedAnswers`/`setItems`.
- `Exercise.wordInfoIds = command.wordIds()`; `command.thematicTopic()` пробрасывается в
  `Exercise.create(...)` и далее в `ExerciseDto` (null/blank сохраняются как «не задана»).
- После `repository.save(exercise)` определяются реально использованные слова:
  значение встречается в `item.sentence()` ИЛИ `item.options()` (whole-word без учёта
  регистра, `Pattern.quote` + `\b`) — единый критерий с PDF-блоком used words
  (`generator.GenerateExercisePdfUseCase`).
- Генерация и регенерация упражнения расписание повторений не меняют (`nextReviewAt` слов не
  изменяется); прогресс начисляется только на финальном сабмите интерактивного упражнения
  (`SubmitInteractiveExerciseAttempt` → порт `RecordWordReview`: верные слова `+1` и дата по
  лестнице, слова только из неверных пунктов — дата «сегодня» без инкремента, слова вне
  упражнения не меняются; issue #102).

### RateExerciseUseCase / ExerciseFeedbackQueryUseCase
- `RateExerciseUseCase` — доменные правила оценки (создание/переоценка/идемпотентность), см. раздел
  «Оценка упражнений» выше. `ExerciseFeedbackQueryUseCase` — витрина `/admin` (read-only, без N+1).
- Метрика `eta.exercise.feedback` считается по событиям сохранения (создание/изменение); агрегат
  витрины — по текущим оценкам из БД (переоценка не «откатывает» счётчик).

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
- `SpringAiExerciseLlmClient` — адаптер порта `ExerciseLlmClient` на Spring AI
  (`ChatClient`, бин поставляется конфигурацией `shared :: ai`): один вызов
  `chatClient.prompt().system().user().call().chatResponse()` с готовыми сообщениями; **не зависит от
  каталога, типов упражнений и доступа**, формат ответа не навязывает (`responseEntity` не используется).
  Пишет `eta.llm.call`, usage и `eta.llm.call.errors{reason=transport}`; сбой провайдера →
  `ExerciseGenerationException` (причина — в `cause`). Сборка запроса (`PromptAssembler`), разбор и
  структурная проверка ответа (контракты типов) — в `application` (`ExerciseDraftService`).
- `SpringAiTopicValidator` (`infrastructure.ai`, `@Component`) — адаптер порта
  `CustomTopicValidator`; промпт `exercise/prompts/topic-validation-system.txt`,
  user-сообщение со списком видимых листьев каталога (slug + name), структурированный вердикт
  `AiTopicValidationResponse{valid, canonicalName, matchedCatalogTopic, reason}`.
- Учёт токенов/стоимости (#96): адаптеры (`SpringAiExerciseLlmClient`, `SpringAiTopicValidator`)
  извлекают usage/model из `ChatResponseMetadata` одного вызова LLM и пишут их через `shared :: llm`
  (`LlmUsageRecorder`); метрики `eta.llm.call`/`eta.llm.call.errors` (#95) не трогаются.
- Ресурсы: `exercise/topics/grammar-topics.json` (индекс каталога), `exercise/topics/specs/<slug>.json`
  (спецификации тем — слой 3 промпта), `exercise/prompts/core.txt` и `exercise/prompts/types/*.txt`
  (слои 1–2 промпта).
- Persistence (`infrastructure.persistence`, JPA/PostgreSQL): `ExerciseFeedbackJpa` (таблица
  `exercise_feedback`, PK = `exercise_id`, без ассоциаций — без дополнительных SELECT), `JpaExerciseFeedbackRepository`
  (upsert `ON CONFLICT (exercise_id) DO UPDATE`), `ExerciseJpa` (`expectedAnswers`/`items` —
  jsonb через `@JdbcTypeCode(SqlTypes.JSON)` + Jackson в `ExerciseJpaMapper`, `wordInfoIds` —
  `@ElementCollection` → `exercise_word_info`), `ExerciseDataRepository` (`JOIN FETCH wordInfoIds`) и
  `JpaExerciseRepository`. Тема хранится типизированно: дискриминатор `topic_kind`
  (`catalog`/`custom`/`review`, enum `TopicKind` + `TopicKindConverter`, V7) + значение в `topic`
  (slug, канонический текст или маркер `review`). Легаси display-строки загружаются как `CustomTopic`.
  Тема режима «Повторение» хранится с `topic_kind = 'review'` (`TopicKind.REVIEW`) и маркером
  `topic = 'review'`; при чтении значение `topic` игнорируется. Запись сгенерированного
  упражнения — в retry write-единице `PersistGeneratedExercise` (LLM-вызов вне транзакции);
  расписание слов генерация не меняет.

## Оптимистическая блокировка и диффинг (issue #71)

- `ExerciseJpa` имеет `@Version version` (V5).
- Retry (3 × 50 мс) у `CheckExerciseUseCase` (оркестратор + `CheckExerciseAttempt`) и
  `GenerateExerciseUseCase` вокруг write-единицы `PersistGeneratedExercise`
  (`save(exercise)` + инкременты; LLM-вызов остаётся вне транзакции и вне retry).
- `ExerciseJpaMapper.sync` диффит `wordInfoIds` (минимальный diff вместо clear+addAll).
