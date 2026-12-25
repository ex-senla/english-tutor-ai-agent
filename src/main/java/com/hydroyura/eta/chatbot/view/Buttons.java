package com.hydroyura.eta.chatbot.view;

import com.hydroyura.eta.shared.api.Glyphs;
import java.util.Set;

public final class Buttons {

    public static final String NEW_STUDENT = Glyphs.ADD + " Новый студент";

    public static final String LIST_STUDENT = Glyphs.STUDENTS_LIST + " Мои студенты";

    public static final String FIND_STUDENT = Glyphs.SEARCH + " Найти ученика";

    public static final String FINISH_LESSON = Glyphs.LESSON_FINISH + " Завершить урок";

    public static final String RESUME_LESSON_FOR = Glyphs.PLAY + " Продолжить · %s";

    public static final String FINISH_LESSON_FOR = Glyphs.LESSON_FINISH + " Завершить · %s";

    public static final String START_LESSON = Glyphs.PLAY + " Начать урок";

    public static final String CONTINUE_LESSON = Glyphs.PLAY + " Продолжить урок";

    public static final String DETAILS = Glyphs.DETAILS + " Детали";

    public static final String CHANGE_LEVEL = Glyphs.CHANGE + " Изменить уровень";

    public static final String DELETE_STUDENT = Glyphs.DELETE + " Удалить ученика";

    public static final String DELETE_CONFIRM = Glyphs.CONFIRM + " Да, удалить";

    public static final String DELETE_CANCEL = Glyphs.CANCEL + " Отмена";

    public static final String EXERCISE = Glyphs.EXERCISE + " Упражнение";

    public static final String BACK = Glyphs.BACK + " Назад";

    public static final String NOUN = Glyphs.POS_NOUN + " Существительное";

    public static final String VERB = Glyphs.POS_VERB + " Глагол";

    public static final String ADJECTIVE = Glyphs.POS_ADJECTIVE + " Прилагательное";

    public static final String EXPRESSION = Glyphs.POS_EXPRESSION + " Выражение";

    public static final String CHANGE_POS = Glyphs.CHANGE + " Изменить часть речи";

    public static final String SEARCH = Glyphs.SEARCH + " Поиск";

    public static final String SELF_TOPIC = Glyphs.WRITE + " Своя тема";

    /** Отметка платной темы/кнопки, недоступной по тарифу преподавателя (design D11, Q9). */
    public static final String PREMIUM_MARK = Glyphs.PREMIUM;

    /** Подпись с отметкой {@link #PREMIUM_MARK} в начале (при усечении подписи отметка сохраняется). */
    public static String premiumMarked(String label) {
        return PREMIUM_MARK + " " + label;
    }

    public static final String TOPIC_CONFIRM_USE = Glyphs.CONFIRM + " Использовать";

    public static final String TOPIC_CONFIRM_REENTER = Glyphs.WRITE + " Ввести заново";

    public static final String TOPIC_CONFIRM_CATALOG = Glyphs.TOPIC + " Использовать тему каталога";

    public static final String TOPIC_BACK = Glyphs.BACK + " Назад";

    public static final String TOPIC_SEARCH_BACK = Glyphs.BACK + " Назад к списку тем";

    public static final String TOPIC_SKIP = Glyphs.SKIP + " Пропустить";

    public static final String TOPIC_CANCEL = Glyphs.CANCEL + " Отмена";

    public static final String OWN_TRANSLATION = Glyphs.WRITE + " Свой перевод";

    public static final String UPDATE_TRANSLATIONS = Glyphs.CHANGE + " Обновить переводы";

    public static final String SKIP_DEDUP = Glyphs.SKIP + " Пропустить";

    public static final String DICTIONARY = Glyphs.DICTIONARY + " Словарь";

    public static final String EXPORT_PDF = Glyphs.EXPORT_PDF + " Экспорт в PDF";

    // ---- student review (к повторению) (#102) ----
    public static final String REVIEW_DUE = Glyphs.REVIEW_DUE + " К повторению сегодня (%d)";

    public static final String REVIEW_START = Glyphs.REVIEW_START + " Повторить сейчас";

    // ---- student progress (#104) ----
    public static final String PROGRESS = Glyphs.PROGRESS + " Прогресс";

    public static final String PROGRESS_PDF = Glyphs.EXPORT_PDF + " PDF";

    public static final String PROGRESS_PERIOD_7_DAYS = "7 дней";

    public static final String PROGRESS_PERIOD_30_DAYS = "30 дней";

    public static final String PROGRESS_PERIOD_ALL_TIME = "Всё время";

    /** Маркер выбранного пресета периода (U+2713 и один пробел, без вариационного селектора). */
    public static final String SELECTED_MARK = Glyphs.SELECTED + " ";

    public static final String PREV = Glyphs.PAGE_PREV;

    public static final String NEXT = Glyphs.PAGE_NEXT;

    public static final String RESET = Glyphs.RESET;

    public static final String DONE = Glyphs.CONFIRM + " Готово";

    public static final String CONTINUE = Glyphs.PLAY + " Продолжить";

    public static final String BACK_TO_SELECTION = Glyphs.BACK + " Вернуться к выбору";

    public static final String BACK_TO_STUDENT = Glyphs.BACK + " Назад";

    /**
     * Префикс-маркер кнопки текущего уровня CEFR на экране смены уровня (issue #130, design D1):
     * U+2713 и один пробел, без вариационного селектора U+FE0F. В {@link #REPLY_BUTTONS} не входит.
     */
    public static final String CURRENT_LEVEL_MARK = Glyphs.SELECTED + " ";

    public static final String ACCOUNT = Glyphs.ACCOUNT + " Личный кабинет";

    /** Инлайн-кнопка «Подписки» в личном кабинете. */
    public static final String SUBSCRIPTIONS = Glyphs.SUBSCRIPTIONS + " Подписки";

    public static final String HELP = Glyphs.HELP + " Справка";

    /**
     * Кнопка входа в меню обучающих роликов (issue #113). В {@link #REPLY_BUTTONS} не входит:
     * inline-маршрутизация идёт по {@code callbackData}.
     */
    public static final String LEARNING_VIDEOS = Glyphs.VIDEO + " Обучающие ролики";

    /**
     * Кнопка возврата в меню роликов и на экране справки {@code ACTIVE} (issue #113). Семантически
     * отдельная константа от {@link #TOPIC_BACK}/{@link #BACK_TO_STUDENT} (значение совпадает
     * осознанно): inline-маршрутизация идёт по {@code callbackData}, в {@link #REPLY_BUTTONS} не
     * входит.
     */
    public static final String NAV_BACK = Glyphs.BACK + " Назад";

    public static final String SUPPORT = Glyphs.SUPPORT + " Поддержка";

    public static final String ADMIN_PANEL = Glyphs.ADMIN + " Админка";

    public static final Set<String> REPLY_BUTTONS = Set.of(NEW_STUDENT, LIST_STUDENT, FIND_STUDENT, FINISH_LESSON,
            ACCOUNT, ADMIN_PANEL);

    public static Set<String> getReplyButtons() {
        return REPLY_BUTTONS;
    }

}
