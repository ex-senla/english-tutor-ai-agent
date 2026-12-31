# Chatbot State Machine

## Состояния

| Состояние | Назначение |
|-----------|------------|
| `INITIAL` | Пользователь открыл бота, но не зарегистрирован |
| `AWAITING_REGISTRATION_NAME` | Ожидание имени учителя |
| `ACTIVE` | Зарегистрирован. Экран главного меню — сообщение с непустой inline-клавиатурой (без reply-клавиатуры): блок активных уроков учителя чата (строки «▶ Идёт урок: <имя>» и пары «▶ Продолжить · <имя>» / «🏁 Завершить · <имя>», до 10 уроков + «…и ещё N») выше двух рядов быстрых кнопок `[👥 Мои студенты, ➕ Новый студент]` / `[🔍 Найти ученика, 👤 Личный кабинет]`; меню — отслеживаемое активное inline-меню (#131). Навигация также доступна через нативное Telegram-меню команд |
| `AWAITING_STUDENT_NAME` | Ожидание имени нового ученика |
| `AWAITING_STUDENT_LEVEL` | Выбор CEFR-уровня нового ученика |
| `STUDENTS_LIST` | Inline-кнопки со списком учеников |
| `STUDENT_OPTIONS` | Меню действий для выбранного ученика; кнопка запуска урока (`action:startlesson`) подписана «▶ Продолжить урок» при активном уроке выбранного ученика, иначе «▶ Начать урок» (#153) |
| `STUDENT_DETAILS` | Карточка ученика |
| `AWAITING_STUDENT_LEVEL_CHANGE` | Выбор нового CEFR-уровня ученика |
| `AWAITING_STUDENT_DELETE` | Подтверждение удаления ученика: только `studentdelok:<UUID>` текущего открытия в активном меню; старая кнопка (включая `studentdelok` без токена) отклоняется без смены выбора или меню (#209) |
| `IN_LESSON` | Активный урок, режим ввода слов |
| `AWAITING_POS` | Ручное меню выбора части речи (fallback) |
| `AWAITING_TRANSLATION_CHOICE` | Экран подтверждения/выбора перевода |
| `AWAITING_MANUAL_TRANSLATION` | Ручной ввод переводов |
| `AWAITING_DEDUP` | Дубль слова: выбор «обновить переводы / пропустить» |
| `STUDENT_SEARCH` | Поиск ученика по фрагменту имени |
| `AWAITING_EXERCISE_TYPE` | Выбор типа упражнения |
| `AWAITING_EXERCISE_TOPIC` | Экран выбора грамматической темы (дерево/поиск): заголовок корня «🗂️ Выберите грамматическую тему:», узла — «🗂️ <путь>:» + «Выберите подтему:» |
| `AWAITING_CUSTOM_TOPIC` | Ввод «✍️ Своя тема» |
| `AWAITING_EXERCISE_TOPIC_CONFIRM` | Подтверждение LLM-валидированной «Своей темы» |
| `AWAITING_EXERCISE_THEMATIC_TOPIC` | Ввод тематической темы (свободный текст / «⏭ Пропустить») |
| `AWAITING_EXERCISE_WORD_SELECTION` | Шаг выбора слов для упражнения |
| `EXERCISE_REVIEW` | Экран ревью сгенерированного упражнения («✅ Одобрить» / «📝 Замечание» / «👍 Хорошо» / «👎 Плохо») |
| `AWAITING_EXERCISE_REMARK` | Ввод замечания для регенерации упражнения |
| `STUDENT_DICTIONARY` | Меню «Словарь» ученика (открывается из `STUDENT_OPTIONS`; «🔙 Назад» и `/cancel` возвращают в `STUDENT_OPTIONS`) |
| `STUDENT_REVIEW` | Экран «к повторению сегодня» (issue #102): список due-слов с пагинацией, «🎯 Повторить сейчас», «🔙 Назад»; при 0 due-слов — «✅ На сегодня всё повторено» и только «🔙 Назад». Открывается кнопкой `🔔 К повторению сегодня (N)` (`review:open`) из `STUDENT_OPTIONS`; «🔙 Назад» и `/cancel` возвращают в `STUDENT_OPTIONS` |
| `STUDENT_PROGRESS` | Экран «Прогресс» ученика за период: имя, CEFR, пресеты `7d`/`30d`/`all` (дефолт «30 дней»), динамика и «Было → стало», выученные за период слова, история `ENDED`-уроков с пагинацией, «📄 PDF», «🔙 Назад»; открывается из `STUDENT_DETAILS` кнопкой «📈 Прогресс» (`progress`) |
| `STUDENT_PROGRESS_LESSON` | Детализация завершённого урока: дата, длительность и слова в порядке добавления; «🔙 Назад» (`prback`) возвращает в `STUDENT_PROGRESS` с тем же периодом и той же страницей |
| `ACCOUNT` | Личный кабинет учителя (профиль, поддержка, подписки, справка) |
| `SUPPORT` | Режим поддержки: текст уходит в диалог учителя с поддержкой |
| `ADMIN_MENU` | Админ-панель: пункты «Учителя», «Обращения», «Качество упражнений» и возврат в меню |
| `ADMIN_TEACHERS` | Список всех учителей (для админа) |
| `ADMIN_TEACHER_STUDENTS` | Экран выбранного учителя: имена его учеников (только просмотр) + единственная кнопка «🔙 Назад» |
| `ADMIN_THREADS` | Список диалогов поддержки (для админа) |
| `ADMIN_THREAD_VIEW` | Просмотр диалога + ввод ответа администратора |
| `ADMIN_FEEDBACK` | Витрина «Качество упражнений» (read-only): последние 👎, агрегат 👍/👎 по темам и типам, кнопка «🔙 Назад» в меню админки |

## Флоу упражнения

На зарегистрированных продолжениях старой настройки Open cloze / Sentence transformation проверка типа
срабатывает до темы, `VALIDATE` и `GENERATE`: настройки удаляются, тот же ученик возвращается к выбору типа.
`/cancel` и `exselback` остаются обычными выходами. Снятые типы выдаются только из сохранённого ревью.

```
AWAITING_EXERCISE_TYPE
  ├─ exercise:<fillintheblank|multiplechoice> → AWAITING_EXERCISE_TOPIC (дерево каталога)
  ├─ exercise:<opencloze|sentencetransformation> → отказ + актуальное меню выбора
  └─ exercise:matching → EXERCISE_TOPIC=NoTopic, EXERCISE_THEMATIC_TOPIC удаляется → AWAITING_EXERCISE_WORD_SELECTION (тема и тематика пропускаются, issue #103)

AWAITING_EXERCISE_TOPIC
        ├─ topicnav:<slug> → дерево (спуск/назад)
        ├─ topicnav: (пустой payload) → корневой список тем («Назад» из корневого раздела)
        ├─ topic:<slug> (лист) → сохранить CatalogTopic(slug) → AWAITING_EXERCISE_THEMATIC_TOPIC
        ├─ topic:<раздел> (устаревшая кнопка «Выбрать эту тему») → навигация в раздел, состояние то же
        ├─ topic:<скрытая/неизвестная тема> → «Эта тема больше недоступна…» (TextResponse), состояние и контекст не меняются
        ├─ topic:<платная тема> при плане FREE → «💎 Эта тема доступна в платном тарифе…» (TextResponse), состояние и контекст не меняются; платные листья помечены 💎 в дереве и поиске
        ├─ topicsearch → экран «🔍 Поиск по темам» с кнопкой «🔙 Назад к списку тем» (→ topicnav:[<node>]); пустой ввод → тот же экран новым сообщением; непустой ввод → поиск по листьям всего видимого каталога
        ├─ topicself → AWAITING_CUSTOM_TOPIC (план FREE и tier «своей темы» PREMIUM → «💎 Эта тема доступна в платном тарифе…», состояние не меняется; кнопка помечена 💎)
        ├─ topicpg:prev|next → пагинация дерева/поиска
        └─ /cancel → STUDENT_OPTIONS

AWAITING_CUSTOM_TOPIC
  ├─ ввод текста → пре-проверки → LLM-валидация (ValidateCustomTopic)
  │     ├─ fail-open (validated=false / пустой вердикт / сбой адаптера) → CustomTopic(trimmed) → AWAITING_EXERCISE_THEMATIC_TOPIC
  │     ├─ исключение валидации (RuntimeException из ValidateCustomTopic) → fail-open → CustomTopic(trimmed) → AWAITING_EXERCISE_THEMATIC_TOPIC
  │     ├─ невалидно / valid=true без canonicalName → показать причину, снять ключи подтверждения, остаться
  │     ├─ валидно, slug есть → TOPIC_CANONICAL_NAME + TOPIC_MATCHED_SLUG → AWAITING_EXERCISE_TOPIC_CONFIRM (с кнопкой 🗂️)
  │     └─ валидно, slug нет (null/blank) → TOPIC_CANONICAL_NAME, topicMatchedSlug удаляется → AWAITING_EXERCISE_TOPIC_CONFIRM (без 🗂️)
  ├─ topicconfirm:back → AWAITING_EXERCISE_TOPIC
  └─ /cancel → STUDENT_OPTIONS

AWAITING_EXERCISE_TOPIC_CONFIRM
  ├─ topicconfirm:use → CustomTopic(canonicalName) → AWAITING_EXERCISE_THEMATIC_TOPIC
  ├─ topiccatalog:<slug> (видимый лист) → CatalogTopic(slug) → AWAITING_EXERCISE_THEMATIC_TOPIC
  ├─ topiccatalog:<скрытая/неизвестная тема> → «Эта тема больше недоступна…», состояние и контекст не меняются
  ├─ topiccatalog:<платная тема> при плане FREE → «💎 Эта тема доступна в платном тарифе…», состояние и контекст не меняются
  ├─ topicconfirm:reenter → AWAITING_CUSTOM_TOPIC
  ├─ topicconfirm:back → AWAITING_EXERCISE_TOPIC
  └─ /cancel → STUDENT_OPTIONS

AWAITING_EXERCISE_THEMATIC_TOPIC
  ├─ ввод текста → trim → пусто/длинно (>100): остаться с подсказкой
  │     └─ иначе: сохранить EXERCISE_THEMATIC_TOPIC → AWAITING_EXERCISE_WORD_SELECTION
  ├─ topicskip → (тематика не сохраняется) → AWAITING_EXERCISE_WORD_SELECTION
  └─ /cancel → STUDENT_OPTIONS

AWAITING_EXERCISE_WORD_SELECTION
  ├─ exword:<wordId> → toggle выбора слова; exfilter:<filter> → фильтр по статусу; expg:prev|next → пагинация (ряд «⬅️/➡️» под списком слов, над фильтрами; в тексте «Страница N/M» при ≥2 страниц)
  ├─ exdone/excont → генерация упражнения (GenerateExercise) → EXERCISE_REVIEW
  │     └─ сохранённая тема стала недоступной (скрыта после обновления каталога) → «Эта тема больше недоступна…» → STUDENT_OPTIONS, квота `generate` не списана
  │     └─ платная тема при плане FREE (устаревшая кнопка/смена плана) → «💎 Эта тема доступна в платном тарифе…» → STUDENT_OPTIONS, квота `generate` не списана
  │     ├─ Matching: без квоты; пустой exdone или старый excont оставляют выбор с подсказкой о 4 парах,
  │     │  0–3 пригодных пары после отсева → MATCHING_NOT_ENOUGH_PAIRS с числами; отметки сохраняются
  │     ├─ пустой exdone предупреждает о продолжении без слов только для LLM-типа
  │     └─ тип отсутствует → AWAITING_EXERCISE_TYPE, без квоты и подстановки
  ├─ exback → возврат к выбору слов; exselback → к опциям ученика
  └─ /cancel → STUDENT_OPTIONS

EXERCISE_REVIEW
  ├─ exreview:approve → публикация текущего ID + ссылка и два PDF, без генерации → STUDENT_OPTIONS
  ├─ exreview:remark → AWAITING_EXERCISE_REMARK (кнопка/подсказка только для доступных LLM-типов)
  │     └─ отказ по снятому типу до ввода или на вводе → то же ревью, без записи; если ID/строки нет → STUDENT_OPTIONS
  ├─ exreview:good → оценка GOOD (upsert, идемпотентно) + подтверждение; состояние/контекст и меню ревью не меняются
  ├─ exreview:bad → оценка BAD (upsert, идемпотентно) + подтверждение; состояние/контекст и меню ревью не меняются
  ├─ exreview:<неизвестный> → USE_BUTTONS_BELOW; состояние/контекст не меняются
  ├─ exreview:good|bad при отсутствии exerciseId в контексте → USE_BUTTONS_BELOW (use case не вызывается)
  └─ /cancel → STUDENT_OPTIONS

AWAITING_EXERCISE_REMARK
  ├─ ввод текста → регенерация с учётом замечания (GenerateExercise) → EXERCISE_REVIEW
  │     └─ сохранённая тема стала недоступной → «Эта тема больше недоступна…» → STUDENT_OPTIONS, квота не списана
  │     └─ платная тема при плане FREE → «💎 Эта тема доступна в платном тарифе…» → STUDENT_OPTIONS, квота не списана
  └─ /cancel → STUDENT_OPTIONS
```

## Флоу урока: старт, восстановление и завершение (issue #133)

```
STUDENT_OPTIONS  (подпись кнопки запуска урока: активный урок выбранного ученика есть →
                  «▶ Продолжить урок», иначе → «▶ Начать урок»; критерий — ActiveLessonSupport.activeLessonOf,
                  тот же, что и у обработчика нажатия; callback всегда action:startlesson, #153)
  └─ action:startlesson → активного урока ученика нет → StartLesson → IN_LESSON («▶ Урок начат: …»)
                           активный урок ученика есть → IN_LESSON того же урока («▶ Урок продолжен: …»)
                           поведение зависит от фактического состояния уроков, а не от подписи кнопки

Глобально (во всех не-INITIAL состояниях):
  ├─ /finishlesson | 🏁 Завершить урок → выбор цели:
  │     • в состояниях урока (IN_LESSON, AWAITING_POS, AWAITING_TRANSLATION_CHOICE,
  │       AWAITING_MANUAL_TRANSLATION, AWAITING_DEDUP) — активный урок выбранного ученика,
  │       если он среди активных уроков учителя чата;
  │     • иначе 0 активных уроков → «ℹ️ Нет активного урока» (состояние/контекст прежние),
  │       1 → завершить его, ≥2 → экран выбора «🏁 Завершить · <имя>» (состояние/контекст прежние);
  │     • AWAITING_REGISTRATION_NAME (чат без учителя) → «ℹ️ Нет активного урока», регистрация продолжается
  ├─ callback lesson:resume:<lessonId> → IN_LESSON (cleanup сообщения с кнопкой)
  ├─ callback lesson:finish:<lessonId> → STUDENT_OPTIONS ученика (итог LES-06, cleanup сообщения с кнопкой)
  └─ цель ищется только среди активных уроков учителя чата; иначе —
     «⚠️ Урок уже завершён или недоступен» без смены состояния и контекста

Завершение/возобновление сбрасывают ключи прерванного флоу (TEACHER_BOUND_KEYS ∪ ADMIN_SESSION_KEYS).
Ответы «Нет активного урока», «Урок уже завершён или недоступен» и экран выбора контекст и
состояние не меняют.
```

Команда `/start` из любого не-`INITIAL` состояния возвращает в `ACTIVE` с блоком активных уроков
учителя текущего Telegram-чата; урок при этом не завершается и не создаётся. `/start` удаляет
только ключи незавершённого слова (`WORD_FLOW_KEYS`). См. также `docs/modules/chatbot.md` (раздел
«Активный урок: восстановление и завершение»).

## Reply-клавиатура урока (issue #151)

Reply-клавиатура урока (единственная кнопка «🏁 Завершить урок», `LessonView.lessonKeyboard`)
активна ровно в пяти состояниях урока — `LessonStates.ALL`: `IN_LESSON`, `AWAITING_POS`,
`AWAITING_TRANSLATION_CHOICE`, `AWAITING_MANUAL_TRANSLATION`, `AWAITING_DEDUP`. Множество задано
явно в `chatbot.domain.chat.LessonStates` (не выводится из `ChatFlow`), им же пользуется
`FinishLessonTransition` для выбора цели завершения урока (#133).

Снятие reply-клавиатуры (шаг 7 конвейера, `EnglishTutorBot`) — одно решение
`ReplyKeyboardPolicy.shouldRemove(old, new)` (design D2); служебное сообщение «...» с
`ReplyKeyboardRemove` отправляется и сразу удаляется (fail-soft WARN) **не более одного раза за
апдейт**:

| Переход (`old → new`) | Снятие |
|---|---|
| `old != new` и выполнено хотя бы одно: `old` — состояние урока и `new` — не урок; `old == ACTIVE`; `new == ACTIVE` | да (одно служебное «...») |
| оба состояния — урок (`IN_LESSON ↔ AWAITING_*`, `AWAITING_* ↔ AWAITING_*`) | нет |
| без смены состояния (`old == new`, любая информационная реакция) | нет |
| `AWAITING_* → STUDENT_OPTIONS` (завершение кнопкой/`/finishlesson`/`lesson:finish:<id>`), `IN_LESSON → STUDENT_OPTIONS` | да |
| `AWAITING_* → ACTIVE` (`/start`), `IN_LESSON → ACTIVE` | да, ровно одно (не два) |
| `ACTIVE → любое не-ACTIVE` | да (существующее правило выхода из `ACTIVE`) |
| вход в `ACTIVE` из любого не-`ACTIVE` состояния (в т.ч. из подсостояний урока) | да, ровно одно |

Служебное «...» отправляется после удаления устаревших inline-сообщений и **до** доставки
основного ответа (сводка «🏁 Урок завершён» приходит после него).

**Видимое изменение поведения (Q1=A, G4 F1).** Раньше предикат снимал клавиатуру только при
выходе из `IN_LESSON` и при входе/выходе `ACTIVE`: при `IN_LESSON → AWAITING_*` (ввод слова)
отправлялось лишнее служебное «...», а при выходе из подсостояния в не-урок клавиатура не
снималась и оставалась на `STUDENT_OPTIONS` и далее. Теперь в подсостояниях урока клавиатура
остаётся видимой (кнопка «🏁 Завершить урок» в них активна с #133), при `IN_LESSON → AWAITING_*`
служебное «...» **не отправляется**, а при выходе из подсостояния в не-урок (завершение урока,
`/start` и любой другой выход) — **отправляется**. См. также `docs/modules/chatbot.md`, раздел
«Инфраструктура»; ручной кейс `LES-16`.

## Флоу добавления слова

```
IN_LESSON
  ├─ ввод слова → валидация (CheckWord) → one-shot POS+переводы (WordTranslator.suggestPosAndTranslations)
  │     ├─ успех → экран подтверждения (AWAITING_TRANSLATION_CHOICE)
  │     └─ сбой → AWAITING_POS (ручное меню из 4 кнопок)
  ├─ кнопка/команда «Завершить урок» → STUDENT_OPTIONS (глобальный FinishLessonTransition, см. выше)
  └─ /cancel → «Нет активного действия»

AWAITING_TRANSLATION_CHOICE
  ├─ translation:<i> → добавить слово → IN_LESSON
  │     └─ если слово уже есть (без учёта регистра) → AWAITING_DEDUP
  ├─ translation:own → AWAITING_MANUAL_TRANSLATION
  ├─ poschange → AWAITING_POS (меню 4 кнопок)
  └─ /cancel → IN_LESSON

AWAITING_POS
  ├─ pos:noun|verb|adjective|expression → translate(word, pos) → AWAITING_TRANSLATION_CHOICE / AWAITING_MANUAL_TRANSLATION
  └─ /cancel → IN_LESSON

AWAITING_DEDUP
  ├─ dedup:update → обновить переводы/часть речи существующего слова (UpdateWordInDictionary) → IN_LESSON
  ├─ dedup:skip → пропустить (без изменений) → IN_LESSON
  └─ /cancel → IN_LESSON
```

## Админ-панель: витрина «Качество упражнений» (issue #106)

```
ADMIN_MENU
  └─ adm:feedback (только администратор по свежим данным БД) → ADMIN_FEEDBACK
       ├─ последние 👎 (≤ 10, от новых к старым): тема (полный каталог / «своя тема» / slug вне каталога),
       │  тип, дата, exercise id; агрегат 👍/👎 и доля 👎 по темам и типам (top-10, сортировка порта)
       ├─ признак обрезки при totalBad > recentBad или > 10 строк агрегата либо превышении лимита 4096
       ├─ adm:back:menu → EditMessageText того же сообщения в ADMIN_MENU + очистка ADMIN_SESSION_KEYS
       ├─ /cancel → ADMIN_MENU + очистка ADMIN_SESSION_KEYS
       └─ прочие adm:* → ADMIN_FEEDBACK_HINT (состояние и контекст не меняются)
```

Раздел read-only: данные и `audit_log` не изменяются; при снятой роли администратора переход
отвечает `ADMIN_ACCESS_DENIED` без смены состояния.

## Флоу прогресса ученика (issue #104)

```
STUDENT_DETAILS
  └─ progress → STUDENT_PROGRESS (дефолт: пресет «30 дней», страница 0; EditMessageText того же сообщения)
       ├─ prperiod:<7d|30d|all> → перерисовка экрана прогресса (маркер на выбранном пресете, страница 0)
       ├─ prpg:<prev|next> → пагинация уроков (кламп страницы; «Страница N/M» при ≥2 страницах)
       ├─ prlesson:<lessonId> → STUDENT_PROGRESS_LESSON (ENDED-урок этого ученика, слова по position)
       │     └─ prback → STUDENT_PROGRESS с тем же периодом и той же страницей
       ├─ prpdf → SendDocument за выбранный период (отчёт пересчитывается на момент нажатия, to = now);
       │          состояние STUDENT_PROGRESS и активное inline-меню не меняются; PdfRenderException → ошибка
       └─ prback → STUDENT_DETAILS того же ученика (очистка progressPeriod/progressPage)
Неизвестный payload prperiod:*/prpg:* → USE_BUTTONS_BELOW без смены состояния/контекста;
prlesson:<malformed> → PROGRESS_LESSON_NOT_FOUND без смены состояния.
```

## Флоу повторения слов (issue #102)

- **Вход.** `STUDENT_OPTIONS` + callback `review:open` (`OpenCbStudentOptionsTransition`) →
  `STUDENT_REVIEW`, `REVIEW_PAGE = 0`, `EditMessageText` (активное меню редактируется на месте,
  #131). Кнопка `🔔 К повторению сегодня (N)` в меню ученика присутствует всегда (включая `N = 0`).
- **Экран.** При `N > 0` — постраничный список (`StudentReviewView.list`, размер страницы
  `eta.chatbot.pagination.page-size`, индикатор «Страница N/M» и ряд «⬅️/➡️» при ≥ 2 страницах,
  «🎯 Повторить сейчас» `review:now`, «🔙 Назад» `review:back`); при `N = 0` —
  `StudentReviewView.empty` («✅ На сегодня всё повторено», только «🔙 Назад»). Обе формы —
  `EditMessageText`; страница клампится к последней существующей.
- **«🎯 Повторить сейчас»** (`StartCbStudentReviewTransition`): свежее чтение `FindDueWords` →
  0 due-слов: остаёмся в `STUDENT_REVIEW` с пустым экраном (без квоты и генерации); иначе проверка
  допуска режима Gap Fill и квота
  `GENERATE` (отказ → сброс в `STUDENT_OPTIONS`, `LLM_RATE_LIMIT_EXCEEDED`); контекст
  `EXERCISE_TYPE = FILL_IN_THE_BLANK`, `EXERCISE_TOPIC = ReviewTopic.INSTANCE`, тематика
  удаляется, `WORD_SELECTION` = первые `N_max` (`eta.chatbot.review.max-words`, default 10) due-слов;
  `GenerateExercise` с `itemCount = 2 × dueCount` → `EXERCISE_REVIEW` (подпись «Тема: Повторение
  слов»); `ExerciseGenerationException` → сброс `EXERCISE_FLOW_KEYS` + `WORD_SELECTION_KEYS`,
  `STUDENT_OPTIONS` с сообщением об ошибке. Тема не проверяется `TopicAccess` (режим доступен
  FREE/PREMIUM/админу).
- **Ревью/замечание.** «✅ Одобрить» (`ApproveCbExerciseReviewTransition`) не меняется: ссылка + 2 PDF
  с подписью «Повторение слов»; «📝 Замечание» (`InputAwaitingExerciseRemarkTransition`) передаёт
  `itemCount = ReviewExerciseItemCount.forCommand(topic, wordIds)` (2 × dueCount по сохранённому
  `WORD_SELECTION`), поэтому регенерация при 1–2 due-словах сохраняет эффективное число пунктов
  `min(sentence-count, 2 × dueCount)`; квота — 1 `GENERATE` за действие.
- **Отмена/назад.** `CancelRule(STUDENT_REVIEW → STUDENT_OPTIONS, {REVIEW_PAGE})`; «🔙 Назад» также
  очищает `REVIEW_PAGE`. `DefaultResponsesConfig[STUDENT_REVIEW]` →
  `TextResponse(USE_BUTTONS_BELOW)`; неизвестный payload `review:*` в `STUDENT_REVIEW`/`STUDENT_OPTIONS`
  → `USE_BUTTONS_BELOW` без смены состояния и контекста (#151).
- **Эталоны:** 36 состояний (`MAIN` 21), 266 переходов, 36 записей `defaultResponses`.

## Команда `/cancel`

Правила отмены (цель → ключи для удаления):

| Состояние | Возврат | Удаляемые ключи |
|-----------|---------|-----------------|
| `AWAITING_REGISTRATION_NAME` | `INITIAL` | — |
| `AWAITING_STUDENT_NAME` | `ACTIVE` | `pendingStudentName` |
| `AWAITING_STUDENT_LEVEL` | `ACTIVE` | `pendingStudentName` |
| `AWAITING_STUDENT_LEVEL_CHANGE` | `STUDENT_DETAILS` | — |
| `AWAITING_STUDENT_DELETE` | `STUDENT_DETAILS` | `studentDeleteConfirmation` (автоматически при выходе из состояния) |
| `AWAITING_POS` | `IN_LESSON` | `wordValue` |
| `AWAITING_TRANSLATION_CHOICE` | `IN_LESSON` | `wordValue`, `wordPos`, `wordTranslations` |
| `AWAITING_MANUAL_TRANSLATION` | `IN_LESSON` | `wordValue`, `wordPos`, `wordTranslations` |
| `AWAITING_DEDUP` | `IN_LESSON` | `wordValue`, `wordPos`, `wordTranslations` |
| `STUDENT_SEARCH` | `ACTIVE` | — |
| `AWAITING_EXERCISE_TYPE` | `STUDENT_OPTIONS` | — |
| `AWAITING_EXERCISE_TOPIC` | `STUDENT_OPTIONS` | `exerciseType`, `topicSearchQuery`, `topicPage` |
| `AWAITING_CUSTOM_TOPIC` | `STUDENT_OPTIONS` | `exerciseType` |
| `AWAITING_EXERCISE_TOPIC_CONFIRM` | `STUDENT_OPTIONS` | `exerciseType`, `topicCanonicalName`, `topicMatchedSlug` |
| `AWAITING_EXERCISE_THEMATIC_TOPIC` | `STUDENT_OPTIONS` | `exerciseType`, `exerciseTopic`, `exerciseThematicTopic` |
| `AWAITING_EXERCISE_WORD_SELECTION` | `STUDENT_OPTIONS` | `exerciseType`, `exerciseTopic`, `exerciseThematicTopic`, `wordSelection`, `wordFilter`, `selectionPage` |
| `EXERCISE_REVIEW` | `STUDENT_OPTIONS` | `exerciseId`, `exerciseType`, `exerciseTopic`, `exerciseThematicTopic`, `wordSelection`, `wordFilter`, `selectionPage` |
| `AWAITING_EXERCISE_REMARK` | `STUDENT_OPTIONS` | `exerciseId`, `exerciseType`, `exerciseTopic`, `exerciseThematicTopic`, `wordSelection`, `wordFilter`, `selectionPage` |
| `STUDENT_DICTIONARY` | `STUDENT_OPTIONS` | `dictionaryPage` |
| `STUDENT_REVIEW` | `STUDENT_OPTIONS` | `reviewPage` |
| `STUDENT_PROGRESS` | `STUDENT_DETAILS` | `progressPeriod`, `progressPage` |
| `STUDENT_PROGRESS_LESSON` | `STUDENT_DETAILS` | `progressPeriod`, `progressPage` |
| `ACCOUNT` | `ACTIVE` | — |
| `SUPPORT` | `ACTIVE` | `supportThreadId` |
| `ADMIN_TEACHERS` | `ADMIN_MENU` | `adminSelectedTeacherId`, `adminSelectedTeacherName`, `supportThreadId` |
| `ADMIN_TEACHER_STUDENTS` | `ADMIN_MENU` | `adminSelectedTeacherId`, `adminSelectedTeacherName`, `supportThreadId` |
| `ADMIN_THREADS` | `ADMIN_MENU` | `adminSelectedTeacherId`, `adminSelectedTeacherName`, `supportThreadId` |
| `ADMIN_THREAD_VIEW` | `ADMIN_MENU` | `adminSelectedTeacherId`, `adminSelectedTeacherName`, `supportThreadId` |
| `ADMIN_MENU` | `ADMIN_MENU` | `adminSelectedTeacherId`, `adminSelectedTeacherName`, `supportThreadId` |
| `ADMIN_FEEDBACK` | `ADMIN_MENU` | `adminSelectedTeacherId`, `adminSelectedTeacherName`, `supportThreadId` |

Состояния `INITIAL`, `ACTIVE`, `STUDENTS_LIST`, `STUDENT_OPTIONS`, `STUDENT_DETAILS`, `IN_LESSON` —
no-op: «Нет активного действия для отмены», состояние и контекст не меняются (в том числе
`/cancel` в `ACTIVE` для администратора).

## Callback-префиксы

| Префикс | Payload | Назначение |
|---------|---------|-----------|
| `topicnav` | `slug` / пусто | навигация по дереву тем / «назад» (в т.ч. кнопка «🔙 Назад к списку тем» на экранах поиска); пустой payload — возврат к корневому списку |
| `topic` | `slug` | выбор темы (лист/не-лист/результат поиска); платная тема при плане FREE → сообщение о платном доступе без смены состояния (метка 💎 на кнопке) |
| `topicsearch` | — | вход в поиск темы (экран «🔍 Поиск по темам» с кнопкой «🔙 Назад к списку тем») |
| `topicself` | — | вход в «✍️ Своя тема» (при плане FREE — сообщение о платном доступе, состояние не меняется; кнопка помечена 💎) |
| `topicpg` | `prev`/`next` | пагинация дерева/поиска |
| `topicconfirm` | `use`/`reenter`/`back` | подтверждение/повтор/назад «Своей темы» |
| `topiccatalog` | `slug` | «🗂️ Использовать тему каталога» |
| `topicskip` | — | «⏭ Пропустить» на шаге тематической темы |
| `poschange` | — | «🔄 Изменить часть речи» |
| `pos` | `noun`/`verb`/`adjective`/`expression` | ручной выбор части речи |
| `translation` | `index`/`own` | выбор/свой перевод |
| `exercise` | `fillintheblank`/`multiplechoice`/`opencloze`/`sentencetransformation`/`matching` | три кнопки; старые `opencloze`/`sentencetransformation` распознаются для отказа; `matching` ведёт сразу к выбору слов |
| `exreview` | `approve`/`remark`/`good`/`bad` | ревью упражнения: «✅ Одобрить» / «📝 Замечание» / «👍 Хорошо» / «👎 Плохо» |
| `exword`/`exfilter`/`expg`/`exdone`/`excont`/`exback`/`exselback` | — | шаг выбора слов |
| `dedup` | `update`/`skip` | дубль слова: «обновить переводы» / «пропустить» |
| `lesson` | `resume:<lessonId>`/`finish:<lessonId>` | возобновление/завершение активного урока из любого не-`INITIAL` состояния |
| `mainmenu` | `list`/`new`/`find`/`account` | быстрые кнопки главного меню (#128): эквивалентны командам `/list`, `/new`, `/find`, `/account` |
| `wdpg`/`wdreset`/`wdback` | — | словарь; `wdback` («🔙 Назад») → `STUDENT_OPTIONS` (меню ученика, #146) |
| `account` | `support`/`subs`/`onboarding`/`profile`/`back` | действия личного кабинета; «Подписки» и «Справка» показываются правкой сообщения кабинета с кнопкой «🔙 Назад» (`profile` — возврат из этих подэкранов в профиль, #147); `back` — из профиля в главное меню |
| `support` | `back` | выход из режима поддержки |
| `adm` | `teachers`/`threads`/`feedback`/`teacher:<id>`/`thread:<id>`/`back:<target>` | навигация админ-панели; `feedback` открывает витрину качества, `back:menu` из неё правит сообщение в меню админки (устаревший `adm:imp:<id>` не обрабатывается — запасной ответ состояния) |
| `progress` | — | вход в экран прогресса из карточки ученика (`STUDENT_DETAILS` → `STUDENT_PROGRESS`, дефолтный пресет «30 дней», страница 1) |
| `prperiod` | `7d`/`30d`/`all` | смена пресета периода на экране прогресса (сброс страницы на 1); неизвестный payload → `USE_BUTTONS_BELOW` без смены состояния/контекста |
| `prpg` | `prev`/`next` | пагинация истории уроков (ряд «⬅️/➡️», при 0 уроках отсутствует); неизвестный payload → `USE_BUTTONS_BELOW` |
| `prlesson` | `<lessonId>` | открытие детализации `ENDED`-урока (`STUDENT_PROGRESS_LESSON`); активный/чужой/несуществующий урок и некорректный UUID → `PROGRESS_LESSON_NOT_FOUND` без смены состояния |
| `prpdf` | — | отправка PDF-отчёта за выбранный в контексте период (`SendDocument`, экран остаётся активным inline-меню; отчёт пересчитывается на момент нажатия, `to = now`) |
| `prback` | — | «🔙 Назад»: из `STUDENT_PROGRESS` → `STUDENT_DETAILS` с очисткой `progressPeriod`/`progressPage`; из `STUDENT_PROGRESS_LESSON` → `STUDENT_PROGRESS` с тем же периодом/страницей |
| `review` | `open`/`page:prev`/`page:next`/`now`/`back` | экран «к повторению сегодня» (#102): `open` из `STUDENT_OPTIONS` (`STUDENT_REVIEW`, `reviewPage = 0`); `page:*` — пагинация; `now` — «🎯 Повторить сейчас» (генерация режима «Повторение»); `back` — «🔙 Назад» в `STUDENT_OPTIONS` с очисткой `reviewPage`; неизвестный payload → `USE_BUTTONS_BELOW` без мутаций |
| `videos` | `menu`/`back`/`<topic-id>` | обучающие ролики (#113), один переход в `ACTIVE` и `ACCOUNT`: `menu` — меню 6 тем + «🔙 Назад» правкой того же сообщения (`VideoView.menu`); `back` — экран справки исходного состояния (`HelpView.reference` в `ACTIVE`, `AccountView.onboardingReview` в `ACCOUNT`); `<topic-id>` — `SendVideo` с `file_id` темы из `eta.chatbot.videos.file-ids.<topic>` и её caption (пустой `file_id` → WARN + `VIDEO_UNAVAILABLE`); неизвестный payload → `USE_BUTTONS_BELOW` |

## Обучающие ролики и экран справки `ACTIVE` (issue #113)

- **Команда `/help` в `ACTIVE`** (`HelpCmdActiveTransition`, вместо прежнего перехода-заглушки главного меню):
  показывает экран справки — текст ровно `Messages.ONBOARDING_REVIEW` (без суффикса «Главное
  меню»), кнопки «🎬 Обучающие ролики» (`videos:menu`) и «🔙 Назад» (`mainmenu:main`). Состояние
  `ACTIVE` и контекст чата не меняются; новое сообщение заменяет прежнее активное inline-меню по
  правилам #131. `/help` в `INITIAL`, `IN_LESSON`, `STUDENTS_LIST` и контекстный ответ #129 в
  остальных состояниях не меняются; `/help` остаётся зарегистрированной командой `ACTIVE` (число
  командных переходов не изменилось).
- **Возврат в главное меню** — под-действие `main` существующего префикса `mainmenu`
  (`MainMenuCbActiveTransition`): `activeMenuSupport.render(chat, callback.messageId())`,
  сообщение справки удаляется, активное inline-меню ровно одно; при активном уроке главное меню
  снова содержит кнопки активных уроков (`lesson:resume|finish:<id>`).
- **Флоу «справка ↔ меню роликов»**: `videos:menu` редактирует то же сообщение в меню из 6 тем
  (3 ряда по 2 темы в порядке каталога `VideoTopic.values()`) и «🔙 Назад»; `videos:back` правит то
  же сообщение обратно в экран справки; `videos:<topic-id>` отправляет **новое** сообщение
  `SendVideo` (`file_id` + caption), не меняя состояние/контекст и не удаляя активное inline-меню
  (видео — информационный ответ `InlineMenuPolicy.Keep`). `/start` из меню или после ролика
  работает как прежде: `ACTIVE` с главным меню.
- **Точки входа**: онбординг-сообщение после регистрации (3-й ряд кнопок — «🎬 Обучающие ролики»
  после быстрых рядов), экран «📖 Справка» личного кабинета (`account:onboarding`: ряд входа +
  «🔙 Назад» → `account:profile`), экран справки `/help` в `ACTIVE`.
- **Эталоны после #113:** 36 состояний (`MAIN` 21), **268 переходов**, 47 известных
  callback-префиксов, 94 пары «состояние × префикс» с переходом и 1504 контекстные пары,
  36 записей `defaultResponses` (без изменений), 82 фабрики view-слоя.

## Админка и поддержка

- Имперсонация учителя удалена в #149: кнопки «👤 Войти как учитель», callback `adm:imp:<id>` и
  индикатора в главном меню нет. Ключи контекста: `supportThreadId`, `adminSelectedTeacherId`,
  `adminSelectedTeacherName`.
- `ChatTeacherResolver` — единая точка «учитель чата»: `teacherId(chatId)` — учитель по `chatId`
  (`FindTeacher`, при отсутствии — `DomainException`), `studentIds(chatId)` — ученики учителя
  (пустое множество для чата без учителя). Контекст чата не читается, сигнатуры не принимают `Chat`.
- `AdminGuard` проверяет учителя чата (`FindTeacher` → `TeacherDirectory.findById().admin()`);
  применяется во всех admin-переходах.
- `ActiveMenuSupport` — единый рендер главного меню: всегда `TextWithInlineKeyboard` без
  reply-клавиатуры и без индикатора — блок активных уроков учителя чата (при их наличии) выше
  двух рядов быстрых кнопок `mainmenu:*` (#128) через `ActiveLessonSupport`/`MenuView`; меню
  становится отслеживаемым активным inline-меню чата (#131). Навигация из `ACTIVE` также доступна
  через нативное Telegram-меню команд.
- Экран учителя (`ADMIN_TEACHER_STUDENTS`) read-only: `AdminView.teacher(name, students)` рисует
  имена учеников и единственную кнопку «🔙 Назад» (`adm:back:teachers`). Устаревший callback
  `adm:imp:<id>` в `ADMIN_TEACHER_STUDENTS` получает `USE_BUTTONS_BELOW` без мутации чата.
- Команда `/account` из `ACTIVE` (`AccountCmdActiveTransition`, `Transition<Action>`) открывает личный кабинет так же, как устаревшая reply-кнопка «👤 Личный кабинет» и быстрая кнопка `mainmenu:account`; reply-кнопки главного меню прежних версий продолжают работать.
- `/start` сбрасывает любое не-`INITIAL` состояние в `ACTIVE` (удаляет только `WORD_FLOW_KEYS`) и
  рендерит меню учителя чата; `/cancel` в `ACTIVE` — no-op («Нет активного действия для отмены»).
- `LlmRateLimitSupport.allowed(chatId, group)` расходует лимит только учителя текущего чата.
- Push-ответы админа: порт `BotNotifier` (`chatbot/application/notification`) → `TelegramBotNotifier` (best-effort); адресат = владелец треда, состояние чата учителя не читается/не пишется.

## Команды нативного меню вне своего экрана (issue #129)

Нативное меню показывает 10 базовых команд по умолчанию (`MenuCommands.BASE`), а у учителя с
`teacher.admin = true` — 11 команд (`MenuCommands.ALL`: те же 10 + `/admin` «Админ-панель» последней,
#148). Сверка списка с ролью выполняется при старте приложения (`CommandMenuSynchronizer.syncOnStartup`:
default-scope из 10 команд + chat-scoped по одному вызову на каждого учителя с привязанным
Telegram-чатом) и после точного `/start` (`syncChat(chatId)`: 11 команд админу, 10 остальным, для
чата без учителя вызова нет). Принятое ограничение: `/start@<bot>` и `/start <payload>` меню не
синхронизируют (хук срабатывает только на точное совпадение с `Commands.START`). Правило
контекстного ответа ниже по-прежнему знает все 11 команд меню (`MenuCommands.contains("/admin")
== true`), независимо от того, показана ли команда в меню.

В стейт-машине большинство команд меню зарегистрировано только для отдельных состояний. Если
команда меню приходит в состояние, где перехода по ней нет (кроме `INITIAL` и
`AWAITING_REGISTRATION_NAME`), `StateMachine` вызывает `UnmatchedCommandResponder`
(presentation-бин `ContextualCommandResponder`) и отвечает контекстным текстом:

> Команда %s доступна из главного меню. Отправьте /start, чтобы вернуться в главное меню.

Вместо `%s` подставляется команда в том виде, как её отправил пользователь (например `/find`).
Ответ — обычный `SendMessage` без клавиатуры и без `cleanupMessageId`.

**Исключения:**

- `/register` вне `INITIAL`/`AWAITING_REGISTRATION_NAME`/`ACTIVE` — существующий текст
  «Вы уже зарегистрированы. Личный кабинет — /account, список команд — /help» (`ALREADY_REGISTERED`);
  в `ACTIVE` — тот же текст существующим переходом; в `INITIAL` — переход в
  `AWAITING_REGISTRATION_NAME` («Введите ваше имя»).
- `INITIAL` и `AWAITING_REGISTRATION_NAME` — поведение команд не меняется, подсказка
  «Отправьте /start» не показывается.
- Неизвестные команды (`/foo`, `/find@botName`, команды с аргументами) — прежний фолбэк:
  `defaultResponses[state]` (в `ACTIVE` — «Неизвестная команда. /help — список команд»).
- Переход важнее фолбэка: пары «состояние × команда» с зарегистрированным переходом работают как
  прежде (например `/help` в `IN_LESSON` возвращает клавиатуру урока) — набор из 266 переходов не
  менялся.

**Где какие команды имеют переход:**

| Команда | Состояния с переходом |
|---------|------------------------|
| `/start` | все 36 состояний |
| `/cancel` | все 36 состояний |
| `/finishlesson` | все 35 состояний, кроме `INITIAL` |
| `/register` | `INITIAL`, `ACTIVE` |
| `/help` | `INITIAL`, `ACTIVE`, `IN_LESSON`, `STUDENTS_LIST` |
| `/new`, `/list` | `ACTIVE`, `STUDENTS_LIST` |
| `/find`, `/account`, `/support`, `/admin` | `ACTIVE` |

Остальные пары (34 не-регистрационных состояния × 11 команд: 260 пар без перехода, из них 33 —
`/register`) получают контекстный ответ (для пар вне `INITIAL`/`AWAITING_REGISTRATION_NAME`).

**Побочные эффекты:** состояние и контекст чата не меняются (побайтово), переход не вызывается,
порты других модулей не вызываются — `UNEXPECTED_ERROR` и ERROR-логи не появляются. Активное
inline-меню остаётся на месте и не удаляется (`InlineMenuPolicy` → информационный ответ R8 #131),
`activeInlineMenuId` не меняется, кнопки текущего экрана продолжают работать. Reply-клавиатура
урока («🏁 Завершить урок») не скрывается: служебное сообщение «...» с `ReplyKeyboardRemove`
отправляется только по правилу `ReplyKeyboardPolicy.shouldRemove(old, new)` (design D2 #151, см.
раздел «Reply-клавиатура урока») — без смены состояния снятия нет.

В `IN_LESSON` и `AWAITING_EXERCISE_THEMATIC_TOPIC` (их дефолты несли клавиатуру) поведение
видимо изменилось: раньше необработанная команда была «заменой экрана» (удаление активного
inline-меню и/или повторная отправка reply-клавиатуры), теперь — информационный ответ без
клавиатуры; фолбэк `Input`/`Callback`/`Button` в этих состояниях не менялся (с #151 известные
кнопки/callback без перехода получают контекстный ответ на неактуальную кнопку — см. ниже,
а неизвестные (`bogus`, произвольный текст) — прежний `defaultResponses[state]`).

## Кнопки и callback вне своего экрана (issue #151)

Симметрично контекстному ответу на команды (#129): если приходит `Action.Callback` или
`Action.Button`, для которого в текущем состоянии нет зарегистрированного перехода, но триггер
известен машине по регистрации хотя бы в одном состоянии (callback — по префиксу, часть до
первого `:`; reply-кнопка — по тексту), `StateMachine` вызывает `UnmatchedButtonResponder`
(presentation-бин `ContextualButtonResponder`) и отвечает текстом:

> ℹ️ Эта кнопка неактуальна на текущем экране
>
> Отправьте /start, чтобы вернуться в главное меню.

Ответ — обычный `SendMessage` (`ActionResult.TextResponse`) без клавиатуры и без
`cleanupMessageId`, один и тот же для callback и reply-кнопки.

**Приоритеты:** переход важнее ответа (в т.ч. композитные переходы и их запасные ответы):
`lesson:unknown` в `STUDENT_OPTIONS` → «Используйте кнопки ниже» (`USE_BUTTONS_BELOW`),
`topicconfirm:whatever` в `AWAITING_EXERCISE_TOPIC_CONFIRM` → возврат к выбору темы,
`exreview:bogus` в `EXERCISE_REVIEW` → `USE_BUTTONS_BELOW`.

**Исключения:**

- `INITIAL` и `AWAITING_REGISTRATION_NAME` — поведение не меняется (`defaultResponses[state]`,
  подсказка «Отправьте /start» не показывается): `ContextualButtonResponder` переиспользует
  `ContextualCommandResponder.REGISTRATION_STATES`;
- неизвестные триггеры (callback-префикс не зарегистрирован ни в одном состоянии, например
  `bogus`; текст не из reply-кнопок) — `defaultResponses[state]`, включая keyboard-дефолты
  `IN_LESSON` (`LessonView.lessonKeyboard`) и `AWAITING_EXERCISE_THEMATIC_TOPIC` («⏭ Пропустить»);
- общие префиксы (`back`, `action`, `student`, `lesson`, `topicconfirm`, `account`, `support`,
  `level`, `exercise`, `adm`): если префикс зарегистрирован в текущем состоянии, работает переход
  (проверяется только префикс, payload-уровень вне scope).

**Побочные эффекты:** состояние и контекст чата не меняются (побайтово), переход не вызывается,
порты других модулей не вызываются — `UNEXPECTED_ERROR` и ERROR-логи не появляются. Активное
inline-меню остаётся на месте (`InlineMenuPolicy` → информационный ответ R8 #131),
`activeInlineMenuId` не меняется, кнопки текущего экрана продолжают работать; reply-клавиатура
урока не снимается (состояние не изменилось → `ReplyKeyboardPolicy.shouldRemove` = `false`).
Контекстный ответ не регистрируется как переход: 266 переходов и `isReady()` не менялись.
Легаси-reply-кнопки главного меню (`Buttons.REPLY_BUTTONS`) остаются зарегистрированными в
`ACTIVE`/`STUDENTS_LIST`; в чужих состояниях они получают этот контекстный ответ.

## Индикаторы обработки

| Состояние + триггер | Индикатор |
|---------------------|-----------|
| `AWAITING_EXERCISE_WORD_SELECTION` + callback `exdone`/`excont` | «⏳ Генерирую упражнение…» |
| `AWAITING_CUSTOM_TOPIC` + Input | «⏳ Проверяю тему…» |
| `IN_LESSON` + Input | «⏳ Перевожу…» |
| `AWAITING_POS` + callback `pos:*` | «⏳ Перевожу…» |

Индикатор — информационное сообщение без клавиатуры (решение Telegram-адаптера
`EnglishTutorBot.indicatorFor` по паре «состояние до перехода × действие»); стейт-машина об
индикаторах не знает. Индикатор удаляется при любом исходе обработки апдейта: успех,
fallback, штатный отказ и исключение перехода — в последнем случае до уведомления
`UNEXPECTED_ERROR`/повторной отрисовки состояния (`stateMachine.applyAction` в `try/finally`).
Сбой отправки/удаления индикатора — WARN без прерывания обработки и без `UNEXPECTED_ERROR`
(issue #134).

## Активное inline-меню

Инвариант (issues #131/#135/#139): после обработки каждого апдейта в Telegram-чате остаётся не
больше одного сообщения бота с непустой inline-клавиатурой — оно представляет текущий экран.
Механизм живёт в Telegram-адаптере (`InlineMenuPolicy` + шаги `EnglishTutorBot`), таблицы
переходов, default-ответы, `ActionResult`, reply-клавиатуры и границы модулей не меняются.
Подробности и таблица решений — `docs/modules/chatbot.md`, раздел «Активное inline-меню».

**Что считается активным меню.** Только сообщение бота, у которого inline-клавиатура содержит
хотя бы одну кнопку. Сообщения без клавиатуры, reply-клавиатура урока, документы, push и
служебные сообщения конвейера («⏳ …», «...», «Пожалуйста, отправьте текст») активным меню не
считаются и механизмом не удаляются. Сообщения, отправленные до деплоя, и неудалённые сообщения
в инварианте не учитываются.

**Замена экрана.** Ответ доставляется новым сообщением (`TextResponse`,
`TextWithInlineKeyboard`, `TextWithReplyKeyboard`, `SendDocument`, `SendDocuments`,
`TextMessages`) и одновременно либо меняется состояние чата, либо ответ несёт непустую
inline- или reply-клавиатуру. Тогда бот удаляет предыдущее активное inline-меню до доставки
первого сообщения нового экрана (в т.ч. до служебного «...» скрытия reply-клавиатуры), а после
доставки активным меню становится отправленное сообщение с непустой inline-клавиатурой (если
такого нет — активного меню нет). Ответы об ошибке/валидации/LLM-лимите с собственной
клавиатурой или со сменой состояния (ошибка генерации, лимит «Своей темы», ошибка регенерации)
считаются заменой экрана (F1).

**Редактирование на месте.** `EditMessageText` того же отслеживаемого сообщения его не удаляет:
при непустой клавиатуре оно остаётся активным меню, при пустой — активного меню нет. Если
редактируется другое сообщение и после редактирования у него есть кнопки, прежнее активное меню
удаляется, а активным становится отредактированное сообщение; если кнопок нет — отслеживание не
меняется.

**Информационные ответы (R8) сохраняют меню.** Новое сообщение без клавиатуры в том же
состоянии (default-ответы состояний, «Используйте кнопки ниже», контекстный ответ на команду
меню #129, валидация без клавиатуры, PDF без клавиатуры, push-уведомление, индикатор) не удаляет
активное inline-меню и не меняет его отслеживание. R8 применяется только к ответам без клавиатуры
и без смены состояния (F1).

**Связь с `cleanupMessageId`.** Сигнал `ActionResult.WithCleanup` («Назад») сохранён и входит в
тот же шаг удаления, что и активное меню: список удалений — `cleanupMessageId`, затем
отслеживаемый id, без дублей (одно сообщение за апдейт удаляется не более одного раза). Сбой
удаления (и по сигналу «Назад», и по активному меню) логируется WARN и не прерывает доставку
целевого экрана (без re-render и `UNEXPECTED_ERROR`); ретраев нет.

**Персистентность.** id активного меню хранится в `chat.context` под
`ContextKey.ACTIVE_INLINE_MENU_ID` (`activeInlineMenuId`, `Integer`, jsonb-тег `int`) и не входит
ни в одну группу очистки контекста (`TOPIC_NAVIGATION_KEYS` … `TEACHER_BOUND_KEYS`). Снапшот id
читается до перехода, поэтому `/cancel`, `resume`, `finish`, `/start` не теряют предыдущее меню
до его удаления; id переживает перезапуск и повторную загрузку `Chat` из БД.

## Интерактивное упражнение (по ссылке)

После одобрения в `EXERCISE_REVIEW` публикуется интерактивная ссылка (`PublishInteractiveExercise`),
по которой ученик решает упражнение в браузере. Это отдельный web-флоу модуля `exercise`
(`interactive`), не использующий состояния чат-бота; публичный вход — `GET /exercises/<token>`
за nginx (см. `docs/modules/exercise.md`).

### Page-модели

| Модель | Назначение | Ключевые поля |
|--------|-----------|----------------|
| `ExerciseSolvePageModel` | Страница решения (HTML) | `token`, `exerciseType`, `topicLabel`, `thematicTopic`, `items` (без ответов), `attemptsRemaining`, `timeLimitMinutes` |
| `ExerciseResultPageModel` | Страница результата проверки | `token`, `itemResults` (по-пунктовые вердикты), `scorePercent`, `passed`, `canRetry`, `attemptsUsed`, `attemptsTotal` |

Обе модели намеренно не содержат ожидаемых ответов: решение проверяется сервером, а по-пунктовые
вердикты/процент возвращаются только на странице результата.

### Флоу решения

```
GET /exercises/<token> → страница решения (ExerciseSolvePageModel)
  └─ submit ответов → проверка (порог pass-threshold-percent=60)
        ├─ passed ∨ попытки исчерпаны (attempts=2) → финальная попытка → начисление повторений
        │     └─ страница результата (ExerciseResultPageModel), retry — только если canRetry
        └─ иначе → повторная попытка (attemptsRemaining уменьшается)
```

Повторения слова (`NEW → IN_PROGRESS → LEARNED`) начисляются только на финальной попытке
(`passed ∨ attemptsUsed ≥ attempts=2`) и только за корректно отвеченные слова; `LEARNED`
требует `currentRepetitions ≥ targetRepetitions` (default 2), т.е. два отдельных прохождения.
