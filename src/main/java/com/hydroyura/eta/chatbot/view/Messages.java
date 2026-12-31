package com.hydroyura.eta.chatbot.view;

import com.hydroyura.eta.shared.api.Glyphs;

public final class Messages {

    public static final String CHOOSE_EXERCISE_TYPE = "Выберите тип упражнения кнопками ниже";

    public static final String CHOOSE_EXERCISE_TYPE_HINT =
            """
                    Выберите тип упражнения:

                    %s Fill in the blank (Gap Fill) — предложение с пропуском и подсказкой, ученик вписывает пропущенное слово сам.
                    Пример: She ___ (go) to school every day.

                    %s Multiple choice — предложение с пропуском и 4 вариантами, из которых верный только один.
                    Пример: She ___ to school every day.
                    goes / go / going / gone

                    %s Matching — пары «слово — перевод» из словаря ученика, без грамматической темы.
                    Пример: apple — яблоко"""
                    .formatted(Glyphs.TYPE_GAP_FILL, Glyphs.TYPE_MULTIPLE_CHOICE,
                            Glyphs.TYPE_MATCHING);

    public static final String EXERCISE_TYPE_UNAVAILABLE = "Этот формат недоступен для генерации.";

    public static final String EXERCISE_REMARK_UNAVAILABLE = "Новую версию упражнения создать нельзя.";

    public static final String TOPIC_SELECTION = "Выберите грамматическую тему:";

    /** Заголовок корня дерева тем (класс A, формируется {@code TopicFlowSupport.renderTree}). */
    public static final String TOPIC_TREE_ROOT = Glyphs.TOPIC + " Выберите грамматическую тему:";

    /** Заголовок подраздела дерева тем (класс A, формируется {@code TopicFlowSupport.renderTree}). */
    public static final String TOPIC_TREE_NODE = Glyphs.TOPIC + " %s:\n\nВыберите подтему:";

    public static final String TOPIC_SEARCH = Glyphs.SEARCH + " Поиск по темам\n\nВведите фрагмент названия "
            + "грамматической темы (например, present). Поиск выполняется по всем темам каталога.";

    public static final String TOPIC_UNAVAILABLE = "Эта тема больше недоступна. Выберите другую тему из списка.";

    /**
     * Отказ в платной теме/«Своей теме» (design D11): только текст, без кнопки. Подписи кнопок в тексте
     * совпадают с {@link Buttons#ACCOUNT} и кнопкой «💳 Подписки» личного кабинета.
     */
    public static final String PREMIUM_REQUIRED = Glyphs.PREMIUM + " Эта тема доступна в платном тарифе. "
            + "Бесплатные темы показаны без значка " + Glyphs.PREMIUM + ".\n\n"
            + "Подробнее: «" + Buttons.ACCOUNT + "» → «" + Buttons.SUBSCRIPTIONS + "».";

    public static final String SEARCH_RESULTS_TITLE = Glyphs.SEARCH + " Найдено:";

    public static final String TOPIC_SEARCH_RESULTS = SEARCH_RESULTS_TITLE;

    public static final String TOPIC_SELF_INPUT = "Введите свою грамматическую тему (до 100 символов):";

    public static final String TOPIC_CONFIRM = Glyphs.TOPIC + " Тема: %s\n\nПодтвердите использование:";

    public static final String TOPIC_INVALID =
            Glyphs.ERROR + " %s\n\nВведите тему заново или вернитесь назад.";

    public static final String TOPIC_EMPTY = "Тема не может быть пустой. Введите тему заново:";

    public static final String TOPIC_TOO_LONG = "Тема слишком длинная (максимум 100 символов). Введите короче:";

    public static final String CHECKING_TOPIC = Glyphs.PENDING + " Проверяю тему…";

    public static final String THEMATIC_TOPIC_PROMPT =
            "Введите тематику упражнения (например, Travel, Food, Work) или нажмите " + Buttons.TOPIC_SKIP + ":";

    public static final String THEMATIC_TOPIC_EMPTY =
            "Тематика не может быть пустой. Введите тематику или нажмите " + Buttons.TOPIC_SKIP + ":";

