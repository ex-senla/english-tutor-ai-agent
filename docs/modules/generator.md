# Generator

Модуль рендеринга: превращает сгенерированные упражнения и словарь ученика в PDF-документы,
а также рендерит HTML-страницы интерактивных упражнений. Не содержит бизнес-логики
упражнений/словаря — только presentation-рендеринг по данным из других модулей.

## Составляющие

### Value-типы и команды (`api/document`)

- `PdfDocument(String fileName, byte[] content)` — нейтральный PDF-документ (имя файла +
  содержимое); конструктор проверяет non-null полей.
- `ExercisePdfDocument(String fileName, byte[] content)` — PDF-документ упражнения (лист
  ученика либо лист ответов учителя).
- `ExercisePdfBundle(ExercisePdfDocument exercise, ExercisePdfDocument answers)` — пара PDF:
  лист ученика + лист ответов учителя.
- `GenerateExercisePdfCommand(ExerciseDto exercise, List<WordProjection> vocabularyWords,
  String studentName, String cefrLevel)` — команда генерации PDF упражнения; принимает
  `ExerciseDto` (`exercise :: exercise`), словарь-проекции `WordProjection`
  (`dictionary :: word`) и данные ученика.
- `GenerateDictionaryPdfCommand(String studentName, String cefrLevel,
  List<WordProjection> words)` — команда генерации PDF словаря.
