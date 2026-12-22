# Валидация результата генерации упражнений

> Issue #166, PR-4. Документ описывает, как результат LLM проверяется детерминированно перед
> сохранением, как устроены два уровня повторов (validation-retry приложения и транспортный retry SDK),
> какие проверки остаются неполными (остаточные риски) и как настраиваются лимиты. Сборка запроса —
> `docs/exercise-prompt-architecture.md`; контракты типов — `docs/exercise-types.md`; общий поток —
> `docs/exercise-generation-flow.md`.

## 1. Десять проверок и коды нарушений

Проверки выполняются в `exercise.application.validation.ExerciseValidator` (общий конвейер) плюс
правила типа из `ExerciseTypeContract` (`GapFillContract`, `MultipleChoiceContract`). Нарушения
собираются сразу (не fail-first); каждое нарушение — `Violation(code, itemIndex, message)`, результат —
`ValidationReport`. Нормализация ответа — `AnswerNormalizer` (trim, lowercase, сжатие пробелов,
`’ → '`, срез конечных `.?!`).

| # | Проверка | Код(ы) нарушения | Кто |
|---|---|---|---|
| 1 | Корректность структуры | `INVALID_RESPONSE` (не разобран JSON), `EMPTY_ITEMS` (пустой `items`) | `ExerciseDraftService` + валидатор |
| 2 | Обязательные поля | `MISSING_FIELD` (пустые sentence/answer; для MC — options) | валидатор + контракт |
| 3 | Количество | `WRONG_COUNT` (число пунктов ≠ запрошенному) | валидатор |
| 4 | Соответствие типу | `TYPE_MISMATCH`, `BLANK_COUNT`, `HINT_MISSING`, `HINT_FORBIDDEN` | контракт типа |
| 5 | Корректные ответы | `ANSWER_INVALID` (GF: >4 слов, `/`, ` or `, скобки), `ANSWER_NOT_IN_OPTIONS` (MC) | контракт типа |
| 6 | Дубликаты | `DUPLICATE_SENTENCE`, `DUPLICATE_ANSWER` | валидатор |
| 7 | Пустые/короткие предложения | `SENTENCE_TOO_SHORT`, `SENTENCE_NO_PUNCTUATION`, `NON_ENGLISH` | валидатор |
| 8 | Соответствие теме | `TOPIC_MISMATCH` (regex `answerMustNotMatch`) | валидатор + спецификация |
| 9 | Соответствие CEFR | `LEVEL_TOO_COMPLEX` (длина предложения) | валидатор + свойства |
| 10 | Однозначность ответа | `AMBIGUOUS_OPTIONS` (MC: эквивалентные варианты) | контракт типа |

Правило `POSITION_SKEW` намеренно отсутствует: позиция правильного варианта MC не отбраковывается,
а выравнивается кодом (раздел «Выравнивание позиций Multiple Choice» ниже).

## 2. Коды нарушений (enum ViolationCode)

Ровно эти 18 кодов; список программно сверяется с `ViolationCode` тестом
`ExerciseValidationDocsTest`:

`INVALID_RESPONSE`, `EMPTY_ITEMS`, `MISSING_FIELD`, `WRONG_COUNT`, `TYPE_MISMATCH`, `BLANK_COUNT`,
`HINT_MISSING`, `HINT_FORBIDDEN`, `ANSWER_INVALID`, `ANSWER_NOT_IN_OPTIONS`, `DUPLICATE_SENTENCE`,
`DUPLICATE_ANSWER`, `SENTENCE_TOO_SHORT`, `SENTENCE_NO_PUNCTUATION`, `NON_ENGLISH`, `TOPIC_MISMATCH`,
`LEVEL_TOO_COMPLEX`, `AMBIGUOUS_OPTIONS`.

Код `INVALID_RESPONSE` учитывается в метрике как `reason=invalid_response`, остальные — как
`reason=validation_failed`.

## 3. Два уровня повторов и формула наихудшего ожидания (D8)

| Уровень | Кто повторяет | Что повторяет | Настройка | Значение MVP |
|---|---|---|---|---|
| A. Validation-retry | приложение (`ExerciseDraftService`) | успешный HTTP-ответ, который не разобран или не прошёл валидацию | `eta.exercise.generation.max-attempts` (1…3) | 2 |
| B. Транспортный retry | OpenAI SDK внутри `ChatClient` | `IOException`/таймаут, HTTP 408/409/429/≥500 | `spring.ai.openai.max-retries` | 0 |
| Таймаут одной HTTP-попытки | SDK/okhttp (`callTimeout`) | — | `spring.ai.openai.timeout` | 60 s |

Повторяется **только** невалидный ответ (`invalid_response`) и нарушения валидации
(`validation_failed`); повторный запрос дополняется блоком нарушений предыдущей попытки. Транспортные
ошибки, таймаут, доступ и каталог **не** повторяются приложением. Транспортный retry SDK отключён явно
(`max-retries=0`, дефолт Spring AI = 3 — иначе SDK давал бы до 4 HTTP-запросов на одну попытку приложения).

Наихудшее ожидание на одно действие преподавателя:

```
max-attempts × (max-retries + 1) × timeout = 2 × 1 × 60 = 120 s
```

