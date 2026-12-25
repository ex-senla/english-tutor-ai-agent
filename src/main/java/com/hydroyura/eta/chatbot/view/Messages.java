package com.hydroyura.eta.chatbot.view;

public final class Messages {

    public static final String CHOOSE_EXERCISE_TYPE = "Выберите тип упражнения кнопками ниже";

    public static final String CHOOSE_EXERCISE_TYPE_HINT = """
            Выберите тип упражнения:

            ✏️ Fill in the blank — предложение с пропуском, ученик вписывает пропущенное слово сам.
            Пример: She ___ to school every day.

            🔤 Multiple choice — предложение с пропуском и 4 вариантами, из которых верный только один.
            Пример: She ___ to school every day.
            goes / go / going / gone

            ✏️ Open cloze — предложение с пропуском без подсказки и вариантов, нужное слово ученик вспоминает сам.
            Пример: She ___ to school every morning.

            ✏️ Sentence transformation — исходное предложение и задание переписать его в нужной форме.
            Пример: Rewrite as a negative statement: She likes tea.

            🔗 Matching — пары «слово — перевод» из словаря ученика, без грамматической темы.
            Пример: apple — яблоко""";

    public static final String TOPIC_SELECTION = "Выберите грамматическую тему:";

    public static final String TOPIC_SEARCH = "🔍 Поиск по темам\n\nВведите фрагмент названия "
            + "грамматической темы (например, present). Поиск выполняется по всем темам каталога.";

    public static final String TOPIC_UNAVAILABLE = "Эта тема больше недоступна. Выберите другую тему из списка.";

    /**
     * Отказ в платной теме/«Своей теме» (design D11): только текст, без кнопки. Подписи кнопок в тексте
     * совпадают с {@link Buttons#ACCOUNT} и кнопкой «💳 Подписки» личного кабинета.
     */
    public static final String PREMIUM_REQUIRED = "💎 Эта тема доступна в платном тарифе. "
            + "Бесплатные темы показаны без значка 💎.\n\n"
            + "Подробнее: «" + Buttons.ACCOUNT + "» → «" + Buttons.SUBSCRIPTIONS + "».";

    public static final String TOPIC_SEARCH_RESULTS = "Найдено:";

    public static final String TOPIC_SELF_INPUT = "✍️ Введите свою грамматическую тему (до 100 символов):";

    public static final String TOPIC_CONFIRM = "Тема: %s\n\nПодтвердите использование:";

    public static final String TOPIC_INVALID =
            "❌ %s\n\nТема не распознана как грамматическая. Введите заново или вернитесь назад.";

    public static final String TOPIC_EMPTY = "Тема не может быть пустой. Введите тему заново:";

    public static final String TOPIC_TOO_LONG = "Тема слишком длинная (максимум 100 символов). Введите короче:";

    public static final String CHECKING_TOPIC = "⏳ Проверяю тему…";

    public static final String THEMATIC_TOPIC_PROMPT =
            "Введите тематику упражнения (например, Travel, Food, Work) или нажмите ⏭ Пропустить:";

    public static final String THEMATIC_TOPIC_EMPTY =
            "Тематика не может быть пустой. Введите тематику или нажмите ⏭ Пропустить:";

    public static final String THEMATIC_TOPIC_TOO_LONG =
            "Тематика слишком длинная (максимум 100 символов). Введите короче или нажмите ⏭ Пропустить:";

    public static final String CHOOSE_STUDENT = "Выберите ученика кнопками ниже";

    public static final String CANCELLED = "✅ Действие отменено";

    public static final String NOTHING_TO_CANCEL = "Нет активного действия для отмены";

    public static final String SEARCH_PROMPT = "🔍 Введите фрагмент имени ученика";

    public static final String SEARCH_NOTHING_FOUND = "Ничего не найдено";

    public static final String TRANSLATION_SUGGESTIONS_FAILED =
            "⚠️ Не удалось предложить переводы. Введите перевод вручную.";

    public static final String TRANSLATION_PROMPT = "Введите переводы через запятую (например: дом, здание, строение)";

    public static final String WORD_NOT_FOUND = "⚠️ Слово не найдено. Начните заново.";

    public static final String CHOOSE_POS = "Выберите часть речи кнопками ниже";

    public static final String EXERCISE_NOT_FOUND = "⚠️ Упражнение не найдено. Начните заново.";

    public static final String EXERCISE_ENTER_ANSWER = """
            %s | Тема: %s

            %s

            ✍️ Введите ваш ответ:""";

    public static final String EXERCISE_GENERATED = "✅ Упражнение сгенерировано.";

    public static final String GENERATING_EXERCISE = "⏳ Генерирую упражнение…";

