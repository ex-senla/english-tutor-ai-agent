# Типы упражнений

> Issue #166, PR-3. В MVP два типа: **Gap Fill** (`FILL_IN_THE_BLANK`) и **Multiple Choice**
> (`MULTIPLE_CHOICE`). Имена значений хранятся в БД (`exercise.exercise_type`) и в контексте чата —
> не переименовывать. Сборка запроса к LLM — `docs/exercise-prompt-architecture.md`; общий поток —
> `docs/exercise-generation-flow.md`.

## 1. Что такое тип

Тип описывается в двух местах.

1. `ExerciseType` (`exercise.api.exercise`) — **представление** типа, нужное нескольким модулям:
   - `label()` — название для бейджа в PDF и на интерактивной странице («Fill in the blank»,
     «Multiple choice»);
   - `studentDirections()` — инструкция ученику;
   - `answerFormat()` — `AnswerFormat.WRITE_IN` (ученик пишет ответ: строка в PDF, текстовое поле на
     странице) или `AnswerFormat.SELECT_OPTION` (варианты A–D в PDF, radio-кнопки на странице).
   Шаблоны `exercise.html`, `answers.html`, `interactive-page.html` не сравнивают имена типов: модуль
   `generator` передаёт им метку, инструкцию и признак формата ответа.
2. `ExerciseTypeContract` (`exercise.application.type`) — **поведение** типа: файл правил для промпта,
   разбор ответа LLM, структурная проверка, текстовая сводка. Реестр `ExerciseTypeContracts` при старте
   проверяет, что у каждого значения `ExerciseType` ровно один контракт.

## 2. Контракты двух типов

| | **Gap Fill** | **Multiple Choice** |
|---|---|---|
| Что тренирует | активное воспроизведение формы (*production*) | распознавание и различение формы среди типичных ошибок (*recognition*) |
| Схема ответа LLM | `{"items":[{"sentence","answer"}]}` | `{"items":[{"sentence","options":[4],"answer"}]}` |
| В `ExerciseItem` | `options = []`, `correctAnswer = answer` | `options` — 4 варианта, `correctAnswer = answer` |
| Пропуск | один `___` | один `___` |
| Подсказка | если ответ содержит изменяемую форму знаменательного слова — начальная форма в скобках сразу после пропуска: `She ___ (go) to work.`; для служебных слов (вспомогательные глаголы, артикли, предлоги) не нужна | **запрещена** — выдаёт ответ |
| Ответ | один канонический, без альтернатив, `/` и `or` | точный текст одного из вариантов |
| Варианты | нет | ровно 4, одного стиля, различных по смыслу; неверные — типичные ошибки темы |
| PDF ученика | предложение + линия для письма | предложение + варианты A–D, без линии |
| PDF ответов | `№. ответ` | `№. ответ` |
| Интерактив | `<input type="text">` | `<input type="radio">` × 4 |
| `AnswerFormat` | `WRITE_IN` | `SELECT_OPTION` |

Различие типов — не только наличие поля `options`: у них разные файлы правил (`gap-fill.txt`,
`multiple-choice.txt`), разные схемы ответа и разные структурные правила.

### Что проверяется сейчас

`ExerciseTypeContract.parse` снимает markdown-ограждения и обрамляющий текст (берётся JSON-объект от первой `{`
до последней `}`), BOM, разбирает `items` и приводит пункты к нейтральному `CandidateItem`. Не-JSON, корень не
объект, `items` не массив, поле не той формы — `LlmResponseFormatException`.

`validateItem(item, itemIndex)` и `validateSet(items)` — правила типа; общие проверки (число пунктов,
дубликаты, длина предложений, подсказка-лемма и правила темы) выполняет `ExerciseValidator`. Структурные
правила типа:

- ответ содержит хотя бы один пункт, у каждого непустые `sentence` и `answer`;
- Gap Fill: поля `options` нет (непустые варианты — нарушение);
- Multiple Choice: ровно 4 непустых варианта и ответ точно совпадает с одним из них.

При нарушении `ExerciseDraftService` повторяет запрос (до `eta.exercise.generation.max-attempts`, см.
`docs/exercise-validation.md`), передавая нарушения в блок «предыдущая попытка отклонена»; после исчерпания
попыток бросает `ExerciseGenerationException`, упражнение не сохраняется. Невалидный формат ответа
учитывается метрикой `eta.llm.call.errors{reason=invalid_response}`, нарушения правил —
`reason=validation_failed`.

### Текстовая сводка

`ExerciseTypeContract.renderContent` формирует `Exercise.content`: `N. предложение`, для вариантов — строки
`A) …` … `D) …`. Старые упражнения (без подсказки-леммы, MC в прежнем формате) читаются, проверяются и
рендерятся без миграции данных — формат хранения пунктов (`ExerciseItem(sentence, options, correctAnswer)`) не менялся.

