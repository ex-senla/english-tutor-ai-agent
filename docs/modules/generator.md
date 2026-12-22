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

## Use Cases (Application)

### GenerateExercisePdfUseCase
Реализует `GenerateExercisePdf`: рендерит два PDF — лист ученика (`exercise`) и лист ответов
учителя (`answers`). Определяет реально использованные слова упражнения по критерию
whole-word-совпадения значения слова в `item.sentence()` или `item.options()` (без учёта
регистра, `Pattern.quote` + `\b`) — единый критерий с `exercise.GenerateExerciseUseCase`.
Данные типа упражнения (метка для бейджа, инструкция ученику, признак строки для письма — по
`ExerciseType.answerFormat()`) кладутся в модель шаблонов ключами `typeLabel`, `studentDirections`, `writeIn`:
шаблоны `exercise.html` и `answers.html` не сравнивают имена типов, а новый тип с существующим форматом
ответа не требует правок шаблонов (`docs/exercise-types.md`).
Строит `ExercisePdfBundle`. Имя файла собирается детерминированно по шаблону
`<kind>[_<topic>][_<cefr>][_<student>]_<utc-timestamp>.pdf` через `PdfFileNames` (санитизация
не-буквенно-цифровых символов, UTC-timestamp по инъектированному `Clock`).

### GenerateDictionaryPdfUseCase
Реализует `GenerateDictionaryPdf`: группирует слова по статусам (`NEW`/`IN_PROGRESS`/`LEARNED`)
и внутри статуса по частям речи, формирует сводку и секции и рендерит `PdfDocument` из
шаблона `dictionary`. Имя файла — `dictionary[_<student>][_<cefr>]_<utc-timestamp>.pdf`.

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
поля ввода — по `AnswerFormat`: `WRITE_IN` — текстовое поле на месте `___`, `SELECT_OPTION` — radio-кнопки.

## Ресурсы

Корень ресурсов: `src/main/resources/generator/`.

- Шаблоны `generator/templates/*.html` (7 файлов): `exercise`, `answers`, `dictionary`,
  `interactive-page`, `interactive-result`, `link-invalid`, `time-expired`.
- Шрифт: `generator/fonts/DejaVuSans.ttf`.
