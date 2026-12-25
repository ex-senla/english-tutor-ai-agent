# Архитектура промптов генерации упражнений

> Issue #166, PR-3. Документ описывает, **из чего** собирается запрос к LLM, **где** живёт каждая его
> часть и **как** новая тема или новый тип подключаются без правок общего потока. Формат результата
> и типы упражнений — `docs/exercise-types.md`; поток генерации целиком — `docs/exercise-generation-flow.md`.

## 1. Три слоя и контекст

Запрос состоит из двух сообщений. **System** — стабильная часть: общие правила, правила типа, спецификация
темы. **User** — контекст конкретного ученика и запроса.

```
system  =  [Слой 1: Core]  +  [Слой 2: тип упражнения]  +  [Слой 3: спецификация темы]
user    =  Task · Grammar topic (+ scope) · Language level · General topic ·
           Teacher revision feedback · Target vocabulary · Previous-attempt problems
```

| Слой | Единственный источник | Содержит | Не содержит |
|---|---|---|---|
| 1. Core | `core.txt` | роль учителя, методика, дисциплина CEFR, естественность языка, персонализация по словарю, ограничение сложности, требования к качеству, строгий формат (`only JSON`), запрет выдумывать правила | названий типов упражнений, вариантов ответа, подсказок-лемм |
| 2. Тип | `exercise/prompts/types/<тип>.txt` (`gap-fill.txt`, `multiple-choice.txt`) | назначение типа, правила пункта, **формат ответа LLM** (строка `Format:` с JSON-примером), частные правила | общих правил Core, правил конкретной темы |
| 3. Тема | `specs/<slug>.json` → `TopicSpecRenderer` | описание, цели, правила, примеры, типичные ошибки, допустимые/недопустимые конструкции | названий типов, формата ответа, числа пунктов, плейсхолдеров |
| Контекст | `PromptAssembler` из команды | уровень, число пунктов, лимит слов в предложении, тематика, замечание учителя, словарь, нарушения прошлой попытки | правил грамматики |

