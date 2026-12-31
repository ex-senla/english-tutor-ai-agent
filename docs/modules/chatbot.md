# Chatbot

Модуль стейт-машины чата. Платформонезависимый — Telegram подключается через инфраструктуру.

## Составляющие

### Action (Domain, `domain/action`)
Sealed-иерархия действий — единственная абстракция «что пришло от пользователя»:
- `Command(String command)` — команда (`/new`, `/list`, ...) — определяется по `BOT_COMMAND` entity
- `Input(String text)` — свободный текст (смысл задаётся состоянием)
- `Callback(CallbackData data, int messageId)` — inline-кнопка; типизированные данные разобраны
  парсером один раз; делегирующие доступы `prefix()`/`payload()` для обратной совместимости
- `Button(String command)` — reply-кнопка; текст совпал со словарём `view/Buttons.REPLY_BUTTONS`

### ActionResult (Domain, `domain/action`)
Sealed-иерархия ответов: `TextResponse`, `TextWithInlineKeyboard`, `TextWithReplyKeyboard`,
`EditMessageText`, `DeleteMessage`, `SendDocument` (fileName + содержимое + caption),
`SendDocuments` (список документов + текст с inline-клавиатурой). `TextResponse`,
`TextWithInlineKeyboard` и `TextWithReplyKeyboard` реализуют вложенный интерфейс `WithCleanup`
(`cleanupMessageId` — id сообщения, которое конвейер должен удалить до доставки ответа, например
устаревшую inline-клавиатуру при возврате «Назад»); сигнал очистки ортогонален типу разметки
ответа. С #131 сигнал `cleanupMessageId` объединён с механизмом активного inline-меню в один шаг
удаления (`deleteStaleMessages`, см. «Активное inline-меню»): список удалений — `cleanupMessageId`,
затем отслеживаемый id, без дублей; поведение «Назад» для пользователя сохранено. У
`TextWithInlineKeyboard` есть удобный конструктор `(text, keyboard)` с `cleanupMessageId = null`;
главное меню всегда `TextWithInlineKeyboard` (блок активных уроков и быстрые кнопки, #128),
поэтому возврат «Назад» передаёт cleanup, чтобы удалялось устаревшее сообщение.

### Chat (Domain Entity, `domain/chat`)
- `ChatId id` — record с `Long chatId`
- `ChatState state` — текущее состояние
- `Map<String, Object> context` — key-value хранилище. Ключи типизированы enum'ом `ContextKey`
  (`TEACHER_NAME`, `SELECTED_STUDENT_ID`, `SELECTED_STUDENT_NAME`, `ACTIVE_LESSON_ID`,
  `PENDING_STUDENT_NAME`, `WORD_VALUE`, `WORD_POS`, `WORD_TRANSLATIONS`, `EXERCISE_TYPE`,
  `EXERCISE_ID`, `EXERCISE_TOPIC` (хранит `ExerciseTopic`), `EXERCISE_THEMATIC_TOPIC` (строка
  тематической темы), `TOPIC_SEARCH_QUERY`, `TOPIC_PAGE`,
  `TOPIC_NODE`, `TOPIC_CANONICAL_NAME`, `TOPIC_MATCHED_SLUG`, `DICTIONARY_PAGE`, `REVIEW_PAGE`
  (`Integer`, входит в `TEACHER_BOUND_KEYS`; issue #102), `WORD_SELECTION`,
  `WORD_FILTER`, `SELECTION_PAGE`, `PROGRESS_PERIOD` (enum `ProgressPeriod`), `PROGRESS_PAGE`
  (`Integer`), `PROGRESS_KEYS` (группа ключей прогресса, входит в `TEACHER_BOUND_KEYS`),
  `ACTIVE_INLINE_MENU_ID` (id активного inline-меню, `Integer`, вне групп очистки — issue #131))
- `ofDefaults(ChatId)` — фабрика, начальное состояние `INITIAL`

### ChatState (Enum, `domain/chat`)
36 состояний: `INITIAL`, `AWAITING_REGISTRATION_NAME`, `ACTIVE`, `AWAITING_STUDENT_NAME`,
`AWAITING_STUDENT_LEVEL`, `STUDENTS_LIST`, `STUDENT_OPTIONS`, `STUDENT_DETAILS`,
`STUDENT_DICTIONARY`, `STUDENT_REVIEW`, `STUDENT_PROGRESS`, `STUDENT_PROGRESS_LESSON`,
`AWAITING_STUDENT_LEVEL_CHANGE`, `AWAITING_STUDENT_DELETE`, `IN_LESSON`,
`AWAITING_POS`, `AWAITING_TRANSLATION_CHOICE`, `AWAITING_MANUAL_TRANSLATION`, `AWAITING_DEDUP`,
`STUDENT_SEARCH`, `AWAITING_EXERCISE_TYPE`, `AWAITING_EXERCISE_TOPIC`, `AWAITING_CUSTOM_TOPIC`,
`AWAITING_EXERCISE_TOPIC_CONFIRM`, `AWAITING_EXERCISE_THEMATIC_TOPIC`,
`AWAITING_EXERCISE_WORD_SELECTION`, `EXERCISE_REVIEW`, `AWAITING_EXERCISE_REMARK`, `ACCOUNT`,
`SUPPORT`, `ADMIN_MENU`, `ADMIN_TEACHERS`, `ADMIN_TEACHER_STUDENTS`, `ADMIN_THREADS`,
`ADMIN_THREAD_VIEW`, `ADMIN_FEEDBACK`.

Каждая константа объявляет ровно один `ChatFlow` (см. ниже). Полная карта состояний и
переходов — `docs/chat-bot-state-machine.md`.

### ChatFlow (Enum, `domain/chat`)
Флоу чата — чистая метаданная состояния: `REGISTRATION`, `MAIN`, `LESSON`, `EXERCISE`.
Распределение состояний по флоу: `REGISTRATION` — 2, `MAIN` — 21, `LESSON` — 5,
`EXERCISE` — 8 (итого 36). Флоу не участвует в маршрутизации, рендере, регистрации
`/start`/`/cancel` и переходах; структурный гард `ChatFlowGuardTest` запрещает его
использование вне `domain/chat`.

### StateMachine (Application, `application/statemachine`)
Чистая маршрутизация без персистенции — `(Chat, Action) → ActionResult`. Четыре таблицы переходов:
- `commandTransitions`: `TransitionKey(state, команда)` → `Transition<? super Action.Command>`
- `buttonTransitions`: `TransitionKey(state, текст кнопки)` → `Transition<? super Action.Button>`
- `callbackTransitions`: `TransitionKey(state, префикс колбэка)` → `Transition<? super Action.Callback>`
- `inputTransitions`: `ChatState` → `Transition<? super Action.Input>` (свободный текст
  резолвится только состоянием)

`applyAction(Chat, Action)` выбирает таблицу по типу действия. Для `Action.Command` без
зарегистрированного перехода сначала запрашивается контекстный ответ на команду
(`UnmatchedCommandResponder`, issue #129). Для `Action.Callback`/`Action.Button` без перехода
(issue #151) сначала определяется, известен ли триггер машине (`isKnownCallback(prefix)` /
`isKnownButton(text)` — по фактическим регистрациям переходов во всех состояниях): для
известного триггера запрашивается контекстный ответ на неактуальную кнопку
(`UnmatchedButtonResponder`), и только если он пуст (или триггер неизвестен) —
`defaultResponses[state]`. Переход важнее контекстного ответа; для `Action.Input` без перехода —
сразу `defaultResponses[state]`. Контекстный ответ не является переходом и в
`transitionCount()` не входит. Сохранение чата выполняет вызывающий код (`EnglishTutorBot` после
`applyAction`), машина репозиториев не знает.

Конструктор — единственный: `StateMachine(Map<ChatState, ActionResult> defaultResponses,
UnmatchedCommandResponder unmatchedCommandResponder, UnmatchedButtonResponder
unmatchedButtonResponder)`; все три аргумента обязательны (`Objects.requireNonNull`),
production-сборка без фолбэка команд/кнопок невозможна. Контракты живут в
`chatbot.domain.action`: `UnmatchedCommandResponder` (`Optional<ActionResult>
respond(ChatState, Action.Command)`) и `UnmatchedButtonResponder` (`Optional<ActionResult>
respond(ChatState, Action)`). Они получают состояние, а не `Chat`, поэтому мутировать чат не
могут; `StateMachine` и `StateMachineConfig` не импортируют `chatbot.view` (гард
`StateMachineViewImportGuardTest`).

Регистрация: `onCommand(state, команда, t)` / `onButton(state, кнопка, t)` /
`onCallback(state, префикс, t)` / `onInput(state, t)`. Read-only introspection для теста полноты
набора переходов: `hasCommand(state, command)`, `hasCallback(state, prefix)`,
`hasButton(state, button)`, `hasInput(state)`, `isKnownCallback(prefix)`,
`isKnownButton(text)` и `transitionCount()` (суммарный размер четырёх таблиц).

Шов `TransitionRegistrar` (`void register(StateMachine)`) — интерфейс регистрации переходов
одного флоу; реализации-конфигураторы живут в `application/config/flow` (см. ниже).

### Transition (Application, `application/statemachine/transition`)
`Transition<T>` — обработчик одного (состояние, триггер): `transit(Chat, T)`.
Типизация по триггеру: `Transition<Action.Command|Input|Callback|Button>`; если логика не
зависит от триггера (общая для кнопки и команды) — `Transition<Action>`
(`FinishLessonTransition`, `StudentSearchTransition`).

Переход — application-оркестратор: вызывает use case-порты других модулей (`RegisterTeacher`,
`StartLesson`, `AddWordToDictionary`, `GenerateExercise`, `GenerateDictionaryPdf`, ...),
мутирует собственный агрегат `Chat` и возвращает `ActionResult`. Чужие репозитории не инжектятся.

Композитные callback-переходы (один префикс → несколько под-действий) диспатчат payload
через `CallbackDispatcher` (`application/statemachine/transition`): декларативные регистрации
`exact(tokens…)` (точное совпадение последовательности payload-частей) и `subAction(token)`
(совпадение первой payload-части при наличии аргумента), плюс явный `otherwise(...)`
(по умолчанию `USE_BUTTONS_BELOW`). Первичный диспатч по префиксу остаётся в `StateMachine`
(`TransitionKey(state, prefix)`), под-действия читаются из `CallbackData` без строковой хирургии.

Закрытие обращения поддержки админом (#99): состояние `ADMIN_THREAD_VIEW` обрабатывает
`AdminThreadViewCbTransition` (диспатч `adm:closethread:<id>` → `CloseCbAdminThreadViewTransition`,
`adm:back:threads` → `BackCbAdminTransition`). Успешное закрытие удаляет `SUPPORT_THREAD_ID`,
переводит чат в `ADMIN_THREADS` и рендерит обновлённый список только `OPEN`-обращений
(`FindSupportThreads.findAllOpen()`); закрытие не шлёт push учителю. Список обращений
(`ThreadsCbAdminTransition` и `BackCbAdminTransition.toThreads`) также использует `findAllOpen()`.
Кнопка «🔒 Закрыть обращение» рендерится `AdminView.threadView(threadId, teacherName, history)`.

Аудит админ-действий (#100): закрытие и ответ в обращение поддержки пишут append-only запись в
модуль `audit` (`SUPPORT_THREAD_CLOSE`/`SUPPORT_THREAD_REPLY`) внутри `@Transactional`-use case
модуля `support` в той же транзакции. `chatbot` от `audit` не зависит (граница удалена в #149):
просмотровые операции админ-панели, `/start` и `/cancel` аудит не пишут. Значения
`IMPERSONATION_START`/`IMPERSONATION_END` и тип цели `TEACHER` сохранены в `audit` только для
чтения исторических записей. Исполнитель — администратор текущего чата через
`AdminGuard.actorTeacherId(chat)`; пустой результат разрешается `orElseThrow` (fail-closed).

Экран учителя в админ-панели (`ADMIN_TEACHER_STUDENTS`): `AdminView.teacher(name, students)`
показывает имена учеников и единственную кнопку «🔙 Назад» (`adm:back:teachers`); экран строго
read-only (имперсонация удалена в #149). Устаревший callback `adm:imp:<id>` в
`ADMIN_TEACHER_STUDENTS` получает запасной ответ диспетчера `USE_BUTTONS_BELOW` без мутаций
`Chat`; вне админки `adm:*` попадает в `defaultResponses` состояния.

Завершение регистрации (`InputAwaitingRegistrationNameTransition`) вызывает `RegisterTeacher`,
переводит чат в `ACTIVE`, вызывает порт `CompleteOnboarding` модуля teacher и возвращает одно
сообщение — онбординг-обзор (`Messages.ONBOARDING_REVIEW`) + главное меню без reply-клавиатуры
(`ActiveMenuSupport.renderWithMessage` → `MenuView.activeMenuWithMessage` → `TextWithInlineKeyboard`
с двумя рядами быстрых кнопок).
Повторный просмотр обзора — из личного кабинета: кнопка «📖 Справка» (`Buttons.HELP`, payload
`onboarding` → `account:onboarding`) роутится `AccountCbTransition` в `OnboardingCbAccountTransition`
(`EditMessageText` сообщения кабинета с кнопкой «🔙 Назад» → `account:profile`; состояние `ACCOUNT` и БД не меняются).
Кнопка «Назад» подэкранов («Подписки»/«Справка») возвращает профиль правкой того же сообщения:
`ProfileCbAccountTransition` (имя и число учеников читаются заново, состояние `ACCOUNT`, без записи в БД, #147).

Содержание обзора (#127): приветствие и назначение → строка «С чего начать» (первое действие —
добавить ученика: кнопка «➕ Новый студент» или `/new`) → «Как устроена работа» — пять
пронумерованных этапов флоу в порядке «Ученик → Урок → Слова → Словарь → Упражнение», каждый с
реальным действием/кнопкой/командой (в этапе «Упражнение» — интерактивная ссылка ученику и PDF для
ученика и с ответами) → навигация (команды меню Telegram ☰; в «👤 Личный кабинет» — «📖 Справка»
и «💬 Поддержка»). Один и тот же текст используется после регистрации и в «📖 Справка» (design D1);
подписи этих двух кнопок личного кабинета вынесены в `Buttons.HELP`/`Buttons.SUPPORT` (значения
посимвольно прежние, в `REPLY_BUTTONS` не входят). Текст — русский plain text (бот не задаёт
`parse_mode`), ≤ 1200 символов, без разметки, `/addword` и подписок. Конвенция гарда: подписи
кнопок в тексте оформляются ёлочками «…» и совпадают посимвольно с константами `Buttons`, а каждая
команда `/…` входит в `MenuCommands.ALL`. Дрейф от UX ловит `OnboardingMessageTest` (гард команд и
подписей, порядок пяти этапов, маркеры, длина, негативный self-check).

Именование: `<Что><Триггер><Состояние>Transition`, триггеры: `Cmd` / `Inp` / `Cb` / `Btn`.
Например `NewCmdActiveTransition`, `StudentListTransition`, `PosCbAwaitingPosTransition`.
Пакеты по состояниям (`active/`, `initial/`, `studentslist/`, `studentsearch/`, `cancel/`,
`awaitingtranslationchoice/`, `awaitingmanualtranslation/`, `studentdictionary/`,
`awaitingexercisewordselection/`, ...). В корне пакета — общие артефакты: `TransitionKey`,
`StudentSupport` (работа с выбранным учеником в контексте; терпимое чтение текущего уровня
`currentLevel(studentQuery, chat)` для маркера на экране смены уровня — #130), `NewStudentTransition` и
`StudentListTransition` (регистрируются под несколькими ключами).

Флоу слова переиспользует `transition/word/LessonWordSupport` — общий код добавления слова в
словарь и активный урок (через порты `AddWordToDictionary` + `AddWordToLesson`) с обработкой
дубликата (`WordAlreadyExistsException`). Перевод предлагает порт `WordTranslator` из
`dictionary.api.word` (адаптер на Spring AI — `dictionary.infrastructure.ai.SpringAiWordTranslator`).

### Default-ответы (`view/DefaultResponsesConfig`)
Дефолтная реакция состояния на любой нераспознанный триггер («Введите имя ученика»,
«Используйте кнопки ниже», ...). Задана статической картой `Map<ChatState, ActionResult>
defaultResponses` в presentation-слое (`@Configuration com.hydroyura.eta.chatbot.view.DefaultResponsesConfig`):
`EnumMap` на 36 состояний (по одной записи на значение `ChatState`), обёрнутая в
`Collections.unmodifiableMap`. Полнота проверяется fail-fast при создании бина
(`DefaultResponsesConfig.requireComplete` — `IllegalStateException`, если какое-то состояние
не покрыто). Бин инъектируется в `StateMachine`, поэтому routing-слой (`application`) не
импортирует `chatbot.view` в механизме default-ответов. При добавлении нового значения
`ChatState` fail-fast и интеграционный тест полноты (`DefaultResponsesCoverageTest`) требуют
явно добавить запись в карту.

#### Контекстный ответ на команды (issue #129)

Команда нативного Telegram-меню, для которой в текущем состоянии нет перехода, получает не
дефолт состояния, а контекстный ответ (presentation-бин `view.ContextualCommandResponder`,
контракт `domain.action.UnmatchedCommandResponder`, инъекция в `StateMachine`):

- текст — `Messages.COMMAND_AVAILABLE_FROM_MAIN_MENU` («Команда %s доступна из главного меню.
  Отправьте /start, чтобы вернуться в главное меню.»), `%s` — команда в том виде, как её
  отправил пользователь;
- исключение `/register` вне `INITIAL`/`AWAITING_REGISTRATION_NAME`/`ACTIVE` — существующий
  текст `Messages.ALREADY_REGISTERED` («Вы уже зарегистрированы…»); в `ACTIVE` остаётся
  существующий переход с тем же текстом;
- `INITIAL` и `AWAITING_REGISTRATION_NAME` — поведение не меняется (подсказка «Отправьте
  /start» там не показывается);
- неизвестные команды (`/foo`, `/find@botName`, команды с аргументами) — прежний фолбэк:
  `defaultResponses[state]` (в `ACTIVE` — `UNKNOWN_COMMAND`);
- переход важнее фолбэка: если переход зарегистрирован, responder не вызывается (в т.ч. `/help`
  в `IN_LESSON` = `lessonKeyboard(LESSON_INSTRUCTION)`, совпадающий с дефолтом состояния).

Ответ — всегда `ActionResult.TextResponse(text)` без клавиатуры и без `cleanupMessageId`, то есть
информационный ответ по R8 активного inline-меню (#131): меню текущего экрана не удаляется,
`activeInlineMenuId` не меняется, состояние и контекст чата не мутируются, `UNEXPECTED_ERROR` и
ERROR-логи не появляются (переход не вызывается, порты других модулей не задействованы).

Набор команд меню — единый источник `view.MenuCommands`: `BASE` (10 команд с описаниями в порядке
`/start`, `/cancel`, `/register`, `/help`, `/new`, `/list`, `/find`, `/account`,
`/finishlesson`, `/support`; `/cancel` намеренно вторая, сразу после `/start` — #144; порядок
задаётся только в `BASE`), `ADMIN_ENTRY` (`/admin` «Админ-панель») и `ALL = BASE + ADMIN_ENTRY`
(11 команд). Из него строятся списки `BotCommands.defaultList()` (10, default-scope и меню
обычного учителя) и `BotCommands.adminList()` (11, chat-scoped меню админа, #148), а правило
`ContextualCommandResponder` по-прежнему использует `ALL` (`MenuCommands.contains("/admin") ==
true`); второго списка команд нет.

Видимое изменение поведения — в двух состояниях, чей дефолт несёт клавиатуру: `IN_LESSON`
(`TextWithReplyKeyboard`) и `AWAITING_EXERCISE_THEMATIC_TOPIC` (`TextWithInlineKeyboard` с
«⏭ Пропустить»). Раньше необработанная команда была «заменой экрана» (удаление активного
inline-меню и/или повторная отправка клавиатуры), теперь — информационный текст без клавиатуры:
reply-клавиатура урока остаётся у клиента (Telegram не скрывает её без явного
`ReplyKeyboardRemove`, который конвейер отправляет только при смене состояния), а активное
inline-меню «⏭ Пропустить» не удаляется и его кнопка продолжает работать. Фолбэк
`Input`/`Callback`/`Button` в этих состояниях не менялся.

Известное ограничение: `/register` в чате без учителя (особенность существующего перехода
`/start` из `AWAITING_REGISTRATION_NAME` в `ACTIVE`) всё ещё получает «Вы уже зарегистрированы»:
решение принимается по состоянию, без запроса учителя (как и в `RegisterCmdActiveTransition`).
Исправление перехода вне scope #129.

#### Контекстный ответ на кнопки (issue #151)

Нажатие неактуальной inline- или reply-кнопки, у которой в текущем состоянии нет перехода, но
триггер известен машине по регистрации в другом состоянии (для callback — по префиксу, для
кнопки — по тексту), получает не дефолт состояния, а контекстный ответ
(presentation-бин `view.ContextualButtonResponder`, контракт
`domain.action.UnmatchedButtonResponder`, инъекция в `StateMachine`):

- текст — `Messages.BUTTON_NOT_ACTIVE` («ℹ️ Эта кнопка неактуальна на текущем экране» + «Отправьте
  /start, чтобы вернуться в главное меню.») — один для callback и reply-кнопки;
- `INITIAL` и `AWAITING_REGISTRATION_NAME` — поведение не меняется (используется общий
  `ContextualCommandResponder.REGISTRATION_STATES`: responder возвращает `Optional.empty()`, и
  машина возвращает `defaultResponses[state]`, без подсказки «Отправьте /start»);
- неизвестные триггеры (`bogus`, произвольный текст) responder не опрашивают — сразу
  `defaultResponses[state]` (включая keyboard-дефолты `IN_LESSON` и
  `AWAITING_EXERCISE_THEMATIC_TOPIC`);
- переход и запасной ответ композитного `CallbackDispatcher` важнее контекстного ответа:
  `lesson:unknown` в `STUDENT_OPTIONS` → «Используйте кнопки ниже» (`USE_BUTTONS_BELOW`),
  `topicconfirm:whatever` в `AWAITING_EXERCISE_TOPIC_CONFIRM` → возврат к выбору темы.

Ответ — всегда `ActionResult.TextResponse(text)` без клавиатуры и без `cleanupMessageId`, то есть
информационный ответ по R8 активного inline-меню (#131): меню текущего экрана не удаляется,
`activeInlineMenuId` не меняется, reply-клавиатура урока не снимается, состояние и контекст чата
не мутируются, переходы и порты других модулей не задействованы. Contextual-ответ не
регистрируется как переход: `transitionCount()` (266), `isReady()` и `has*` не меняются.
`StateMachine` и `StateMachineConfig` остаются без импортов `view`. Известное ограничение —
уровень payload композитных префиксов (проверяется только префикс): устаревшая кнопка с общим
префиксом (`back`, `action`, `lesson`, …) в состоянии с переходом по этому префиксу пойдёт в
переход.

### StateMachineConfig (`application/config`)
Тонкая точка сборки: `@Bean stateMachine(Map<ChatState, ActionResult> defaultResponses,
UnmatchedCommandResponder unmatchedCommandResponder, UnmatchedButtonResponder
unmatchedButtonResponder, List<TransitionRegistrar> transitionRegistrars)` принимает ровно
четыре входа: карту дефолтных ответов, контракт контекстного ответа на команды (#129), контракт
контекстного ответа на неактуальные кнопки и callback (#151) и список конфигураторов; создаёт
`StateMachine`, вызывает `register(...)` у каждого конфигуратора из списка и после регистрации
проверяет `isReady()` (при неготовности — `IllegalStateException`). Оба контекстных ответа — не
переходы и в число переходов не попадают; отсутствие любого контракта — fail-fast в конструкторе
`StateMachine`. Полноту карты в точке сборки НЕ
проверяет (она гарантирована при создании бина). Прямых регистраций `on*` и приватных
масс-методов в точке сборки нет; список конфигураторов Spring собирает автоматически.

Регистрация переходов разнесена по 11 конфигураторам в пакете `application/config/flow`,
каждый реализует шов `TransitionRegistrar` и регистрирует только свой флоу:
`OnboardingFlowRegistrar` (INITIAL), `MainMenuFlowRegistrar` (ACTIVE), `StudentsFlowRegistrar`,
`LessonFlowRegistrar` (ввод и `/help` в `IN_LESSON`, а также `/finishlesson`, кнопка
`🏁 Завершить урок` и callback `lesson` в каждом из 34 не-`INITIAL` состояний),
`WordFlowRegistrar`, `ExerciseFlowRegistrar`, `AccountFlowRegistrar`, `SupportFlowRegistrar`,
`AdminFlowRegistrar`, `CancelFlowRegistrar` (`/cancel` для всех 36 состояний), `StartFlowRegistrar`
(`/start` для всех не-`INITIAL` состояний). Переходы по-прежнему обычные объекты (`new ...Transition(deps)`), а не
Spring-бины; регистрируемые под несколькими ключами — локальные переменные конфигуратора.

Общие помощники флоу — `@Component` с constructor injection: `ChatTeacherResolver`,
`ActiveMenuSupport`, `ActiveLessonSupport`, `AdminGuard`, `LessonWordSupport`, `TopicFlowSupport`,
`ExerciseWordSelectionSupport`, `StudentDictionarySupport`, `StudentProgressSupport`; тройка
`(StudentQuery, FindWords, ChatbotPaginationProperties)` передаётся только на границе DI, а
`TopicFlowSupport` и `ActionCbStudentOptionsTransition` получают вложенных помощников инъекцией,
а не `new`. Свойства `ChatbotSearchProperties`/`ChatbotPaginationProperties`/
`ChatbotExerciseGenerationProperties` включаются через `@EnableConfigurationProperties`.
Свойства `LlmRateLimitProperties` (`eta.llm.rate-limit`) включаются там же; бин `LlmRateLimiter`
собирается в `StateMachineConfig` с инъекцией `Clock`.

### Rate limiting LLM-вызовов (issue #96)

- `application.ratelimit.LlmRateGroup` — группы GENERATE/TRANSLATE/VALIDATE; соответствие
  операций `GENERATE_EXERCISE→GENERATE`, `TRANSLATE_WORD`+
  `SUGGEST_POS_TRANSLATIONS→TRANSLATE`, `VALIDATE_TOPIC→VALIDATE`.
- `application.ratelimit.LlmRateLimiter` — in-memory скользящее окно (24 ч) по числу вызовов
  на учителя: `ConcurrentHashMap<TeacherId, TeacherBuckets>` (3 группы + глобальная deque),
  per-teacher lock, check-and-consume (отказ ничего не потребляет), инъекция `Clock`;
  после рестарта расход сбрасывается. При отказе пишется счётчик
  `eta.llm.rate_limit.rejected` (тег `group`).
- `application.statemachine.transition.LlmRateLimitSupport.allowed(chatId, group)` — резолвит
  учителя текущего Telegram-чата (`ChatTeacherResolver.teacherId(chatId)`) и вызывает
  `LlmRateLimiter.tryAcquire`; bucket другого учителя не расходуется.
- Проверка выполняется до вызова LLM-портов в четырёх переходах:
  - `InputInLessonTransition` (IN_LESSON, TRANSLATE): отказ → сообщение + клавиатура урока,
    состояние IN_LESSON, слово не потребляется;
  - `PosCbAwaitingPosTransition` (AWAITING_POS, TRANSLATE): отказ → сообщение с клавиатурой
    выбора POS, состояние AWAITING_POS, слово/POS сохранены;
  - `InputAwaitingCustomTopicTransition` (AWAITING_CUSTOM_TOPIC, VALIDATE): отказ →
    текст-приглашение, состояние AWAITING_CUSTOM_TOPIC (детерминированные пре-проверки
    выполняются до лимита);
  - `GenerateCbAwaitingExerciseWordSelectionTransition` (AWAITING_EXERCISE_WORD_SELECTION,
    GENERATE): отказ → `reset(chat)` + клавиатура опций ученика, состояние `STUDENT_OPTIONS`
    (зеркально error-пути генерации).
- Текст — `Messages.LLM_RATE_LIMIT_EXCEEDED`; view-хелперы `LessonView.rateLimitExceeded()` и
  `WordView.rateLimitExceededPos(messageId)`.

Команда `/cancel` регистрируется для всех 36 состояний через `CancelRule`/`CancelScreenRenderer`
(29 правил) + `NoCancelCmdTransition` для 6 no-op состояний (`INITIAL`, `ACTIVE`, `STUDENTS_LIST`,
`STUDENT_OPTIONS`, `STUDENT_DETAILS`, `IN_LESSON`); рендер главного меню после отмены — одна
реализация `activeMenuSupport::render` для целевого состояния `ACTIVE`. Команда `/start`
регистрируется во всех 36 состояниях: в `INITIAL` — онбординг-переход приветствия, в остальных
34 — `StartCmdTransition` сброса в `ACTIVE`.

### Валидация «Своей темы» (issue #142)

- `InputAwaitingCustomTopicTransition` (AWAITING_CUSTOM_TOPIC, Input): пре-проверки (пусто /
  длиннее 100 / rate limit `VALIDATE`) → `ValidateCustomTopic.validate(...)` → ветки результата.
- Вызов `ValidateCustomTopic` обёрнут в узкий `try/catch (RuntimeException)`: исключение
  use case (вопреки его fail-open-контракту) логируется `log.warn` с `chatId` и превращается в
  fail-open — `enterThematicTopicStep(chat, CustomTopic(trimmed))` (шаг тематики, без экрана
  подтверждения). `Error` не перехватывается; программные ошибки самого перехода (вне `try`)
  по-прежнему идут в `UNEXPECTED` (`EnglishTutorBot.handleError`).
- Ветка `!result.validated()` (сбой LLM / пустой вердикт) — прежний fail-open
  `CustomTopic(trimmed)` → `enterThematicTopicStep` (очищает `TOPIC_NAVIGATION_KEYS`, включая
  ключи подтверждения).
- Политика ключей подтверждения по исходам (`TOPIC_CANONICAL_NAME` / `TOPIC_MATCHED_SLUG`):
  - `valid`, имя непусто, slug есть → `put` обоих ключей, `AWAITING_EXERCISE_TOPIC_CONFIRM`,
    `TopicSelectionView.confirm(имя, true, slug)` (с кнопкой `🗂️ Использовать тему каталога`);
  - `valid`, имя непусто, slug `null`/пустой → `TOPIC_CANONICAL_NAME` записан, `TOPIC_MATCHED_SLUG`
    удаляется (`chat.remove`, без `put(null)`), `confirm(имя, false, null)` — экран без кнопки `📚`;
  - `!valid` или `valid=true` с `null`/blank `canonicalName` → оба ключа удаляются,
    `TopicSelectionView.invalid(reason ?: "")`, состояние остаётся `AWAITING_CUSTOM_TOPIC`;
  - `!validated`/исключение → ключи снимаются через `enterThematicTopicStep`.
- Имя темы обрезается (`canonicalName.trim()`), пустой `matchedSlug` нормализуется к `null`
  (защита от кнопки `topiccatalog:` с пустым slug). Инвариант: ключи подтверждения существуют
  только вместе с экраном подтверждения; `Chat.put` остаётся fail-fast на `null`.

### Дерево тем: кнопка «🔙 Назад» (issue #140)

- Кнопка `🔙 Назад` (`Buttons.TOPIC_BACK`) показывается на экране любого выбранного узла дерева
  тем (`TOPIC_NODE` задан): корневого раздела, промежуточного или листового. На корневом списке
  (`TOPIC_NODE` отсутствует) её нет.
- Адресат кнопки — `TopicSelectionView.backButton(parentSlug)`: если у узла есть активный
  родитель — `topicnav:<parentSlug>` (возврат к списку подтем родителя), иначе (корневой раздел
  или узел без активного родителя, например устаревший slug) — `topicnav:` с пустым payload.
  `parentSlug` вычисляет `TopicFlowSupport.renderTree` через `exerciseTopics.parent(current)`.
- Пустой payload обрабатывает существующий `TopicNavCbAwaitingExerciseTopicTransition` →
  `TopicFlowSupport.navigate(chat, "", messageId)`: удаляются `TOPIC_NODE` и
  `TOPIC_SEARCH_QUERY`, `TOPIC_PAGE` становится `0`, состояние остаётся
  `AWAITING_EXERCISE_TOPIC`, рендерится корневой список (`Messages.TOPIC_TREE_ROOT` — заголовок «🗂️ Выберите грамматическую тему:»). Экран
  совпадает с экраном входа в дерево тем (`enterTopicSelection`). Формат `topicnav:` — тот же,
  что у кнопки возврата экрана поиска при отсутствующем `TOPIC_NODE` (единый `navButton`,
  issue #141; подписи кнопок различаются).
- Порядок рядов клавиатуры: «🔍 Поиск» + «✍️ Своя тема» → кнопки узлов текущей страницы →
  «🔙 Назад» (только при заданном `TOPIC_NODE`) → пагинация (если страниц больше одной). Новых
  callback-префиксов, ключей контекста и состояний нет.
- **Каталог v2 (issue #166, PR-1).** Кнопка «✅ Выбрать эту тему» удалена: раздел нельзя выбрать как
  тему. Префикс кнопки узла определяет `TopicView.leaf`: лист — `topic:<slug>`, раздел — `topicnav:<slug>`.
  В дереве, поиске и списке тем для LLM-валидации «своей темы» участвуют только видимые узлы
  (`published ∧ enabled`); поиск возвращает только листья.
- `TopicFlowSupport.selectCatalogTopic(chat, slug, messageId)` (вызывается из `Callbacks.TOPIC` и
  `Callbacks.TOPIC_CATALOG`) резолвит `exerciseTopics.find(slug)`: пусто (скрытая тема, черновик,
  неизвестный slug) → `TextResponse(Messages.TOPIC_UNAVAILABLE)`, состояние и контекст чата **не
  меняются**, `EXERCISE_TOPIC` не записывается; раздел (устаревшая кнопка `topic:<раздел>` из старого
  сообщения) → навигация внутрь раздела; лист → шаг тематики. Количество переходов `StateMachine`
  не меняется.
- **Устаревший `EXERCISE_TOPIC`.** `GenerateCbAwaitingExerciseWordSelectionTransition` и
  `InputAwaitingExerciseRemarkTransition` до `rateLimitSupport.allowed` вызывают
  `TopicAccess.requireAccess` (через `ExerciseTopicAvailability.reject`: доступность темы → план) и
  перехватывают `TopicUnavailableException` и `TopicAccessDeniedException` раньше
  `ExerciseGenerationException`: пользователь видит `Messages.TOPIC_UNAVAILABLE` («Эта тема больше
  недоступна. Выберите другую тему из списка.») либо `Messages.PREMIUM_REQUIRED`, чат сбрасывается в
  `STUDENT_OPTIONS`, квота `generate` не списывается. Те же исключения из use case (гонка) обрабатываются
  так же, а не общим `error-message`.

### Доступ FREE/PREMIUM в потоке выбора темы (issue #166, PR-2)

Решение о доступе принимает модуль `exercise` (`TopicAccess`, см. `docs/exercise-access-model.md`);
chatbot только отображает результат и ловит ошибки. `TopicFlowSupport` получил зависимости `TopicAccess` и
`ChatTeacherResolver`.

- **Отметки 💎.** `TopicFlowSupport.accessMarks(chat)` — один вызов `availableTiers` (и один резолв учителя) на
  рендер дерева/поиска; `TopicSelectionView.AccessMarks(availableTiers, customTopicTier)` помечает префиксом
  `Buttons.PREMIUM_MARK` («💎 ») платные **листья** (`TopicView.accessTier`/`TopicButton.tier`) и кнопку
  «✍️ Своя тема», если их tier недоступен плану; разделы не помечаются. Метка стоит в начале подписи, поэтому
  `ViewUtils.truncateButtonLabel` (лимит 64 байта) сохраняет значок при усечении длинного пути в поиске.
  Payload `topic:<slug>` не меняется.
- **Отказ на шаге темы.** `selectCatalogTopic` (`topic:`, `topiccatalog:`) после проверки видимости вызывает
  `requireAccess`: платная тема без доступа → `TextResponse(Messages.PREMIUM_REQUIRED)`; «✍️ Своя тема»
  (`TopicFlowSupport.enterSelf`, `Callbacks.TOPIC_SELF`) — тот же отказ; состояние и контекст чата не
  меняются, режим ввода и LLM-валидация «своей темы» не запускаются, меню дерева остаётся на экране.
  Сообщение — только текст, **без новой кнопки**: новых переходов нет, число переходов `StateMachine` = 266.
- **Генерация и регенерация.** `GenerateExerciseCommand` получает `teacherId` из `ChatTeacherResolver`;
  `requireAccess` выполняется до списания квоты (порядок `requireAccess → allowed → execute`).
- **Тексты.** `Messages.PREMIUM_REQUIRED` и значок `Buttons.PREMIUM_MARK` — в слое представления.

### Экран поиска темы (issue #141)

- Экран входа в поиск (`🔍 Поиск`, callback `topicsearch`) редактирует существующее сообщение
  дерева (`EditMessageText` с тем же `messageId`) и показывает текст `Messages.TOPIC_SEARCH`:
  «🔍 Поиск по темам», пустая строка, «Введите фрагмент названия грамматической темы (например,
  present). Поиск выполняется по всем темам каталога.» Клавиатура — один ряд с единственной
  кнопкой возврата.
- Подпись кнопки возврата на всех экранах потока поиска — «🔙 Назад к списку тем»
  (`Buttons.TOPIC_SEARCH_BACK`): приглашение (`searchPrompt`/`searchPromptFresh`), результаты
  (`searchResults`/`searchResultsFresh`), «🔍 Ничего не найдено» (`searchNothingFound`/
  `searchNothingFoundFresh`). На экранах дерева тем (#140) и подтверждения/ошибки кастомной темы
  подпись остаётся «🔙 Назад» (`Buttons.TOPIC_BACK`).
- Callback-формат не изменился: `navButton(label, slug)` строит `topicnav:` (при отсутствии
  `TOPIC_NODE`) или `topicnav:<node>` — единый для дерева и поиска. Возврат обрабатывает прежний
  `TopicNavCbAwaitingExerciseTopicTransition` → `navigate`: `TOPIC_SEARCH_QUERY` очищается,
  `TOPIC_PAGE = 0`, состояние остаётся `AWAITING_EXERCISE_TOPIC`.
- Пустой/пробельный ввод в `AWAITING_EXERCISE_TOPIC` (`InputAwaitingExerciseTopicTransition`) не
  ищет и не меняет состояние/контекст: возвращается `TopicSelectionView.searchPromptFresh`
  (`TextWithInlineKeyboard` с тем же текстом приглашения и кнопкой возврата по текущему
  `TOPIC_NODE`). Это новое сообщение, поэтому по политике активного inline-меню (#131) прежнее
  отслеживаемое меню удаляется до доставки (замена экрана), а новое становится активным.
- Область поиска не изменилась: `GrammarTopicCatalog.search` ищет по всему активному каталогу
  (подстрока названия, `trim`, без учёта регистра). Тексты результатов («🔍 Найдено:») и пустого
  результата («🔍 Ничего не найдено»), состав кнопок и пагинация `topicpg:prev|next` прежние; новых
  callback-префиксов, ключей контекста, состояний и переходов нет.

### Активный урок: восстановление и завершение (issue #133)

- `ActiveLessonSupport` (`application/statemachine/transition/lesson`) — единая точка активных
  уроков учителя текущего Telegram-чата: `activeLessons(chat)` (`ChatTeacherResolver.studentIds` →
  `FindActiveLesson.findActiveByStudentIds` → имена через `StudentQuery.findStudentsByIds`, порядок
  `startedAt ASC`, уроки удалённых учеников отбрасываются; пустое множество учеников — пустой
  список), `resume(chat, lesson, cleanupMessageId)` (ключи `TEACHER_BOUND_KEYS ∪
  ADMIN_SESSION_KEYS`, затем `selectedStudentId`/`selectedStudentName`/`activeLessonId`, состояние
  `IN_LESSON`, ответ «▶ Урок продолжен: …» с клавиатурой урока) и `finish(chat, lesson,
  cleanupMessageId)` (`EndLesson`, сводка LES-06, `STUDENT_OPTIONS` завершённого ученика, та же
  очистка ключей). Сводка `finish` перечисляет слова урока в порядке добавления из
  `EndLessonResult.wordInfoIds()` (issue #138): карта `id → value` из
  `FindWords.findByDictionaryId` используется только для поиска, порядок обхода словаря не влияет на
  вывод, слова урока, отсутствующие в словаре ученика, отбрасываются с сохранением порядка
  остальных, дубликаты устраняются `.distinct()`; формат `LessonView.finishMenuWithKeyBoard` не
  меняется. Очистка контекста происходит только при фактическом `resume`/`finish`: ответы
  `NO_ACTIVE_LESSON`, `LESSON_NOT_AVAILABLE` и экран выбора контекст и состояние не трогают.
- `FinishLessonTransition implements Transition<Action>` (команда `/finishlesson` и кнопка
  `🏁 Завершить урок` во всех 34 не-`INITIAL` состояниях) выбирает цель по правилам: в состояниях
  урока (`LESSON_STATES` — явный `EnumSet`, не `ChatFlow`) — активный урок `selectedStudentId` из
  `activeLessons(chat)`; иначе 0 уроков → `ℹ️ Нет активного урока` (состояние прежнее), 1 →
  завершить, ≥2 → `LessonView.finishChoice` (кнопки `lesson:finish:<lessonId>`, состояние и контекст
  прежние). В `AWAITING_REGISTRATION_NAME` (чат без учителя) срабатывает общее правило и даёт
  `ℹ️ Нет активного урока`, регистрация продолжается.
- `LessonCbTransition` (callback-префикс `lesson` во всех 34 не-`INITIAL` состояниях,
  `CallbackDispatcher.subAction`) обслуживает `lesson:resume:<lessonId>` и `lesson:finish:<lessonId>`:
  цель ищется только среди `activeLessons(chat)`, иначе — `⚠️ Урок уже завершён или недоступен`
  без изменения состояния и контекста; неизвестный sub-action → `USE_BUTTONS_BELOW`. Cleanup —
  `callback.messageId()`.
- `ActionCbStudentOptionsTransition` (`action:startlesson`): при наличии активного урока ученика
  (общий критерий `ActiveLessonSupport.activeLessonOf(chat, studentId)`) — `resume` без вызова
  `StartLesson`; при гонке `ActiveLessonAlreadyExistsException` — повторный поиск и `resume`,
  иначе `LESSON_NOT_AVAILABLE`. Урок чужого учителя не возобновляется. Подпись кнопки
  `action:startlesson` в меню ученика динамическая (см. раздел «Динамическая подпись кнопки урока
  в меню ученика (issue #153)»): «▶ Продолжить урок» при активном уроке выбранного ученика, иначе
  «▶ Начать урок»; критерий общий с обработчиком.
- `ActiveMenuSupport` при каждом рендере передаёт активные уроки в `MenuView`: меню всегда
  `TextWithInlineKeyboard` с двумя рядами быстрых кнопок (#128); пусто → прежний заголовок
  байт-в-байт + быстрые кнопки; есть уроки → `TextWithInlineKeyboard` со строками
  «▶ Идёт урок: <имя>» (не больше 10 + «…и ещё N») и рядами `lesson:resume:<id>` /
  `lesson:finish:<id>` выше быстрых кнопок, с сохранением `cleanupMessageId`.
- `StartCmdTransition` (`/start`): удаляет только `WORD_FLOW_KEYS` (незавершённое слово), переводит
  чат в `ACTIVE` и рендерит главное меню учителя чата; урок не завершается и не создаётся.

### Динамическая подпись кнопки урока в меню ученика (issue #153)

- **Единый критерий.** `ActiveLessonSupport.activeLessonOf(chat, studentId)` (перенесён из
  `ActionCbStudentOptionsTransition.startLesson`) ищет активный урок ученика среди
  `activeLessons(chat)` (ученики учителя чата, имя найдено); его вызывают и обработчик
  `action:startlesson`, и определение подписи — «подпись ⇔ действие» гарантировано кодом.
  `ActiveLessonSupport.hasActiveLesson(chat)` — только чтение контекста: `SELECTED_STUDENT_ID`
  нет/пустой/не-UUID/значение неожиданного типа → WARN и `false`; `DomainException` резолвера
  учителя → WARN и `false`; прочие исключения не гасятся. Чат, контекст и уроки не меняются.
- **Шов рендера `StudentOptionsSupport`** (`application/statemachine/transition`):
  `options(chat, messageId, name)`, `optionsFresh(chat, name)`, `keyboard(chat)` вызывают
  `StudentView` с `hasActiveLesson(chat)`. Через шов идут все точки рендера меню ученика:
  `StudentSupport.selectStudentOrNotFound` (`/list`, `/find`), `BackCbStudentDetailsTransition`,
  `SelectionBackCbAwaitingExerciseWordSelectionTransition`, `GenerateCbAwaitingExerciseWordSelectionTransition`
  (лимит LLM и ошибка генерации), `ApproveCbExerciseReviewTransition` (с PDF и ошибка PDF),
  `InputAwaitingExerciseRemarkTransition` (ревью недоступно), `CancelFlowRegistrar` (`/cancel` из
  состояний упражнений и словаря), `BackCbStudentDictionaryTransition` («🔙 Назад» из словаря,
  #146).
- **View.** `StudentView.optionsKeyboard(boolean, int)`, `options(int, String, boolean, int)`,
  `optionsFresh(String, boolean, int)` с `dueCount` (issue #102); беспараметрических вариантов нет.
  Первая кнопка — `lessonButton(boolean)`
  (`Buttons.CONTINUE_LESSON` = «▶ Продолжить урок», U+25B6 без VS16 / `Buttons.START_LESSON`), callback
  всегда `action:startlesson`; с #102 добавлен ряд `🔔 К повторению сегодня (N)` (`review:open`) перед
  «🎯 Упражнение» — всего 6 рядов. Экран итога
  `LessonView.finishMenuWithKeyBoard` не меняется (остаётся «▶ Начать урок» и 4 кнопки).
- **Устаревшие кнопки.** Поведение нажатия зависит от фактического состояния (D7): старая
  «▶ Начать урок» при идущем уроке возобновляет его, старая «▶ Продолжить урок» после завершения
  создаёт новый урок либо даёт `LESSON_NOT_AVAILABLE`.
- **Эталоны и производительность.** Переходов 266 (по состоянию #102); `ScreenCatalog` — ключи
  `StudentView#optionsKeyboard(boolean,int)`, `options(int,String,boolean,int)`, `optionsFresh(String,boolean,int)`
  (всего фабрик 77); один рендер меню ученика — 6 SQL-запросов (4 существующих: teacher по chatId,
  id учеников, активные уроки, имена + `getDictionaryId` + `FindDueWords` с #102), без N+1. Тесты: `StudentViewTest`, `ActiveLessonSupportTest`,
  `StudentOptionsSupportTest`, `ActionCbStudentOptionsTransitionTest`, `StateMachineCancelTest`,
  `ActiveLessonSupportQueryCountTest`, `DynamicLessonButtonE2ETest`.

### Навигация «Назад» из словаря (issue #146)

Словарь открывается только из `STUDENT_OPTIONS` (`action:dictionary`), поэтому «🔙 Назад» (`wdback`)
и `/cancel` в `STUDENT_DICTIONARY` возвращают в меню ученика `STUDENT_OPTIONS`, а не в карточку
`STUDENT_DETAILS`. `BackCbStudentDictionaryTransition` зависит только от `StudentOptionsSupport`: берёт
имя из `SELECTED_STUDENT_NAME` (fallback «?»), ставит `STUDENT_OPTIONS` и возвращает `EditMessageText`
с тем же `messageId` через `StudentOptionsSupport.options` (подпись кнопки урока — как в остальных точках
рендера меню). Контекст не мутируется (`DICTIONARY_PAGE` перезаписывается при следующем
`action:dictionary` → `0`). `/cancel`: `CancelRule(STUDENT_OPTIONS, {DICTIONARY_PAGE})` + `optionsFresh`.
Кнопки `wdpg`/`wdpdf`/`wdreset` не меняются. Тесты: `StudentDictionaryTransitionTest`,
`StateMachineCancelTest`, `DictionaryPdfExportE2ETest`, `DynamicLessonButtonE2ETest`,
`ActiveInlineMenuE2ETest`.

### Быстрые кнопки главного меню (issue #128)

🏠 Главное меню: (`ACTIVE`) всегда рендерится новым сообщением с непустой inline-клавиатурой
(`MenuView.render` → `TextWithInlineKeyboard`), reply-клавиатура не используется. Клавиатура:
сначала блок активных уроков (строки «▶ Идёт урок: <имя>», пары `lesson:resume:<id>` /
`lesson:finish:<id>`, лимит 10 + «…и ещё N»), затем два ряда быстрых кнопок:
`[👥 Мои студенты, ➕ Новый студент]` и `[🔍 Найти ученика, 👤 Личный кабинет]`. Подписи —
существующие константы `Buttons` (`LIST_STUDENT`, `NEW_STUDENT`, `FIND_STUDENT`, `ACCOUNT`), новых
публичных view-фабрик нет (`quickNavigationRows()` — `private static`, число фабрик не увеличивается).
Тексты всех вариантов меню (`🏠 Главное меню:`, «сообщение + заголовок», онбординг) не изменились.

- **Callback-префикс `mainmenu`** (`Callbacks.MAIN_MENU`) с payload-токенами `list`, `new`, `find`,
  `account` → wire-формат `mainmenu:<действие>` (≤ 64 байт). Значение не пересекается с payload
  `Callbacks.MENU`/`MAIN`.
- **Композитный переход** `MainMenuCbActiveTransition` (`Transition<Action.Callback>`, пакет
  `transition/active`) — единственная новая запись в таблице переходов `(ACTIVE, mainmenu)`
  (`CallbackDispatcher.exact`); делегирует тем же экземплярам переходов, что и команды: `/list`,
  `/new` (`NewStudentTransition`), `/find`, `/account` (`AccountCmdActiveTransition`, расширен до
  `Transition<Action>` и один экземпляр используется и командой, и композитом). Несовпавший
  payload (`mainmenu`, `mainmenu:bogus`, `mainmenu:list:extra`) → `USE_BUTTONS_BELOW` без смены
  состояния.
- **Активное inline-меню (#131)**: меню — замена экрана (`InlineMenuPolicy` не менялся), после
  доставки его id пишется в `ContextKey.ACTIVE_INLINE_MENU_ID`; уход с меню (команда, быстрая
  кнопка, легаси reply-кнопка) удаляет сообщение меню до доставки нового экрана; возврат «Назад»
  удаляет исходный экран ровно один раз и делает новое меню единственным активным. После `/find`
  активное inline-меню — приглашение поиска (`back:main`), после `/new` активного меню нет.
- **Контекстный ответ (#151)**: префикс `mainmenu` известен машине по регистрации в `ACTIVE`, в
  остальных нерегистрационных состояниях устаревшая кнопка даёт `BUTTON_NOT_ACTIVE` без мутации
  чата и без удаления активного меню; в `INITIAL`/`AWAITING_REGISTRATION_NAME` — default-ответ.
- **Эталоны** (актуальные значения #102): 266 переходов, 46 известных callback-префиксов, 92 пары
  «состояние × префикс» с переходом, 1472 контекстные пары; ответы `defaultResponses` (36 состояний),
  `Buttons.REPLY_BUTTONS` (6), `MenuCommands`/`BotCommands.adminList()` (11 команд для контекстного
  правила; default-scope — 10 без `/admin`, #148), 78 фабрик view-слоя. Тесты: `MenuViewTest`,
  `MainMenuCbActiveTransitionTest`, `MainMenuQuickButtonsEquivalenceTest`,
  `StateMachineWiringTest#mainMenuCallbacksShouldBeWired`, `MainMenuButtonsE2ETest`.

### Оценка упражнения на ревью и витрина «Качество упражнений» (issue #106)

- **Экран ревью.** `ExerciseReviewView.reviewKeyboard()` — два ряда: `[✅ Одобрить (exreview:approve),
  📝 Замечание (exreview:remark, только для доступных LLM-типов)]` и `[👍 Хорошо (exreview:good), 👎 Плохо (exreview:bad)]`; все payload'ы
  ≤ 64 байт. Композитный `ExerciseReviewCbExerciseReviewTransition` диспатчит `approve`/`remark`/`good`/`bad`;
  неизвестный payload → `USE_BUTTONS_BELOW`.
- **Оценка.** `RateCbExerciseReviewTransition` (один класс, два экземпляра GOOD/BAD; зависимости
  `FeedbackRating`, `RateExercise`, `ChatTeacherResolver`, константа подтверждения): сначала проверяет
  наличие `EXERCISE_ID` в контексте (иначе `USE_BUTTONS_BELOW` без вызова use case), затем резолвит
  `TeacherId` по chatId и вызывает `RateExercise`; `ExerciseNotFoundException` → `USE_BUTTONS_BELOW`;
  результат — `TextResponse(Messages.EXERCISE_FEEDBACK_SAVED_GOOD/BAD)`. Состояние `EXERCISE_REVIEW` и
  контекст флоу не изменяются, `chat.updateState`/`remove` не вызываются; `TextResponse` без клавиатуры
  по R8 сохраняет активное inline-меню ревью (инвариант #131), кнопки одобрения/замечания/оценки
  продолжают работать.
- **Витрина.** `ChatState.ADMIN_FEEDBACK` (флоу `MAIN`), вход из `ADMIN_MENU` кнопкой
  «📊 Качество упражнений:» (`adm:feedback`, `FeedbackCbAdminMenuTransition`: `AdminGuard` → гейт, затем
  `AdminView.feedback(ExerciseFeedbackQuery.overview())`). `AdminFeedbackCbTransition`: `adm:back:menu` →
  `EditMessageText` того же сообщения в `ADMIN_MENU` (`AdminView.menuKeyboard()`) + очистка
  `ADMIN_SESSION_KEYS`; прочие `adm:*` → `TextResponse(ADMIN_FEEDBACK_HINT)`; не-админ →
  `ADMIN_ACCESS_DENIED` без смены состояния. `/cancel` в `ADMIN_FEEDBACK` → `ADMIN_MENU` + очистка
  `ADMIN_SESSION_KEYS`. Раздел read-only, `audit_log` не пополняется.
- **Текст витрины** (`AdminView.feedback`): заголовок, секция «👎 Последние (N из M)» (≤ 10; тема
  обрезается до 80 символов с «…», дата — `dd.MM.yyyy HH:mm` через `RATED_AT_FORMATTER`), агрегат
  top-10 из полного агрегата порта (`👍 X / 👎 Y — Z %`), пустые состояния
  `ADMIN_FEEDBACK_EMPTY`/`ADMIN_FEEDBACK_NO_BAD`, маркер `ADMIN_FEEDBACK_TRUNCATED` при
  `totalBad > recentBad.size()`, `aggregates.size() > 10` или превышении бюджета 4096 символов.
- **API модуля `exercise`.** `RateExercise` (с `MetricsAwareRateExercise` — счётчик
  `eta.exercise.feedback{rating,type}`), `ExerciseFeedbackQuery.overview()` — 2 SQL-проекции без N+1.
- **Эталоны:** `StateMachineTransitionSetTest` (266 переходов), `ChatFlowTest` (36 состояний, `MAIN` 21),
  `DefaultResponsesGoldenTest` (36 кейсов, `ADMIN_FEEDBACK` → `ADMIN_FEEDBACK_HINT`),
  `ContextualButtonMatrixTest`/`ContextualCommandMatrixTest`, `ScreenButtonHandlerGuardTest` (78 фабрик),
  `ReplyKeyboardPolicyTest` (36 состояний), `ExerciseReviewViewTest` (2 ряда кнопок).

### View (презентация, `view/`)
Статические билдеры `ActionResult`: `MenuView` (главное меню — всегда `TextWithInlineKeyboard` без reply-клавиатуры: при активных
уроках — блок «▶ Идёт урок: <имя>» и inline-пары «Продолжить»/«Завершить», не больше 10 строк +
«…и ещё N», подписи через `ViewUtils.truncateButtonLabel`; ниже — два ряда быстрых кнопок
`mainmenu:*` (#128); навигация также доступна через нативное Telegram-меню команд),
`StudentView` (список/опции/карточка ученика, поиск `searchPrompt`/`searchResults`,
клавиатуры уровней CEFR: смена уровня `levelKeyboardWithBack(Optional<CefrLevel>)` помечает текущий
уровень ученика префиксом «✓ » (`Buttons.CURRENT_LEVEL_MARK`, #130), `levelKeyboard()` (создание
ученика) — без маркера, `optionsKeyboard(boolean, int)` / `options(int,String,boolean,int)` /
`optionsFresh(String,boolean,int)` с кнопкой `▶ Продолжить урок` (`Buttons.CONTINUE_LESSON`) при активном
уроке выбранного ученика или `▶ Начать урок` без него (#153), кнопка «🗑 Удалить ученика» в карточке,
экран `deleteConfirmation`, рендер `deletedStudentsList`/`studentNotFoundOrDeleted`),
`Chat` хранит `STUDENT_DELETE_CONFIRMATION` в контексте как [ID ученика, messageId, UUID открытия] (#209); при выходе из `AWAITING_STUDENT_DELETE` привязка очищается.
`StudentDictionaryView` (меню «Словарь»:
при `totalPages > 1` первой строкой текста — индикатор «Страница N/M» (`ViewUtils.pageIndicator`),
пагинация (ряд «⬅️/➡️» через `ViewUtils.appendPaginationRow`), кнопка «↺» только для LEARNED, кнопка
«📄 Экспорт в PDF» над «Назад» при непустом словаре; порядок: «↺» → «⬅️/➡️» → «Экспорт» → «Назад»), `WordView` (`posMenu` из четырёх кнопок,
`wordConfirmation`, `translationChoice`, `manualTranslationPrompt`, `posLabel`, `statusLabel`,
маппинг payload → `PartOfSpeech` в т.ч. `EXPRESSION`),
`LessonView` (клавиатура урока — только «🏁 Завершить урок», сводка завершения с опциональным
`cleanupMessageId`, экран выбора урока для завершения `finishChoice`),
`ExerciseView` (три формата генерации, трёхблочная подсказка `CHOOSE_EXERCISE_TYPE_HINT` и
распознавание двух снятых callback), `TopicSelectionView` (дерево тем, поиск — информативное приглашение
`searchPrompt`/`searchPromptFresh` с кнопкой «🔙 Назад к списку тем», результаты/пустой результат,
«✍️ Своя тема», подтверждение, шаг тематической темы с кнопкой «⏭ Пропустить»),
`ExerciseWordSelectionView` (шаг выбора слов: toggle ✓/○;
порядок клавиатуры «слова → ряд «⬅️/➡️» (`expg`) → фильтры по статусу → «Готово» → «Назад»»; при
`totalPages > 1` под приглашением строка «Страница N/M» — одинаково в `selection` и `selectionFresh`;
предупреждение о продолжении без слов для LLM или подсказка о четырёх парах для Matching).

Словари констант — единый источник для рендера и парсинга:
- `Buttons` — тексты кнопок + `REPLY_BUTTONS` (множество reply-кнопок для `UpdateParser`)
- `Callbacks` — префиксы и payload колбэков (`"student"`, `"action"`, `"pos"`, `"level"`,
  `"translation"`, `"own"`, `"onboarding"`, `"lesson"` (`"resume"`/`"finish"`), ...)
- `Commands` — команды (`"/register"`, `"/new"`, `"/find"`, `"/account"`, `"/cancel"`, ...)
- `MenuCommands` — единый источник набора команд нативного меню (`MenuCommand(command,
  description)`, `BASE` 10 + `ADMIN_ENTRY` + `ALL` 11, `contains(String)`), issue #129/#148
- `ContextualCommandResponder` (`@Component`) — правило контекстного ответа на команду меню без
  перехода (`UnmatchedCommandResponder`): `INITIAL`/`AWAITING_REGISTRATION_NAME` и неизвестные
  команды → `Optional.empty()`, `/register` → `ALREADY_REGISTERED`, остальные команды меню →
  `TextResponse(COMMAND_AVAILABLE_FROM_MAIN_MENU.formatted(cmd))`
- `ContextualButtonResponder` (`@Component`) — правило контекстного ответа на неактуальную
  кнопку (`UnmatchedButtonResponder`, #151): `INITIAL`/`AWAITING_REGISTRATION_NAME` (общий
  `REGISTRATION_STATES` командного responder'а), `null` и не-кнопочные `Action` →
  `Optional.empty()`, иначе `TextResponse(BUTTON_NOT_ACTIVE)`
- `Messages` — тексты сообщений (в т.ч. `SUPPORT_HISTORY_TRUNCATED` «⚠️ Показаны последние %d сообщений» и `SUPPORT_MESSAGE_VALIDATION_FAILED` для отклонённого ввода поддержки)
- `util/ViewUtils.createCallbackData(...)` — сборка `"prefix:payload"` через
  `CallbackData.of(...).raw()` (симметрично разбору); при превышении лимита Telegram
  callback data (64 байта UTF-8) логирует WARN (fail-soft, payload не усекается)
- `util/ViewUtils.truncateButtonLabel(...)` — транкирование подписи inline-кнопки до 64 байт
  UTF-8 с «…»; `pageCount/hasPrev/hasNext/pageSlice` — хелперы пагинации
- `util/ViewUtils.appendPaginationRow(keyboard, page, totalPages, callbackPrefix)` — единая сборка
  ряда «⬅️/➡️» (`<prefix>:prev|next`, ряд добавляется только если непустой; `void`, чтобы не считаться
  фабрикой экрана в `ScreenButtonHandlerGuardTest`); используется `ExerciseWordSelectionView`,
  `StudentDictionaryView`, `TopicSelectionView`. `util/ViewUtils.pageIndicator(page, totalPages)` —
  строка «Страница N/M» (`Messages.PAGE_INDICATOR`, N 1-based) при `totalPages > 1`, иначе `""`
  (#143, #145)


## Визуальный стиль (issue #108)

Единый визуальный язык Telegram-бота: единственный каталог глифов, единые правила их применения,
единый формат заголовков и текстов, русский язык подписей. Структурные гарды (plain JUnit, без
Spring): `GlyphCatalogTest` (правила каталога и инварианты кнопок), `GlyphLiteralGuardTest`
(запрет эмодзи-литералов вне каталога в поверхности `chatbot/**`, `exercise/**`, `generator/**` и
`interactive-result.html`), `ScreenHeaderFormatTest` (формат заголовков всех фабрик
`ScreenCatalog`, captions/уведомлений и рефлексия по всем `String`-константам `Messages`).

### Каталог глифов `Glyphs`

Единственное место объявления глифов — `Glyphs` в `shared.api` (named interface `shared`, доступен
`chatbot`, `exercise`, `generator` без новых зависимостей). Константы именуются по семантической
роли; каждая содержит ровно один глиф (code point или ZWJ-последовательность). Тексты и шаблоны
остаются в `Buttons`/`Messages`/`*View`, где глифы подставляются константами `Glyphs`.

| Константа | Глиф | Кодпоинты | Роль |
|---|---|---|---|
| `MAIN_MENU` | 🏠 | U+1F3E0 | Заголовок главного меню. |
| `TELEGRAM_MENU` | ☰ | U+2630 | Кнопка меню Telegram (текст онбординга). |
| `BACK` | 🔙 | U+1F519 | Возврат назад. |
| `CANCEL` | ✖️ | U+2716 U+FE0F | Отмена действия. |
| `CONFIRM` | ✅ | U+2705 | Подтверждение / готово. |
| `SUCCESS` | ✅ | U+2705 | Успех (совмещено с CONFIRM). |
| `VERDICT_CORRECT` | ✅ | U+2705 | Вердикт «верно» (совмещено с CONFIRM). |
| `WORD_LEARNED` | ✅ | U+2705 | Статус слова «выучено» (совмещено с CONFIRM). |
| `ERROR` | ❌ | U+274C | Ошибка. |
| `VERDICT_WRONG` | ❌ | U+274C | Вердикт «неверно» (совмещено с ERROR). |
| `WARNING` | ⚠️ | U+26A0 U+FE0F | Предупреждение / сбой / ограничение. |
| `INFO` | ℹ️ | U+2139 U+FE0F | Нейтральное уведомление. |
| `PENDING` | ⏳ | U+23F3 | Ожидание / выполнение. |
| `SEARCH` | 🔍 | U+1F50D | Поиск. |
| `PAGE_PREV` | ⬅️ | U+2B05 U+FE0F | Пагинация «назад». |
| `PAGE_NEXT` | ➡️ | U+27A1 U+FE0F | Пагинация «вперёд». |
| `SELECTED` | ✓ | U+2713 | Отметка «выбрано» (без U+FE0F; `CURRENT_LEVEL_MARK = SELECTED + " "`). |
| `UNSELECTED` | ○ | U+25CB | Отметка «не выбрано». |
| `PLAY` | ▶ | U+25B6 | Урок: запуск / продолжение; «продолжить». |
| `LESSON_FINISH` | 🏁 | U+1F3C1 | Завершение урока. |
| `STUDENT` | 🧑‍🎓 | U+1F9D1 U+200D U+1F393 | Ученик (ZWJ-последовательность). |
| `TEACHER` | 👨‍🏫 | U+1F468 U+200D U+1F3EB | Учитель (ZWJ-последовательность). |
| `STUDENTS_LIST` | 👥 | U+1F465 | Список учеников. |
| `DICTIONARY` | 📚 | U+1F4DA | Словарь. |
| `EXERCISE` | 🎯 | U+1F3AF | Упражнение. |
| `TOPIC` | 🗂️ | U+1F5C2 U+FE0F | Тема / каталог тем. |
| `ACCOUNT` | 👤 | U+1F464 | Личный кабинет. |
| `SUPPORT` | 💬 | U+1F4AC | Поддержка. |
| `ADMIN` | 🛡 | U+1F6E1 | Админка. |
| `THREADS` | 📨 | U+1F4E8 | Обращения поддержки в админке. |
| `PREMIUM` | 💎 | U+1F48E | Платный доступ. |
| `WORD_NEW` | 🆕 | U+1F195 | Статус слова «новое». |
| `WORD_IN_PROGRESS` | 🔄 | U+1F504 | Статус слова «в процессе» (совмещено с CHANGE). |
| `CHANGE` | 🔄 | U+1F504 | Изменить / обновить (совмещено с WORD_IN_PROGRESS). |
| `ADD` | ➕ | U+2795 | Добавить (новый студент). |
| `DETAILS` | 📋 | U+1F4CB | Детали / карточка. |
| `DELETE` | 🗑 | U+1F5D1 | Удалить. |
| `WRITE` | ✍️ | U+270D U+FE0F | Ввод / написать (своя тема, свой перевод, ответ, замечание). |
| `SKIP` | ⏭ | U+23ED | Пропустить. |
| `EXPORT_PDF` | 📄 | U+1F4C4 | Экспорт PDF. |
| `RESET` | ↺ | U+21BA | Сброс статуса слова. |
| `NOTE` | 📝 | U+1F4DD | Пометка / запись / слова урока (совмещено с REMARK). |
| `REMARK` | 📝 | U+1F4DD | Замечание к упражнению (совмещено с NOTE). |
| `STATS` | 📊 | U+1F4CA | Показатель / уровень. |
| `DATE` | 📅 | U+1F4C5 | Дата. |
| `DURATION` | ⏱ | U+23F1 | Длительность. |
| `LINK` | 🔗 | U+1F517 | Ссылка / публикация. |
| `LOCK` | 🔒 | U+1F512 | Закрыть обращение. |
| `SUBSCRIPTIONS` | 💳 | U+1F4B3 | Подписки. |
| `HELP` | 📖 | U+1F4D6 | Справка. |
| `GREETING` | 👋 | U+1F44B | Приветствие. |
| `TYPE_GAP_FILL` | ✏️ | U+270F U+FE0F | Тип «Fill in the blank». |
| `TYPE_MULTIPLE_CHOICE` | 🔤 | U+1F524 | Тип «Multiple choice». |
| `TYPE_OPEN_CLOZE` | ✏️ | U+270F U+FE0F | Тип «Open cloze» (#103; совмещено с TYPE_GAP_FILL). |
| `TYPE_SENTENCE_TRANSFORMATION` | ✏️ | U+270F U+FE0F | Тип «Sentence transformation» (#103; совмещено с TYPE_GAP_FILL). |
| `TYPE_MATCHING` | 🔗 | U+1F517 | Тип «Matching» (#103; совмещено с LINK). |
| `REVIEW_DUE` | 🔔 | U+1F514 | Напоминание о повторении SRS (#102). |
| `REVIEW_START` | 🎯 | U+1F3AF | «Повторить сейчас» (#102; совмещено с EXERCISE). |
| `PROGRESS` | 📈 | U+1F4C8 | Прогресс ученика (#104). |
| `RATING_GOOD` | 👍 | U+1F44D | Оценка упражнения «Хорошо» (#106). |
| `RATING_BAD` | 👎 | U+1F44E | Оценка упражнения «Плохо» (#106). |
| `POS_NOUN` | 📛 | U+1F4DB | Часть речи «Существительное». |
| `POS_VERB` | 🏃 | U+1F3C3 | Часть речи «Глагол». |
| `POS_ADJECTIVE` | 🎨 | U+1F3A8 | Часть речи «Прилагательное». |
| `POS_EXPRESSION` | 🗣️ | U+1F5E3 U+FE0F | Часть речи «Выражение». |

Канонические формы зафиксированы явно: U+FE0F входит в константу там, где нужен
(`CANCEL` ✖️, `WARNING` ⚠️, `INFO` ℹ️, `TOPIC` 🗂️, `PAGE_PREV` ⬅️, `PAGE_NEXT` ➡️, `WRITE` ✍️,
`TYPE_GAP_FILL`/`TYPE_OPEN_CLOZE`/`TYPE_SENTENCE_TRANSFORMATION` ✏️, `POS_EXPRESSION` 🗣️);
дублирующие формы одного символа (с/без U+FE0F) запрещены. ZWJ-глифы `STUDENT` 🧑‍🎓 и `TEACHER` 👨‍🏫
объявлены одной константой. `Buttons.CURRENT_LEVEL_MARK = Glyphs.SELECTED + " "` = `"\u2713 "`
(U+2713 без U+FE0F); `Buttons.PREMIUM_MARK = Glyphs.PREMIUM` (💎), отметка всегда в префиксе и
переживает `ViewUtils.truncateButtonLabel` (64 байта UTF-8).

**`Glyphs.SHARED_GLYPH_ROLES`** — единственные допустимые совмещения ролей на одном глифе:

- `{CONFIRM, SUCCESS, VERDICT_CORRECT, WORD_LEARNED}` → ✅
- `{ERROR, VERDICT_WRONG}` → ❌
- `{CHANGE, WORD_IN_PROGRESS}` → 🔄
- `{NOTE, REMARK}` → 📝
- `{EXERCISE, REVIEW_START}` → 🎯
- `{TYPE_GAP_FILL, TYPE_OPEN_CLOZE, TYPE_SENTENCE_TRANSFORMATION}` → ✏️
- `{LINK, TYPE_MATCHING}` → 🔗

### Формат заголовков и текстов

- **Класс A** (меню/список/карточка): `<глиф> <Название>:` — заглавная буква, без завершающей
  точки; карточка — `<глиф> <Роль>: <значение>`. Примеры: `🏠 Главное меню:`,
  `👥 Ваши ученики:`, `🔍 Найдено:`, `📚 Словарь:`, `🎯 Выберите слова для упражнения:`,
  `🗂️ Выберите грамматическую тему:`, `🔔 К повторению:`, `📈 Прогресс:`, `📅 Урок: <дата>`,
  `📊 Качество упражнений:`, `🧑‍🎓 Ученик: <имя>`, `🗂️ Тема: <название>`.
- **Класс B** (подтверждение/статус/результат/предупреждение/ошибка): `<глиф> <Название>` — без
  завершающей точки и без `!` в первой строке; далее может идти тело. Примеры:
  `🎯 Упражнение сгенерировано`, `📚 Словарь пуст`, `🏁 Урок завершён`, `⚠️ Ученик не найден или удалён`,
  `✅ Сообщение отправлено в поддержку`, `✅ На сегодня всё повторено`, `💬 Поддержка`.
- **Класс C** (сервисная подсказка, инструкция, prompt ввода, default-ответ): заголовка с маркером
  нет. Глифы внутри допустимы только как часть названия кнопки/типа (`⏭ Пропустить`,
  `✏️ Fill in the blank`). Тексты без заголовка: `CHOOSE_EXERCISE_TYPE`, `CHOOSE_EXERCISE_TYPE_HINT`,
  `TOPIC_SELECTION`, `TOPIC_UNAVAILABLE`, `TOPIC_SELF_INPUT`, `TOPIC_EMPTY`, `TOPIC_TOO_LONG`,
  `THEMATIC_TOPIC_PROMPT`, `THEMATIC_TOPIC_EMPTY`, `THEMATIC_TOPIC_TOO_LONG`, `CHOOSE_STUDENT`,
  `NOTHING_TO_CANCEL`, `SEARCH_PROMPT`, `TRANSLATION_PROMPT`, `CHOOSE_POS`, `EXERCISE_ENTER_ANSWER`,
  `EXERCISE_REVIEW_HINT`, `EXERCISE_REVIEW_HINT_NO_REMARK`, `EXERCISE_REMARK_PROMPT`,
  `EXERCISE_PASSED_LABEL`, `EXERCISE_FAILED_LABEL`, `CHOOSE_LEVEL`, `CHOOSE_NEW_LEVEL`,
  `ENTER_STUDENT_NAME`, `ENTER_NEW_STUDENT_NAME`, `ENTER_YOUR_NAME`, `ENTER_TRANSLATIONS`,
  `ENTER_WORD_IN_ENGLISH`, `ENTER_EXERCISE_TOPIC`, `ENTER_EXERCISE_GRAMMAR`, `LESSON`,
  `LESSON_INSTRUCTION`, `ACTIVE_LESSONS_MORE`, `NO_STUDENTS`, `UNKNOWN_COMMAND`,
  `ALREADY_REGISTERED`, `COMMAND_AVAILABLE_FROM_MAIN_MENU`, `USE_BUTTONS_BELOW`, `PLEASE_SEND_TEXT`,
  `WELCOME`, `REVIEW_WORD_LINE`, `PROGRESS_RANGE`, `PROGRESS_RANGE_ALL_TIME`,
  `PROGRESS_LEARNED_EMPTY`, `PROGRESS_LESSONS_EMPTY`, `PROGRESS_WORD_LINE`, `PROGRESS_LESSON_LINE`,
  `PROGRESS_LESSON_DETAIL_EMPTY`, `PAGE_INDICATOR`, `ACCOUNT_HINT`, `SUPPORT_HINT`,
  `SUPPORT_MESSAGE_VALIDATION_FAILED`, `ADMIN_MENU_HINT`, `ADMIN_TEACHERS_HINT`,
  `ADMIN_TEACHER_STUDENTS_HINT`, `ADMIN_THREADS_HINT`, `ADMIN_THREAD_VIEW_HINT`,
  `ADMIN_FEEDBACK_HINT`, `ADMIN_FEEDBACK_TRUNCATED`, `ADMIN_THREAD_NOT_FOUND`.
- **`KEYBOARD_ONLY`** — фабрики, возвращающие только клавиатуру без текста:
  `StudentView#optionsKeyboard`, `StudentView#levelKeyboard()`, `StudentView#levelKeyboardWithBack`,
  `AdminView#menuKeyboard()`.
- **Mixed-исключения** (первая строка — сообщение/аргумент вызывающего перехода):
  `MenuView#activeMenuWithMessage*` (статус + заголовок), `ExerciseReviewView#reviewWithMessage`
  (статус + ревью), `LessonView#lessonKeyboard*` (сообщение перехода + reply-клавиатура),
  `TopicSelectionView#customPrompt` / `#thematicPrompt` (сообщение перехода),
  `TopicSelectionView#tree` (заголовок формирует `TopicFlowSupport.renderTree`),
  `WordView#rateLimitExceededPos` (предупреждение + POS-клавиатура),
  `WordView#manualTranslationPrompt` (карточка + предупреждение + инструкция),
  `ExerciseWordSelectionView#selectionWithNotice` (notice перехода + экран выбора класса A).
  `Messages.PREMIUM_REQUIRED` — явное исключение класса B (первая строка содержит предложение с
  точкой); пять меток типов упражнений (`FILL_IN_THE_BLANK`, `MULTIPLE_CHOICE`, `OPEN_CLOZE`,
  `SENTENCE_TRANSFORMATION`, `MATCHING`) — согласованные английские исключения R29.
- Маркер в подписи/строке — только в префиксе и отделён ровно одним пробелом; суффиксный маркер
  (`name + " 🛡"`) запрещён (список учителей админки — префикс `🛡 <имя>`). Поле/значение — через
  `: `; запись словаря — `слово: переводы (POS, статус)` (например,
  `apple: яблоко (📛 Существительное, ✅ Выучено)`). Подпись кнопки слова на экране выбора слов —
  `⟨✓|○⟩ слово: переводы (⟨глиф POS⟩, ⟨глиф и подпись статуса⟩)`: текстовая подпись POS с кириллицей
  не помещается в 64 байта вместе с переводом и статусом, поэтому часть речи передаётся глифом каталога
  (`WordView.posGlyph`), статус — глифом и полной русской подписью, а переводы (у экстремально
  длинного слова — и само слово) усекаются с «…» по остатку бюджета
  (`ViewUtils.truncateToBytes`, например `✓ apple: яблоко (📛, 🆕 Новое)` — 47 байт). `·` допустим
  только в шаблонах подписей кнопок
  действий урока (`▶ Продолжить · <имя>`, `🏁 Завершить · <имя>`, `📅 <дата> · <мин> · <N> слова`).
- Завершающая пунктуация статусов (класс B) — без `!`; тексты plain (без `parse_mode`), лимиты
  Telegram: сообщение ≤ 4096, caption ≤ 1024, подпись кнопки ≤ 64 байт UTF-8. Причина отказа
  `Messages.TOPIC_INVALID` приходит из LLM-валидации, поэтому нормализуется в `TopicSelectionView.invalid`
  (пустая/пробельная → «Тема не распознана как грамматическая», первая буква — заглавная, завершающая
  пунктуация снимается), и первая строка всегда отвечает классу B.

### Язык подписей и согласованные исключения

Все подписи кнопок и пользовательские тексты — на русском. Вне перевода остаются: коды CEFR
(`A1`…`C2`), `PDF`, `AI` и все пять названий типов упражнений `Fill in the blank` /
`Multiple choice` / `Open cloze` / `Sentence transformation` / `Matching` (совпадают с
`ExerciseType.label()` в бейджах PDF и интерактивной страницы). Части речи в боте — `📛 Существительное`,
`🏃 Глагол`, `🎨 Прилагательное`, `🗣️ Выражение`; статусы слов — `🆕 Новое`, `🔄 В процессе`,
`✅ Выучено`. Известное следствие (вне объёма #108): словарный PDF сохраняет английские заголовки
групп (`Noun`/`Verb`/`Adjective`/`Expression`) и названия типов — расхождение «бот ↔ документ».

## Application Layer

- `ChatService` — загрузка/сохранение `Chat` через `ChatRepository` (`getOrCreate`, `save`)

## Инфраструктура (`infrastructure/bot`)
- `UpdateParser` — `Update` → `Action`: callback-данные разбираются один раз в
  `CallbackData.parse(...)` (`prefix:part[:part…]`); `BOT_COMMAND` entity → `Action.Command`;
  текст из `Buttons.REPLY_BUTTONS` → `Action.Button`; остальной текст → `Action.Input`
- `EnglishTutorBot` — `TelegramLongPollingBot`: chatId → `ChatService.getOrCreate` → снапшот
  отслеживаемого id активного inline-меню (`activeInlineMenuId`, fail-soft чтение) →
  `UpdateParser` → индикатор «⏳ Генерирую упражнение…» для `AWAITING_EXERCISE_WORD_SELECTION` +
  callback `exdone`/`excont`, «⏳ Проверяю тему…» для `AWAITING_CUSTOM_TOPIC` + Input и
  «⏳ Перевожу…» для `IN_LESSON` + Input и `AWAITING_POS` + callback `pos:*` (issue #134;
  на шаге тематической темы `AWAITING_EXERCISE_THEMATIC_TOPIC` индикатор не отправляется) и
  «⏳ Формирую PDF словаря…» только для `STUDENT_DICTIONARY` + callback `wdpdf` (#200) →
  `StateMachine.applyAction` → уборка индикатора перевода, темы или упражнения → `InlineMenuPolicy.plan(trackedBefore,
  oldState != newState, result)` → применение известного до доставки отслеживания к `Chat` →
  `ChatService.save` → `deleteStaleMessages` (удаление `cleanupMessageId` и предыдущего активного
  inline-меню, fail-soft) → скрытие reply-клавиатуры → `deliver` (возвращает id последнего
  отправленного сообщения с непустой inline-клавиатурой) → запись `ACTIVE_INLINE_MENU_ID` и
  дополнительный fail-soft `save` при новом меню → (шаг 10, #148) `syncChat(chatId)` для точного
  `/start` → уборка индикатора экспорта после отправки PDF или штатного текста ошибки,
  без удаления или изменения меню словаря. `finally` охватывает шаги 3–10: при исключении
  оставшийся индикатор удаляется до `handleError`/`sendNotice`/`reRender`. Id индикатора локален
  для апдейта; не более одной попытки удаления, сбои показа и удаления — fail-soft WARN.
  `SendMessageConverter` → порт `ResponseSender`
  (send/edit/delete). `SendDocuments` отправляется батчем: документы по одному, затем текст с
  inline-клавиатурой. Скрытие reply-клавиатуры (`ReplyKeyboardRemove` + удаление служебного
  сообщения, шаг 7) — одна точка вызова: `ReplyKeyboardPolicy.shouldRemove(old, new)`
  (`chatbot.infrastructure.bot`, package-private, без Spring и I/O, design D2 #151):

  `shouldRemove(old, new)` истинно, когда `old != new` и выполнено хотя бы одно условие:
  `old == ACTIVE`, `new == ACTIVE`, либо `old` — состояние урока
  (`LessonStates.ALL`: `IN_LESSON`, `AWAITING_POS`, `AWAITING_TRANSLATION_CHOICE`,
  `AWAITING_MANUAL_TRANSLATION`, `AWAITING_DEDUP`) и `new` — не состояние урока. Внутри урока
  клавиатура не снимается; без смены состояния снятия нет; за один апдейт — не более одного
  снятия; переход `AWAITING_POS → ACTIVE` даёт ровно одну пару «отправить/удалить».

  `LessonStates` (`domain/chat`) — единственное определение пяти состояний урока (используется и
  `FinishLessonTransition`, и `ReplyKeyboardPolicy`); оно не выводится из `ChatFlow`
  (`ChatFlowGuardTest`).
  Служебные update (`my_chat_member` — кик, смена статуса) пропускаются до обёртки конвейера.
  Исключения конвейера классифицируются `BotErrorMapper` и обрабатываются политикой из
  `handleError` (см. «Обработка ошибок конвейера»); сбои вспомогательных шагов активного
  inline-меню локальны (WARN) и в `handleError` не попадают.
- `BotInitializer`, `SendMessageConverter` (в т.ч. `convertDocument` /
  `convertTextWithInlineKeyboard`; `SendDocuments` конвертером не разбирается — обрабатывается ботом).
  Все текстовые выходы (`buildText`/`buildInline`/`buildReply`/`buildEdit`) проходят защитную
  `truncateText` до лимита Telegram 4096 символов (code-point-aware, без разрыва суррогатной пары);
  caption у `SendDocument` не обрезается (non-goal).
- `BotCommands` — публичные команды нативного Telegram-меню (включая `/account` «Личный кабинет»);
  два явных списка из единого источника `view.MenuCommands`: `defaultList()` (10 команд без
  `/admin`) и `adminList()` (11 команд, `/admin` последней), плюс `forRole(boolean admin)`
  (#129/#148). Ролевая видимость `/admin`: default-scope при старте — 10 команд без `/admin`;
  chat-scoped (`BotCommandScopeChat`) список — 11 команд для `teacher.admin = true` и 10 команд
  для учителя без роли; для чата без учителя вызовов нет (действует default-список).
- `CommandMenuSender` — отдельный исходящий порт регистрации меню
  (`void setMyCommands(SetMyCommands) throws TelegramApiException`); продакшн-адаптер
  `TelegramCommandMenuSender` (`@Component`, `@ConditionalOnProperty(telegram.bot.enabled)`)
  делегирует в `execute(...)` бота через `ObjectProvider<EnglishTutorBot>` (разрыв цикла).
  `SetMyCommands` остаётся вне порта `ResponseSender`.
- `CommandMenuSynchronizer` (`@Component`, `@ConditionalOnProperty(telegram.bot.enabled)`,
  зависимости `CommandMenuSender`, `FindTeacher`, `TeacherDirectory`) — единая точка сверки меню
  (#148): `syncDefault()` (scope и `languageCode` не задаются), `syncAllTeacherChats()` (по одному
  chat-scoped вызову на чат из `TeacherDirectory.findAllTelegramChats()`, сбой одного чата не
  останавливает остальные), `syncOnStartup()` = `syncDefault()` затем `syncAllTeacherChats()`,
  `syncChat(long)` — после `/start` (нет учителя → вызова нет). Fail-soft: любой сбой Telegram API
  или чтения БД → WARN, наружу не бросается, `UNEXPECTED_ERROR`/ERROR-логов нет.
- `BotRegistrar` / `TelegramBotRegistrar` — seam регистрации бота (`BotSession register(LongPollingBot)`):
  `TelegramBotRegistrar` (`@Component`, `@ConditionalOnProperty(telegram.bot.enabled)`) лениво
  создаёт `TelegramBotsApi(DefaultBotSession.class)` внутри `register`; `BotInitializer` принимает
  `BotRegistrar` и `CommandMenuSynchronizer` и в `@PostConstruct init()` выполняет `register(bot)` →
  `botHealthMetrics.sessionStarted(session)` → `commandMenuSynchronizer.syncOnStartup()` (при ошибке
  регистрации сверка не выполняется).
- Хук `/start` в `EnglishTutorBot`: после доставки ответа (шаг 10) для точного `Action.Command` с
  `Commands.START` вызывается `commandMenuSynchronizer.syncChat(chatId)` (не более одного вызова на
  `/start`, fail-soft). Принятое ограничение: `/start@<bot>` и `/start <payload>` не совпадают с
  `Commands.START` и меню не синхронизируют (маршрутизация стейт-машины у них прежняя); меню
  обновится при следующем точном `/start` или рестарте. На прочих апдейтах вызовов меню нет.
  Роль `teacher.admin` меняется только SQL-ом: промоушен/демоушен видны на ближайшем `/start`
  (или при старте по сверке); клиент Telegram может применить новый список с задержкой.
  Строки учителей с нечисловым `TELEGRAM`-идентификатором пропускаются с WARN в
  `JpaTeacherRepository.findAllTelegramChats()` и не отменяют сверку остальных чатов.
- `ResponseSender` — порт исходящих вызовов конвейера: `Message send(SendMessage)`,
  `void send(SendDocument)`, `void edit(EditMessageText)`, `void delete(DeleteMessage)`, каждый
  `throws TelegramApiException`. `EnglishTutorBot` отправляет все ответы конвейера только через порт.
  Продакшн-адаптер `TelegramResponseSender` (`@Component`, `@ConditionalOnProperty(telegram.bot.enabled)`)
  хранит `DefaultAbsSender` (бот через `@Lazy` — разрыв цикла бот↔порт↔бот) и делегирует в `execute(...)`
  без изменения семантики; `SetMyCommands` остаётся вне порта `ResponseSender` (отдельный порт
  `CommandMenuSender`)

### Активное inline-меню (issues #131/#135/#139)

- **Инвариант:** после обработки каждого апдейта в чате остаётся не больше одного сообщения бота
  с непустой inline-клавиатурой (хотя бы одна кнопка в любом ряду). Сообщения без клавиатуры,
  с reply-клавиатурой, документы, push-уведомления и служебные сообщения конвейера активным
  меню не считаются. Сообщения, отправленные до деплоя фикса, и сообщения, которые не удалось
  удалить, в инварианте не учитываются (F3); их кнопки обрабатываются прежней маршрутизацией
  состояний (вне scope: #129, #151).
- **Хранение:** id активного inline-меню — `ContextKey.ACTIVE_INLINE_MENU_ID`
  (`"activeInlineMenuId"`, `Integer`, jsonb-тег `int`, без миграции). Ключ не входит ни в одну
  группу очистки (`TOPIC_NAVIGATION_KEYS` … `TEACHER_BOUND_KEYS`), строковое имя есть в
  `ChatbotContextGuardTest.CONTEXT_KEY_VALUES`. Снапшот `trackedBefore` читается до перехода,
  поэтому `/cancel`, `resume`, `finish`, `/start` и любые `removeAll` не теряют предыдущее меню
  до его удаления (при плане `Keep` значение восстанавливается в `Chat`).
- **Политика** `InlineMenuPolicy` (`chatbot.infrastructure.bot`, package-private, без Spring и
  I/O): `plan(trackedId, stateChanged, result)` → `InlineMenuPlan(deleteBeforeDelivery, tracking)`,
  `tracking` — sealed `MenuTracking` (`Keep`, `Clear`, `Track(messageId)`, `TrackSent`).
  `hasInlineButtons(keyboard)` — хотя бы одна кнопка. «Новое сообщение» — `TextResponse`,
  `TextWithInlineKeyboard`, `TextWithReplyKeyboard`, `SendDocument`, `SendDocuments`,
  `TextMessages`; `replaces = stateChanged || carriesKeyboard(result)`, где `carriesKeyboard` —
  непустая inline- или reply-клавиатура.

| Результат | Условие | `deleteBeforeDelivery` (без `null` и дублей) | `tracking` |
|---|---|---|---|
| новое сообщение | `replaces` | `cleanupMessageId`, затем `trackedId` | `TrackSent` |
| новое сообщение | `!replaces` (информационный) | `cleanupMessageId` | `Clear`, если `trackedId == cleanupMessageId`, иначе `Keep` |
| `EditMessageText(id, kb)` | `id == trackedId` | — | `hasInlineButtons(kb) ? Keep : Clear` |
| `EditMessageText(id, kb)` | `id != trackedId`, есть кнопки | `trackedId` | `Track(id)` |
| `EditMessageText(id, kb)` | `id != trackedId`, кнопок нет | — | `Keep` |
| `DeleteMessage(id)` | — | — (удаляет доставка) | `Clear`, если `id == trackedId`, иначе `Keep` |

- **Исполнение в конвейере:** снапшот → план → до-доставочное применение `tracking` к `Chat`
  (`Keep` — восстановить снапшот; `Clear`/`TrackSent` — `remove`; `Track(id)` — `put`) → основное
  сохранение до доставки → `deleteStaleMessages` (по одному `responseSender.delete` на id,
  дедупликация `cleanupMessageId` и `trackedId`) → скрытие reply-клавиатуры → `deliver` →
  при `TrackSent` и непустом id отправленного меню `put(ACTIVE_INLINE_MENU_ID, sentMenuId)` и
  дополнительный fail-soft `save`. `deliver` возвращает id последнего отправленного сообщения с
  непустой inline-клавиатурой (`TextWithInlineKeyboard`, текст `SendDocuments`, часть
  `TextMessages`; `null` для mock-`send`, reply-клавиатур и документов). `reRender` после `SEND`
  удалений не делает, но записывает вернувшийся id меню тем же fail-soft путём.
- **Информационные ответы (R8):** новое сообщение без клавиатуры в том же состоянии меню не
  удаляет и отслеживание не меняет (default-ответы состояний, PDF без клавиатуры, «Используйте
  кнопки ниже», стикер-подсказка, push-уведомления `BotNotifier`, индикаторы «⏳ …»).
- **F1:** ответы об ошибке/валидации/LLM-лимите с собственной inline-клавиатурой или со сменой
  состояния считаются заменой экрана (R4): ошибка генерации/лимит → `STUDENT_OPTIONS` с
  `StudentView.optionsKeyboard(boolean)` (через `StudentOptionsSupport`), лимит/валидация «Своей темы» → `customPrompt` с кнопкой
  отмены, ошибка регенерации → ревью с клавиатурой. R8 действует только для ответов без
  клавиатуры и без смены состояния; иное прочтение нарушило бы R1 (два меню в чате).
- **Fail-soft (D6):** удаление (шаг `deleteStaleMessages`) — одна попытка на id, `catch (Exception)`
  → WARN `chatId=… failed to delete stale inline message <id>: …`, без ретраев и без `handleError`;
  повреждённое значение `activeInlineMenuId` (несовпадение типа) при снапшоте → WARN, ключ
  удаляется, `tracked = null`; дополнительное сохранение после доставки — `catch (RuntimeException)`
  → WARN без уведомления об ошибке/re-render. Неудалённое сообщение остаётся кликабельным и
  обрабатывается прежней маршрутизацией (R12).
- **Reply-клавиатуры (R17):** механизм удаления `removeReplyKeyboard` (отправить `...` с
  `ReplyKeyboardRemove` и удалить служебное сообщение, fail-soft WARN) не изменился; правило
  снятия — единое решение `ReplyKeyboardPolicy.shouldRemove(old, new)` (issue #151, design D2):
  выход из пяти состояний урока в не-урок, выход из `ACTIVE`, вход в `ACTIVE` (не более одного
  снятия за апдейт). Кнопка «🏁 Завершить урок» по-прежнему зарегистрирована во всех 34
  не-`INITIAL` состоянии. Механизм удаляет только сообщения с непустой inline-клавиатурой.
- **Тесты:** `InlineMenuPolicyTest` (таблица D3), `EnglishTutorBotActiveInlineMenuTest`
  (порядок/снапшот/fail-soft/`reRender`), `ActiveInlineMenuE2ETest` (AC #131/#135/#139, R8,
  устойчивость, персистентность), `OutgoingCallsRecorderTest` (модель истории и автоинвариант
  «≤ 1 inline-меню» в `BotTester`), `ContextKeyTest`/`ChatTest`/`ChatContextJsonTest`/
  `ChatPersistenceRoundTripTest` (ключ и round-trip).


Персистентность (`infrastructure.persistence`, JPA/PostgreSQL): `ChatJpa` (`chat_id` BIGINT PK,
`state` STRING, `context` jsonb), `ChatDataRepository`, `JpaChatRepository` (чистый `findById` без
создания записи; get-or-create только в `ChatService`). Контекст сериализуется типизированным
конвертером `ChatContextJson` (`{"key": {"t": тег, "v": значение}}`; null-значения пропускаются
при записи, неизвестный тег при чтении — WARN + пропуск; неизвестный строковый ключ
`restoreContext` пропускает с WARN). Data-миграция `V11__remove_impersonation_context.sql` (#149)
санирует legacy-чаты: строки с ключом смены учителя и ACTIVE-чаты с оставшимися ключами
`TEACHER_BOUND_KEYS`/`ADMIN_SESSION_KEYS` переводятся в `ACTIVE` с пустым `context` и `version + 1`;
`audit_log` не затрагивается. Проактивное сообщение с меню после миграции не отправляется:
санированный чат становится `ACTIVE`, главное меню приходит по `/start` (следующий
нераспознанный триггер получает дефолтный ответ состояния `ACTIVE`).

## Тесты

Юнит-тесты зеркалируют структуру модуля (`src/test/java/.../chatbot`):
переходы флоу слова (`InputInLessonTransition` — one-shot POS+переводы,
`PosChangeCbAwaitingTranslationChoiceTransition`, `PosCbAwaitingPosTransition`,
`TranslationCbAwaitingTranslationChoiceTransition`, `InputAwaitingManualTranslationTransition`,
`LessonWordSupport`), флоу темы (`awaitingexercisetopic/*`, `awaitingcustomtopic/*`,
`awaitingexercisetopicconfirm/*`, `awaitingexercisethematictopic/*`), поиска (`studentsearch`), отмены (`cancel`, `StateMachineCancelTest`),
`LevelCbAwaitingStudentLevelTransition`, `BackCbAwaitingStudentLevelChangeTransition`/`LevelCbAwaitingStudentLevelChangeTransition`,
`SendMessageConverterTest`, `BotCommandsTest`, `WordViewTest`, `TopicFlowTransitionTest`,
`StartCmdTransitionTest`, `ActiveLessonSupportTest`, `FinishLessonTransitionTest`,
`LessonCbTransitionTest`, `MenuViewTest`, `LessonViewTest`, контекстные команды #129:
`ContextualCommandResponderTest` (правило responder'а), `StateMachineCommandFallbackTest`
(ветка `Action.Command`, приоритет перехода, NPE, неизменность чата),
`ContextualCommandMatrixTest` (исчерпывающая матрица 34 состояний × 11 команд, регистрационные
состояния, неизвестные команды), `BotCommandsMenuSourceTest` (единый источник меню),
`StateMachineViewImportGuardTest` (импортные границы `application`/`view`).

Ролевая видимость `/admin` (issue #148):
- `BotCommandsTest` / `BotCommandsMenuSourceTest` — `defaultList()` (10, без `/admin`) и
  `adminList()` (11, `/admin` последней), `forRole`, `MenuCommands.BASE`/`ADMIN_ENTRY`/`ALL`,
  `contains("/admin") == true`; порядок #144: `/start` = индекс 0, `/cancel` = индекс 1 (во всех
  списках), `/cancel` встречается ровно один раз;
- `CommandMenuSynchronizerTest` — default-scope форма (scope не chat, `languageCode == null`),
  chat-scope админа/не-админа, старт и `/start`, изоляция сбоя одного чата, fail-soft WARN без ERROR;
- `TelegramCommandMenuSenderTest` / `BotInitializerTest` — адаптер (делегирование и проброс
  `TelegramApiException`) и проводка старта `register → sessionStarted → syncOnStartup` (seam
  `BotRegistrar`);
- `EnglishTutorBotCommandMenuSyncTest` — хук `/start` после доставки ответа, отсутствие вызовов на
  прочих апдейтах, `/start@<bot>`/`/start <payload>` не синхронизируют;
- `AdminMenuVisibilityE2ETest` (in-process E2E, без нового контекста) — промоушен/демоушен,
  `INITIAL` без учителя, ошибка API, старт-сверка через `syncOnStartup()` на реальной БД
  (включая битый `TELEGRAM`-идентификатор).

Активные кнопки и reply-клавиатура (issue #151):
- `LessonStatesTest` (`domain/chat`) — ровно 5 состояний урока, неизменяемость, `null` → `false`;
- `ReplyKeyboardPolicyTest` — матрица 36×36 пар `(old, new)` против литерального эталона (5
  состояний урока + `ACTIVE`), `ChatState.values().length == 36`, `shouldRemove(s, s) == false`;
- `EnglishTutorBotReplyKeyboardTest` — шаг 7 конвейера: одно снятие при `AWAITING_POS → ACTIVE`,
  ноль внутри урока, порядок `delete(меню) → «...» → delete(служебного) → ответ`, fail-soft WARN,
  `ReplyKeyboardRemove`-markup и литерал `"..."` (ключевые красные ассерты — на существующем API);
- `StateMachineButtonFallbackTest` — ветки `Callback`/`Button`: переход > известный триггер >
  responder > default, `Input` не опрашивает, `isKnownCallback`/`isKnownButton`, NPE третьего
  аргумента, неизменность introspection и чата;
- `ContextualButtonResponderTest` (`view`) — регистрационные состояния, типы `Action`, текст
  `BUTTON_NOT_ACTIVE` без клавиатуры/cleanup и ≠ всех 36 default-ответов;
- `ContextualButtonMatrixTest` (`application/config`) — исчерпывающая матрица 34 не-регистрационных
  состояний × известные префиксы `Callbacks` (46, отфильтрованные `isKnownCallback`) и ×
  `REPLY_BUTTONS` (6): пары с переходом пропускаются, остальные → `BUTTON_NOT_ACTIVE` без мутации
  чата; регистрационные состояния и `bogus` → default; `lesson:unknown`/`topicconfirm:whatever` →
  прежние fallback'и; `transitionCount() == 266`, `isReady()`;
- **структурный гард R10** (`view/ScreenButtonHandlerGuardTest`, `ScreenCatalog`, `ScreenFixtures`,
  без Spring): полнота каталога по рефлексии `src/main/java/.../chatbot/view/**` (public static
  не-synthetic/non-bridge методы с generic-возвращаемым типом `ActionResult`/подтип,
  `List<List<InlineButton>>`, `List<List<String>>` — всего 78 фабрик), инвариант «inline-кнопка →
  `hasCallback(S, prefix)`, reply-кнопка → `hasButton(S, text)` и `text ∈ Buttons.REPLY_BUTTONS»,
  default-ответы всех 36 состояний, `noButtons`-варианты, негативные self-check. При добавлении
  новой публичной фабрики экрана её нужно внести в `ScreenCatalog` (ключ
  `Class#method(ParamSimpleType,…)`) с фикстурами максимального набора кнопок либо в
  `ScreenCatalog.EXCEPTIONS` с непустым обоснованием; иначе гард падает с именем фабрики.
  Ограничения гарда: **E1** — легаси reply-кнопки главного меню (проверяется только
  распознавание/регистрация, в чужих состояниях — контекстный ответ); **E2** — payload
  композитных переходов (проверяется только префикс, запасные ответы `CallbackDispatcher` не
  меняются); **E3** — устаревшие сообщения вне активного inline-меню (#131). Случай «экран
  показан в состоянии не из каталога» статически не ловится — его закрывает runtime-проверка
  `BotTester` в bot-e2e;
- `BotTesterRuntimeCheckTest`, `OutgoingCallsRecorderTest` — модель reply-клавиатуры и кнопок
  живых inline-меню, runtime-проверка `BotTester` (без Spring).

Индикаторы обработки (issue #134):
- `EnglishTutorBotIndicatorTest` — таблица `indicatorFor`: `IN_LESSON` + Input и `AWAITING_POS`
  + callback `pos:*` → «⏳ Перевожу…»; все негативные пары (команды/кнопки/устаревшая
  `pos:noun` в уроке, `AWAITING_MANUAL_TRANSLATION`, `AWAITING_DEDUP`, `AWAITING_TRANSLATION_CHOICE`,
  `AWAITING_EXERCISE_REMARK`, `AWAITING_EXERCISE_THEMATIC_TOPIC`) → `null`; неизменность текстов
  `GENERATING_EXERCISE`/`CHECKING_TOPIC` и `TRANSLATING_WORD = "⏳ Перевожу…"`;
- `EnglishTutorBotIndicatorPipelineTest` — конвейер индикатора (Mockito + `ListAppender`, без
  Spring): `send(индикатор) → applyAction → delete(id) → основной ответ/`
  `UNEXPECTED_ERROR`/`reRender`, ровно одно удаление за апдейт, удаление до `UNEXPECTED_ERROR`
  при `DomainException`/`IllegalStateException`/`TelegramApiException` из `applyAction`,
  fail-soft сбоя `send`/`delete` (WARN, без `render`/`UNEXPECTED_ERROR`/ERROR), несуществующий
  id не удаляется, `null`-ответ `send` поглощается fail-soft;
- `EnglishTutorBotReplyKeyboardTest` (адаптация 4 тестов без ослабления ассертов: реалистичные
  `Action.Command`/`Action.Callback` вместо `Input` в сценариях не-индикаторных переходов,
  для `IN_LESSON → AWAITING_TRANSLATION_CHOICE` ассерт удаления усилен до id индикатора).

In-process E2E (`src/test/java/.../chatbot/infrastructure/bot/e2e/`):
- `BotE2eTestBase` — наследует промежуточную базу `BotEnabledIntegrationTestBase` (а та —
  `PostgresIntegrationTestBase`); реальный бин `EnglishTutorBot` и его коллабораторы,
  `telegram.bot.enabled=true` и `telegrambots.enabled=false` (нет стартерных
  `TelegramBotsApi`/`TelegramBotInitializer`) задаются `@TestPropertySource`; `@MockitoBean` на
  `BotInitializer`, `WordTranslator`, `ExerciseLlmClient`, `CustomTopicValidator`; исходящие порты
  `ResponseSender` и `CommandMenuSender` перехватываются `@Bean @Primary`-моками nested
  `@TestConfiguration` при сохранении реальных `TelegramResponseSender` и
  `TelegramCommandMenuSender`; мок `CommandMenuSender` сбрасывается в `resetMocks` и
  `CucumberE2eHooks` (изоляция от порядка тестов); очистка БД — канонический `TestDatabaseCleaner`; хелперы
  индикатора перевода #134: `translatingIndicators()`, `singleTranslatingIndicator()`,
  `deletedMessageIds()`, `assertTranslatingIndicatorRemoved()`, `callIndex(Predicate<BotCall>)`
- `BotTester` — фасад: `TestUpdates` (фабрика Update: текст/команда/reply-кнопка/callback),
  `OutgoingCallsRecorder` (перехват исходящих вызовов в порядке вызова, синтетические `messageId`),
  `BotDbInspector` (JDBC-чтение `chat` и таблиц в обход JPA-кэшей; `chatState` строгий,
  `chatStateOrNull` — для runtime-проверки)
- модель reply-клавиатуры в `OutgoingCallsRecorder` (design D9, #151): для каждого чата
  (`per-chat`) `ReplyKeyboardMarkup` → видима (кнопки сообщения), `ReplyKeyboardRemove` → не
  видима, остальные отправки/редактирования/удаления модель не меняют; ключи живых inline-меню
  хранят текущие кнопки каждого меню (`liveInlineMenuButtons(chatId)`); обе модели **переживают
  `reset()`** (`reset()` очищает только `calls`), `ReplyKeyboardRemove` не меняет классификацию
  `BotCall.SentMessage.keyboard()` (остаётся `KeyboardKind.NONE`). Хелперы `BotTester`:
  `replyKeyboardVisible()`, `replyKeyboardButtons()`
- runtime-проверка показанных кнопок в `BotTester` (#151): после `bot.onUpdateReceived` и
  **после** `verifySingleInlineMenuInvariant` фасад с `StateMachine` (новый конструктор с
  `StateMachine`; 5-аргументный конструктор проверку не выполняет — unit-тесты захвата)
  проверяет для своего чата: каждая inline-кнопка активного inline-меню (`liveInlineMenuId()`)
  имеет `hasCallback(state, prefix)`, каждая кнопка видимой reply-клавиатуры — `hasButton(state,
  text)`, а reply-клавиатура допустима только в пяти состояниях урока; нарушение →
  `AssertionError("Shown button without handler: state=…, button=…")`. Отключается флагом
  `allowStaleInlineMenus()` (вместе с инвариантом меню). **Правило пропуска (G4 F5):** если
  `BotDbInspector.chatStateOrNull(chatId)` вернул `null` (строки `chat` ещё нет — не-текстовый
  апдейт до регистрации, например `sticker()` в `BotMetricsE2ETest`), проверка для этого апдейта
  пропускается без ошибки; неизвестное значение состояния и другие ошибки чтения БД не
  подавляются. `BotE2eTestBase` (включая `tester(chatId)`) и `CucumberE2eHooks` получают
  `@Autowired StateMachine` — новых Spring-контекстов нет
- сценарии: `BotE2eContextTest` (smoke), `RegistrationE2ETest`, `AddStudentE2ETest`,
  `StartCommandResetE2ETest`, `StudentProgressE2ETest` (экран прогресса: пресеты/пагинация/
  детализация урока/PDF/назад/`/cancel`, пустой и удалённый ученик, устаревшие кнопки),
  `LessonWordE2ETest` (в т.ч. индикатор «⏳ Перевожу…» на
  `IN_LESSON` + Input и `AWAITING_POS` + `pos:*`, его удаление до основного ответа и при
  fallback/отказах — невалидное слово, исчерпанный лимит `TRANSLATE`), `ExerciseGenerationE2ETest`,
  `BotErrorMappingE2ETest` (доменное/непредвиденное исключение → `UNEXPECTED_ERROR`;
  индикатор удаляется до `UNEXPECTED_ERROR`, в т.ч. на `pos:*` и неизвестном payload части речи),
  `ActiveLessonRecoveryE2ETest` (восстановление/завершение активного урока, #133),
  `ContextualCommandE2ETest` (контекстный ответ на команду меню, #129: меню ученика, урок,
  `/register`, восстановление через `/start`, тематическая тема, неизвестные команды,
  регистрационные состояния), `ActiveButtonsE2ETest` (#151: завершение урока из подсостояния
  кнопкой/callback-ом, отсутствие reply-клавиатуры на следующих экранах, добавление слова без
  снятия клавиатуры, `/start` из подсостояния — ровно одно снятие, устаревшие inline-кнопки в
  меню ученика и уроке, легаси reply-кнопка в чужом состоянии, `bogus`/неизвестный текст,
  регистрационные состояния, проверка отсутствия ERROR/`UNEXPECTED_ERROR`; #134: индикатор
  перевода не снимает reply-клавиатуру и не показывается на негативных границах —
  `/finishlesson`, `🏁 Завершить урок`, ручной перевод, `dedup:*`, `translation:*`/`poschange`,
  тематическая тема; инвариант #131 для индикатора проверяется в `ActiveInlineMenuE2ETest`)

Cucumber/BDD-слой поверх in-process E2E (`src/test/java/.../chatbot/infrastructure/bot/e2e/cucumber/`
и `src/test/resources/features/`):
- `BotE2eCucumberConfig` — `@CucumberContextConfiguration`, наследует `BotEnabledIntegrationTestBase`
  (реальный `EnglishTutorBot`, `telegram.bot.enabled=true`, `telegrambots.enabled=false`, `@MockitoBean`
  на порты/адаптеры, `@Primary`-мок `ResponseSender`); datasource — общий singleton-холдер
  `TestPostgres` + `TestcontainersDatasourceInitializer`, без eager-контейнера и `@DynamicPropertySource`;
  делит Spring-контекст bot-e2e с JUnit E2E-классами в одном surefire-JVM
- `BotE2eCucumberTest` — `@Suite` + `@IncludeEngines("cucumber")` + `@SelectClasspathResource("features")`,
  glue `chatbot/infrastructure/bot/e2e/cucumber`, отчёты JSON+HTML в `target/cucumber-reports/`
- `CucumberScenarioState` (singleton) + `CucumberE2eHooks` (`@Before`: `Mockito.reset` шести моков
  (включая `CommandMenuSender`) →
  очистка таблиц через `TestDatabaseCleaner` → свежий `OutgoingCallsRecorder`/`BotTester` с chatId `777L`,
  ассерт непересоздания контекста + кросс-движковый `E2eContextWitness.record`)
- 4 русских `*.feature`-сценария (AC-1…AC-5): регистрация, добавление ученика, урок + слово,
  генерация упражнения; step definitions делегируют `BotTester`/`BotDbInspector` и не дублируют логику
  прогона/ассертов; LLM-моки конфигурируются внутри сценариев

### Прогресс-отчёты ученика (issue #104)

- **Состояния и вход.** `ChatState.STUDENT_PROGRESS` и `ChatState.STUDENT_PROGRESS_LESSON`
  (`ChatFlow.MAIN`, всего 36 состояний). Кнопка «📈 Прогресс» (`Buttons.PROGRESS`, callback
  `progress`) добавлена на карточку `STUDENT_DETAILS` (`StudentView.detailsKeyboard`, порядок
  кнопок `CHANGE_LEVEL`, `PROGRESS`, `DELETE_STUDENT`, `BACK`).
- **Пресеты и границы.** `ProgressPeriod` (`SEVEN_DAYS`=`7d`, `THIRTY_DAYS`=`30d`,
  `ALL_TIME`=`all`) и `ProgressPeriods` (`application.progress`): «7 дней» — 00:00 дня (сегодня−6),
  «30 дней» — 00:00 дня (сегодня−29), «Всё время» — без нижней границы; верхняя граница —
  `clock.instant()` (бин `Clock` контекста, `@Primary` UTC). Зона — `ZoneId.systemDefault()`
  (параметризуется в конструкторе для тестов, F8). Один `ProgressRange` используется на весь
  рендер экрана. Дефолт при входе — `THIRTY_DAYS` (`StudentProgressSupport.DEFAULT_PERIOD`) и
  `PROGRESS_PAGE = 0` (F12).
- **Ключи контекста.** `ContextKey.PROGRESS_PERIOD` (`ProgressPeriod`, jsonb-тег
  `progress-period`) и `ContextKey.PROGRESS_PAGE` (`Integer`), группа `PROGRESS_KEYS` входит в
  `TEACHER_BOUND_KEYS`; `/cancel` из обоих состояний и «🔙 Назад» с экрана прогресса чистят
  `PROGRESS_KEYS` и возвращают в `STUDENT_DETAILS` того же ученика (выбранный ученик сохраняется).
- **Экран прогресса.** `StudentProgressSupport` вызывает `FindStudentProgress.findReport`
  (`student :: student`) и рендерит `StudentProgressView.progress(int, ProgressScreenModel)`:
  имя, CEFR, период и диапазон `dd.MM.yyyy–dd.MM.yyyy` («за всё время» для `ALL_TIME`), динамика
  (добавлено/выучено за период, текущий срез, «Было → стало»), выученные слова, история
  `ENDED`-уроков с пагинацией `ChatbotPaginationProperties.pageSize`; кнопки: три пресета
  (`prperiod:7d|30d|all`, выбранный помечен `Buttons.SELECTED_MARK`), кнопки уроков
  (`prlesson:<lessonId>`, подпись усечена `ViewUtils.truncateButtonLabel`), ряд `prpg:prev|next`
  (`ViewUtils.appendPaginationRow`, при 0 уроков отсутствует), «📄 PDF» (`prpdf`), «🔙 Назад»
  (`prback`). Экран детализации — `StudentProgressView.lessonDetail(int, LessonProgressDetails)`
  (`prlesson` → `STUDENT_PROGRESS_LESSON`, слова в порядке `position`, дата/длительность, кнопка
  «🔙 Назад» → `STUDENT_PROGRESS` с тем же периодом и страницей).
- **Переходы пакета `studentprogress`.** `ProgressCbStudentDetailsTransition` (`progress`,
  дефолт `THIRTY_DAYS`/страница 0, атомарный рендер без мутации чата при ошибке),
  `PeriodCbStudentProgressTransition` (`prperiod`, сброс страницы 0; неизвестный payload →
  `CallbackDispatcher.otherwise` → `USE_BUTTONS_BELOW` без изменения чата, F9),
  `PageCbStudentProgressTransition` (`prpg:prev|next`, кламп страницы, F9),
  `LessonCbStudentProgressTransition` (`prlesson`, недоступный/чужой/активный урок и
  IllegalArgumentException от `UUID.fromString` → `TextResponse(Messages.PROGRESS_LESSON_NOT_FOUND)`
  без смены состояния, F9), `PdfCbStudentProgressTransition` (`prpdf`), `BackCbStudentProgressTransition`
  (`prback` → `STUDENT_DETAILS`), `BackCbStudentProgressLessonTransition` (`prback` →
  `STUDENT_PROGRESS`). Регистрация — в `StudentsFlowRegistrar`; `CancelFlowRegistrar` —
  `CancelRule(STUDENT_DETAILS, PROGRESS_KEYS)` для обоих состояний; `DefaultResponsesConfig` —
  `USE_BUTTONS_BELOW` для обоих состояний. Устаревшие кнопки прогресса из чужого состояния
  обрабатываются контекстным ответом (#129/#151), навигация — `EditMessageText` того же
  сообщения, reply-клавиатура не появляется, инвариант одного активного inline-меню (#131)
  сохраняется.
- **PDF.** `PdfCbStudentProgressTransition` пересчитывает отчёт на момент нажатия: `from` берётся
  из периода в контексте, `to = now` (F10), вызывает `GenerateProgressPdf` (`generator :: document`)
  и возвращает `ActionResult.SendDocument` с caption «Прогресс: <имя>»; состояние и экран не
  меняются (`InlineMenuPolicy` → `Keep`). `PdfRenderException` → `TextResponse(Messages.PROGRESS_PDF_ERROR)`;
  отчёт/PDF доступны на `FREE` и `PREMIUM`, без LLM-портов и без `LlmRateLimiter` (F11).
- **Удалённый ученик.** `findReport`/`findStudentDetails` пусты → `IllegalStateException` как в
  существующих экранах (`UNEXPECTED_ERROR`, состояние и контекст не меняются).
- **Эталоны** (актуальные значения #102): 36 состояний (`MAIN` 21), 266 переходов (команды 121,
  кнопки 41, callback 93, input 11), 46 известных callback-префиксов, 92 пары «состояние × префикс»
  с переходом и 1472 контекстные пары; кнопочные пары 40/164; командная матрица 114/260 = 33
  `/register` + 227 контекстных; `defaultResponses` — 36 кейсов; 78 фабрик view-слоя.
  Тесты: `ProgressPeriodsTest`, `StudentProgressViewTest`, `StudentProgressTransitionsTest`,
  `StudentProgressE2ETest`, `StateMachineTransitionSetTest`, `ContextualButtonMatrixTest`,
  `ContextualCommandMatrixTest`, `ContextualCommandE2ETest` / `WordProgressHistoryIntegrationTest`
  (модуль `dictionary`).

### Экран «к повторению сегодня» и режим «Повторение» (issue #102)

- **Состояние и вход.** `ChatState.STUDENT_REVIEW` (`ChatFlow.MAIN`, всего 36 состояний). Кнопка
  меню ученика `🔔 К повторению сегодня (N)` (`Buttons.REVIEW_DUE`, callback `review:open`)
  добавляется в `StudentView.optionsKeyboard(boolean, int)` всегда, включая `N = 0`; `N` —
  число слов с `nextReviewAt <= сегодня (UTC)` из `FindDueWords` (`StudentOptionsSupport.dueCount`).
  Нет выбранного ученика/словаря → `N = 0` без вызова `getDictionaryId`/`FindDueWords`. Полный
  рендер меню ученика — 6 SQL (4 существующих + `getDictionaryId` + `FindDueWords`), константно,
  без N+1.
- **Экран.** `StudentReviewSupport` (`FindDueWords` + `Clock`, пагинация
  `eta.chatbot.pagination.page-size`, клампинг страницы) и `StudentReviewView`:
  `list(messageId, pageWords, page, totalPages)` — строки
  `значение: переводы (часть речи, статус), повтор: DD.MM.YYYY`, индикатор «Страница N/M» и
  ряд «⬅️/➡️» только при ≥ 2 страницах, кнопки «🎯 Повторить сейчас» (`review:now`) и «🔙 Назад»
  (`review:back`); `empty(messageId)` — «✅ На сегодня всё повторено» и только «🔙 Назад». Обе формы —
  `EditMessageText` (одно активное inline-меню, #131).
- **Переходы пакета `studentreview`.** `OpenCbStudentOptionsTransition` (`STUDENT_OPTIONS` +
  `review:open` → `STUDENT_REVIEW`, `REVIEW_PAGE = 0`; иной payload → `USE_BUTTONS_BELOW` без
  мутаций), `PageCbStudentReviewTransition` (`review:page:prev|next`), `BackCbStudentReviewTransition`
  («🔙 Назад» → `STUDENT_OPTIONS`, ключ `REVIEW_PAGE` удаляется), `StartCbStudentReviewTransition`
  («🎯 Повторить сейчас»: свежий `FindDueWords` → 0 due: остаёмся в `STUDENT_REVIEW` с пустым
  экраном без квоты/генерации; квота `GENERATE` → отказ: сброс в `STUDENT_OPTIONS` с
  `LLM_RATE_LIMIT_EXCEEDED`; контекст `EXERCISE_TYPE = FILL_IN_THE_BLANK`,
  `EXERCISE_TOPIC = ReviewTopic.INSTANCE`, тематика удаляется, `WORD_SELECTION` = первые `N_max`
  due-слов; `GenerateExercise` с `itemCount = ReviewExerciseItemCount.forCommand(ReviewTopic.INSTANCE,
  wordIds)`; успех → `EXERCISE_REVIEW`; `ExerciseGenerationException` → сброс ключей флоу и
  сообщение об ошибке с меню ученика). `ReviewCbStudentReviewTransition` диспатчит `page`/`now`/`back`
  под префиксом `review`; неизвестный payload → `USE_BUTTONS_BELOW` (#151). Регистрация —
  `ReviewFlowRegistrar`; `CancelFlowRegistrar` — `CancelRule(STUDENT_REVIEW → STUDENT_OPTIONS,
  {REVIEW_PAGE})`; `DefaultResponsesConfig` — `USE_BUTTONS_BELOW` для `STUDENT_REVIEW`.
- **Настройки.** `ChatbotReviewProperties` (`eta.chatbot.review.max-words`, default 10, ≥ 1;
  невалидное значение отвергается при биндинге).
- **Режим «Повторение»** (генерация): тема `ReviewTopic` («Повторение слов»), тип
  Gap Fill (`FILL_IN_THE_BLANK`), допуск до квоты, без грамматической темы и тарифной проверки, то же
  правило квоты/валидации/метрик; эффективное число пунктов `min(sentence-count, 2 × dueCount)`
  (передаётся и при первичной генерации, и в `InputAwaitingExerciseRemarkTransition` через
  `ReviewExerciseItemCount`); «📝 Замечание» расходует 1 `GENERATE` за действие (D12), контекст
  `WORD_SELECTION` сохраняется. `ChatContextJson` — тег `review-topic`.
- **Эталоны #102:** 36 состояний, 266 переходов, 46 известных callback-префиксов, 92/1472 пары
  callback, 40/164 кнопочные пары, 114/260/33/227 командная матрица, 36 default-ответов, 78 фабрик
  view-слоя. Тесты: `StudentReviewViewTest`, `StudentReviewTransitionsTest`,
  `ReviewExerciseItemCountTest`, `ChatbotReviewPropertiesTest`, `StudentReviewE2ETest`,
  `DynamicLessonButtonE2ETest`, `ActiveLessonSupportQueryCountTest`, `StateMachineCancelTest`.

## Зависимости
```java
@ApplicationModule(allowedDependencies = {
    "teacher :: teacher",
    "student :: student",
    "student :: lesson",
    "dictionary :: dictionary",
    "dictionary :: word",
    "shared :: shared",
    "exercise :: exercise",
    "exercise :: interactive",
    "generator :: document",
    "support :: support"
})
```

`dictionary :: word` используется портом `WordTranslator` (перевод слова) в флоу урока;
`generator :: document` — в переходах экспорта словаря в PDF
(`ExportCbStudentDictionaryTransition` → `GenerateDictionaryPdf`) и PDF-отчёта о прогрессе
(`PdfCbStudentProgressTransition` → `GenerateProgressPdf`) → `ActionResult.SendDocument`.

## Известные долги
- Полный редизайн диалога по целевому сценарию #7 — post-MVP follow-up; baseline зафиксирован в
  `openspec/changes/archive/2026-12-06-7-ux-baseline/design.md` (раздел «Baseline»), главное меню уже
  переведено на нативное Telegram-меню команд.
- Поиск имени ученика: batch-загрузка активных учеников (`findAllActiveByIds`) + фильтрация в Java
- Контекст чата остаётся stringly-typed: `Map<String, Object>` + касты, несмотря на `ContextKey`
  (`StudentSupport` использует строку `"selectedStudentId"`)
- `ChatRepository.findById` — чистый find; создание чата только в `ChatService` (запись — после обработки)
- FIXME в `ExerciseCbAwaitingExerciseTypeTransition` (NPE-комментарий к lookup payload)

## Обработка ошибок конвейера (issue #70)

- Тело `EnglishTutorBot.onUpdateReceived` после раннего выхода для `my_chat_member` обёрнуто
  в `try/catch (Exception)`; ни одно исключение конвейера не покидает обработку апдейта.
- Классификация — `chatbot.infrastructure.bot.BotErrorMapper` (без зависимостей) + enum `BotError`:
  (a) `DomainException` → `DOMAIN`, (b) `TelegramApiException` → `SEND`, (c) прочее → `UNEXPECTED`.
  Порядок проверок детерминирован: domain → send → прочее.
- Реакция — приватный `handleError` в `EnglishTutorBot` (exhaustive-switch по `BotError`):
  - `DOMAIN` → WARN-лог (`chatId` + сообщение, без stack trace) + одно уведомление
    `Messages.UNEXPECTED_ERROR`;
  - `UNEXPECTED` → ERROR-лог (`chatId` + полный stack trace) + то же уведомление
    `Messages.UNEXPECTED_ERROR`;
  - `SEND` → WARN-лог + однократный re-render текущего состояния через `StateMachine.render`
    (default-view без перехода и без мутации чата).
- `Messages.UNEXPECTED_ERROR` = «⚠️ Произошла ошибка» + «Попробуйте ещё раз.» — единственный текст
  уведомления об ошибке конвейера; сырое `getMessage()` пользователю не отправляется.
- Re-render структурно не циклит: `reRender` не вызывает `handleError`/сам себя, его сбой
  только логируется; `sendNotice` — one-shot без re-render. Максимум одна повторная доставка
  на апдейт.
- Доставка шага 8 выделена в `deliver(ActionResult, Long)` и используется и happy-path-ом, и
  re-render-ом; `chatService.save` по-прежнему выполняется до доставки ответов.
- Сбои вспомогательных шагов активного inline-меню обрабатываются локально и в `handleError` не
  попадают (ADDED `bot-error-mapping`, #131): `deleteStaleMessages` (и `cleanupMessageId`, и
  предыдущее активное меню) — одна попытка, `TelegramApiException`/любое исключение → WARN с
  `chatId` и id, без re-render, `UNEXPECTED_ERROR` и ERROR-лога; сбой удаления по сигналу «Назад»
  теперь приводит к доставке целевого экрана перехода (а не к default-ответу через re-render).
  Дополнительное сохранение id меню после доставки — `catch (RuntimeException)` → WARN без
  уведомления об ошибке и повторной отрисовки. Основное сохранение чата остаётся до доставки.

## Оптимистическая блокировка чата (issue #71)

- `ChatJpa` имеет `@Version version` (V5) без retry: конкурирующий `save` той же строки
  всплывает как `OptimisticLockingFailureException` в `EnglishTutorBot.onUpdateReceived`.
- Переход стейт-машины (`applyAction`) выполняется ровно один раз; сайд-эффекты перехода
  уже закоммичены до сохранения chat. Принятая v1-несогласованность: при OLE состояние chat
  не сохраняется (переход не повторяется).
- После #70 `OptimisticLockingFailureException` классифицируется как `UNEXPECTED`: ERROR-лог +
  уведомление пользователя `UNEXPECTED_ERROR`, без повторного перехода (решение Q1=B сохраняется).


## Генерация и сохранённые форматы упражнений (#188)
Меню: Gap Fill, Multiple Choice и Matching. `ExerciseSetupGuard` возвращает со старой настройки Open cloze
или Sentence transformation к выбору типа до темы/квоты; отмена и обычный выход не перехватываются.
Matching сразу ведёт к выбору слов (`NoTopic`, тег `no-topic`) без темы, тематики и квоты; пустой выбор,
старый excont и нехватка пригодных пар оставляют отметки, фильтр и страницу.
Снятые типы только для совместимости: замечание отвергается до квоты с тем же ревью или опциями ученика.
Замечание показывается только для доступных LLM-типов; одобрение публикует текущий ID без регенерации.

## Обучающие ролики (issue #113)

Интеграция обучающих motion-роликов: контент внешний (видео загружает пользователь/дизайнер в
Telegram бота своей среды), в репозитории видеофайлов нет; код доставляет ролик по готовому
Telegram `file_id` из конфигурации.

- **Каталог тем (`view/videos/VideoTopic`).** Ровно 6 тем в фиксированном порядке:
  `registration` (📝 Регистрация учителя), `student` (➕ Добавление ученика), `lesson`
  (📚 Урок и добавление слов), `exercise` (🎯 Генерация упражнения), `account`
  (👤 Словарь и кабинет), `support` (💬 Поддержка и связь). `id` темы — одновременно ключ
  конфигурации `eta.chatbot.videos.file-ids.<id>`, payload callback `videos:<id>` и стабильный
  идентификатор; подпись кнопки и caption ролика — константы `Messages.VIDEO_CAPTION_*`
  (plain text, подписи ≤ 64 байт, caption ≤ 1024).
- **Конфигурация (`ChatbotVideoProperties`, `@ConfigurationProperties("eta.chatbot.videos")`).**
  `file-ids.<topic>` → env `ETA_VIDEO_<TOPIC>` (`ETA_VIDEO_REGISTRATION` … `ETA_VIDEO_SUPPORT`,
  пустые значения по умолчанию в `application.yaml` и `.env.example`). Пустое/пробельное/отсут-
  ствующее значение допустимо: старт успешен, меню роликов показывает все 6 тем; замена ролика —
  правка конфигурации без правок кода. Биндинг и `application.yaml` пинятся `ChatbotVideoPropertiesTest`
  (через Spring `Binder` и загрузку `application.yaml`).
- **Доставка (`ActionResult.SendVideo`).** Новый подтип `ActionResult` — `SendVideo(fileId, caption)`;
  конвертер (`SendMessageConverter.convertVideo`) строит Telegram `SendVideo` с `InputFile(fileId)`
  **без потока и байтов** (`getNewMediaStream() == null`) и без `parse_mode`; порт `ResponseSender`
  получил `send(SendVideo)` (`TelegramResponseSender` делегирует в `execute(...)`); `video_note`
  (тип видеосообщения-кружка) не используется.
- **Меню роликов (`view/videos/VideoView`, `VideosCbTransition`).** Один общий переход на
  состояния `ACTIVE` и `ACCOUNT` (префикс `Callbacks.VIDEOS = "videos"`): `videos:menu` → меню
  3×2 тем + «🔙 Назад» (`videos:back`) правкой того же сообщения; `videos:back` → экран справки
  исходного состояния (`HelpView::reference` для `ACTIVE`, `AccountView::onboardingReview` для
  `ACCOUNT`); `videos:<topic-id>` → `SendVideo` с `file_id` темы и её caption (новое сообщение,
  состояние/контекст и активное inline-меню не меняются — `InlineMenuPolicy` классифицирует видео
  как информационный ответ `Keep`); неизвестный payload → `USE_BUTTONS_BELOW`.
- **Точки входа.** Онбординг-сообщение после регистрации (`MenuView.activeMenuWithMessage(...,
  extraRows)` → 3-й ряд «🎬 Обучающие ролики» после быстрых рядов; текст и `CompleteOnboarding`
  не изменены), экран «📖 Справка» личного кабинета (`AccountView.onboardingReview`: ряд входа +
  «🔙 Назад» → профиль), `/help` в `ACTIVE` (`HelpCmdActiveTransition` → `HelpView.reference()`:
  текст ровно `Messages.ONBOARDING_REVIEW` без суффикса «Главное меню», кнопки `videos:menu` и
  `mainmenu:main`). Возврат `mainmenu:main` (`MainMenuCbActiveTransition` + `ActiveMenuSupport.
  render(chat, messageId)`) показывает главное меню (при активном уроке — снова с кнопками урока),
  сообщение справки удаляется. `/help` в `INITIAL`, `IN_LESSON`, `STUDENTS_LIST` и контекстный ответ
  #129 в остальных состояниях не менялись; прежний переход-заглушка `/help` в `ACTIVE` удалён.
- **Fail-soft.** Пустой/незаданный `file_id` — в переходе: WARN `VideosCbTransition`
  (`learning video file_id is not configured: topic=…`) + `TextResponse(Messages.VIDEO_UNAVAILABLE)`
  без `SendVideo`; отказ Telegram API при `send(SendVideo)` — локально в `EnglishTutorBot.deliver`
  (`deliverVideo`): WARN + `SendMessage(Messages.VIDEO_UNAVAILABLE)`, без `ERROR`-лога, без
  `UNEXPECTED_ERROR`, без re-render; сбой и информационного сообщения — WARN, апдейт завершается
  без исключения. «Ролик временно недоступен» — обязательная подстрока `VIDEO_UNAVAILABLE`.
- **Инварианты.** Новых `ChatState`/`ContextKey`/миграций/межмодульных зависимостей нет; новых
  переходов 2 (`(ACTIVE, videos)`, `(ACCOUNT, videos)`). Эталоны после #113: **36 состояний,
  268 переходов, 47 известных callback-префиксов, 94 пары «состояние × префикс» с переходом и
  1504 контекстные пары, 36 default-ответов, 82 фабрики view-слоя** (`ScreenCatalog` +4:
  `HelpView#reference()`, `HelpView#reference(int)`, `VideoView#menu(int)`,
  `MenuView#activeMenuWithMessage(String,TeacherInfo,List,List)`; `EXCEPTIONS` пуст); глиф
  роликов — `Glyphs.VIDEO` (🎬), подписи входа/возврата — `Buttons.LEARNING_VIDEOS`/`Buttons.NAV_BACK`.
- **Тесты.** `VideoTopicTest`, `VideoViewTest`, `HelpViewTest`, `VideosCbTransitionTest`,
  `HelpCmdActiveTransitionTest`, `ChatbotVideoPropertiesTest`, `EnglishTutorBotVideoDeliveryTest`,
  `LearningVideosE2ETest` (онбординг/ЛК/`/help` → меню → ролик, замена `file_id`, два ролика подряд,
  возврат в справку, fail-soft пустого `file_id` и отказа Telegram API, `/start`, активный урок),
  структурный гард `LearningVideosGuardTest` (нет видеофайлов в дереве, нет вызовов видео-кружков и `video_note`, нет ссылок/`data:video`). Реальное воспроизведение ролика в клиенте Telegram
  автотестами не доказывается (`file_id` привязан к боту/среде) — проверяется на стенде с реальным
  `ETA_VIDEO_*`.