    public static final String TRANSLATING_WORD = "⏳ Перевожу…";

    public static final String EXERCISE_PDF_ERROR = "⚠️ Не удалось сформировать PDF упражнения. Попробуйте ещё раз.";

    public static final String EXERCISE_REVIEW_HEADER = "🧪 Упражнение сгенерировано";

    public static final String EXERCISE_REVIEW_HINT =
            "Проверьте пункты и ответы ниже и нажмите «✅ Одобрить» или «📝 Замечание».";

    public static final String EXERCISE_REVIEW_HINT_NO_REMARK =
            "Проверьте пункты и ответы ниже и нажмите «✅ Одобрить».";

    public static final String EXERCISE_FEEDBACK_SAVED_GOOD = "👍 Оценка сохранена: Хорошо";

    public static final String EXERCISE_FEEDBACK_SAVED_BAD = "👎 Оценка сохранена: Плохо";

    public static final String EXERCISE_REMARK_PROMPT =
            "✍️ Напишите замечание к упражнению — сгенерирую новую версию с учётом текста.";

    public static final String EXERCISE_PUBLISHED_TEMPLATE = "🔗 Упражнение опубликовано. Ссылка для ученика:\n%s";

    public static final String EXERCISE_PDF_CAPTION = "Упражнение";

    public static final String EXERCISE_ANSWERS_PDF_CAPTION = "Ответы (для учителя)";

    public static final String EXERCISE_ALREADY_PUBLISHED = "⚠️ Упражнение уже опубликовано.";

    public static final String EXERCISE_STARTED_NOTIFICATION = "✍️ Ученик %s начал решать упражнение.";

    public static final String EXERCISE_COMPLETED_NOTIFICATION = "🏁 Ученик %s завершил упражнение: %d%% — %s.";

    public static final String EXERCISE_PASSED_LABEL = "зачтено";

    public static final String EXERCISE_FAILED_LABEL = "не зачтено";

    public static final String LLM_RATE_LIMIT_EXCEEDED =
            "⚠️ Лимит AI-запросов на сегодня исчерпан. Попробуйте, пожалуйста, завтра.";

    public static final String FILL_IN_THE_BLANK = "✏️ Fill in the blank";

    public static final String OPEN_CLOZE = "✏️ Open cloze";

    public static final String SENTENCE_TRANSFORMATION = "✏️ Sentence transformation";

    public static final String MATCHING = "🔗 Matching";

    public static final String CHOOSE_LEVEL = "Выберите уровень ученика (CEFR):";

    public static final String CHOOSE_NEW_LEVEL = "Выберите новый уровень (CEFR):";

    public static final String ENTER_ANOTHER_NAME = "❌ %s. Введите другое имя:";

    public static final String ENTER_STUDENT_NAME = "Введите имя ученика";

    public static final String ENTER_NEW_STUDENT_NAME = "Введите имя нового ученика";

    public static final String ENTER_YOUR_NAME = "Введите ваше имя";

    public static final String ENTER_TRANSLATIONS = "Введите переводы через запятую";

    public static final String ENTER_WORD_IN_ENGLISH = "Введите слово на английском";

    public static final String ENTER_EXERCISE_TOPIC = "Введите тему упражнения";

    public static final String ENTER_EXERCISE_GRAMMAR = "Введите грамматическое правило";

    public static final String INVALID_INPUT = "❌ Некорректный ввод";

    public static final String LESSON = "Урок %s";

    public static final String LESSON_INSTRUCTION = """
            Просто отправьте слово — добавим его в словарь.
            %s — завершить урок""".formatted(Buttons.FINISH_LESSON);

    public static final String LESSON_STARTED = """
            Урок начат для %s!

            """ + LESSON_INSTRUCTION;

    public static final String LESSON_RESUMED = "Урок продолжен для %s!\n\n" + LESSON_INSTRUCTION;

    public static final String ACTIVE_LESSON_LINE = "▶️ Идёт урок: %s";

    public static final String ACTIVE_LESSONS_MORE = "…и ещё %d";

    public static final String NO_ACTIVE_LESSON = "ℹ️ Нет активного урока";

    public static final String CHOOSE_LESSON_TO_FINISH = "Идёт несколько уроков. Выберите, какой завершить:";

    public static final String LESSON_NOT_AVAILABLE = "⚠️ Урок уже завершён или недоступен";

    public static final String STUDENT_ADDED = "✅ Ученик '%s' добавлен!";

    public static final String STUDENT_DELETE_CONFIRM = "Удалить ученика \"%s\"? Подтвердите удаление";

    public static final String STUDENT_DELETE_LESSON_ACTIVE = "⚠️ Завершите урок перед удалением";