Число HTTP-запросов на действие ≤ `max-attempts × (max-retries + 1)` = 2. Если продукт захочет
устойчивость к 429/5xx, `ETA_LLM_MAX_RETRIES=1` — осознанное изменение конфигурации с пересчётом
формулы; значение > 2 не допускается (`LlmClientSettingsTest`). Стоимость: каждая HTTP-попытка —
потенциально оплачиваемые токены, поэтому при значениях MVP верхняя граница — ×2 (а не ×8 при дефолтах).

Повторные попытки уровня A **не расходуют** квоту `GENERATE` (квота считается на действие
преподавателя, а не на вызов провайдера).

## 4. Метрики

- `eta.llm.call` — каждый вызов `ChatClient` (SDK-повторы для него невидимы — ещё одна причина
  держать `max-retries=0`).
- `eta.llm.call.errors{reason}` — `transport` (адаптер порта), `invalid_response` (разбор) и
  `validation_failed` (валидация; новое значение PR-4).
- `eta.exercise.mc.answer_position{position}` — исходная (до перестановки) позиция правильного
  варианта MC; наблюдение за смещением LLM к «B/C» без отбраковки.

## 5. Остаточные риски

Проверки №8–№10 покрывают форму, но не семантику:

- **№8 тема** — regex `answerMustNotMatch` ловит только «чужую форму ответа»; семантическое
  соответствие темы не проверяется. Компенсация — teacher-in-the-loop на шаге `EXERCISE_REVIEW`
  («Замечание»), секция `forbidden` в промпте.
- **№9 CEFR** — проверяется только длина предложения, лексический уровень не проверяется (нет
  разрешённого словаря CEFR). Компенсация — секция `Language level` и лимит слов по уровню.
- **№10 Gap Fill** — «второй допустимый ответ» по смыслу не ловится. Компенсация — раскрытие стяжений
  в `CheckExerciseAttempt` (снимает основной случай `doesn't`/`does not`).

## 6. Оценка семантической валидации второй LLM (D9)

Вторая LLM не реализуется. Оценка: +1 LLM-вызов на каждую попытку (≈ +100 % стоимости и +2–6 с
латентности при ~5 пунктах) ради ловли ошибок, которые частично ловят детерминированные проверки и
teacher-in-the-loop. Валидатор — конвейер шагов, поэтому добавление семантического шага (за флагом
`eta.exercise.generation.semantic-validation=false`) не меняет `GenerateExerciseUseCase`.

## 7. Лимиты длины по CEFR

Лимит слов в предложении задаётся свойствами `eta.exercise.generation.max-sentence-words.<уровень>`
(стартовые значения A1 10, A2 14, B1 18, B2 24, C1 30, C2 36; `ExerciseGenerationProperties`). Он же
выводится в секцию `Language level` запроса. После релиза лимиты корректируются данными (не кодом) по
метрике `validation_failed{code=LEVEL_TOO_COMPLEX}` и результату калибровочного прогона.

## 8. Правила `answerMustNotMatch`

Regex применяется к нормализованному ответу целиком (`find()`), поэтому:

1. **Якорение обязательно** — каждый шаблон начинается `^` и заканчивается `$` (загрузчик каталога
   отклоняет неякорный). Подстрока внутри слова (`\b\w+ing$`) ловит окончание, а не конструкцию.
2. **Закрытые классы вместо открытой морфологии** — запрещённая конструкция описывается списком
   служебных слов, а не суффиксом.
3. **Открытый суффикс (`-ing`, `-ed`, `-s`) — только со списком исключений** `(?!…)`; голый суффикс
   запрещён ревью-чек-листом.
4. **Корпус-ловушек обязателен** (`src/test/resources/exercise/topics/answer-corpus/<slug>.txt`):
   верные формы (включая слова с тем же суффиксом, что у запретного шаблона) не отбрасываются, чужие
   формы — отбрасываются.
5. Покрытие намеренно частичное (проверка №8) — остаточный риск закрывается teacher review, а не
   ужесточением шаблона ценой ложных отказов.

## 9. Выравнивание позиций Multiple Choice (D24)

Порядок вариантов не несёт методической нагрузки (ответ хранится текстом), поэтому после успешной
валидации `MultipleChoiceContract.normalize` переставляет варианты детерминированно: циклические
целевые позиции `0,1,2,3,0,…`, перемешанные seed'ом от стабильного хэша набора (инъектируемый для
тестов). Гарантия: при ≥ 4 пунктах ни одна позиция не занята более чем у `ceil(n/4)` пунктов.
Исходная позиция LLM пишется в `eta.exercise.mc.answer_position{position}` до перестановки.

## 10. Тесты

| Что | Тест |
|---|---|
| негатив на каждую из 10 проверок и каждый код | `ExerciseValidatorTest` |
| позитивный корпус 12 тем × 2 типа без ложных отказов | `ExerciseValidatorCorpusTest` |
| retry-цикл, `max-attempts` 1…3, метрики причин | `ExerciseDraftServiceTest` |
| матрица AI-интеграционных кейсов на stub-порте | `ExerciseGenerationFailureMatrixTest` |
| чистота слоя (`org.springframework.ai` не в application/domain) | `ExerciseLayerPurityTest` |
| таймаут и транспортный retry в `application.yaml` | `LlmClientSettingsTest` |
| выравнивание позиций MC | `PositionBalanceTest` |
| сверка кодов нарушений документа с `ViolationCode` | `ExerciseValidationDocsTest` |