    public static final String THEMATIC_TOPIC_TOO_LONG =
            "Тематика слишком длинная (максимум 100 символов). Введите короче или нажмите " + Buttons.TOPIC_SKIP + ":";

    public static final String CHOOSE_STUDENT = "Выберите ученика кнопками ниже";

    public static final String CANCELLED = Glyphs.SUCCESS + " Действие отменено";

    public static final String NOTHING_TO_CANCEL = "Нет активного действия для отмены";

    public static final String SEARCH_PROMPT = "Введите фрагмент имени ученика";

    public static final String SEARCH_NOTHING_FOUND = Glyphs.SEARCH + " Ничего не найдено";

    public static final String TRANSLATION_SUGGESTIONS_FAILED =
            Glyphs.WARNING + " Не удалось предложить переводы\n\nВведите перевод вручную.";

    public static final String TRANSLATION_PROMPT = "Введите переводы через запятую (например: дом, здание, строение)";

    public static final String WORD_NOT_FOUND = Glyphs.WARNING + " Слово не найдено\n\nНачните заново.";

    public static final String CHOOSE_POS = "Выберите часть речи кнопками ниже";

    public static final String EXERCISE_NOT_FOUND = Glyphs.WARNING + " Упражнение не найдено\n\nНачните заново.";

    public static final String EXERCISE_ENTER_ANSWER = """
            %s | Тема: %s

            %s

            """ + Glyphs.WRITE + " Введите ваш ответ:";

    public static final String EXERCISE_GENERATED = Glyphs.SUCCESS + " Упражнение сгенерировано";

    public static final String GENERATING_EXERCISE = Glyphs.PENDING + " Генерирую упражнение…";

    public static final String TRANSLATING_WORD = Glyphs.PENDING + " Перевожу…";

    public static final String EXERCISE_PDF_ERROR =
            Glyphs.WARNING + " Не удалось сформировать PDF упражнения\n\nПопробуйте ещё раз.";

    public static final String EXERCISE_REVIEW_HEADER = Glyphs.EXERCISE + " Упражнение сгенерировано";

    public static final String EXERCISE_REVIEW_HINT =
            "Проверьте пункты и ответы ниже и нажмите «" + Glyphs.CONFIRM + " Одобрить» или «"
                    + Glyphs.REMARK + " Замечание».";

    public static final String EXERCISE_REVIEW_HINT_NO_REMARK =
            "Проверьте пункты и ответы ниже и нажмите «" + Glyphs.CONFIRM + " Одобрить».";

    public static final String EXERCISE_FEEDBACK_SAVED_GOOD = Glyphs.RATING_GOOD + " Оценка сохранена: Хорошо";

    public static final String EXERCISE_FEEDBACK_SAVED_BAD = Glyphs.RATING_BAD + " Оценка сохранена: Плохо";

    public static final String EXERCISE_REMARK_PROMPT =
            "Напишите замечание к упражнению — сгенерирую новую версию с учётом текста.";

    public static final String EXERCISE_PUBLISHED_TEMPLATE =
            Glyphs.LINK + " Упражнение опубликовано\n\nСсылка для ученика:\n%s";

    public static final String EXERCISE_PDF_CAPTION = Glyphs.EXERCISE + " Упражнение";

    public static final String EXERCISE_ANSWERS_PDF_CAPTION = Glyphs.CONFIRM + " Ответы (для учителя)";

    public static final String EXERCISE_ALREADY_PUBLISHED = Glyphs.WARNING + " Упражнение уже опубликовано";

    public static final String EXERCISE_STARTED_NOTIFICATION =
            Glyphs.WRITE + " Ученик %s начал решать упражнение";

    public static final String EXERCISE_COMPLETED_NOTIFICATION =
            Glyphs.LESSON_FINISH + " Ученик %s завершил упражнение: %d%% — %s";

    public static final String EXERCISE_PASSED_LABEL = "зачтено";

    public static final String EXERCISE_FAILED_LABEL = "не зачтено";

    public static final String LLM_RATE_LIMIT_EXCEEDED =
            Glyphs.WARNING + " Лимит AI-запросов на сегодня исчерпан…\n\nПопробуйте, пожалуйста, завтра.";

