# Валидация результата генерации упражнений

> Issue #166, PR-4. Документ описывает, как результат LLM проверяется детерминированно перед
> сохранением, как устроены два уровня повторов (validation-retry приложения и транспортный retry SDK),
> какие проверки остаются неполными (остаточные риски) и как настраиваются лимиты. Сборка запроса —
> `docs/exercise-prompt-architecture.md`; контракты типов — `docs/exercise-types.md`; общий поток —
> `docs/exercise-generation-flow.md`.

## 1. Десять проверок и коды нарушений

Проверки выполняются в `exercise.application.validation.ExerciseValidator` (общий конвейер) плюс
правила типа из `ExerciseTypeContract` (`GapFillContract`, `MultipleChoiceContract`,
`OpenClozeContract`, `SentenceTransformationContract`, `MatchingContract`). Валидатор спрашивает
применимость проверок у контракта: `validatesSentenceShape()`, `validatesCefrLength()`,
`levelBasisSentence(...)` (issue #103) — ветвлений по значениям `ExerciseType` нет. Нарушения
собираются сразу (не fail-first); каждое нарушение — `Violation(code, itemIndex, message)`, результат —
`ValidationReport`. Нормализация ответа — `AnswerNormalizer` (trim, lowercase, сжатие пробелов,
`’ → '`, срез конечных `.?!`).

| # | Проверка | Код(ы) нарушения | Кто |
|---|---|---|---|
| 1 | Корректность структуры | `INVALID_RESPONSE` (не разобран JSON), `EMPTY_ITEMS` (пустой `items`) | `ExerciseDraftService` + валидатор |
| 2 | Обязательные поля | `MISSING_FIELD` (пустые sentence/answer; для MC — options) | валидатор + контракт |
| 3 | Количество | `WRONG_COUNT` (число пунктов ≠ запрошенному) | валидатор |
| 4 | Соответствие типу | `TYPE_MISMATCH`, `BLANK_COUNT`, `HINT_MISSING`, `HINT_FORBIDDEN` (GF/MC/Open Cloze/Sentence Transformation/Matching) | контракт типа |
| 5 | Корректные ответы | `ANSWER_INVALID` (GF: >4 слов; Open Cloze: >3 слов; Sentence Transformation: <2 слов; `/`, ` or `, скобки, `___`), `ANSWER_NOT_IN_OPTIONS` (MC и Matching: ровно один раз в `options`) | контракт типа |
| 6 | Дубликаты | `DUPLICATE_SENTENCE`, `DUPLICATE_ANSWER` (служебные ответы по `FunctionWords` не считаются; Matching — строгая уникальность слов и переводов) | валидатор + контракт Matching |
| 7 | Пустые/короткие предложения | `SENTENCE_TOO_SHORT`, `SENTENCE_NO_PUNCTUATION`, `NON_ENGLISH` — только при `validatesSentenceShape()` (не для Matching) | валидатор (признак контракта) |
| 8 | Соответствие теме | `TOPIC_MISMATCH` (regex `answerMustNotMatch`; не проверяется при `topicSpec == null`, в т. ч. для Matching/«своей темы»/повторения) | валидатор + спецификация |
| 9 | Соответствие CEFR | `LEVEL_TOO_COMPLEX` (длина `contract.levelBasisSentence(sentence)`; только при `validatesCefrLength()`; не для Matching) | валидатор + свойства + признак контракта |
| 10 | Однозначность ответа | `AMBIGUOUS_OPTIONS` (MC и Matching: эквивалентные варианты пула) | контракт типа |

Правило `POSITION_SKEW` намеренно отсутствует: позиция правильного варианта MC не отбраковывается,
а выравнивается кодом (раздел «Выравнивание позиций Multiple Choice» ниже).

**Правила новых типов (issue #103).** Open Cloze: ровно один `___`, любые скобки запрещены
(`HINT_FORBIDDEN`), варианты запрещены (`TYPE_MISMATCH`), один канонический ответ ≤ 3 слов без
альтернатив (`ANSWER_INVALID`). Sentence Transformation: `___` и варианты запрещены
(`TYPE_MISMATCH`), ответ — полное предложение ≥ 2 слов без альтернатив; длина по CEFR считается по
тексту после первого `:` (`levelBasisSentence`), поэтому длинная формулировка задания не даёт
`LEVEL_TOO_COMPLEX`. Matching: предложенческие проверки (форма и CEFR) отключены признаками контракта,
проверяются непустые слово/перевод (`MISSING_FIELD`), число пар ≥ 4 (`WRONG_COUNT`), уникальность слов
(`DUPLICATE_SENTENCE`) и переводов (`DUPLICATE_ANSWER`), наличие ответа в пуле ровно один раз
(`ANSWER_NOT_IN_OPTIONS`) и неэквивалентность вариантов пула (`AMBIGUOUS_OPTIONS`); порог `< 4` в потоке
дополнительно отсекается доменным `InsufficientMatchingPairsException` до валидатора.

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
| позитивный корпус 22 тем × 2 типа без ложных отказов | `ExerciseValidatorCorpusTest` |
| retry-цикл, `max-attempts` 1…3, метрики причин | `ExerciseDraftServiceTest` |
| матрица AI-интеграционных кейсов на stub-порте | `ExerciseGenerationFailureMatrixTest` |
| чистота слоя (`org.springframework.ai` не в application/domain) | `ExerciseLayerPurityTest` |
| таймаут и транспортный retry в `application.yaml` | `LlmClientSettingsTest` |
| выравнивание позиций MC | `PositionBalanceTest` |
| сверка кодов нарушений документа с `ViolationCode` | `ExerciseValidationDocsTest` |

## 11. Калибровочный прогон с реальной моделью (4.10, F11/T-P4-10)

Ручной прогон вне CI: модель `deepseek-chat` (`https://api.deepseek.com`), 12 опубликованных на дату прогона тем ×
2 типа × 3 генерации = 72 вызова `ExerciseDraftService.generate` на уровне B1/A1 темы (уровень —
минимальный CEFR темы), словарь пуст, `max-attempts=2`, `timeout=60s`, `max-retries=0`
(дата прогона: 2026-12-22).

| Метрика | Значение |
|---|---|
| Успешных запросов | 60 из 72 (83 %) |
| Успешных с первой попытки | 54 из 72 (75 %) |
| Ошибок после исчерпания попыток | 12 из 72 (17 %) |
| `invalid_response` | 0 |
| `validation_failed` (счётчик попыток) | 30 |
| Среднее число попыток на запрос | 1,42 |
| Латентность p50 / p95 (одна попытка) | 1017 мс / 1888 мс |

Распределение отказов по кодам: `DUPLICATE_ANSWER` — 18 попыток (60 %), `BLANK_COUNT` — 4,
`HINT_MISSING` — 3, `ANSWER_INVALID` — 1; прочие коды не встречались.

Наблюдения:

- **`DUPLICATE_ANSWER` — ложные отказы на служебных ответах.** Тема `indefinite-article` провалилась
  6/6: единственно возможные ответы `a`/`an` повторяются в 5 пунктах, правило
  `max(2, ceil(0.4·count))` (≤ 2 повтора) отбраковывает корректный набор. Аналогично `future-simple`
  MC (ответ `will`). Кандидат на правку правила: не учитывать служебные ответы (расширить
  `FunctionWords`) — требует отдельного решения (отклонение от design (в), проверка №6).
- **`HINT_MISSING`** (`present-perfect` GF, `countable-uncountable-nouns` GF) — LLM иногда пропускает
  подсказку-лемму при знаменательном ответе; повтор исправляет (1 из 3 провалов).
- **`BLANK_COUNT`** (`present-continuous` GF, `be-going-to` GF) — LLM делает два пропуска в пункте;
  повтор обычно исправляет.
- **Лимиты длины по CEFR (`LEVEL_TOO_COMPLEX`)** — ни одного отказа, стартовые значения
  (10/14/18/24/30/36) подтверждены.
- **`max-attempts=2`** — оставлено: из 18 запросов с первой невалидной попыткой 6 успешны со второй;
  повышение до 3 ловит ещё часть провалов ценой +1 LLM-вызова только по невалидным ответам.
- **`timeout=60s`, `max-retries=0`** — подтверждены: p95 одной попытки 1,9 с, ни одного таймаута; при
  `max-attempts=2` наихудшее ожидание 120 с остаётся верным.

Вывод: доля отказов 17 % приемлема для teacher-in-the-loop, но правило `DUPLICATE_ANSWER` давало
систематические ложные отказы на темах со служебными ответами. По итогам калибровки правило
исправлено: ответы, целиком состоящие из служебных слов (`FunctionWords`: `a`/`an`, `will`, …), не
участвуют в подсчёте повторов (знаменательные ответы считаются как прежде — не более
`max(2, ceil(0.4·count))`). Контрольный прогон после правки: `indefinite-article` и `future-simple`
(оба типа, по 3 генерации) — все 12 запросов успешны с первой попытки.

> После #106 опубликовано 22 темы (2 FREE + 20 PREMIUM); для наполнения новых тем калибровочный
> прогон не обязателен (Assumptions #106), но обязателен при плановой ревизии промптов/спецификаций —
> см. `docs/exercise-content-revision.md`.
