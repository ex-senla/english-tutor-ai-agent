# Dictionary

Словарь принадлежит ученику. Содержит слова, собранные во время уроков.

## Составляющие

### Dictionary (@AggregateRoot)
- Корень агрегата, владеет списком `WordInfo`.
- Поля: `id` (@Identity), `words` (Set<Word>), `name`.
- Инварианты: не допускает дубликатов слов по value (case-insensitive).
- Связь со Student: Student ссылается на DictionaryId. Dictionary не знает про Student.

### Word (@Entity)
- Слово с упорядоченным списком переводов, частью речи и прогрессом изучения.
- Immutable поля: `id` (@Identity), `value`, `translations` (List<String>).
  `translations` — немодифицируемый упорядоченный список: порядок сохраняется как передан
  (включая ручной ввод и LLM-подсказки), точные дубликаты устраняются по первому вхождению
  (`distinct()`), конструктор выполняет защитную копию `List.copyOf(...)`, а `getTranslations()`
  возвращает её напрямую (попытка `add`/`remove`/`clear`/`set` — `UnsupportedOperationException`);
  внешняя mutable-коллекция не хранится. Изменение переводов существующего слова —
  `updateTranslations(List<String>)` с той же нормализацией.
- Mutable поля: `partOfSpeech` (PartOfSpeech), `targetRepetitions`, `currentRepetitions`,
  `resetCount` (счётчик сбросов обучения, 0 при создании), `nextReviewAt` (`LocalDate`, non-null —
  дата следующего повторения, issue #102).
- Статус вычисляется: NEW / IN_PROGRESS / LEARNED.
- Методы: `setPartOfSpeech()`,
  `recordCorrectReview(LocalDate)` (верный ответ: currentRepetitions +1 и `nextReviewAt` по
  лестнице интервалов от «сегодня»),
  `recordIncorrectReview(LocalDate)` (`nextReviewAt = сегодня` без инкремента),
  `resetLearning(LocalDate)` (только LEARNED: currentRepetitions = 0, resetCount +1,
  `nextReviewAt = сегодня`; для NEW/IN_PROGRESS — `WordResetNotAllowedException` без мутаций).
- Инвариант non-null `nextReviewAt` структурный: конструктор (и фабрика, и `restore`) отвергает
  `null` (`NullPointerException`); отдельного предиката в `WordInfoSpecifications` нет (D1/D17).
  `LEARNED` остаётся в расписании: лестница не смотрит на статус.
- Инвариант non-null переводов структурный: конструктор отвергает `null`-список переводов и
  `null`-элемент (`NullPointerException` из `List.copyOf`); отдельного предиката
  `translationsNotNull()` в `WordInfoSpecifications` нет и в `validForCreation()` он не входит.
- Валидация переводов (`WordInfoSpecifications`) порядконезависима и состав переводов не меняет;
  регистр не нормализуется — «Книга» и «книга» считаются разными переводами.

### WordFactory
- Фабрика для создания Word с валидацией через `WordInfoSpecifications`.
- Нормализует значение до валидации: trim + схлопывание внутренних пробелов в один
  (`«  look   forward   to  »` → `«look forward to»`); проверка дублей идёт по нормализованному значению.
- Конфигурация спецификаций через `WordInfoSpecificationProperties`.
- `PartOfSpeech` включает `NOUN`, `VERB`, `ADJECTIVE`, `EXPRESSION` (русская подпись «Выражение»).

### WordStatus (Enum)
NEW, IN_PROGRESS, LEARNED

### Исключения

Контрактные исключения, доступные другим модулям, лежат в `api` (наследники `shared.api.DomainException`):
- `dictionary.api.dictionary.WordAlreadyExistsException` — слово уже есть в словаре (по value, case-insensitive);
- `dictionary.api.word.WordValidationException` — значение слова не прошло валидацию.

Внутримодульные доменные исключения остаются в `domain`:
- `DictionaryDomainException` (базовый) и `DictionaryNotFoundException`;
- `WordDomainException` (базовый), `WordResetNotAllowedException`, `WordNotFoundException`.

## API (публичные интерфейсы)

| Интерфейс | Метод |
|-----------|-------|
| `CreateDictionary` | `DictionaryId execute(CreateDictionaryCommand)` |
| `AddWordToDictionary` | `WordId execute(AddWordCommand)` |
| `WordTranslator` (в `api.word`) | `List<String> translate(WordTranslationCommand)`, `WordPosTranslations suggestPosAndTranslations(String)` |
| `ResetWordLearning` | `void execute(DictionaryId, WordInfoId)` |
| `RecordWordReview` | `void execute(DictionaryId, Set<WordInfoId> correctWordIds, Set<WordInfoId> incorrectWordIds)` |
| `FindDueWords` | `DueWords execute(DictionaryId, LocalDate dueDate)` — слова к повторению (`ReviewWordProjection`) с количеством |
| `FindWordProgress` | `WordProgressSummary findProgress(WordProgressQuery)`<br>`Set<WordInfoId> findWordIds(DictionaryId)` |

## Use Cases (Application)

| Use Case | Статус |
|----------|--------|
| `CreateDictionary` | ✅ |
| `AddWordToDictionary` | ✅ |
| `ResetWordLearning` | ✅ |
| `RecordWordReview` | ✅ |
| `FindDueWords` | ✅ |

### CreateDictionaryUseCase
- Реализует `CreateDictionary` + `@ApplicationModuleListener` для `EntityCreated<Teacher>`.
- При создании Teacher автоматически создаёт Dictionary для каждого Student.

### AddWordToDictionaryUseCase
- Реализует `AddWordToDictionary`. Использует `WordInfoFactory` + `DictionaryRepository`.

### ResetWordLearningUseCase
- Реализует `ResetWordLearning`: загружает `Dictionary`, находит `WordInfo` по `WordInfoId`
  (отсутствие → `WordNotFoundException`), вызывает доменную операцию `resetLearning(today)`
  (для NEW/IN_PROGRESS — `WordResetNotAllowedException`), сохраняет агрегат.
  «Сегодня» — UTC-дата из `Clock` бина `dictionaryClock`.

### RecordWordReviewUseCase
- Реализует `RecordWordReview`: одна транзакционная попытка (`RecordWordReviewAttempt`, retry
  3 × 50 мс при оптимистичном конфликте корня `Dictionary`). Верные слова получают
  `recordCorrectReview(today)` (+1 повторение и дата по лестнице), неверные —
  `recordIncorrectReview(today)` (дата «сегодня» без инкремента); пересечение множеств
  трактуется в пользу верного исхода; слова вне множеств не меняются; отсутствующие id
  пропускаются с `log.warn`. Событие журнала статусов пишется при смене статуса.

### FindDueWordsService
- Реализует `FindDueWords` (read-only): слова словаря с `nextReviewAt <= dueDate` через
  `DictionaryRepository.findDueWords` (один SQL с `LEFT JOIN FETCH` переводов без дублей),
  порядок «`nextReviewAt` ↑, значение без учёта регистра ↑, значение ↑, id ↑», проекция
  `ReviewWordProjection(id, value, translations, partOfSpeech, status, nextReviewAt)`, `total =
  words.size()`; неизвестный словарь → `DictionaryNotFoundException`.

## История прогресса слов (issue #104)

- `WordInfo` получает `createdAt` (`Instant`, non-null; `WordInfoFactory.create(...)` и
  `WordInfo.restore(...)` принимают его явно, прежние перегрузки делегируют с `Instant.now()`).
  Значение неизменно при `recordCorrectReview()`, `recordIncorrectReview()`, `resetLearning()`,
  `updateTranslations()`, `setPartOfSpeech()`.
- Append-only журнал переходов статуса: таблица `word_info_status_event` (`word_info_id` FK
  `ON DELETE CASCADE`, `status`, `occurred_at TIMESTAMPTZ NOT NULL`, BIGSERIAL `id` для tie-break
  порядка) и доменный порт `WordStatusEventRepository.append(WordInfoId, WordStatus, Instant)`.
  Адаптер `JpaWordStatusEventRepository` пишет только через `EntityManager.persist` (без
  `delete*`/`update*`/`remove` и `@Modifying`), что закреплено структурным гардом
  `WordStatusEventAppendOnlyGuardTest` (F7). `ON DELETE CASCADE` — страховка ссылочной
  целостности; приложение слова не удаляет (единственная теоретическая точка удаления —
  `orphanRemoval` в `DictionaryJpaMapper`, которую домен не использует).
- Событие пишется в той же транзакции, что и изменение слова: `AddWordToDictionaryAttempt` —
  `NEW` с `occurred_at = created_at` (один `Instant now` на операцию);
  `RecordWordReviewAttempt` — только при изменении `WordInfo.getStatus()` до/после
  `recordCorrectReview()` (один `Instant now` на вызов; неверный ответ статус не меняет и событие
  не пишет); `ResetWordLearningAttempt` — `NEW`;
  `UpdateWordInDictionaryAttempt` (dedup-обновление переводов/POS) событий не пишет. При
  optimistic-конфликте транзакция откатывается вместе с событием, retry-попытка вставляет его
  заново — дублей нет.
- Миграция `V16__word_info_status_event.sql` (после `V15__exercise_feedback.sql` из #106):
  `word_info.created_at TIMESTAMPTZ NOT NULL` (без DEFAULT) с бэкфиллом `MIN(lesson.started_at)`
  по урокам со словом либо `now()` для слов без уроков; затем создаётся журнал и бэкфилл ровно
  одного события на слово с текущим вычисленным статусом и `occurred_at = created_at`. Down-миграций
  в проекте нет (ручной откат — `DROP TABLE`/`DROP COLUMN`, см. `docs/agentcraft` / design #104).
- **Ограничение бэкфилла (Q10):** реальной истории до `V16` нет, поэтому срез «было на начало
  периода» для старых данных приближён (одно событие на слово с текущим статусом на
  `created_at`); read-тесты «за период» строятся на синтетических событиях.
- Семантика периодов: «за период» = `from ≤ occurred_at ≤ to` (обе границы включительны),
  «было на начало периода» = срез на `T = from` (последнее событие с `occurred_at ≤ from`).
  Событие ровно с `occurred_at == from` намеренно учитывается и в периоде, и в срезе на начало
  (детерминированный двойной учёт, F6). «Добавлено за период» = `created_at ∈ [from, to]`.
- Read-порт `FindWordProgress` (`dictionary.api.dictionary`) реализован проекционным адаптером
  `JdbcFindWordProgress` (SQL без загрузки агрегата `Dictionary`): `findProgress` считает
  добавленные, выученные за период (уникальность по слову, дата последнего `LEARNED` в периоде),
  текущий срез `DictionaryStats` и срез на начало периода (для «Всё время» — без SQL, нулевой),
  `findWordIds` возвращает существующие слова словаря для фильтрации битых ссылок уроков.

## Расписание повторений (issue #102)

- Доменное правило — `ReviewSchedule` (`dictionary.domain.word`): лестница интервалов
  `0 → сегодня, 1 → +1 день, 2 → +3 дня, 3 → +7 дней, 4 → +14 дней, ≥ 5 → +30 дней`, метод
  `nextDate(today, repetitions)` и `today(clock)` — UTC-дата через
  `LocalDate.ofInstant(clock.instant(), ZoneOffset.UTC)` (зона самого `Clock` не влияет).
- «Сегодня» в `dictionary` берётся из собственного бина `@Bean Clock dictionaryClock()`
  (`Clock.systemUTC()`) в `DictionaryModuleConfig`; `@Qualifier("dictionaryClock")` передаётся в
  `AddWordToDictionaryAttempt`, `ResetWordLearningAttempt`, `RecordWordReviewAttempt` (в полном
  контексте уже есть два `Clock`-бина, а slice-контекст импортирует только конфиг словаря).
- `WordInfoFactory.create(..., LocalDate today)` задаёт новому слову `nextReviewAt = today`;
  `AddWordToDictionaryAttempt` передаёт `ReviewSchedule.today(clock)`.
- Миграция `V17__word_info_next_review_at.sql` (после `V16` из #104): `ADD COLUMN next_review_at
  DATE`, бэкфилл существующих строк по той же лестнице от `(CURRENT_TIMESTAMP AT TIME ZONE 'UTC')::date`,
  затем `SET NOT NULL` без `DEFAULT` (значение всегда задаёт домен). Новых таблиц не добавляет
  (таблиц 18). Тест `FlywayV17MigrationTest` берёт базовую дату из строки с
  `current_repetitions = 0` (детерминизм на границе UTC-полуночи).
- `WordInfoJpa.nextReviewAt` (`@Column(name = "next_review_at", nullable = false)`), маппер
  `DictionaryJpaMapper.syncWord`/`toDomainWord` и `WordInfo.restore(..., LocalDate nextReviewAt, ...)`.
- `DictionaryRepository.findDueWords(DictionaryId, LocalDate)` — JPQL-выборка
  `DictionaryDataRepository.findWithDueWords` (один SQL: существование словаря + due-слова с
  `LEFT JOIN FETCH` переводов, дубли дедуплицируются); `DictionaryNotFoundException` для
  неизвестного словаря. `FindDueWordsService` отдаёт `DueWords(words, total)`.

## Зависимости
```java
@ApplicationModule(allowedDependencies = {"shared :: shared", "shared :: llm", "shared :: ai"})
```

## Инфраструктура
- Persistence (`infrastructure.persistence`, JPA/PostgreSQL): `DictionaryJpa` + `WordInfoJpa`
  (`created_at` — `Instant` из `V16`). Журнал статусов — `WordStatusEventJpa` и
  `JpaWordStatusEventRepository` (append-only), read-проекции — `JdbcFindWordProgress`.
  Переводы слова — отдельная сущность `WordInfoTranslationJpa` (`word_info_translation`) с
  `@EmbeddedId` `(word_info_id, translation)` (PK не меняется; дубль строки перевода невозможен)
  и неключевой колонкой `position INT NOT NULL`; в `WordInfoJpa` — `@OneToMany(mappedBy="wordInfo",
  cascade = ALL, orphanRemoval = true)` + `@OrderBy("position ASC")`. Миграция
  `V12__word_translation_position.sql` добавляет `position` (без DEFAULT) и бэкфиллит существующие
  строки детерминированным алфавитным порядком (`lower(translation), translation`): исходный
  порядок ввода для слов, сохранённых до #136, никогда не хранился и не восстанавливается.
  `DictionaryDataRepository` (Spring Data, `findWithWordInfos` с `LEFT JOIN FETCH` слов и
  переводов), `DictionaryJpaMapper` (`toDomain` читает переводы по возрастанию `position`, diff
  порядконезависим) и `JpaDictionaryRepository` — адаптер порта `DictionaryRepository`
  (включая `findDueWords`). `WordInfoJpa` хранит `next_review_at` (`LocalDate`, `NOT NULL`).
- `SpringAiWordTranslator` (`infrastructure.ai`, `@Component`) — адаптер порта `WordTranslator` на Spring AI `ChatClient`; читает `WordTranslationProperties` (`eta.dictionary.translation.variant-count`, default 3) и `WordInfoSpecificationProperties`, валидирует и дедуплицирует варианты, отбрасывает невалидные, при ошибке/пустом ответе AI возвращает пустой список. Метод `suggestPosAndTranslations` (промпт `word-pos-translations-system.txt`) определяет POS (`noun`/`verb`/`adjective`/`expression`) и переводы одним вызовом; неизвестный POS/пустой ответ/пустые переводы/сбой → `partOfSpeech == null`. Инжектит тип Spring AI `ChatClient`, который поставляется единственным бином `shared.infrastructure.ai.AiConfig` (`shared :: ai`); от `exercise` модуль не зависит.
- Учёт токенов/стоимости (#96): обе операции адаптера используют `.call().responseEntity(...)` вместо `.entity(...)`, извлекают usage/model из `ChatResponseMetadata` и пишут их через `shared :: llm` (`LlmUsageRecorder`); метрики #95 не трогаются.

## Оптимистическая блокировка и диффинг (issue #71)

- `DictionaryJpa` имеет `@Version version` (V5). Корень не имеет изменяемых скалярных полей,
  а `wordInfos` — inverse `@OneToMany`, поэтому для детекции lost update на child-мутациях
  (`recordCorrectReview`/`recordIncorrectReview`/`resetLearning`/`addWord`) `JpaDictionaryRepository.save`
  принудительно инкрементирует версию корня (`OPTIMISTIC_FORCE_INCREMENT`).
- Retry (3 × 50 мс, оркестратор + `@Transactional`-attempt) у `AddWordToDictionaryUseCase`,
  `RecordWordReviewUseCase`, `ResetWordLearningUseCase`.
- `DictionaryJpaMapper.syncWord` диффит `translations` без `clear()`+`addAll()`: удаляет только
  отсутствующие в домене переводы, вставляет только новые (повторная вставка существующей пары
  `(word_info_id, translation)` запрещена — иначе нарушение PK) и выравнивает `position` только
  у строк с изменившейся позицией. Перестановка переводов — это UPDATE неключевой колонки
  `position`, без INSERT/DELETE и без конфликта PK; неизменное сохранение не даёт DML по
  `word_info_translation`. Инвариант результата: `position` переводов слова — уникальные
  непрерывные целые `0..n−1` (нормализуется в маппере, в БД uniqueness `position` не закреплён).