    public static final String FILL_IN_THE_BLANK = Glyphs.TYPE_GAP_FILL + " Fill in the blank";

    public static final String OPEN_CLOZE = Glyphs.TYPE_OPEN_CLOZE + " Open cloze";

    public static final String SENTENCE_TRANSFORMATION = Glyphs.TYPE_SENTENCE_TRANSFORMATION
            + " Sentence transformation";

    public static final String MATCHING = Glyphs.TYPE_MATCHING + " Matching";

    public static final String CHOOSE_LEVEL = "Выберите уровень ученика (CEFR):";

    public static final String CHOOSE_NEW_LEVEL = "Выберите новый уровень (CEFR):";

    public static final String ENTER_ANOTHER_NAME = Glyphs.ERROR + " %s\n\nВведите другое имя:";

    public static final String ENTER_STUDENT_NAME = "Введите имя ученика";

    public static final String ENTER_NEW_STUDENT_NAME = "Введите имя нового ученика";

    public static final String ENTER_YOUR_NAME = "Введите ваше имя";

    public static final String ENTER_TRANSLATIONS = "Введите переводы через запятую";

    public static final String ENTER_WORD_IN_ENGLISH = "Введите слово на английском";

    public static final String ENTER_EXERCISE_TOPIC = "Введите тему упражнения";

    public static final String ENTER_EXERCISE_GRAMMAR = "Введите грамматическое правило";

    public static final String INVALID_INPUT = Glyphs.ERROR + " Некорректный ввод";

    public static final String LESSON = "Урок %s";

    public static final String LESSON_INSTRUCTION = """
            Просто отправьте слово — добавим его в словарь.
            %s — завершить урок""".formatted(Buttons.FINISH_LESSON);

    public static final String LESSON_STARTED = Glyphs.PLAY + " Урок начат: %s\n\n" + LESSON_INSTRUCTION;

    public static final String LESSON_RESUMED = Glyphs.PLAY + " Урок продолжен: %s\n\n" + LESSON_INSTRUCTION;

    public static final String ACTIVE_LESSON_LINE = Glyphs.PLAY + " Идёт урок: %s";

    public static final String ACTIVE_LESSONS_MORE = "…и ещё %d";

    public static final String NO_ACTIVE_LESSON = Glyphs.INFO + " Нет активного урока";

    public static final String CHOOSE_LESSON_TO_FINISH =
            Glyphs.LESSON_FINISH + " Завершить урок:\n\nВыберите, какой завершить:";

    public static final String LESSON_NOT_AVAILABLE = Glyphs.WARNING + " Урок уже завершён или недоступен";

    public static final String STUDENT_ADDED = Glyphs.CONFIRM + " Ученик '%s' добавлен";

    public static final String STUDENT_DELETE_CONFIRM =
            Glyphs.DELETE + " Удалить ученика: %s\n\nПодтвердите удаление";

    public static final String STUDENT_DELETE_LESSON_ACTIVE = Glyphs.WARNING + " Завершите урок перед удалением";

    public static final String STUDENT_NOT_FOUND_OR_DELETED = Glyphs.WARNING + " Ученик не найден или удалён";

    public static final String STUDENT_DELETED = Glyphs.CONFIRM + " Ученик удалён";

    public static final String MULTIPLE_CHOICE = Glyphs.TYPE_MULTIPLE_CHOICE + " Multiple choice";

    public static final String NO_STUDENTS = """
            У вас пока нет учеников.
            %s — добавить ученика""".formatted(Buttons.NEW_STUDENT);

    public static final String STUDENTS_LIST_TITLE = Glyphs.STUDENTS_LIST + " Ваши ученики:";

    public static final String STUDENT_CARD_TITLE = Glyphs.STUDENT + " Ученик: %s";

    public static final String DICTIONARY_TITLE = Glyphs.DICTIONARY + " Словарь:";

    public static final String UNKNOWN_COMMAND = "Неизвестная команда. /help — список команд";

    public static final String ALREADY_REGISTERED =
            "Вы уже зарегистрированы. Личный кабинет — /account, список команд — /help";

    public static final String COMMAND_AVAILABLE_FROM_MAIN_MENU =
            "Команда %s доступна из главного меню. Отправьте /start, чтобы вернуться в главное меню.";

