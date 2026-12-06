# Teacher

Учитель. Управляет учениками, ведёт уроки.

## Составляющие

### Teacher (@Entity)
- `id` (@Identity, TeacherId), `name`, `admin` (DB-managed), `onboardingCompleted` (domain-managed),
  `identifiers` (Identifiers), `studentIds` (@Association Set<StudentId>).
- Статические фабрики: `Teacher.create(id, name)` (admin=false, onboardingCompleted=false) и
  `Teacher.reconstitute(id, name, admin, onboardingCompleted)`.
- Методы: `addStudent(StudentId)`, `getStudentIds()` (unmodifiable set), `isAdmin()`,
  `completeOnboarding()` (выставляет `true`, идемпотентен), `isOnboardingCompleted()`.
  Мутатора флага `admin` нет — назначение роли только SQL; `onboardingCompleted` меняется только
  доменным методом `completeOnboarding()`.

### Identifiers (Value Object)
- Key-value хранилище идентификаторов преподавателя: `Map<IdentifierType, Object>`.
- Используется для связи Telegram chatId ↔ Teacher.
- Методы: `put(type, value)`, `get(type)`, `asMap()`.

### IdentifierType (Enum)
Типы идентификаторов (TELEGRAM_CHAT_ID и др.).

## API (публичные интерфейсы)

| Интерфейс | Метод |
|-----------|-------|
| `RegisterTeacher` | `TeacherId execute(RegisterTeacherCommand)` |
| `CompleteOnboarding` | `void execute(TeacherId)` |
| `CreateStudentWithDictionary` | `StudentId execute(CreateStudentWithDictionaryCommand)` |
| `FindTeacher` | `findByTelegramChatId(Long) → Optional<TeacherId>`<br>`getStudentIds(Long chatId) → Set<StudentId>` |
| `TeacherDirectory` | `findById(TeacherId)`, `findAll()`, `findByIds(Set<TeacherId>)`, `findTelegramChatId(TeacherId)`, `getStudentIds(TeacherId)` — лёгкие read-проекции без загрузки коллекций (без N+1) |

`FindTeacher.getStudentIds(chatId)` и `findByTelegramChatId(chatId)` разрешают `TeacherId` скалярным
запросом по `teacher_identifier` (без загрузки агрегата `Teacher` с коллекциями); `getStudentIds` затем
читает ID учеников нативным скаляром по `teacher_student`.

### RegisterTeacher
- Перед созданием преподавателя выполняет пред-чек `TeacherRepository.findByIdentifier(TELEGRAM, chatId)`;
  при найденном идентификаторе бросает узкое доменное исключение `TeacherAlreadyExistsException`
  (наследник `shared.DomainException`, пакет `teacher.api.teacher`), новый `Teacher` не сохраняется,
  demo-сидирование не запускается.
- Атомарно сохраняет пару `Teacher` + `teacher_identifier` в одной транзакции.
- Demo-сидирование выполняется после коммита регистрации через событие
  `TeacherRegisteredEvent` и слушателя `@TransactionalEventListener(AFTER_COMMIT)`; сбой сидирования
  перехватывается и логируется WARN, `execute` возвращает `TeacherId`.
- Окно гонки между пред-чеком и вставкой — известное ограничение: физическую уникальность
  гарантирует только индекс `uq_teacher_identifier_value`, конфликт остаётся сырым
  `DataIntegrityViolationException` (без перевода в доменное исключение).

### CreateStudentWithDictionary
- Оркестрирует создание Student + Dictionary в одной транзакции:
  1. `CreateDictionary` → DictionaryId
  2. `CreateStudent` с этим DictionaryId
  3. `Teacher.addStudent(StudentId)`
- При отсутствии преподавателя по `teacherId` бросает `TeacherNotFoundException`
  (наследник `DomainException`, пакет `teacher.api.teacher`).

### CompleteOnboarding
- `CompleteOnboardingUseCase`: `findById` → «Teacher not found» (`TeacherNotFoundException`) →
  `completeOnboarding` → `save`.

## Use Cases (Application)

| Use Case | Статус |
|----------|--------|
| `RegisterTeacher` | ✅ |
| `CompleteOnboarding` | ✅ |
| `CreateStudentWithDictionary` | ✅ |
| `FindTeacherService` | ✅ |

## Зависимости
```java
@ApplicationModule(allowedDependencies = {
    "dictionary :: dictionary", "dictionary :: wordInfo", "student :: student", "student :: lesson"
})
```

## Демо-наполнение (тестовое)

`DemoStudentsSeeder` (в `application/demo`) после фиксации регистрации преподавателя создаёт демо-учеников
со словарями. Вызывается post-commit слушателем `TeacherRegisteredEventListener`
(`@TransactionalEventListener(AFTER_COMMIT)`), а не внутри транзакции регистрации; сбой сидирования
перехватывается и логируется WARN, не откатывая регистрацию. Управляется конфигурацией, по умолчанию выключено.

Конфигурация (`eta.demo-students.*` в `application.yaml`):
- `enabled` (default `false`) — включает/выключает наполнение;
- `student-count` (default `3`) — количество учеников;
- `min-words-per-student` (default `3`) и `max-words-per-student` (default `5`) — диапазон слов в словаре.

Демо-слова берутся из курируемого каталога `DemoWordCatalog`, который проходит валидацию
`WordInfoSpecifications`. Имена учеников — детерминированное базовое имя + порядковый суффикс.
Идемпотентность достигается пред-чеком `StudentQuery.existsByName` ДО `CreateStudentWithDictionary`:
существующее имя → WARN и пропуск ученика (без исключений).

Тип `PartOfSpeech` для наполнения словаря потребовал добавить зависимость `dictionary :: wordInfo`.

## Инфраструктура
- Persistence (`infrastructure.persistence`, JPA/PostgreSQL): `TeacherJpa` + `TeacherIdentifierJpa`
  (идентификаторы — отдельная таблица `teacher_identifier`, значение хранится строкой и конвертируется
  по `IdentifierType.getValueClass()`), `studentIds` — `@ElementCollection` → `teacher_student`;
  `TeacherDataRepository` (`findWithChildren`/`findByIdentifier` — `LEFT JOIN FETCH` коллекций),
  `TeacherJpaMapper` (diff-sync идентификаторов) и `JpaTeacherRepository`.
- Read-проекции: `findInfoById` (точечная конструкторная проекция `TeacherRow` по PK),
  `findInfosByIds` (один `IN`-запрос по набору `TeacherId`) и `findIdByIdentifier` (скалярный
  `teacher_identifier.teacher_id`). `TeacherDirectory.findById` использует точечную проекцию,
  `TeacherDirectory.findByIds` возвращает `Map<TeacherId, TeacherInfo>` одним `IN`-запросом.

## Оптимистическая блокировка и диффинг (issue #71)

- `TeacherJpa` имеет `@Version version` (V5).
- Retry (3 × 50 мс) у `CompleteOnboardingUseCase` и `CreateStudentWithDictionaryUseCase`
  (оркестратор + `@Transactional`-attempt; attempt переносит всё тело, атомарный откат
  dictionary/student при конфликте teacher).
- `TeacherJpaMapper.sync` диффит `studentIds` (решение Q2, минимальный diff вместо clear+addAll).
