# Типы упражнений

> Issue #166 (PR-3), расширение issue #103. Поддерживаются пять типов: **Gap Fill**
> (`FILL_IN_THE_BLANK`), **Multiple Choice** (`MULTIPLE_CHOICE`), **Matching** (`MATCHING`),
> **Sentence transformation** (`SENTENCE_TRANSFORMATION`) и **Open cloze** (`OPEN_CLOZE`).
> Имена значений хранятся в БД (`exercise.exercise_type`) и в контексте чата —
> не переименовывать (каждое ≤ 32 символов). Сборка запроса к LLM —
> `docs/exercise-prompt-architecture.md`; общий поток — `docs/exercise-generation-flow.md`.

Для **новой генерации в MVP v1.0.0** утверждены Gap Fill с подсказкой, Multiple Choice и Matching ([граница релиза](mvp-scope.md#актуализация-границы-релиза-186)). Ниже описаны все пять реализованных контрактов. Ограничение новой генерации и совместимость ранее созданных заданий — отдельная задача [#188](https://github.com/ex-senla/english-tutor-ai-agent/issues/188).

## 1. Что такое тип

Тип описывается в двух местах.

1. `ExerciseType` (`exercise.api.exercise`) — **представление** типа, нужное нескольким модулям:
   - `label()` — название для бейджа в PDF, на интерактивной странице и в ревью;
   - `studentDirections()` — инструкция ученику;
   - `answerFormat()` — `AnswerFormat.WRITE_IN` (ученик пишет ответ: строка в PDF, текстовое поле на
     странице) или `AnswerFormat.SELECT_OPTION` (варианты A–D в PDF, radio-кнопки на странице);
   - `usesLlm()` — генерируется ли тип через LLM (`false` только у `MATCHING`: детерминированная
     сборка из данных словаря, без грамматической темы, без LLM-метрик и без квоты `GENERATE`).
   Шаблоны `exercise.html`, `answers.html`, `interactive-page.html` не сравнивают имена типов: модуль
   `generator` передаёт им метку, инструкцию, признак формата ответа и (при наличии) тему.
   Шаблоны скрывают бейдж темы при пустой теме (`th:if="${topic != null and !topic.isEmpty()}"`).
2. `ExerciseTypeContract` (`exercise.application.type`) — **поведение** типа: файл правил для промпта
   (для LLM-типов), разбор ответа LLM, структурная проверка, текстовая сводка, детерминированная сборка
   из словаря (для детерминированного типа) и контрактные признаки для валидатора: `usesLlm()`,
   `promptResource()` (`Optional`), `validatesSentenceShape()`, `validatesCefrLength()`,
   `levelBasisSentence(...)`, `composeDeterministic(...)`. Реестр `ExerciseTypeContracts` при старте
   проверяет, что у каждого значения `ExerciseType` ровно один контракт; реестр `PromptResources`
   грузит файл правил только у контрактов с непустым `promptResource()`.

## 2. Контракты пяти типов

| | **Gap Fill** | **Multiple Choice** | **Open cloze** | **Sentence transformation** | **Matching** |
|---|---|---|---|---|---|
| Значение `ExerciseType` | `FILL_IN_THE_BLANK` | `MULTIPLE_CHOICE` | `OPEN_CLOZE` | `SENTENCE_TRANSFORMATION` | `MATCHING` |
| Метка | Fill in the blank | Multiple choice | Open cloze | Sentence transformation | Matching |
| `AnswerFormat` | `WRITE_IN` | `SELECT_OPTION` | `WRITE_IN` | `WRITE_IN` | `SELECT_OPTION` |
| `usesLlm()` | true | true | true | true | **false** |
| Файл правил | `gap-fill.txt` | `multiple-choice.txt` | `open-cloze.txt` | `sentence-transformation.txt` | нет (`Optional.empty()`) |
| Схема ответа LLM | `{"items":[{"sentence","answer"}]}` | `{"items":[{"sentence","options":[4],"answer"}]}` | `{"items":[{"sentence","answer"}]}` | `{"items":[{"sentence","answer"}]}` | не применяется (детерминированная сборка) |
| Тема / доступ | тема каталога или «своя тема»; `TopicAccess` FREE/PREMIUM | как Gap Fill | как Gap Fill | как Gap Fill | `NoTopic` (без темы и тематики); `TopicAccess` не читает план и каталог |
| Пропуск | один `___` | один `___` | ровно один `___` | **запрещён** (`TYPE_MISMATCH`) | нет |
| Подсказка/скобки | лемма `___ (go)` обязательна для знаменательного ответа | запрещена | **любые скобки запрещены** (`HINT_FORBIDDEN`) | — | — |
| Варианты | нет | ровно 4 | нет (`TYPE_MISMATCH`) | нет (`TYPE_MISMATCH`) | пул первых переводов выбранных слов (общий для всех пунктов) |
| Ответ | один канонический, ≤ 4 слов, без `/`, ` or `, скобок, `___` | точный текст одного варианта | один канонический, ≤ 3 слов, без альтернатив | полное предложение ≥ 2 слов, без альтернатив | первый перевод слова; `options` — пул переводов |
| Особое правило | подсказка-лемма | 4 варианта, неэквивалентность, выравнивание позиций | ответ ≤ 3 слов | CEFR-длина по тексту после первого `:` (`levelBasisSentence`) | минимум 4 пары; исключения; детерминированный шаффл и де-коллизия |
| Число пунктов | `sentence-count` | `sentence-count` | `sentence-count` | `sentence-count` | равно числу участвующих пар (≥ 4), `sentence-count` не применяется |
| PDF ученика | предложение + линия для письма | предложение + варианты A–D | предложение + линия для письма | задание и предложение + линия для письма | слово + `A) перевод`…; бейдж темы отсутствует |
| Интерактив | `<input type="text">` на месте `___` | `<input type="radio">` × 4 | `<input type="text">` на месте `___` | `<input type="text">` после текста пункта (даже без `___`) | `<input type="radio">` × N (пул переводов), без раскрытия верного ответа |
| «📝 Замечание» на ревью | да | да | да | да | **нет** (только «✅ Одобрить») |

Различие типов — не только наличие поля `options`: у LLM-типов разные файлы правил и структурные правила,
у детерминированного `MATCHING` нет файла правил и LLM-пути, а пункты строятся из словаря ученика
(`composeDeterministic`).

### Детерминированный тип Matching

`MatchingContract.composeDeterministic(Set<WordData>)` (issue #103, design D7):

- отбрасывает слова без значения или без первого перевода; исключает слова с дублирующимся
  (нормализованным) значением и **все** слова с эквивалентным первым переводом (сравнение через
  `AnswerNormalizer.equivalenceKey`, с раскрытием стяжений);
- при числе пар меньше 4 бросает `InsufficientMatchingPairsException` (наследник
  `ExerciseGenerationException`, поля `availablePairs`/`requiredPairs`); бот перехватывает его до общего
  исключения генерации и показывает `MATCHING_NOT_ENOUGH_PAIRS`, сохраняя выбор слов и контекст;
- сортирует пары детерминированно, перемешивает пул первых переводов seed'ом от стабильного хэша набора и
  де-коллизирует его так, чтобы верный перевод не оказался на позиции пункта; наружу отдаётся неизменяемый
  общий пул (`List.copyOf`);
- пункт — `CandidateItem(слово, пул, первый перевод)`; число пунктов равно числу пар, жёсткого максимума нет.

### Проверки и коды

`ExerciseTypeContract.parse` снимает markdown-ограждения и обрамляющий текст (берётся JSON-объект от первой `{`
до последней `}`), BOM, разбирает `items` и приводит пункты к нейтральному `CandidateItem`. Не-JSON, корень не
объект, `items` не массив, поле не той формы — `LlmResponseFormatException`.

`validateItem(item, itemIndex)` и `validateSet(items)` — правила типа; общие проверки (число пунктов,
обязательные поля, дубликаты, форма предложения, длина по CEFR, правила темы) выполняет
`ExerciseValidator`. Он спрашивает у контракта `validatesSentenceShape()`/`validatesCefrLength()`
(у `MatchingContract` оба `false`) и считает длину по `levelBasisSentence(...)` (у
`SentenceTransformationContract` — по тексту после первого `:`); ветвлений по значениям `ExerciseType`
нет. Новые коды нарушений не вводятся (полный перечень — `docs/exercise-validation.md`).

При нарушении `ExerciseDraftService` повторяет запрос (до `eta.exercise.generation.max-attempts`, см.
`docs/exercise-validation.md`), передавая нарушения в блок «предыдущая попытка отклонена»; после исчерпания
попыток бросает `ExerciseGenerationException`, упражнение не сохраняется. Невалидный формат ответа
учитывается метрикой `eta.llm.call.errors{reason=invalid_response}`, нарушения правил —
`reason=validation_failed`. Для детерминированного типа LLM-метрики не пишутся.

### Текстовая сводка

`ExerciseTypeContract.renderContent` формирует `Exercise.content`: `N. предложение`, для вариантов — строки
`A) …`. Старые упражнения (без подсказки-леммы, MC в прежнем формате) читаются, проверяются и
рендерятся без миграции данных — формат хранения пунктов (`ExerciseItem(sentence, options, correctAnswer)`) не менялся.

## 3. Оценка форматов упражнений

Оценка 1–5 (5 — лучше всего; для «сложность AI-генерации» 5 = проще всего).

| Формат | Педагогическая ценность | Применимость к темам | Автопроверка | Сложность AI-генерации | PDF | Интерактив | Вывод |
|---|---|---|---|---|---|---|---|
| **Gap Fill** | 4 (активное воспроизведение формы) | 5 | 4 (точное совпадение с учётом стяжений) | 4 | 5 | 5 | **MVP** |
| **Multiple Choice** | 3 (распознавание, дешёвая обратная связь) | 5 | 5 | 4 | 5 | 5 | **MVP** |
| **Open cloze** | 5 (активное воспроизведение без подсказки) | 5 | 4 (единственный ответ ≤ 3 слов) | 4 | 5 | 5 | **реализовано (#103)** |
| **Sentence Transformation** | 5 (глубокая обработка конструкции) | 4 | 2 (много верных вариантов) | 2 | 4 | 3 | **реализовано (#103)** |
| **Matching** | 2 (лексический, не грамматический) | 2 | 5 | 4 | 4 | 4 | **MVP**; детерминированно, без LLM |
| Word Order | 3 | 2 (порядок слов, вопросы) | 4 | 4 | 3 | 4 (drag&drop) | backlog |
| Error Correction | 4 (прямо на типичных ошибках темы) | 4 | 2 | 3 | 4 | 3 | backlog — первый кандидат |
| Translation | 4 | 3 | 1 (неоднозначно) | 3 | 5 | 2 | backlog |
| Sentence Completion | 4 | 3 | 1–2 (открытый ответ) | 3 | 5 | 2 | backlog |

## 4. Как добавить тип упражнения

Общий поток (`GenerateExerciseUseCase`, `ExerciseDraftComposer`), каталог тем и политика доступа **не
меняются**: это закреплено тестом `ExtensibilityCanaryTest` (фикстурные LLM- и детерминированный контракты
проходят всю генерацию) и `ExerciseTypeBranchingGuardTest` (ветвления по конкретным типам разрешены только в
описании типа, контрактах, `ExerciseDraftComposer`-независимом диспетчере и UI выбора типа/подписи в ревью).

1. **Описание типа.** Добавьте константу в `ExerciseType` с меткой, инструкцией ученику, `AnswerFormat` и
   признаком `usesLlm`. Если формат ответа один из существующих (`WRITE_IN`, `SELECT_OPTION`), шаблоны PDF и
   интерактивной страницы менять не нужно; новый формат ответа потребует правок `exercise.html`,
   `interactive-page.html`. Колонка хранения — `exercise_type VARCHAR(32)`, миграция не нужна, если имя ≤ 32
   символов. Для детерминированного типа (без темы) используйте `NoTopic` и `topic_kind='none'`.
2. **Файл правил типа (LLM-тип).** Создайте `src/main/resources/exercise/prompts/types/<тип>.txt` по образцу
   `gap-fill.txt`: назначение типа, правила пункта и **ровно одну строку** `Format: {JSON-пример}`. Не повторяйте
   правила Core (`core.txt`), не упоминайте грамматические темы и названия других типов. У детерминированного
   типа файла правил нет — `promptResource()` возвращает `Optional.empty()`.
3. **Контракт.** Реализуйте `ExerciseTypeContract` (`type()`, `promptResource()`/`parse` для LLM-типа или
   `usesLlm() = false` + `composeDeterministic(...)` для детерминированного; `validateItem`, `validateSet`,
   при необходимости `renderContent`, признаки `validatesSentenceShape()`/`validatesCefrLength()`/
   `levelBasisSentence(...)`; общий разбор — `CandidateItemParser`) и зарегистрируйте бин
   `ExerciseTypeContract` в `ExerciseModuleConfig` — реестр подхватит его автоматически. Без контракта
   приложение не стартует.
4. **UI выбора типа в боте.** Добавьте кнопку и callback (`ExerciseView`, `Callbacks`, `Messages`), сопоставление
   callback → тип в `ExerciseCbAwaitingExerciseTypeTransition` и подпись в `ExerciseReviewView`; добавлять переходы
   `StateMachine` не нужно. Для детерминированного типа там же выбирается ветка `usesLlm()` (пропуск темы и
   тематики, отсутствие квоты `GENERATE` и кнопки «📝 Замечание»). Эти файлы — единственные в chatbot, которым
   разрешено называть конкретные типы (список — в `ExerciseTypeBranchingGuardTest`).
5. **Тесты.** Тест контракта по образцу `GapFillContractTest`/`MatchingContractTest` (образец принимается,
   нарушение каждого правила отвергается, `parse` на ограждениях и мусоре, `renderContent`); добавьте контракт в
   `PromptTypeResourcesTest`, `PromptLayersConsistencyTest` и `ExerciseLlmFixtures` (валидный ответ на N пунктов
   для E2E-stub'ов); проверьте PDF и интерактивную страницу (`ThymeleafPdfRendererTest`,
   `ThymeleafInteractivePageRendererTest`).
6. **Проверка.** `./mvnw test -Dtest='*Contract*Test,Prompt*Test,ExerciseTypeBranchingGuardTest,ExtensibilityCanaryTest'`
   и полный `./mvnw verify`.