    public static final String USE_BUTTONS_BELOW = "Используйте кнопки ниже";

    public static final String BUTTON_NOT_ACTIVE = Glyphs.INFO
            + " Эта кнопка неактуальна на текущем экране\n\nОтправьте /start, чтобы вернуться в главное меню.";

    public static final String PLEASE_SEND_TEXT = "Пожалуйста, отправьте текст";

    public static final String UNEXPECTED_ERROR = Glyphs.WARNING + " Произошла ошибка\n\nПопробуйте ещё раз.";

    public static final String WELCOME = "Добро пожаловать! Для начала зарегистрируйтесь: /register";

    public static final String WORD_ALREADY_EXISTS =
            Glyphs.CHANGE + " Слово уже есть в словаре '%s' (%s)\nПереводы: %s";

    public static final String WORD_DEDUP_PROMPT = Glyphs.CHANGE + " Слово '%s' уже есть в словаре (%s)\n"
            + "Переводы: %s\n\nОбновить переводы или пропустить?";

    public static final String WORD_UPDATED = Glyphs.SUCCESS + " Переводы слова '%s' обновлены: %s";

    public static final String DICTIONARY_EMPTY = Glyphs.DICTIONARY + " Словарь пуст";

    public static final String GENERATING_DICTIONARY_PDF = Glyphs.PENDING + " Формирую PDF словаря…";

    public static final String DICTIONARY_PDF_CAPTION = Glyphs.DICTIONARY + " Словарь: %s";

    public static final String DICTIONARY_PDF_ERROR =
            Glyphs.WARNING + " Не удалось сформировать PDF словаря\n\nПопробуйте ещё раз.";

    // --- повторение слов (#102) ---
    public static final String REVIEW_HEADER = Glyphs.REVIEW_DUE + " К повторению:";

    public static final String REVIEW_EMPTY = Glyphs.SUCCESS + " На сегодня всё повторено";

    public static final String REVIEW_WORD_LINE = "%s: %s (%s, %s), повтор: %s";

    // --- прогресс ученика (#104) ---
    public static final String PROGRESS_RANGE = "%s–%s";

    public static final String PROGRESS_RANGE_ALL_TIME = "за всё время";

    public static final String PROGRESS_SCREEN = Glyphs.PROGRESS + " Прогресс:\n"
            + Glyphs.STUDENT + " Ученик: %s\n"
            + Glyphs.STATS + " Уровень: %s\n"
            + Glyphs.DATE + " Период: %s (%s)\n\n"
            + Glyphs.STATS + " Динамика словаря\n"
            + "• Добавлено за период: %d\n"
            + "• Выучено за период: %d\n"
            + "• Было → стало: всего %d → %d, выучено %d → %d\n"
            + "• Сейчас: всего %d (новые %d, в процессе %d, выучено %d)\n\n"
            + "%s\n\n%s";

    public static final String PROGRESS_LEARNED_HEADER = Glyphs.SUCCESS + " Выучено за период: %d";

    public static final String PROGRESS_LEARNED_EMPTY = "Выучено за период: 0";

    public static final String PROGRESS_LESSONS_HEADER = Glyphs.DATE + " Уроки за период:";

    public static final String PROGRESS_LESSONS_EMPTY = "За период уроков нет";

    public static final String PROGRESS_WORD_LINE = "%s: %s (%s)";

    public static final String PROGRESS_LESSON_LINE = "• %s: %d мин, %d слов";

    public static final String PROGRESS_LESSON_DETAIL = Glyphs.DATE + " Урок: %s\n"
            + Glyphs.DURATION + " Длительность: %d мин\n\n%s";

    public static final String PROGRESS_LESSON_DETAIL_EMPTY = "В уроке нет слов";

    public static final String PROGRESS_LESSON_NOT_FOUND = Glyphs.WARNING + " Урок недоступен или не найден";

    public static final String PROGRESS_PDF_CAPTION = Glyphs.PROGRESS + " Прогресс: %s";

    public static final String PROGRESS_PDF_ERROR =
            Glyphs.WARNING + " Не удалось сформировать PDF отчёта о прогрессе\n\nПопробуйте ещё раз.";