    public static final String STUDENT_NOT_FOUND_OR_DELETED = "Ученик не найден или удалён";

    public static final String STUDENT_DELETED = "✅ Ученик удалён";

    public static final String STUDENT_FEEDBACK = """
            🎯 Ученик: %s

            %s""";

    public static final String MULTIPLE_CHOICE = "🔤 Multiple choice";

    public static final String NO_STUDENTS = """
            У вас пока нет учеников.
            %s — добавить ученика""".formatted(Buttons.NEW_STUDENT);

    public static final String UNKNOWN_COMMAND = "Неизвестная команда. /help — список команд";

    public static final String ALREADY_REGISTERED =
            "Вы уже зарегистрированы. Личный кабинет — /account, список команд — /help";

    public static final String COMMAND_AVAILABLE_FROM_MAIN_MENU =
            "Команда %s доступна из главного меню. Отправьте /start, чтобы вернуться в главное меню.";

    public static final String USE_BUTTONS_BELOW = "Используйте кнопки ниже";

    public static final String BUTTON_NOT_ACTIVE =
            "ℹ️ Эта кнопка неактуальна на текущем экране. Отправьте /start, чтобы вернуться в главное меню.";

    public static final String PLEASE_SEND_TEXT = "Пожалуйста, отправьте текст";

    public static final String UNEXPECTED_ERROR = "⚠️ Произошла ошибка. Попробуйте ещё раз.";

    public static final String WELCOME = "Добро пожаловать! Для начала зарегистрируйтесь: /register";

    public static final String WORD_ALREADY_EXISTS = """
            🔄 Слово уже есть в словаре '%s' (%s)
            Переводы: %s""";

    public static final String WORD_DEDUP_PROMPT = """
            🔄 Слово '%s' уже есть в словаре (%s)
            Переводы: %s

            Обновить переводы или пропустить?""";

    public static final String WORD_UPDATED = """
            ✅ Переводы слова '%s' обновлены: %s""";

    public static final String DICTIONARY_EMPTY = "📚 Словарь пуст.";

    public static final String DICTIONARY_PDF_CAPTION = "Словарь: %s";

    public static final String DICTIONARY_PDF_ERROR =
            "⚠️ Не удалось сформировать PDF словаря. Попробуйте ещё раз.";

    // --- повторение слов (#102) ---
    public static final String REVIEW_HEADER = "🔔 К повторению сегодня";

    public static final String REVIEW_EMPTY = "На сегодня всё повторено";

    public static final String REVIEW_WORD_LINE = "%s — %s (%s, %s), повтор: %s";

    // --- прогресс ученика (#104) ---
    public static final String PROGRESS_RANGE = "%s–%s";

    public static final String PROGRESS_RANGE_ALL_TIME = "за всё время";

    public static final String PROGRESS_SCREEN = """
            📈 Прогресс ученика: %s
            🎓 Уровень: %s
            🗓 Период: %s · %s

            📊 Динамика словаря
            • Добавлено за период: %d
            • Выучено за период: %d
            • Было → стало: всего %d → %d, выучено %d → %d
            • Сейчас: всего %d (новые %d, в процессе %d, выучено %d)

            %s

            %s""";

    public static final String PROGRESS_LEARNED_HEADER = "✅ Выучено за период: %d";

    public static final String PROGRESS_LEARNED_EMPTY = "Выучено за период: 0";

    public static final String PROGRESS_LESSONS_HEADER = "📅 Уроки за период:";

    public static final String PROGRESS_LESSONS_EMPTY = "За период уроков нет";

    public static final String PROGRESS_WORD_LINE = "%s — %s (%s)";

    public static final String PROGRESS_LESSON_LINE = "• %s · %d мин · %d слов";

    public static final String PROGRESS_LESSON_DETAIL = """
            📅 Урок: %s
            ⏱ Длительность: %d мин

            %s""";

    public static final String PROGRESS_LESSON_DETAIL_EMPTY = "В уроке нет слов";

    public static final String PROGRESS_LESSON_NOT_FOUND = "⚠️ Урок недоступен или не найден";

    public static final String PROGRESS_PDF_CAPTION = "Прогресс: %s";

    public static final String PROGRESS_PDF_ERROR =
            "⚠️ Не удалось сформировать PDF отчёта о прогрессе. Попробуйте ещё раз.";

    public static final String WORD_SELECTION_PROMPT = "Выберите слова для упражнения:";

    public static final String PAGE_INDICATOR = "Страница %d/%d";

    public static final String WORD_SELECTION_EMPTY_WARNING =
            "⚠️ Вы не выбрали ни одного слова. Упражнение будет сгенерировано только по теме, без слов из словаря.";

