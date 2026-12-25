package com.hydroyura.eta.chatbot.view.admin;

import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.view.Buttons;
import com.hydroyura.eta.chatbot.view.Callbacks;
import com.hydroyura.eta.chatbot.view.Messages;
import com.hydroyura.eta.exercise.api.exercise.ExerciseFeedbackOverview;
import com.hydroyura.eta.exercise.api.exercise.FeedbackAggregateView;
import com.hydroyura.eta.exercise.api.exercise.FeedbackBadView;
import com.hydroyura.eta.shared.api.Glyphs;
import com.hydroyura.eta.student.api.student.StudentInfo;
import com.hydroyura.eta.support.api.support.SupportAuthor;
import com.hydroyura.eta.support.api.support.SupportThreadHistory;
import com.hydroyura.eta.support.api.support.SupportThreadId;
import com.hydroyura.eta.support.api.support.SupportThreadInfo;
import com.hydroyura.eta.teacher.api.teacher.TeacherInfo;

import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Objects;

import static com.hydroyura.eta.chatbot.view.util.ViewUtils.createCallbackData;

public final class AdminView {

    private static final int TELEGRAM_MESSAGE_TEXT_LIMIT = 4096;

    private static final int TOP_LIMIT = 10;

    private static final int TOPIC_DISPLAY_LIMIT = 80;

    /** Единый форматтер даты оценки для витрины и её тестов (F7: зона — локальная зона приложения). */
    static final DateTimeFormatter RATED_AT_FORMATTER = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm")
            .withZone(ZoneId.systemDefault());

    private AdminView() {
    }

    public record ThreadRow(SupportThreadInfo info, String teacherName) {
    }

    public static ActionResult menu() {
        return new ActionResult.TextWithInlineKeyboard(Messages.ADMIN_MENU, menuKeyboard());
    }

    /** Клавиатура меню админ-панели (единый источник для {@link #menu()} и правки сообщения возврата). */
    public static List<List<ActionResult.InlineButton>> menuKeyboard() {
        return List.of(
                List.of(button(Glyphs.STUDENTS_LIST + " Учителя", Callbacks.TEACHERS)),
                List.of(button(Glyphs.THREADS + " Обращения", Callbacks.THREADS)),
                List.of(button(Glyphs.STATS + " Качество упражнений", Callbacks.FEEDBACK)),
                List.of(backButton(Glyphs.BACK + " В меню", Callbacks.MAIN)));
    }

    public static ActionResult teachers(List<TeacherInfo> teachers) {
        if (teachers.isEmpty()) {
            return new ActionResult.TextWithInlineKeyboard(Messages.ADMIN_TEACHERS_EMPTY,
                    List.of(List.of(backButton(Buttons.BACK, Callbacks.MENU))));
        }
        var keyboard = teachers.stream()
                .map(teacher -> List.of(button(teacher.admin() ? Glyphs.ADMIN + " " + teacher.name() : teacher.name(),
                        Callbacks.TEACHER + ":" + teacher.id().value())))
                .collect(java.util.stream.Collectors.toCollection(java.util.ArrayList::new));
        keyboard.add(List.of(backButton(Buttons.BACK, Callbacks.MENU)));
        return new ActionResult.TextWithInlineKeyboard(Messages.ADMIN_TEACHERS_TITLE, keyboard);
    }

    public static ActionResult teacher(String name, List<StudentInfo> students) {
        var text = new StringBuilder(Glyphs.TEACHER + " Учитель: ").append(name).append("\n\nУченики:\n");
        if (students.isEmpty()) {
            text.append("нет");
        } else {
            students.forEach(s -> text.append("• ").append(s.name()).append('\n'));
        }
        var keyboard = new java.util.ArrayList<List<ActionResult.InlineButton>>();
        keyboard.add(List.of(backButton(Buttons.BACK, Callbacks.TEACHERS)));
        return new ActionResult.TextWithInlineKeyboard(text.toString(), keyboard);
    }

    public static ActionResult threads(List<ThreadRow> rows) {
        if (rows.isEmpty()) {
            return new ActionResult.TextWithInlineKeyboard(Messages.ADMIN_THREADS_EMPTY,
                    List.of(List.of(backButton(Buttons.BACK, Callbacks.MENU))));
        }
        var keyboard = rows.stream()
                .map(row -> List.of(button(row.teacherName(),
                        Callbacks.THREAD + ":" + row.info().id().value())))
                .collect(java.util.stream.Collectors.toCollection(java.util.ArrayList::new));
        keyboard.add(List.of(backButton(Buttons.BACK, Callbacks.MENU)));
        return new ActionResult.TextWithInlineKeyboard(Messages.ADMIN_THREADS_TITLE, keyboard);
    }

    public static ActionResult threadView(SupportThreadId threadId, String teacherName, SupportThreadHistory history) {
        var builder = new StringBuilder(Glyphs.THREADS + " Диалог: ").append(teacherName).append('\n');
        if (history.truncated()) {
            builder.append('\n').append(Messages.SUPPORT_HISTORY_TRUNCATED.formatted(history.messages().size()));
        }
        var messages = history.messages();
        if (messages.isEmpty()) {
            builder.append("\nИстория пуста.");
        } else {
            messages.forEach(message -> builder.append('\n')
                    .append(message.author() == SupportAuthor.TEACHER ? Glyphs.TEACHER + " Учитель"
                            : Glyphs.ADMIN + " Админ")
                    .append(": ")
                    .append(message.text()));
        }
        builder.append("\n\n").append(Messages.ADMIN_THREAD_VIEW_HINT);
        return new ActionResult.TextWithInlineKeyboard(builder.toString(),
                List.of(List.of(
                        button(Glyphs.LOCK + " Закрыть обращение", Callbacks.CLOSE_THREAD + ":" + threadId.value()),
                        backButton(Glyphs.BACK + " К списку", Callbacks.THREADS))));
    }

