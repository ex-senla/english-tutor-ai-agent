package com.hydroyura.eta.shared.api;

import java.util.List;
import java.util.Set;

/**
 * Единый каталог глифов визуального стиля Telegram-бота (issue #108, design D1/D2).
 *
 * <p>Каждая константа именована по семантической роли и содержит ровно один глиф (один code point
 * либо одну ZWJ-последовательность). Каноническая форма записи зафиксирована явно: для символов,
 * которым нужен вариационный селектор U+FE0F, он входит в константу; дублирующие формы (с U+FE0F и
 * без) запрещены. Текстовые подписи и шаблоны остаются в view-слое ({@code Buttons},
 * {@code Messages}, {@code *View}); здесь только глифы.</p>
 *
 * <p>Один и тот же глиф может обозначать разные роли только в наборах, перечисленных в
 * {@link #SHARED_GLYPH_ROLES}; это проверяет структурный гард {@code GlyphCatalogTest}.</p>
 */
public final class Glyphs {

    /** Заголовок главного меню. */
    public static final String MAIN_MENU = "🏠";

    /** Кнопка меню Telegram (текст онбординга). */
    public static final String TELEGRAM_MENU = "☰";

    /** Возврат назад. */
    public static final String BACK = "🔙";

    /** Отмена действия. */
    public static final String CANCEL = "✖️";

    /** Подтверждение / готово. */
    public static final String CONFIRM = "✅";

    /** Успех (совмещено с {@link #CONFIRM}). */
    public static final String SUCCESS = "✅";

    /** Вердикт «верно» (совмещено с {@link #CONFIRM}). */
    public static final String VERDICT_CORRECT = "✅";

    /** Статус слова «выучено» (совмещено с {@link #CONFIRM}). */
    public static final String WORD_LEARNED = "✅";

    /** Ошибка. */
    public static final String ERROR = "❌";

    /** Вердикт «неверно» (совмещено с {@link #ERROR}). */
    public static final String VERDICT_WRONG = "❌";

    /** Предупреждение / сбой / ограничение. */
    public static final String WARNING = "⚠️";

    /** Нейтральное уведомление. */
    public static final String INFO = "ℹ️";

    /** Ожидание / выполнение. */
    public static final String PENDING = "⏳";

    /** Поиск. */
    public static final String SEARCH = "🔍";

    /** Пагинация «назад». */
    public static final String PAGE_PREV = "⬅️";

    /** Пагинация «вперёд». */
    public static final String PAGE_NEXT = "➡️";

    /** Отметка «выбрано» (без U+FE0F; {@code CURRENT_LEVEL_MARK = SELECTED + " "}). */
    public static final String SELECTED = "✓";

    /** Отметка «не выбрано». */
    public static final String UNSELECTED = "○";

    /** Урок: запуск / продолжение; «продолжить». */
    public static final String PLAY = "▶";

    /** Завершение урока. */
    public static final String LESSON_FINISH = "🏁";

    /** Ученик (ZWJ-последовательность). */
    public static final String STUDENT = "🧑‍🎓";

    /** Учитель (ZWJ-последовательность). */
    public static final String TEACHER = "👨‍🏫";

    /** Список учеников. */
    public static final String STUDENTS_LIST = "👥";

    /** Словарь. */
    public static final String DICTIONARY = "📚";

    /** Упражнение. */
    public static final String EXERCISE = "🎯";

    /** Тема / каталог тем. */
    public static final String TOPIC = "🗂️";

    /** Личный кабинет. */
    public static final String ACCOUNT = "👤";

    /** Поддержка. */
    public static final String SUPPORT = "💬";

    /** Админка. */
    public static final String ADMIN = "🛡";

    /** Обращения поддержки в админке. */
    public static final String THREADS = "📨";

    /** Платный доступ. */
    public static final String PREMIUM = "💎";

    /** Статус слова «новое». */
    public static final String WORD_NEW = "🆕";

    /** Статус слова «в процессе» (совмещено с {@link #CHANGE}). */
    public static final String WORD_IN_PROGRESS = "🔄";

