# Student

Два отдельных агрегата: Student и Lesson, связанные по `studentId`.

## Составляющие

### Student (@AggregateRoot)
- `id` (@Identity), `name`, `dictionaryId` (@Association), `deleted` (boolean, default `false`).
- Не знает про Teacher.
- Статическая фабрика: `Student.create(id, dictionaryId, name)` (создаёт живого ученика, флаг `deleted` — `false`).
- Доменные операции: `changeLevel(...)`, `markDeleted()` (идемпотентная установка `deleted = true`).

### Lesson (@Entity, отдельный агрегат)
- `id` (@Identity), `studentId` (@Association), `name`, `wordInfoIds` (@Association Set<WordId>).
- `status`: ACTIVE / ENDED.
- `startedAt`, `endedAt` (Instant).
- Статическая фабрика: `Lesson.start(id, studentId, name)`.
- Методы: `addWord(WordId)`, `end()`.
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
  слов урока (`lesson_word_info` / `JOIN FETCH wordInfoIds`).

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

## Зависимости
```java
@ApplicationModule(allowedDependencies = {
    "dictionary :: dictionary", "dictionary :: wordInfo"
})
```

## Инфраструктура
- Persistence (`infrastructure.persistence`, JPA/PostgreSQL): `StudentJpa` + `LessonJpa`
  (`wordInfoIds` — `@ElementCollection` → `lesson_word_info`), `StudentDataRepository` (Spring Data:
  `findByIdAndDeletedFalse`, `findByIdInAndDeletedFalse`, `findByIdInAndDeletedFalseAndNameContainingIgnoreCase`,
  `existsByIdInAndDeletedFalseAndNameIgnoreCase`),
  `LessonDataRepository` (`JOIN FETCH wordInfoIds`, derived `existsByStudentIdAndStatus`,
  JPQL-проекция `findActiveSummariesByStudentIds` по набору `student_id` и статусу `ACTIVE` с
  `ORDER BY startedAt ASC`; внутренний persistence-record `ActiveLessonProjection` маппится в
  api-record `ActiveLessonSummary` в `JpaLessonRepository` и в домен не протекает), мапперы
  `StudentJpaMapper`/`LessonJpaMapper` и адаптеры `JpaStudentRepository`/`JpaLessonRepository`.
- `StudentRepository.findById` возвращает только неудалённых (`findByIdAndDeletedFalse`);
  `findByIdIncludingDeleted` — осознанный доступ к удалённому агрегату (идемпотентное удаление,
  round-trip персистентности).
- Миграция V6: partial unique index `uq_lesson_student_active` на `lesson(student_id) WHERE status='ACTIVE'`.

## Оптимистическая блокировка и диффинг (issue #71)

- `StudentJpa` и `LessonJpa` имеют `@Version version` (V5).
- Retry (3 × 50 мс) у `ChangeStudentLevelUseCase`, `DeleteStudentUseCase`,
  `AddWordToLessonUseCase`, `EndLessonUseCase` (оркестратор + `@Transactional`-attempt).
- `LessonJpaMapper.sync` диффит `wordInfoIds` (минимальный diff вместо clear+addAll).