    public static final String WORD_SELECTION_PROMPT = Glyphs.EXERCISE + " Выберите слова для упражнения:";

    public static final String PAGE_INDICATOR = "Страница %d/%d";

    public static final String WORD_SELECTION_EMPTY_WARNING = Glyphs.WARNING
            + " Вы не выбрали ни одного слова…\n\n"
            + "Упражнение будет сгенерировано только по теме, без слов из словаря.";

    public static final String MATCHING_WORDS_REQUIRED = Glyphs.WARNING
            + " Выберите минимум 4 подходящие пары «слово — перевод» и нажмите «" + Buttons.DONE + "»";

    public static final String MATCHING_NOT_ENOUGH_PAIRS = Glyphs.WARNING
            + " Для Matching нужно минимум 4 пары «слово — перевод»\n\n"
            + "Подходящих пар: %d из %d. Выберите больше слов и нажмите «" + Buttons.DONE + "».";

    public static final String WORD_POS_TRANSLATIONS = Glyphs.SUCCESS + " Слово '%s' (%s)\n"
            + "Переводы: %s\n\nОтправьте следующее слово.\n"
            + Buttons.FINISH_LESSON + " — завершить урок";

    // --- личный кабинет ---
    public static final String ACCOUNT_PROFILE = Glyphs.ACCOUNT + " Личный кабинет:\n\n"
            + "Имя: %s\nУчеников: %d";

    public static final String ACCOUNT_HINT = "Используйте кнопки: Поддержка, Подписки, Справка или Назад";

    public static final String SUBSCRIPTIONS_STUB = Glyphs.SUBSCRIPTIONS
            + " Подписки\n\nПодписки скоро появятся.\n\nСледите за обновлениями";

    /**
     * Онбординг-обзор: показывается после регистрации и повторно из «📖 Справка» (#127).
     *
     * <p>Конвенция: подписи кнопок в тексте оформляются ёлочками {@code «…»} и должны
     * посимвольно совпадать со строковыми константами {@link Buttons} — это проверяет гард
     * {@code OnboardingMessageTest}; прочие ёлочки в тексте не используются.</p>
     */
    public static final String ONBOARDING_REVIEW = Glyphs.GREETING + " Добро пожаловать\n\n"
            + "Я помогаю вести занятия по английскому: ученики, уроки, словарь и упражнения.\n\n"
            + "С чего начать: добавьте первого ученика — нажмите «" + Buttons.NEW_STUDENT
            + "» или отправьте /new.\n\n"
            + "Как устроена работа:\n"
            + "1. Ученик — «" + Buttons.NEW_STUDENT + "» (или /new); список — «" + Buttons.LIST_STUDENT
            + "» (или /list), выберите ученика.\n"
            + "2. Урок — в меню ученика нажмите «" + Buttons.START_LESSON + "».\n"
            + "3. Слова — на уроке просто отправляйте незнакомые слова: выберите часть речи и перевод.\n"
            + "4. Словарь — «" + Buttons.DICTIONARY + "» в меню ученика: слова и их статусы, экспорт в PDF.\n"
            + "5. Упражнение — «" + Buttons.EXERCISE + "»: тип, слова, проверка. "
            + "Шаг темы зависит от формата: для Matching тема не нужна. Ученик получит "
            + "интерактивную ссылку, а вы — PDF для ученика и PDF с ответами.\n\n"
            + "Управление — командами меню Telegram (" + Glyphs.TELEGRAM_MENU
            + ") и кнопками в сообщениях. В «" + Buttons.ACCOUNT + "» (/account) есть «" + Buttons.HELP
            + "» — это сообщение — и «" + Buttons.SUPPORT + "».";

    // --- поддержка ---
    public static final String SUPPORT_ENTER = Glyphs.SUPPORT
            + " Поддержка\n\nНапишите сообщение — оно будет передано в поддержку.\nВыход — /cancel";

    public static final String SUPPORT_HINT = "Текст сообщений уходит в поддержку. Выход — /cancel";

    public static final String SUPPORT_SENT = Glyphs.CONFIRM + " Сообщение отправлено в поддержку";

    public static final String SUPPORT_HISTORY_TRUNCATED = Glyphs.WARNING + " Показаны последние %d сообщений";