Для режима «Повторение» (issue #102) тема — `ReviewTopic`: `PromptTopic.review()` не имеет
грамматической темы и спецификации, поэтому `PromptAssembler` не добавляет секцию `Grammar topic`
в user и слой 3 в system (system = Core + тип, user = Task · Language level · Target vocabulary);
эффективное число пунктов — `min(sentence-count, 2 × dueCount)`.

Три разных понятия не смешиваются: **Grammar topic** — что практикуем, **Language level** — насколько
сложно всё остальное в предложении, **General topic** — какие ситуации описывают предложения. Словарь —
только контекст и никогда не определяет правильный ответ.

Плейсхолдеров `{…}` в ресурсах нет: количество, уровень и тематика подаются секциями user-сообщения,
а текст не проходит через шаблонизатор — фигурные скобки в JSON-примерах и во вводе учителя передаются
дословно.

## 2. Пример собранного запроса

Тип Fill in the blank, тема `present-simple`, ученик A2, словарь {commute, schedule, tired}, тематика
«Daily routine», пять пунктов, первая попытка, без замечания. Слои 1 и 3 сокращены (`…`).

```
=== CORE ===
You are an experienced English teacher preparing grammar practice for a private tutor's student.
Method
- Every item must force the learner to apply the target grammar rule. …
…
=== EXERCISE TYPE: FILL IN THE BLANK ===
The learner types the missing form. Purpose: active recall of the target form.
- Each item is one sentence with exactly ONE blank written as ___ (three underscores). …
Format: {"items":[{"sentence":"She ___ (go) to work every day.","answer":"goes"}, …]}

=== GRAMMAR TOPIC: Present Simple ===
Habits, routines, permanent situations, general truths and timetabled events, expressed with …
Learning objectives:
- Form affirmative sentences with the correct verb ending: …
Grammar rules:
- Affirmative: subject + base verb; with he/she/it the verb takes -s (works, plays).
…
Correct examples:
- I drink coffee every morning. (habit, base form)
…
Common learner errors (never use the incorrect forms as correct answers):
- "He work in a bank." -> "He works in a bank." (The third-person singular verb needs -s/-es.)
…
Allowed:
- Ordinary action and state verbs (work, live, like, play, study, have, go, watch, need, want).
…
Do not use:
- The verb be and have got as the tested form (they are separate topics).
…
```

```
Task: generate exactly 5 items.

Grammar topic: Present Simple
Grammar scope for level A2: Adds frequency adverbs, -es/-ies spelling, have/has, short answers, questions about routines and preferences.

Language level: A2 — every sentence at most 14 words.

General topic: Daily routine

Target vocabulary (context only, NOT the answer):
  - commute (NOUN): поездка на работу
  - schedule (NOUN): расписание
  - tired (ADJECTIVE): уставший
```

Правила user-сообщения:

- Секции разделены пустой строкой. `General topic` и `Teacher revision feedback` (замечание учителя при
  регенерации) выводятся только когда заданы (пробелы по краям срезаются).
- Название темы — английское название листа (`Present Simple`), без пути каталога и без пометок вроде
  «(раздел: …)». Для «своей темы» — введённый текст, а слоя 3 в system нет и строки `Grammar scope` тоже.
- Словарь выводится в детерминированном порядке (без учёта регистра, затем по точному написанию);
  пустой словарь — явная строка `Target vocabulary: none (build sentences using only the grammar topic)`.
- Блок нарушений предыдущей попытки добавляется в конец (не более 10 строк):
  `Previous attempt was rejected. Fix these problems:` … `Generate the full set of N items again.`
  Сборщик умеет его выводить уже сейчас; повторные попытки генерации появятся в следующем PR серии.
- Ввод учителя (тематика, замечание, «своя тема») попадает только в user-сообщение и только дословно; в system
  он не переносится.

## 3. Уровень ученика и уровни темы

Генерация не блокируется, если уровень ученика вне диапазона `cefrLevels` темы. Область применения
(`levelScope` спецификации) берётся для уровня, **зажатого** в диапазон темы
(`GrammarTopic.clamp`), а если записи для него нет — для ближайшего меньшего определённого (иначе
минимального). Языковая сложность остального предложения всегда определяется уровнем **ученика**
(`Language level`).

| Ученик | Тема | `Grammar scope for level …` | `Language level` |
|---|---|---|---|
| A1 | `second-conditional` (B1–B2) | B1 | A1 |
| C2 | `present-simple` (A1–B1) | B1 | C2 |
| A2 | `present-simple` (A1–B1) | A2 | A2 |

Лимит слов в предложении по уровню задаётся свойствами `eta.exercise.generation.max-sentence-words.<уровень>`
(стартовые значения A1 10, A2 14, B1 18, B2 24, C1 30, C2 36; `ExerciseGenerationProperties`) и выводится
в строке `Language level`. Число пунктов — `eta.exercise.generation.sentence-count` (по умолчанию 5).

## 4. Как тема подключается спецификацией

Новая тема = данные. Слой 3 рендерится единым шаблоном (`TopicSpecRenderer`) из
`TopicSpecification`: заголовки разделов фиксированы в коде рендерера, содержимое берётся из
`specs/<slug>.json`. Отдельного текстового промпта на тему нет — поэтому добавление темы не требует новых
ресурсов промптов и правок Java (инструкция — `docs/grammar-topics-catalog.md`).
Правила `answerMustNotMatch` в запрос не попадают: это правило проверки результата, а не инструкция.

Чистота слоя защищена тестом `PromptLayersConsistencyTest`: в отрендеренном слое темы для каждой из 22
опубликованных тем нет названий типов, `JSON`, фигурных скобок и повторов общих правил Core.

## 5. Как подключается тип

Файл типа — единственный источник формата ответа. Схема разбора в `ExerciseTypeContract` обязана с ним
совпадать: тест `PromptTypeResourcesTest` разбирает JSON-пример из строки `Format:` каждого файла типа
контрактом этого типа и убеждается, что контракт другого типа его отвергает. Подробнее и пошаговая
инструкция «как добавить тип» — `docs/exercise-types.md`.

## 6. Порт LLM

Сборка запроса выполняется в `application`; провайдер получает готовые тексты.

```
GenerateExerciseUseCase → ExerciseDraftService → PromptAssembler → LlmRequest(system, user)
                                              → ExerciseLlmClient.complete(...) → LlmCompletion(text)
                                              → ExerciseTypeContract.parse / validateItem / validateSet → ExerciseDraft
```

`SpringAiExerciseLlmClient` — адаптер порта: `chatClient.prompt().system(…).user(…).call().chatResponse()`,
метрики `eta.llm.call`, расход токенов, транспортные ошибки (`reason=transport`). Адаптер не знает о каталоге,
типах и тарифах (`ExerciseLlmClientDependenciesTest`). Допущения Spring AI закреплены тестом
`SpringAiExerciseLlmClientTest` на настоящем `DefaultChatClient`:

- `.system(…)` на запросе **заменяет** `defaultSystem` из `AiConfig` — в промпте ровно одно system-сообщение;
- `responseEntity(Class)` не используется, поэтому в запрос не добавляется второе описание формата
  (единственный источник формата — файл типа) и ошибки разбора JSON не маскируются под транспортные;
- параметры шаблона (`.param`) не используются, поэтому фигурные скобки передаются дословно.

Ответ без содержимого адаптер возвращает как пустой текст; `ExerciseDraftService` отвергает его как
`invalid_response` (метрика `eta.llm.call.errors{reason=invalid_response}`).

## 7. Тесты

| Что | Тест |
|---|---|
| порядок слоёв, подстановки, 22 темы × 2 типа без плейсхолдеров и пустых секций, зажим уровня, словарь, «своя тема» | `PromptAssemblerTest`, `TopicSpecRendererTest` |
| непротиворечивость слоёв, обязательные инструкции | `PromptLayersConsistencyTest` |
| формат ответа в файле типа разбирается контрактом типа | `PromptTypeResourcesTest` |
| адаптер LLM: `.system()`, скобки, метрики, usage | `SpringAiExerciseLlmClientTest` |
| устаревшие ресурсы и классы удалены | `PromptFragmentsRemovedTest` |