    /**
     * Витрина «Качество упражнений»: последние 👎-оценки (≤ 10) и агрегат по темам/типам (top-10 из
     * полного агрегата) с явным признаком обрезки при превышении top-N или бюджета 4096 символов.
     */
    public static ActionResult feedback(ExerciseFeedbackOverview overview) {
        return feedback(overview, RATED_AT_FORMATTER);
    }

    static ActionResult feedback(ExerciseFeedbackOverview overview, DateTimeFormatter formatter) {
        Objects.requireNonNull(overview, "overview must not be null");
        Objects.requireNonNull(formatter, "formatter must not be null");

        var keyboard = List.of(List.of(backButton(Buttons.BACK, Callbacks.MENU)));
        if (overview.recentBad().isEmpty() && overview.aggregates().isEmpty()) {
            return new ActionResult.TextWithInlineKeyboard(Messages.ADMIN_FEEDBACK_EMPTY, keyboard);
        }

        var text = new FeedbackTextBuilder();
        text.addHeaderLine(Messages.ADMIN_FEEDBACK_HEADER);
        text.addHeaderLine("");
        if (overview.totalBad() == 0) {
            text.addHeaderLine(Glyphs.RATING_BAD + " Последние (0 из 0):");
            text.addHeaderLine(Messages.ADMIN_FEEDBACK_NO_BAD);
        } else {
            text.addHeaderLine(Glyphs.RATING_BAD + " Последние (%d из %d):".formatted(overview.recentBad().size(),
                    overview.totalBad()));
            overview.recentBad().forEach(item -> text.addRow(recentLine(item, formatter)));
        }
        var aggregates = overview.aggregates();
        if (!aggregates.isEmpty()) {
            text.addHeaderLine("");
            text.addHeaderLine(Glyphs.STATS + " Агрегат по темам и типам (GOOD / BAD / доля "
                    + Glyphs.RATING_BAD + "):");
            aggregates.stream().limit(TOP_LIMIT).forEach(row -> text.addRow(aggregateLine(row, formatter)));
        }

        var truncated = overview.totalBad() > overview.recentBad().size()
                || overview.aggregates().size() > TOP_LIMIT
                || text.rowsDropped();
        if (truncated) {
            text.appendMarker(Messages.ADMIN_FEEDBACK_TRUNCATED);
        }
        return new ActionResult.TextWithInlineKeyboard(text.text(), keyboard);
    }

    private static String recentLine(FeedbackBadView item, DateTimeFormatter formatter) {
        return "• " + truncateTopic(item.topicDisplay()) + " — " + item.type().label() + " — "
                + formatter.format(item.ratedAt()) + " — " + item.exerciseId().value();
    }

    private static String aggregateLine(FeedbackAggregateView row, DateTimeFormatter formatter) {
        var total = row.good() + row.bad();
        var share = total == 0 ? 0L : Math.round(100.0 * row.bad() / total);
        return "• " + truncateTopic(row.topicDisplay()) + " — " + row.type().label() + ": "
                + Glyphs.RATING_GOOD + " " + row.good() + " / " + Glyphs.RATING_BAD + " " + row.bad()
                + " — " + share + " %";
    }

    private static String truncateTopic(String topicDisplay) {
        if (topicDisplay.length() <= TOPIC_DISPLAY_LIMIT) {
            return topicDisplay;
        }
        return topicDisplay.substring(0, TOPIC_DISPLAY_LIMIT - 1) + "…";
    }

    private static ActionResult.InlineButton button(String label, String payload) {
        return new ActionResult.InlineButton(label, createCallbackData(Callbacks.ADMIN, payload));
    }

    private static ActionResult.InlineButton backButton(String label, String target) {
        return new ActionResult.InlineButton(label, createCallbackData(Callbacks.ADMIN, Callbacks.BACK + ":" + target));
    }

    /**
     * Сборщик текста витрины: заголовки добавляются как есть, строки списков — только если они
     * помещаются в бюджет Telegram с резервом под маркер обрезки; иначе строка отбрасывается и
     * выставляется признак обрезки.
     */
    private static final class FeedbackTextBuilder {

        private final StringBuilder text = new StringBuilder();

        private boolean rowsDropped;

        void addHeaderLine(String line) {
            appendLine(line);
        }

        void addRow(String row) {
            var extra = text.isEmpty() ? row.length() : row.length() + 1;
            var reserve = Messages.ADMIN_FEEDBACK_TRUNCATED.length() + 2;
            if (text.length() + extra + reserve > TELEGRAM_MESSAGE_TEXT_LIMIT) {
                rowsDropped = true;
                return;
            }
            appendLine(row);
        }

        boolean rowsDropped() {
            return rowsDropped;
        }

        void appendMarker(String marker) {
            appendLine(marker);
        }

        String text() {
            return text.toString();
        }

        private void appendLine(String line) {
            if (!text.isEmpty()) {
                text.append('\n');
            }
            text.append(line);
        }
    }
}
