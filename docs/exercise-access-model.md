# Модель доступа FREE / PREMIUM к грамматическим темам

Документ описывает, кто и когда может генерировать упражнение по теме каталога (issue #166, PR-2).
Платёжная система не реализована: тарифный план выдаётся вручную (см. раздел «Как выдать PREMIUM»),
подписки и оплата — отдельная задача монетизации (#110).

## 1. Три независимых понятия

Понятия не смешиваются ни в данных, ни в коде:

| Понятие | Где живёт | Значения | Кто читает |
|---|---|---|---|
| Видимость темы: `published ∧ enabled` | индекс каталога `grammar-topics.json` (лист) | bool × bool | `GrammarTopicCatalog` (дерево, поиск, `findSelectable`) |
| Уровень доступа темы `accessTier` | индекс каталога (лист) | `FREE` \| `PREMIUM` | `TopicAccessPolicy`, отметки 💎 в боте |
| Тарифный план преподавателя | колонка `teacher.subscription_plan` | `FREE` \| `PREMIUM` (+ администратор ⇒ `PREMIUM`) | `FindSubscriptionPlan` → `TopicAccessPolicy` |

Видимость ортогональна доступу: недоступная (скрытая, неизвестная, раздел) тема отвергается **для любого
плана**, включая `PREMIUM` и администратора, ошибкой `TopicUnavailableException` (вид
`ExerciseGenerationException`). Недоступность по плану — отдельная `TopicAccessDeniedException` (не вид
`ExerciseGenerationException`).

## 2. Правило

`TopicAccessPolicy` (модуль `exercise`, `application.access`) — единственное место правила:

| План преподавателя | Доступные `accessTier` |
|---|---|
| `FREE` | `FREE` |
| `PREMIUM` | `FREE`, `PREMIUM` |

- Администратор (`teacher.admin = TRUE`) имеет эффективный план `PREMIUM`.
- «Своя тема» требует tier из настройки `eta.exercise.access.custom-topic-tier` (по умолчанию `PREMIUM`:
  иначе paywall обходится вводом названия платной темы). Значение `FREE` открывает «Свою тему» бесплатным
  преподавателям; значение вне `FREE`/`PREMIUM` — ошибка старта приложения. Настройку можно переопределить без правки
  кода переменной окружения `ETA_EXERCISE_ACCESS_CUSTOMTOPICTIER` (правила relaxed binding Spring Boot).
- Порядок проверки в `requireAccess`: **сначала доступность темы, затем план**.
- Смена плана в БД действует на следующем же вызове, без перезапуска.

Бесплатные темы (опубликованные, `accessTier = FREE`):

- `present-simple`
- `past-simple`

**PREMIUM — опубликованные платные темы:**

- `present-continuous`
- `present-perfect`
- `future-simple`
- `be-going-to`
- `countable-uncountable-nouns`
- `comparative-adjectives`
- `indefinite-article`
- `modal-obligation`
- `first-conditional`
- `second-conditional`
- `past-continuous`
- `past-perfect`
- `superlative-adjectives`
- `adverbs-of-frequency`
- `definite-article`
- `some-any`
- `modal-ability`
- `modal-advice`
- `there-is-there-are`
- `zero-conditional`

Остальные темы каталога (135) — PREMIUM-заготовки (`published=false`): они не показываются и недоступны никому.
Перечни закреплены автотестом `DocumentationCatalogFactsTest` (сверка с каталогом).

## 3. Где проверяется доступ

Решение принимает один компонент; Telegram-слой только отображает результат.

| # | Где | Что делает | Роль |
|---|---|---|---|
| 1 | Дерево и поиск тем (`TopicFlowSupport` → `TopicSelectionView`) | `TopicAccess.availableTiers` один раз на рендер → 💎 на платных листьях и на кнопке «✍️ Своя тема» | UX, не защита |
| 2 | Нажатие темы (`topic:`), «✍️ Своя тема» (`topicself`), «🗂️ Использовать тему каталога» (`topiccatalog:`) | скрытая тема → «тема недоступна»; платная без доступа → `Messages.PREMIUM_REQUIRED`; состояние и контекст чата не меняются, LLM-валидация «своей темы» не запускается | UX, экономит LLM-вызов |
| 3 | Кнопки генерации (`exdone`, `excont`) и ввод замечания (`AWAITING_EXERCISE_REMARK`) | `requireAccess` **до** `rateLimitSupport.allowed`; отказ → сообщение + сброс в `STUDENT_OPTIONS`, квота `generate` не списана; ловит устаревшую тему в контексте чата | UX, квота |
| 4 | `GenerateExerciseUseCase.execute` | `TopicAccess.requireAccess(teacherId, topic)` до `findWords`, LLM и записи, на каждом вызове (в т. ч. регенерация) | **авторитетная защита** |
| — | Чтение готового упражнения (PDF, интерактивная ссылка, проверка ответов) | проверок нет — tier проверяется только при генерации | — |

Побочные эффекты отказа: LLM не вызван, `Exercise` не создан, повторения слов не начислены, счётчик
`eta.exercise.generation` не изменён, квота `generate` не списана. Отказ по плану учитывается отдельным
счётчиком `eta.exercise.access.denied{tier}`.

Сообщение о платном доступе — только текст (без кнопки; кнопка «💳 Подписки» маршрутизируется лишь в состоянии
`ACCOUNT` и появится вместе с монетизацией): «💎 Эта тема доступна в платном тарифе…» с указанием пути
«👤 Личный кабинет» → «💳 Подписки». Тексты — в `Messages`, значок — `Buttons.PREMIUM_MARK` (`Glyphs.PREMIUM`); отметка ставится `Buttons.premiumMarked(label)` в префиксе и переживает `ViewUtils.truncateButtonLabel` (64 байта UTF-8).

## 4. Как расширить тарифы

Новый план (например, `PRO`):

1. добавить константу в `SubscriptionPlan` (`teacher.api.teacher`);
2. добавить строку в карту `TopicAccessPolicy.DEFAULT_TIERS_BY_PLAN` — конструктор политики проверяет, что у
   каждого значения enum есть строка, иначе приложение не стартует;
3. при необходимости добавить tier в `AccessTier`.

Генератор, каталог и Telegram-обработчики не меняются. Лимиты вида «N генераций в день» — второй метод
политики, вызываемый тем же use case. Колонка `subscription_plan` без CHECK-ограничения, DDL не нужен;
неизвестное значение в БД читается как `FREE` с WARN в журнале (fail-safe).

## 5. Как выдать PREMIUM

План меняется только вручную, прямым SQL (админ-команды в боте нет). Агрегат `Teacher` колонку не пишет, поэтому
выдача не откатывается ни одним последующим сохранением карточки преподавателя.

```sql
-- по идентификатору преподавателя
UPDATE teacher SET subscription_plan = 'PREMIUM' WHERE id = '<uuid преподавателя>';

-- по Telegram chatId
UPDATE teacher SET subscription_plan = 'PREMIUM'
WHERE id = (SELECT teacher_id FROM teacher_identifier
            WHERE identifier_type = 'TELEGRAM' AND identifier_value = '<chatId>');

-- вернуть бесплатный план
UPDATE teacher SET subscription_plan = 'FREE' WHERE id = '<uuid преподавателя>';

-- проверка
SELECT id, name, admin, subscription_plan FROM teacher ORDER BY name;
```

Порядок выката: миграция `V14__teacher_subscription_plan.sql` ставит **всем** существующим преподавателям
`FREE`; колонка `subscription_plan` появляется только после применения V14 при первом старте нового
релиза, поэтому список пилотных преподавателей, которым нужен платный доступ, получает `PREMIUM` одним
запросом **сразу после применения V14** и до объявления релиза пилотам (иначе им будут доступны только две
бесплатные темы и закрыта «Своя тема»). Администраторы получают `PREMIUM` автоматически.

## 6. Тесты и документы

- Правило: `TopicAccessPolicyTest` (матрица план × tier × каталожная/своя тема × настройка), use case —
  `GenerateExerciseUseCaseTest`, `TopicAccessIntegrationTest` (реальный PostgreSQL: смена плана SQL без
  перезапуска, admin, готовое упражнение у FREE-учителя остаётся открываемым).
- Хранение плана: `FlywayV14MigrationTest`, `TeacherSubscriptionPlanIntegrationTest`,
  `TeacherJpaMapperTest`.
- Telegram: `TopicFlowAccessTest`, `TopicSelectionViewTest`, `exercise-generation.feature` (пять путей:
  бесплатная тема, платная тема у FREE, отметки, платная тема у PREMIUM, «Своя тема» у FREE).
- Модули: `docs/modules/teacher.md`, `docs/modules/exercise.md`, `docs/modules/chatbot.md`; каталог тем —
  `docs/grammar-topics-catalog.md`.
