package com.hydroyura.eta.chatbot.view;

import java.util.Set;

public final class Buttons {

    public static final String NEW_STUDENT = "➕ Новый студент";

    public static final String LIST_STUDENT = "👥 Мои студенты";

    public static final String FIND_STUDENT = "🔍 Найти ученика";

    public static final String FINISH_LESSON = "🏁 Завершить урок";

    public static final String RESUME_LESSON_FOR = "▶ Продолжить · %s";

    public static final String FINISH_LESSON_FOR = "🏁 Завершить · %s";

    public static final String START_LESSON = "▶ Start Lesson";

    public static final String CONTINUE_LESSON = "▶ Продолжить урок";

    public static final String DETAILS = "📋 Details";

    public static final String CHANGE_LEVEL = "🔄 Изменить уровень";

    public static final String DELETE_STUDENT = "🗑 Удалить ученика";

    public static final String DELETE_CONFIRM = "✅ Да, удалить";

    public static final String DELETE_CANCEL = "🔙 Отмена";

    public static final String EXERCISE = "🎯 Exercise";

    public static final String BACK = "◀ Back";

    public static final String NOUN = "📛 Noun";

    public static final String VERB = "🏃 Verb";

    public static final String ADJECTIVE = "🎨 Adjective";

    public static final String EXPRESSION = "💬 Выражение";

    public static final String CHANGE_POS = "🔁 Изменить часть речи";

    public static final String SEARCH = "🔍 Поиск";

    public static final String SELF_TOPIC = "✍️ Своя тема";

    /** Отметка платной темы/кнопки, недоступной по тарифу преподавателя (design D11, Q9). */
    public static final String PREMIUM_MARK = "💎";

    /** Подпись с отметкой {@link #PREMIUM_MARK} в начале (при усечении подписи отметка сохраняется). */
    public static String premiumMarked(String label) {
        return PREMIUM_MARK + " " + label;
    }

    public static final String TOPIC_CONFIRM_USE = "✓ Использовать";

    public static final String TOPIC_CONFIRM_REENTER = "✍️ Ввести заново";

    public static final String TOPIC_CONFIRM_CATALOG = "📚 Использовать тему каталога";

    public static final String TOPIC_BACK = "🔙 Назад";

    public static final String TOPIC_SEARCH_BACK = "🔙 Назад к списку тем";

    public static final String TOPIC_SKIP = "⏭ Пропустить";

    public static final String TOPIC_CANCEL = "🔙 Отмена";

    public static final String OWN_TRANSLATION = "✍️ Свой перевод";

    public static final String UPDATE_TRANSLATIONS = "🔄 Обновить переводы";

    public static final String SKIP_DEDUP = "⏭ Пропустить";

    public static final String DICTIONARY = "📚 Словарь";

    public static final String EXPORT_PDF = "📄 Экспорт в PDF";

    // ---- student review (к повторению) (#102) ----
    public static final String REVIEW_DUE = "🔔 К повторению сегодня (%d)";

    public static final String REVIEW_START = "🎯 Повторить сейчас";

    // ---- student progress (#104) ----
    public static final String PROGRESS = "📈 Прогресс";

    public static final String PROGRESS_PDF = "📄 PDF";

    public static final String PROGRESS_PERIOD_7_DAYS = "7 дней";

    public static final String PROGRESS_PERIOD_30_DAYS = "30 дней";

    public static final String PROGRESS_PERIOD_ALL_TIME = "Всё время";

    /** Маркер выбранного пресета периода (U+2713 и один пробел, без вариационного селектора). */
    public static final String SELECTED_MARK = "\u2713 ";

    public static final String PREV = "◀";

    public static final String NEXT = "▶";

    public static final String RESET = "↺";

    public static final String DONE = "✔️ Готово";

    public static final String CONTINUE = "▶️ Продолжить";

    public static final String BACK_TO_SELECTION = "🔙 Вернуться к выбору";

    public static final String BACK_TO_STUDENT = "🔙 Назад";

    /**
     * Префикс-маркер кнопки текущего уровня CEFR на экране смены уровня (issue #130, design D1):
     * U+2713 и один пробел, без вариационного селектора U+FE0F. В {@link #REPLY_BUTTONS} не входит.
     */
    public static final String CURRENT_LEVEL_MARK = "\u2713 ";

    public static final String ACCOUNT = "👤 Личный кабинет";

    /** Инлайн-кнопка «Подписки» в личном кабинете. */
    public static final String SUBSCRIPTIONS = "💳 Подписки";

    public static final String HELP = "📖 Справка";

    public static final String SUPPORT = "💬 Поддержка";

    public static final String ADMIN_PANEL = "🛡 Админка";

    public static final Set<String> REPLY_BUTTONS = Set.of(NEW_STUDENT, LIST_STUDENT, FIND_STUDENT, FINISH_LESSON,
            ACCOUNT, ADMIN_PANEL);

    public static Set<String> getReplyButtons() {
        return REPLY_BUTTONS;
    }

}
