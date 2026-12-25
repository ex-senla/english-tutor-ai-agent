# Student

Два отдельных агрегата: Student и Lesson, связанные по `studentId`.

## Составляющие

### Student (@AggregateRoot)
- `id` (@Identity), `name`, `dictionaryId` (@Association), `deleted` (boolean, default `false`).
- Не знает про Teacher.
- Статическая фабрика: `Student.create(id, dictionaryId, name)` (создаёт живого ученика, флаг `deleted` — `false`).
- Доменные операции: `changeLevel(...)`, `markDeleted()` (идемпотентная установка `deleted = true`).

### Lesson (@Entity, отдельный агрегат)
- `id` (@Identity), `studentId` (@Association), `name`, `wordInfoIds` (@Association, упорядоченный
  `List<WordInfoId>` в порядке добавления, issue #138).
- `status`: ACTIVE / ENDED.
- `startedAt`, `endedAt` (Instant).
- Статическая фабрика: `Lesson.start(id, studentId, name)`.
- Методы: `addWord(WordInfoId)` (дописывает слово в конец; повторное добавление уже
  присутствующего слова — идемпотентный no-op с сохранением первой позиции), `end()`,
  `getWordInfoIds()` (неизменяемый снимок `List.copyOf` в порядке добавления).
- `Lesson.restore(...)` принимает `List<WordInfoId>`, сохраняет переданный порядок и устраняет
  дубликаты по первому вхождению.
- Инварианты: нельзя добавить слово в ENDED, нельзя закончить ENDED.
- Связан со Student по `studentId` (не хранит ссылку на агрегат Student); управляется
  независимо через собственный `LessonRepository` и отдельные use cases. `@Entity`/`@Version`
  в `LessonJpa` — деталь персистентности, а не признак принадлежности агрегату Student.

### LessonStatus (Enum)
ACTIVE, ENDED

## API (публичные интерфейсы)

### Student
| Интерфейс | Метод |
|-----------|-------|
| `CreateStudent` | `StudentId execute(CreateStudentCommand)` |
| `DeleteStudent` | `void execute(DeleteStudentCommand)` |
| `StudentQuery` | `existsByName(query)`, `findByNameIn(query)`, `getDictionaryId(studentId)`, `findStudentsByIds(ids)`, `searchByNameFragment(query)`, `findStudentDetails(studentId)`, `getCefrLevel(studentId)` |
| `FindStudentProgress` | `Optional<StudentProgressReport> findReport(FindStudentProgressQuery)`<br>`Optional<LessonProgressDetails> findLesson(StudentId, LessonId)` |

### Lesson
| Интерфейс | Метод |
|-----------|-------|
| `StartLesson` | `LessonId execute(StartLessonCommand)` |
| `AddWordToLesson` | `void execute(AddWordToLessonCommand)` |
| `EndLesson` | `void execute(EndLessonCommand)` |
| `FindActiveLesson` | `Optional<LessonId> findByStudentId(StudentId)`<br>`boolean existsByStudentId(StudentId)`<br>`List<ActiveLessonSummary> findActiveByStudentIds(Set<StudentId>)` |

`ActiveLessonSummary(LessonId lessonId, StudentId studentId, Instant startedAt)` — лёгкая
проекция активного урока набора учеников (для восстановления урока из чат-бота), порядок
`startedAt ASC`.

- `FindActiveLessonService.findActiveByStudentIds`: пустой набор → `List.of()` без обращения к
  репозиторию (null-аргумент → `NullPointerException`); иначе делегирует
  `LessonRepository.findActiveSummariesByStudentIds` (метод доменного порта возвращает
  api-record `ActiveLessonSummary`).
- Выборка выполняется одним SQL-запросом (JPQL constructor-проекция `SELECT new …`), без загрузки
  слов урока (`lesson_word_info` / `JOIN FETCH words`).

Контрактные исключения (наследники `DomainException`) публикуются в api-пакетах:
`ActiveLessonAlreadyExistsException` (в `student.api.lesson`), `StudentNotFoundException`
(в `student.api.student`), `LessonNotFoundException` (в `student.api.lesson`), чтобы chatbot
мог отличать доменные ошибки от программных.

## Use Cases (Application)

| Use Case | Статус |
|----------|--------|
| `CreateStudent` | ✅ |
| `DeleteStudent` | ✅ |
| `StartLesson` | ✅ |
| `AddWordToLesson` | ✅ |
| `EndLesson` | ✅ |
| `FindActiveLessonService` | ✅ (в т.ч. `findActiveByStudentIds` — один SQL без слов урока) |
| `StudentQueryService` | ✅ |
| `ChangeStudentLevel` | ✅ |
| `StudentProgressQueryService` | ✅ (read-модель отчёта о прогрессе, без N+1) |

### StudentQueryService
- `searchByNameFragment(SearchStudentsQuery)` — ищет учеников по подстроке имени без учёта регистра среди заданного множества `studentIds` серверным derived-запросом `findByIdInAndDeletedFalseAndNameContainingIgnoreCase` (LIKE на стороне SQL), возвращает `List<StudentInfo>` в стабильном порядке (по имени, case-insensitive-сортировка в сервисе). Null/blank-фрагмент и пустой набор ID возвращают пустой список без SQL-запроса.
- `findStudentDetails` для признака активного урока использует exists-проверку `FindActiveLesson.existsByStudentId` (один `EXISTS` по `lesson`, без загрузки `Lesson` и `lesson_word_info`).
- Все read-методы (`findStudentsByIds`, `searchByNameFragment`, `findByNameIn`, `findStudentDetails`, `getCefrLevel`, `getDictionaryId`) исключают удалённых учеников за счёт контрактов репозитория (`findById` возвращает только неудалённых; `findAllActiveByIds` — один SELECT `id IN (...) AND deleted = false`). `existsByName` исключает удалённых на уровне `JpaStudentRepository.existsByNameInIds`.

### StartLesson
- `StartLessonUseCase` (одна `@Transactional`-транзакция): `studentRepository.findById` → «Student not found»
  (`StudentNotFoundException`) для несуществующего или удалённого ученика → проверка отсутствия
  ACTIVE-урока через `lessonRepository.findActiveByStudentId` (присутствует →
  `ActiveLessonAlreadyExistsException`) → `Lesson.start` + `save`.
- Вторая линия защиты инварианта «один ACTIVE-урок» — partial unique index V6:
  `CREATE UNIQUE INDEX uq_lesson_student_active ON lesson (student_id) WHERE status = 'ACTIVE'`;
  конкурентные вставки отклоняются на уровне СУБД.

### DeleteStudent
- `DeleteStudentUseCase`: `findByIdIncludingDeleted` → «Student not found» (`StudentNotFoundException`) → идемпотентный short-circuit `if (isDeleted) return` → проверка активного урока через `LessonRepository.findActiveByStudentId` (присутствует → `StudentDeletionNotAllowedException`) → `markDeleted()` → `save`.
- Повторное удаление — no-op; активный урок для уже удалённого ученика исключение не бросает.

### ChangeStudentLevel
- `ChangeStudentLevelAttempt`: `studentRepository.findById` (только неудалённые) → «Student not found»
  (`StudentNotFoundException`) для несуществующего или удалённого ученика → `changeLevel` → `save`. Дублирующей проверки
  `isDeleted` в use case нет — фильтрацию выполняет контракт репозитория.

### Read-модель отчёта о прогрессе (issue #104)
- `StudentProgressQueryService` (`@Transactional(readOnly = true)`) реализует порт
  `FindStudentProgress` из named interface `student`; DTO — `FindStudentProgressQuery`,
  `StudentProgressReport`, `ProgressDynamics`, `ProgressWord`, `ProgressLessonSummary`,
  `LessonProgressDetails` (все framework-free, в `student.api.student`).
- `findReport`: ученик (`StudentRepository.findById`, только неудалённые) → завершённые уроки
  периода одним запросом (`LessonRepository.findEndedByStudentId`: `ENDED`, `from ≤ started_at ≤ to`,
  `ORDER BY started_at DESC, id DESC`, слова урока по `position ASC`) → `FindWordProgress.findProgress`
  (добавлено/выучено за период, текущий срез и срез «было на начало периода»; для «Всё время»
  срез на начало не запрашивается) → один запрос `FindWords.findByDictionaryId` для текущих
  переводов/POS и фильтрации битых ссылок `lesson_word_info → word_info`. `wordCount` урока = число
  существующих слов словаря ученика; `ProgressLessonSummary.words` заполняется тем же запросом
  словаря (аддитивное расширение DTO D4, согласовано на G4) — для PDF-отчёта без N+1.
- `findLesson`: только `ENDED`-урок этого ученика одним запросом (`LessonRepository.findEndedByIdAndStudentId`),
  слова в порядке `position`, битые/чужие ссылки пропускаются (`FindWords.findByDictionaryIdAndWordIds`);
  для `ACTIVE`/чужого/несуществующего урока — `Optional.empty()`.
- Длительность урока — `Duration.between(startedAt, endedAt).toMinutes()` с клампом ≥ 0 и
  fallback `0` при `endedAt == null`. Сортировка уроков детерминирована (`startedAt DESC, lessonId DESC`).
- Число SQL-запросов константно относительно числа уроков и слов: `findReport` ≤ 8,
  детализация ≤ 3 (N+1-гард `StudentProgressNoNPlusOneTest`).

## Зависимости
```java
@ApplicationModule(allowedDependencies = {
    "dictionary :: dictionary", "dictionary :: wordInfo"
})
```

## Инфраструктура
- Persistence (`infrastructure.persistence`, JPA/PostgreSQL): `StudentJpa` + `LessonJpa`
  (`@OneToMany(mappedBy = "lesson", cascade = ALL, orphanRemoval = true)` + `@OrderBy("position ASC")`
  к `LessonWordJpa` — таблица `lesson_word_info`, PK `(lesson_id, word_info_id)`, неключевая
  колонка `position INT NOT NULL`, issue #138), `StudentDataRepository` (Spring Data:
  `findByIdAndDeletedFalse`, `findByIdInAndDeletedFalse`, `findByIdInAndDeletedFalseAndNameContainingIgnoreCase`,
  `existsByIdInAndDeletedFalseAndNameIgnoreCase`),
  `LessonDataRepository` (`findWithWords`/`findByStudentIdAndStatusWithWords` — `LEFT JOIN FETCH l.words`,
  derived `existsByStudentIdAndStatus`, JPQL-проекция `findActiveSummariesByStudentIds` по набору
  `student_id` и статусу `ACTIVE` с `ORDER BY startedAt ASC`; внутренний persistence-record
  `ActiveLessonProjection` маппится в api-record `ActiveLessonSummary` в `JpaLessonRepository` и в
  домен не протекает), мапперы `StudentJpaMapper`/`LessonJpaMapper` и адаптеры
  `JpaStudentRepository`/`JpaLessonRepository`.
- Слова урока (`LessonWordJpa` + `LessonWordId`, `@EmbeddedId`/`@MapsId`): идентичность строки —
  пара `(lesson_id, word_info_id)` (PK не меняется, дубль слова отклоняется PRIMARY KEY); порядок
  хранится в отдельной неключевой колонке `position` (в PK не входит, уникальность на уровне БД
  намеренно не закреплена). `LessonJpaMapper.toDomain` сортирует строки явно по `position`
  (не полагаясь на SQL-порядок) и передаёт `List<WordInfoId>` в `Lesson.restore`.
- `StudentRepository.findById` возвращает только неудалённых (`findByIdAndDeletedFalse`);
  `findByIdIncludingDeleted` — осознанный доступ к удалённому агрегату (идемпотентное удаление,
  round-trip персистентности).
- Миграция V6: partial unique index `uq_lesson_student_active` на `lesson(student_id) WHERE status='ACTIVE'`.
- Миграция V13 (`V13__lesson_word_position.sql`, issue #138): `ALTER TABLE lesson_word_info ADD COLUMN
  position INT` → детерминированный бэкфилл (`ROW_NUMBER() OVER (PARTITION BY lesson_id ORDER BY
  lower(word_value) ASC NULLS LAST, word_value ASC NULLS LAST, word_info_id ASC) - 1` через
  `LEFT JOIN word_info`) → `ALTER COLUMN position SET NOT NULL` (без `DEFAULT`). Исходный порядок
  добавления слов для уроков, начатых до V13, никогда не хранился и не восстанавливается — для
  них задаётся детерминированный алфавитный порядок (не регрессия); битые ссылки (слово
  отсутствует в `word_info`) получают позиции в конце по `word_info_id`.

## Оптимистическая блокировка и диффинг (issue #71)

- `StudentJpa` и `LessonJpa` имеют `@Version version` (V5).
- Retry (3 × 50 мс) у `ChangeStudentLevelUseCase`, `DeleteStudentUseCase`,
  `AddWordToLessonUseCase`, `EndLessonUseCase` (оркестратор + `@Transactional`-attempt).
- `LessonJpaMapper.sync` диффит слова урока порядок-независимо и минимально (без clear+addAll):
  `removeIf` только отсутствующих в домене, вставка только новых `LessonWordJpa` и выравнивание
  `position` до `0..n−1` (UPDATE только изменившихся строк; неизменное сохранение — 0 DML по
  `lesson_word_info`). Перестановка слов меняет только `position` и не конфликтует с PK.
- `JpaLessonRepository.save` для существующего урока после `mapper.sync` вызывает
  `entityManager.lock(entity, LockModeType.OPTIMISTIC_FORCE_INCREMENT)` (симметрично
  `JpaDictionaryRepository`), если скаляры корня не изменились: слова урока — inverse
  `@OneToMany`, мутация дочерней коллекции не пачкает корень, поэтому версия корня
  инкрементируется принудительно, чтобы retry-обёртки `AddWordToLesson`/`EndLesson` ловили
  конфликт конкурентного изменения слов. При изменённых скалярах корня (например, `end()`) версию
  инкрементирует dirty-checking Hibernate, чтобы она росла ровно на 1 (без двойного инкремента).