- `GenerateProgressPdfCommand(String studentName, String cefrLevel, String periodToken,
  String periodLabel, String periodRange, Instant generatedAt, ProgressDynamicsData dynamics,
  List<ProgressWordItem> learnedWords, List<ProgressLessonItem> lessons)` — нейтральная команда
  PDF-отчёта о прогрессе ученика (#104) без зависимостей от `student`/`chatbot`; вложенные
  `ProgressDynamicsData`, `ProgressWordItem`, `ProgressLessonItem`.
- `PdfRenderException` — исключение рендера; наследник `DomainException` (`shared :: shared`).

### Доменный порт (`domain/document`)

- `ExercisePdfRenderer.render(String templateName, Map<String, Object> model)` — рендерит
  Thymeleaf-шаблон в байты PDF; общий шов для use cases рендера PDF.

## API (публичные интерфейсы)

Named interface `document` (`api/document`):

| Интерфейс | Метод | Возвращает |
|-----------|-------|-----------|
| `GenerateExercisePdf` | `execute(GenerateExercisePdfCommand)` | `ExercisePdfBundle` |
| `GenerateDictionaryPdf` | `execute(GenerateDictionaryPdfCommand)` | `PdfDocument` |
| `GenerateProgressPdf` | `execute(GenerateProgressPdfCommand)` | `PdfDocument` |

## Use Cases (Application)

### GenerateExercisePdfUseCase
Реализует `GenerateExercisePdf`: рендерит два PDF — лист ученика (`exercise`) и лист ответов
учителя (`answers`). Определяет реально использованные слова упражнения по критерию
whole-word-совпадения значения слова в `item.sentence()` или `item.options()` (без учёта
регистра, `Pattern.quote` + `\b`) — единый критерий с `exercise.GenerateExerciseUseCase`.
Данные типа упражнения (метка для бейджа, инструкция ученику, признак строки для письма — по
`ExerciseType.answerFormat()`) кладутся в модель шаблонов ключами `typeLabel`, `studentDirections`, `writeIn`:
шаблоны `exercise.html` и `answers.html` не сравнивают имена типов, а новый тип с существующим форматом
ответа не требует правок шаблонов (`docs/exercise-types.md`). Для типа без грамматической темы
(`MATCHING`, `NoTopic`) `displayTopic` даёт пустую строку: бейдж темы в шаблонах скрывается
(`th:if="${topic != null and !topic.isEmpty()}"`), сегмент темы в имени файла отсутствует, имя остаётся
детерминированным (вид документа, уровень, имя ученика, метка времени). Блок «Used vocabulary» содержит
слова словаря, вошедшие в пункты (для `MATCHING` — слова, вошедшие в пары; исключённые из пар слова
остаются в `exercise_word_info`, но в блок не выводятся).
Строит `ExercisePdfBundle`. Имя файла собирается детерминированно по шаблону
`<kind>[_<topic>][_<cefr>][_<student>]_<utc-timestamp>.pdf` через `PdfFileNames` (санитизация
не-буквенно-цифровых символов, UTC-timestamp по инъектированному `Clock`).

### GenerateDictionaryPdfUseCase
Реализует `GenerateDictionaryPdf`: группирует слова по статусам (`NEW`/`IN_PROGRESS`/`LEARNED`)
и внутри статуса по частям речи, формирует сводку и секции и рендерит `PdfDocument` из
шаблона `dictionary`. Имя файла — `dictionary[_<student>][_<cefr>]_<utc-timestamp>.pdf`.

### GenerateProgressPdfUseCase (issue #104)
Реализует `GenerateProgressPdf`: рендерит шаблон `progress` с русскими подписями — титул (имя,
CEFR, период и диапазон, дата формирования), сводка динамики с «было → стало», «Выучено за
период» (слово — переводы — часть речи), «Уроки за период» (дата `dd.MM.yyyy`, длительность,
число слов и список слов урока), явные тексты пустого состояния. Имя файла —
`progress[_<student>][_<periodToken>]_<utc-timestamp>.pdf` (`periodToken` = `7d`/`30d`/`all`).
Ошибка рендера (включая неожиданное RuntimeException рендерера) → `PdfRenderException`.
PDF пересчитывается на момент нажатия кнопки (`from` из периода в контексте, `to = now`), поэтому
цифры PDF могут отличаться от ранее показанного экрана при событиях между рендерами (F10).
LLM/квоты не затрагиваются.

Оба use case инъектируют `Clock` и порт `ExercisePdfRenderer`; `GenerateExercisePdfUseCase`
дополнительно инъектирует `ExerciseTopics` (`exercise :: exercise`, для `displayTopic(...)`
в модели и в имени файла). Инфраструктурный адаптер выбирается конфигурацией.

## Зависимости

```java
@ApplicationModule(allowedDependencies = {
    "exercise :: exercise",
    "exercise :: interactive",
    "dictionary :: word",
    "shared :: shared"
})
```

Входящая граница: `chatbot → generator :: document` (экспорт PDF упражнения/словаря в чат).

## Инфраструктура

### ThymeleafPdfRenderer (`infrastructure/pdf`)
Адаптер доменного порта `ExercisePdfRenderer`: Thymeleaf (`SpringTemplateEngine`,
`ClassLoaderTemplateResolver`, префикс `/generator/templates/`, суффикс `.html`) +
OpenHTMLtoPDF (`PdfRendererBuilder`) рендерят HTML в PDF; встраивает шрифт
`/generator/fonts/DejaVuSans.ttf`. Ошибки рендера оборачиваются в `PdfRenderException`.
Бин собирается в `GeneratorModuleConfig`.

### ThymeleafInteractivePageRenderer (`infrastructure/html`)
`@Component`, реализует порт `InteractivePageRenderer` из `exercise :: interactive`:
рендерит HTML-страницы решения (`interactive-page`), результата (`interactive-result`) и
служебные страницы «ссылка недействительна» (`link-invalid`) и «время истекло»
(`time-expired`). Бейдж и инструкция берутся из `ExerciseType` (`ExerciseSolvePageModel.exerciseType`); тип
поля ввода — по `AnswerFormat`: `WRITE_IN` — текстовое поле на месте `___`, а если пропуска в тексте нет
(пункт Sentence transformation) — поле `answer<i>` добавляется после текста пункта; `SELECT_OPTION` —
radio-кнопки со всеми вариантами пункта (для `MATCHING` — пул переводов, верный ответ в разметке не
раскрывается). Бейдж темы при пустой теме (`topic` пуст) не выводится.

## Ресурсы

Корень ресурсов: `src/main/resources/generator/`.

- Шаблоны `generator/templates/*.html` (8 файлов): `exercise`, `answers`, `dictionary`,
  `progress`, `interactive-page`, `interactive-result`, `link-invalid`, `time-expired`.
- Шрифт: `generator/fonts/DejaVuSans.ttf`.