    /** Изменить / обновить (совмещено с {@link #WORD_IN_PROGRESS}). */
    public static final String CHANGE = "🔄";

    /** Добавить (новый студент). */
    public static final String ADD = "➕";

    /** Детали / карточка. */
    public static final String DETAILS = "📋";

    /** Удалить. */
    public static final String DELETE = "🗑";

    /** Ввод / написать (своя тема, свой перевод, ответ, замечание). */
    public static final String WRITE = "✍️";

    /** Пропустить. */
    public static final String SKIP = "⏭";

    /** Экспорт PDF. */
    public static final String EXPORT_PDF = "📄";

    /** Сброс статуса слова. */
    public static final String RESET = "↺";

    /** Пометка / запись / слова урока (совмещено с {@link #REMARK}). */
    public static final String NOTE = "📝";

    /** Замечание к упражнению (совмещено с {@link #NOTE}). */
    public static final String REMARK = "📝";

    /** Показатель / уровень. */
    public static final String STATS = "📊";

    /** Дата. */
    public static final String DATE = "📅";

    /** Длительность. */
    public static final String DURATION = "⏱";

    /** Ссылка / публикация. */
    public static final String LINK = "🔗";

    /** Закрыть обращение. */
    public static final String LOCK = "🔒";

    /** Подписки. */
    public static final String SUBSCRIPTIONS = "💳";

    /** Справка. */
    public static final String HELP = "📖";

    /** Приветствие. */
    public static final String GREETING = "👋";

    /** Тип «Fill in the blank». */
    public static final String TYPE_GAP_FILL = "✏️";

    /** Тип «Multiple choice». */
    public static final String TYPE_MULTIPLE_CHOICE = "🔤";

    /** Тип «Open cloze» (#103; совмещено с {@link #TYPE_GAP_FILL}). */
    public static final String TYPE_OPEN_CLOZE = "✏️";

    /** Тип «Sentence transformation» (#103; совмещено с {@link #TYPE_GAP_FILL}). */
    public static final String TYPE_SENTENCE_TRANSFORMATION = "✏️";

    /** Тип «Matching» (#103; совмещено с {@link #LINK}). */
    public static final String TYPE_MATCHING = "🔗";

    /** Напоминание о повторении SRS (#102). */
    public static final String REVIEW_DUE = "🔔";

    /** «Повторить сейчас» (#102; совмещено с {@link #EXERCISE}). */
    public static final String REVIEW_START = "🎯";

    /** Прогресс ученика (#104). */
    public static final String PROGRESS = "📈";

    /** Обучающие ролики (#113). */
    public static final String VIDEO = "🎬";

    /** Оценка упражнения «Хорошо» (#106). */
    public static final String RATING_GOOD = "👍";

    /** Оценка упражнения «Плохо» (#106). */
    public static final String RATING_BAD = "👎";

    /** Часть речи «Существительное». */
    public static final String POS_NOUN = "📛";

    /** Часть речи «Глагол». */
    public static final String POS_VERB = "🏃";

    /** Часть речи «Прилагательное». */
    public static final String POS_ADJECTIVE = "🎨";

    /** Часть речи «Выражение». */
    public static final String POS_EXPRESSION = "🗣️";

    /** Единственные допустимые совмещения ролей на одном глифе (design D2, R8). */
    public static final List<Set<String>> SHARED_GLYPH_ROLES = List.of(
            Set.of("CONFIRM", "SUCCESS", "VERDICT_CORRECT", "WORD_LEARNED"),
            Set.of("ERROR", "VERDICT_WRONG"),
            Set.of("CHANGE", "WORD_IN_PROGRESS"),
            Set.of("NOTE", "REMARK"),
            Set.of("EXERCISE", "REVIEW_START"),
            Set.of("TYPE_GAP_FILL", "TYPE_OPEN_CLOZE", "TYPE_SENTENCE_TRANSFORMATION"),
            Set.of("LINK", "TYPE_MATCHING"));

    private Glyphs() {
    }
}