## 3. Оценка форматов упражнений

Оценка 1–5 (5 — лучше всего; для «сложность AI-генерации» 5 = проще всего).

| Формат | Педагогическая ценность | Применимость к темам | Автопроверка | Сложность AI-генерации | PDF | Интерактив | Вывод |
|---|---|---|---|---|---|---|---|
| **Gap Fill** | 4 (активное воспроизведение формы) | 5 | 4 (точное совпадение с учётом стяжений) | 4 | 5 | 5 | **MVP** |
| **Multiple Choice** | 3 (распознавание, дешёвая обратная связь) | 5 | 5 | 4 | 5 | 5 | **MVP** |
| Sentence Transformation | 5 (глубокая обработка конструкции) | 4 | 2 (много верных вариантов) | 2 | 4 | 3 | backlog (#103) |
| Word Order | 3 | 2 (порядок слов, вопросы) | 4 | 4 | 3 | 4 (drag&drop) | backlog |
| Error Correction | 4 (прямо на типичных ошибках темы) | 4 | 2 | 3 | 4 | 3 | backlog — первый кандидат |
| Matching | 2 (лексический, не грамматический) | 2 | 5 | 4 | 4 | 4 | backlog (#103) |
| Translation | 4 | 3 | 1 (неоднозначно) | 3 | 5 | 2 | backlog |
| Sentence Completion | 4 | 3 | 1–2 (открытый ответ) | 3 | 5 | 2 | backlog (open cloze, #103) |

**Решение.** В MVP остаются два формата — единственные с надёжной детерминированной автопроверкой при
разумной сложности генерации; они покрывают две разные когнитивные задачи: *production* (Gap Fill) и
*recognition* (Multiple Choice). Первый кандидат на добавление — Error Correction: он использует типичные
ошибки темы из спецификации, но требует иной модели проверки (несколько допустимых исправлений).

## 4. Как добавить тип упражнения

Общий поток (`GenerateExerciseUseCase`), каталог тем и политика доступа **не меняются**: это закреплено
тестом `ExtensibilityCanaryTest` (фикстурный контракт проходит всю генерацию) и `ExerciseTypeBranchingGuardTest`
(ветвления по конкретным типам разрешены только в описании типа, контрактах и UI выбора типа).

1. **Описание типа.** Добавьте константу в `ExerciseType` с меткой, инструкцией ученику и `AnswerFormat`.
   Если формат ответа один из существующих (`WRITE_IN`, `SELECT_OPTION`), шаблоны PDF и интерактивной
   страницы менять не нужно; новый формат ответа потребует правок `exercise.html`, `interactive-page.html`.
   Колонка хранения — `exercise_type VARCHAR(32)`, миграция не нужна, если имя ≤ 32 символов.
2. **Файл правил типа.** Создайте `src/main/resources/exercise/prompts/types/<тип>.txt` по образцу
   `gap-fill.txt`: назначение типа, правила пункта и **ровно одну строку** `Format: {JSON-пример}`. Не повторяйте
   правила Core (`core.txt`) и не упоминайте тему.
3. **Контракт.** Реализуйте `ExerciseTypeContract` (`type()`, `promptResource()`, `parse`, `validateItem`, `validateSet`,
   при необходимости `renderContent`; общий разбор — `CandidateItemParser`) и зарегистрируйте бин
   `ExerciseTypeContract` в `ExerciseModuleConfig` — реестр подхватит его автоматически. Без контракта
   приложение не стартует.
4. **UI выбора типа в боте.** Добавьте кнопку и callback (`ExerciseView`, `Callbacks`, `Messages`), сопоставление
   callback → тип в `ExerciseCbAwaitingExerciseTypeTransition` и подпись в `ExerciseReviewView`; добавлять переходы
   `StateMachine` не нужно. Эти файлы — единственные в chatbot, которым разрешено называть конкретные типы
   (список — в `ExerciseTypeBranchingGuardTest`).
5. **Тесты.** Тест контракта по образцу `GapFillContractTest` (образец принимается, нарушение каждого правила
   отвергается, `parse` на ограждениях и мусоре, `renderContent`); добавьте контракт в списки
   `PromptTypeResourcesTest` и `ExerciseLlmFixtures` (валидный ответ на N пунктов для E2E-stub'ов);
   проверьте PDF и интерактивную страницу (`ThymeleafPdfRendererTest`, `ThymeleafInteractivePageRendererTest`).
6. **Проверка.** `./mvnw test -Dtest='*Contract*Test,Prompt*Test,ExerciseTypeBranchingGuardTest,ExtensibilityCanaryTest'`
   и полный `./mvnw verify`.
