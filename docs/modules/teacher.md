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

### Тарифный план (`subscription_plan`, issue #166, PR-2)
- `SubscriptionPlan` (`teacher.api.teacher`): `FREE` | `PREMIUM`; `parse(String)` — неизвестное, пустое и
  `null` значение даёт `FREE` с WARN (в журнал пишется только значение колонки, без персональных данных).
- Хранение — колонка `teacher.subscription_plan VARCHAR(16) NOT NULL DEFAULT 'FREE'` (Flyway
  `V14__teacher_subscription_plan.sql`, без CHECK: новый план не требует DDL). Агрегат `Teacher` **не
  меняется**: в `TeacherJpa` колонка — `String subscriptionPlan` с
  `@Column(insertable = false, updatable = false)`, `TeacherJpaMapper.sync` её не пишет (как `admin`), поэтому
  ручная выдача `PREMIUM` SQL не откатывается ни одним последующим `save` агрегата (`completeOnboarding`,
  `addStudent`, …). Строка, а не `@Enumerated`: неизвестное значение (`'PRO'`) не ломает загрузку агрегата.
- `FindSubscriptionPlanService` читает лёгкую проекцию `TeacherPlanRow(id, admin, subscriptionPlan)`
  (`TeacherRepository.findSubscription` → `TeacherSubscription.effectivePlan()`): один запрос, не зависит
  от числа учеников; смена плана действует без перезапуска.
- Выдача `PREMIUM` вручную (до монетизации #110, админ-команды в боте нет):

```sql
-- один преподаватель
UPDATE teacher SET subscription_plan = 'PREMIUM' WHERE id = '<uuid преподавателя>';
-- по Telegram chatId
UPDATE teacher SET subscription_plan = 'PREMIUM'
WHERE id = (SELECT teacher_id FROM teacher_identifier
            WHERE identifier_type = 'TELEGRAM' AND identifier_value = '<chatId>');
-- вернуть бесплатный план
UPDATE teacher SET subscription_plan = 'FREE' WHERE id = '<uuid преподавателя>';
```
  Администратор (`admin = TRUE`) получает эффективный план `PREMIUM` независимо от колонки.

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
| `FindSubscriptionPlan` | `SubscriptionPlan execute(TeacherId)` — эффективный тарифный план (admin ⇒ `PREMIUM`), один SQL-запрос; `TeacherNotFoundException` |
| `TeacherDirectory` | `findById(TeacherId)`, `findAll()`, `findByIds(Set<TeacherId>)`, `findTelegramChatId(TeacherId)`, `findAllTelegramChats()`, `getStudentIds(TeacherId)` — лёгкие read-проекции без загрузки коллекций (без N+1) |

`FindTeacher.getStudentIds(chatId)` и `findByTelegramChatId(chatId)` разрешают `TeacherId` скалярным
запросом по `teacher_identifier` (без загрузки агрегата `Teacher` с коллекциями); `getStudentIds` затем
читает ID учеников нативным скаляром по `teacher_student`.

`TeacherDirectory.findAllTelegramChats()` (#148) возвращает `List<TeacherTelegramChat(TeacherId,
long chatId, boolean admin)>` — все строки `teacher_identifier` с `identifier_type = TELEGRAM`
одним JPQL-запросом с проекцией `TeacherChatRow(UUID, String, boolean)` и `ORDER BY t.id`
(без N+1). Контракт: возвращаются только строки с валидным числовым `chatId`; строка с
нечисловым значением пропускается с WARN-логом (в сообщении только `teacherId`, без значения
идентификатора), остальные возвращаются, метод не бросает — одна повреждённая строка не отменяет
старт-сверку меню остальных чатов (design D6).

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
| `FindSubscriptionPlanService` | ✅ |

## Зависимости
```java
@ApplicationModule(allowedDependencies = {
    "dictionary :: dictionary", "dictionary :: word", "student :: student", "student :: lesson", "shared :: shared"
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
  `findInfosByIds` (один `IN`-запрос по набору `TeacherId`), `findIdByIdentifier` (скалярный
  `teacher_identifier.teacher_id`) и `findAllTelegramChats` (один JPQL с join `teacher_identifier`
  по `TELEGRAM`, проекция `TeacherChatRow`, `ORDER BY t.id`). `TeacherDirectory.findById` использует
  точечную проекцию, `TeacherDirectory.findByIds` возвращает `Map<TeacherId, TeacherInfo>` одним
  `IN`-запросом. `JpaTeacherRepository.findAllTelegramChats()` парсит `chatId` построчно
  (`Long.parseLong` в `try/catch NumberFormatException`): нечисловое значение → WARN с `teacherId`,
  строка пропускается, метод не бросает.

## Оптимистическая блокировка и диффинг (issue #71)

- `TeacherJpa` имеет `@Version version` (V5).
- Retry (3 × 50 мс) у `CompleteOnboardingUseCase` и `CreateStudentWithDictionaryUseCase`
  (оркестратор + `@Transactional`-attempt; attempt переносит всё тело, атомарный откат
  dictionary/student при конфликте teacher).
- `TeacherJpaMapper.sync` диффит `studentIds` (решение Q2, минимальный diff вместо clear+addAll).