    public static final String SUPPORT_MESSAGE_VALIDATION_FAILED =
            "Сообщение пустое или длиннее 4096 символов. Попробуйте ещё раз.";

    // --- админка ---
    public static final String ADMIN_MENU = Glyphs.ADMIN + " Админ-панель:";

    public static final String ADMIN_MENU_HINT = "Используйте кнопки: Учителя, Обращения или возврат в меню";

    public static final String ADMIN_TEACHERS_TITLE = Glyphs.TEACHER + " Учителя:";

    public static final String ADMIN_TEACHERS_EMPTY = Glyphs.TEACHER + " Учителей нет";

    public static final String ADMIN_TEACHERS_HINT = "Выберите учителя из списка или вернитесь назад";

    public static final String ADMIN_TEACHER_STUDENTS_HINT =
            "Только просмотр: вернитесь к списку учителей кнопкой «" + Buttons.BACK + "»";

    public static final String ADMIN_THREADS_TITLE = Glyphs.THREADS + " Обращения:";

    public static final String ADMIN_THREADS_EMPTY = Glyphs.THREADS + " Обращений нет";

    public static final String ADMIN_THREADS_HINT = "Выберите обращение из списка или вернитесь назад";

    public static final String ADMIN_THREAD_VIEW_HINT = "Введите текст ответа или вернитесь к списку обращений";

    public static final String ADMIN_FEEDBACK_HEADER = Glyphs.STATS + " Качество упражнений:";

    public static final String ADMIN_FEEDBACK_HINT =
            "Раздел качества упражнений. Используйте кнопку «" + Buttons.BACK + "»";

    public static final String ADMIN_FEEDBACK_EMPTY = Glyphs.STATS + " Оценок упражнений пока нет";

    public static final String ADMIN_FEEDBACK_NO_BAD = Glyphs.RATING_BAD + " Оценок пока нет";

    public static final String ADMIN_FEEDBACK_TRUNCATED = "… показаны не все записи (список обрезан)";

    public static final String ADMIN_ACCESS_DENIED = Glyphs.ERROR + " Недостаточно прав для доступа к админ-панели";

    public static final String ADMIN_THREAD_NOT_FOUND = "Диалог не найден. Вернитесь к списку обращений";

    public static final String SUPPORT_ANSWER_PREFIX = Glyphs.SUPPORT + " Ответ поддержки:\n";

    // --- обучающие ролики (#113) ---
    public static final String VIDEOS_MENU = Buttons.LEARNING_VIDEOS + "\n\n"
            + "Выберите тему — бот пришлёт короткий ролик с подсказками. Возврат — «" + Buttons.NAV_BACK + "».";

    /**
     * Ответ на недоступный ролик (пустой/незаданный {@code file_id} или отказ Telegram API):
     * обязательно содержит «Ролик временно недоступен» (spec {@code learning-videos}).
     */
    public static final String VIDEO_UNAVAILABLE = Glyphs.WARNING + " Ролик временно недоступен\n\n"
            + "Попробуйте, пожалуйста, позже.";

    public static final String VIDEO_CAPTION_REGISTRATION = Glyphs.VIDEO
            + " Регистрация учителя: как создать аккаунт в боте и открыть главное меню";

    public static final String VIDEO_CAPTION_STUDENT = Glyphs.VIDEO
            + " Добавление ученика: «" + Buttons.NEW_STUDENT + "» и выбор уровня CEFR";

    public static final String VIDEO_CAPTION_LESSON = Glyphs.VIDEO
            + " Ведение урока и слова: как начать урок и добавить незнакомые слова";

    public static final String VIDEO_CAPTION_EXERCISE = Glyphs.VIDEO
            + " Генерация упражнения: тип, тема, слова и PDF для ученика";

    public static final String VIDEO_CAPTION_ACCOUNT = Glyphs.VIDEO
            + " Словарь и личный кабинет: слова ученика, статусы и «" + Buttons.ACCOUNT + "»";

    public static final String VIDEO_CAPTION_SUPPORT = Glyphs.VIDEO
            + " Поддержка: как задать вопрос через «" + Buttons.SUPPORT + "»";

}