    public static final String MATCHING_NOT_ENOUGH_PAIRS =
            "⚠️ Для Matching нужно минимум 4 пары «слово — перевод» с разными переводами. "
                    + "Подходящих пар: %d из %d. Выберите больше слов и нажмите «✅ Готово».";

    public static final String WORD_POS_TRANSLATIONS = """
            ✅ Слово '%s' (%s)
            Переводы: %s

            Отправьте следующее слово.
            """ + Buttons.FINISH_LESSON + " — завершить урок";

    // --- личный кабинет ---
    public static final String ACCOUNT_PROFILE = """
            👤 Личный кабинет

            Имя: %s
            Учеников: %d""";

    public static final String ACCOUNT_HINT = "Используйте кнопки: Поддержка, Подписки, Справка или Назад";

    public static final String SUBSCRIPTIONS_STUB = """
            Подписки скоро появятся.

            Следите за обновлениями!""";

    /**
     * Онбординг-обзор: показывается после регистрации и повторно из «📖 Справка» (#127).
     *
     * <p>Конвенция: подписи кнопок в тексте оформляются ёлочками {@code «…»} и должны
     * посимвольно совпадать со строковыми константами {@link Buttons} — это проверяет гард
     * {@code OnboardingMessageTest}; прочие ёлочки в тексте не используются.</p>
     */
    public static final String ONBOARDING_REVIEW =
            """
                    👋 Добро пожаловать! Я помогаю вести занятия по английскому: ученики, уроки, словарь и упражнения.

                    С чего начать: добавьте первого ученика — нажмите «➕ Новый студент» или отправьте /new.

                    Как устроена работа:
                    1. Ученик — «➕ Новый студент» (или /new); список — «👥 Мои студенты» (или /list), выберите ученика.
                    2. Урок — в меню ученика нажмите «▶ Start Lesson».
                    3. Слова — на уроке просто отправляйте незнакомые слова: выберите часть речи и перевод.
                    4. Словарь — «📚 Словарь» в меню ученика: слова и их статусы, экспорт в PDF.
                    5. Упражнение — «🎯 Exercise»: тип, тема, слова, проверка. Ученик получит интерактивную ссылку, а вы — PDF для ученика и PDF с ответами.

                    Управление — командами меню Telegram (☰) и кнопками в сообщениях. В «👤 Личный кабинет» (/account) есть «📖 Справка» — это сообщение — и «💬 Поддержка».""";

    // --- поддержка ---
    public static final String SUPPORT_ENTER = """
            💬 Поддержка

            Напишите сообщение — оно будет передано в поддержку.
            Выход — /cancel""";

    public static final String SUPPORT_HINT = "Текст сообщений уходит в поддержку. Выход — /cancel";

    public static final String SUPPORT_SENT = "✅ Сообщение отправлено в поддержку";

    public static final String SUPPORT_HISTORY_TRUNCATED = "⚠️ Показаны последние %d сообщений.";

    public static final String SUPPORT_MESSAGE_VALIDATION_FAILED =
            "Сообщение пустое или длиннее 4096 символов. Попробуйте ещё раз.";

    // --- админка ---
    public static final String ADMIN_MENU = "🛡 Админ-панель";

    public static final String ADMIN_MENU_HINT = "Используйте кнопки: Учителя, Обращения или возврат в меню";

    public static final String ADMIN_TEACHERS_HINT = "Выберите учителя из списка или вернитесь назад";

    public static final String ADMIN_TEACHER_STUDENTS_HINT =
            "Только просмотр: вернитесь к списку учителей кнопкой «🔙 Назад»";

    public static final String ADMIN_THREADS_HINT = "Выберите обращение из списка или вернитесь назад";

    public static final String ADMIN_THREAD_VIEW_HINT = "Введите текст ответа или вернитесь к списку обращений";

    public static final String ADMIN_FEEDBACK_HINT = "Раздел качества упражнений. Используйте кнопку «🔙 Назад»";

    public static final String ADMIN_FEEDBACK_EMPTY = "Оценок упражнений пока нет";

    public static final String ADMIN_FEEDBACK_NO_BAD = "👎-оценок пока нет";

    public static final String ADMIN_FEEDBACK_TRUNCATED = "… показаны не все записи (список обрезан)";

    public static final String ADMIN_ACCESS_DENIED = "❌ Недостаточно прав для доступа к админ-панели";

    public static final String ADMIN_THREAD_NOT_FOUND = "Диалог не найден. Вернитесь к списку обращений";

    public static final String SUPPORT_ANSWER_PREFIX = "📬 Ответ поддержки:\n";

}
