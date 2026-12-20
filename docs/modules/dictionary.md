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
  `resetCount` (счётчик сбросов обучения, 0 при создании).
- Статус вычисляется: NEW / IN_PROGRESS / LEARNED.
- Методы: `setPartOfSpeech()`,
  `incrementRepetition()` (currentRepetitions +1, без верхней границы),
  `resetLearning()` (только LEARNED: currentRepetitions = 0, resetCount +1; для NEW/IN_PROGRESS —
  `WordResetNotAllowedException`).
- Инвариант non-null переводов структурный: конструктор отвергает `null`-список переводов и
  `null`-элемент (`NullPointerException` из `List.copyOf`); отдельного предиката
  `translationsNotNull()` в `WordInfoSpecifications` нет и в `validForCreation()` он не входит.
- Валидация переводов (`WordInfoSpecifications`) порядконезависима и состав переводов не меняет;
  регистр не нормализуется — «Книга» и «книга» считаются разными переводами.

### WordFactory
- Фабрика для создания Word с валидацией через `WordInfoSpecifications`.
- Нормализует значение до валидации: trim + схлопывание внутренних пробелов в один
  (`«  look   forward   to  »` → `«look forward to»`); проверка дублей идёт по нормализованному значению.
- Конфигурация спецификаций через `WordInfoSpecificationConfig` → `WordInfoSpecificationProperties`.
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
| `IncrementWordRepetitions` | `void execute(DictionaryId, Set<WordInfoId>)` |

## Use Cases (Application)

| Use Case | Статус |
|----------|--------|
| `CreateDictionary` | ✅ |
| `AddWordToDictionary` | ✅ |
| `ResetWordLearning` | ✅ |
| `IncrementWordRepetitions` | ✅ |

### CreateDictionaryUseCase
- Реализует `CreateDictionary` + `@ApplicationModuleListener` для `EntityCreated<Teacher>`.
- При создании Teacher автоматически создаёт Dictionary для каждого Student.

### AddWordToDictionaryUseCase
- Реализует `AddWordToDictionary`. Использует `WordInfoFactory` + `DictionaryRepository`.

### ResetWordLearningUseCase
- Реализует `ResetWordLearning`: загружает `Dictionary`, находит `WordInfo` по `WordInfoId`
  (отсутствие → `WordNotFoundException`), вызывает доменную операцию `resetLearning()`
  (для NEW/IN_PROGRESS — `WordResetNotAllowedException`), сохраняет агрегат.

### IncrementWordRepetitionsUseCase
- Реализует `IncrementWordRepetitions`: инкрементирует `currentRepetitions` каждого найденного
  `WordInfo` из набора; отсутствующие id пропускаются с `log.warn`.

## Зависимости
```java
@ApplicationModule(allowedDependencies = {"shared :: shared", "shared :: llm", "shared :: ai"})
```

## Инфраструктура
- Persistence (`infrastructure.persistence`, JPA/PostgreSQL): `DictionaryJpa` + `WordInfoJpa`.
  Переводы слова — отдельная сущность `WordInfoTranslationJpa` (`word_info_translation`) с
  `@EmbeddedId` `(word_info_id, translation)` (PK не меняется; дубль строки перевода невозможен)
  и неключевой колонкой `position INT NOT NULL`; в `WordInfoJpa` — `@OneToMany(mappedBy="wordInfo",
  cascade = ALL, orphanRemoval = true)` + `@OrderBy("position ASC")`. Миграция
  `V12__word_translation_position.sql` добавляет `position` (без DEFAULT) и бэкфиллит существующие
  строки детерминированным алфавитным порядком (`lower(translation), translation`): исходный
  порядок ввода для слов, сохранённых до #136, никогда не хранился и не восстанавливается.
  `DictionaryDataRepository` (Spring Data, `findWithWordInfos` с `LEFT JOIN FETCH` слов и
  переводов), `DictionaryJpaMapper` (`toDomain` читает переводы по возрастанию `position`, diff
  порядконезависим) и `JpaDictionaryRepository` — адаптер порта `DictionaryRepository`.
- `SpringAiWordTranslator` (`infrastructure.ai`, `@Component`) — адаптер порта `WordTranslator` на Spring AI `ChatClient`; читает `WordTranslationProperties` (`eta.dictionary.translation.variant-count`, default 3) и `WordInfoSpecificationProperties`, валидирует и дедуплицирует варианты, отбрасывает невалидные, при ошибке/пустом ответе AI возвращает пустой список. Метод `suggestPosAndTranslations` (промпт `word-pos-translations-system.txt`) определяет POS (`noun`/`verb`/`adjective`/`expression`) и переводы одним вызовом; неизвестный POS/пустой ответ/пустые переводы/сбой → `partOfSpeech == null`. Инжектит тип Spring AI `ChatClient`, который поставляется единственным бином `shared.infrastructure.ai.AiConfig` (`shared :: ai`); от `exercise` модуль не зависит.
- Учёт токенов/стоимости (#96): обе операции адаптера используют `.call().responseEntity(...)` вместо `.entity(...)`, извлекают usage/model из `ChatResponseMetadata` и пишут их через `shared :: llm` (`LlmUsageRecorder`); метрики #95 не трогаются.

## Оптимистическая блокировка и диффинг (issue #71)

- `DictionaryJpa` имеет `@Version version` (V5). Корень не имеет изменяемых скалярных полей,
  а `wordInfos` — inverse `@OneToMany`, поэтому для детекции lost update на child-мутациях
  (`incrementRepetition`/`resetLearning`/`addWord`) `JpaDictionaryRepository.save` принудительно
  инкрементирует версию корня (`OPTIMISTIC_FORCE_INCREMENT`).
- Retry (3 × 50 мс, оркестратор + `@Transactional`-attempt) у `AddWordToDictionaryUseCase`,
  `IncrementWordRepetitionsUseCase`, `ResetWordLearningUseCase`.
- `DictionaryJpaMapper.syncWord` диффит `translations` без `clear()`+`addAll()`: удаляет только
  отсутствующие в домене переводы, вставляет только новые (повторная вставка существующей пары
  `(word_info_id, translation)` запрещена — иначе нарушение PK) и выравнивает `position` только
  у строк с изменившейся позицией. Перестановка переводов — это UPDATE неключевой колонки
  `position`, без INSERT/DELETE и без конфликта PK; неизменное сохранение не даёт DML по
  `word_info_translation`. Инвариант результата: `position` переводов слова — уникальные
  непрерывные целые `0..n−1` (нормализуется в маппере, в БД uniqueness `position` не закреплён).
