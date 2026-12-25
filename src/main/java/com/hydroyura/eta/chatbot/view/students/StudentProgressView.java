package com.hydroyura.eta.chatbot.view.students;

import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.chat.ProgressPeriod;
import com.hydroyura.eta.chatbot.view.Buttons;
import com.hydroyura.eta.chatbot.view.Callbacks;
import com.hydroyura.eta.chatbot.view.Messages;
import com.hydroyura.eta.chatbot.view.util.ViewUtils;
import com.hydroyura.eta.dictionary.api.word.PartOfSpeech;
import com.hydroyura.eta.student.api.student.LessonProgressDetails;
import com.hydroyura.eta.student.api.student.ProgressLessonSummary;
import com.hydroyura.eta.shared.api.Glyphs;
import com.hydroyura.eta.student.api.student.ProgressWord;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

import static com.hydroyura.eta.chatbot.view.util.ViewUtils.createCallbackData;

/**
 * Экран прогресса ученика за период и экран детализации завершённого урока.
 */
public final class StudentProgressView {

    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("dd.MM.yyyy");

    private StudentProgressView() {
    }

    public static ActionResult progress(int messageId, ProgressScreenModel model) {
        var text = Messages.PROGRESS_SCREEN.formatted(
                model.studentName(),
                model.level().code(),
                periodLabel(model.period()),
                periodRange(model.from(), model.to()),
                model.dynamics().addedInPeriod(),
                model.dynamics().learnedInPeriod(),
                model.dynamics().atStart().totalWords(),
                model.dynamics().current().totalWords(),
                model.dynamics().atStart().learnedCount(),
                model.dynamics().current().learnedCount(),
                model.dynamics().current().totalWords(),
                model.dynamics().current().newCount(),
                model.dynamics().current().inProgressCount(),
                model.dynamics().current().learnedCount(),
                learnedSection(model.learnedWords()),
                lessonsSection(model.pageLessons(), model.page(), model.totalPages()));
        return new ActionResult.EditMessageText(messageId, text, progressKeyboard(model));
    }

    public static ActionResult lessonDetail(int messageId, LessonProgressDetails details) {
        var words = details.words().isEmpty()
                ? Messages.PROGRESS_LESSON_DETAIL_EMPTY
                : details.words().stream()
                        .map(StudentProgressView::wordLine)
                        .collect(Collectors.joining("\n"));
        var text = Messages.PROGRESS_LESSON_DETAIL.formatted(
                formatDate(details.startedAt()), details.durationMinutes(), words);
        var keyboard = List.of(List.of(new ActionResult.InlineButton(Buttons.BACK_TO_STUDENT,
                createCallbackData(Callbacks.PROGRESS_BACK))));
        return new ActionResult.EditMessageText(messageId, text, keyboard);
    }

    public static String periodLabel(ProgressPeriod period) {
        return switch (period) {
            case SEVEN_DAYS -> Buttons.PROGRESS_PERIOD_7_DAYS;
            case THIRTY_DAYS -> Buttons.PROGRESS_PERIOD_30_DAYS;
            case ALL_TIME -> Buttons.PROGRESS_PERIOD_ALL_TIME;
        };
    }

    public static String periodRange(Optional<Instant> from, Instant to) {
        if (from.isEmpty()) {
            return Messages.PROGRESS_RANGE_ALL_TIME;
        }
        return Messages.PROGRESS_RANGE.formatted(formatDate(from.get()), formatDate(to));
    }

    public static String formatDate(Instant instant) {
        return LocalDate.ofInstant(instant, ZoneId.systemDefault()).format(DATE_FORMAT);
    }

    private static List<List<ActionResult.InlineButton>> progressKeyboard(ProgressScreenModel model) {
        var keyboard = new ArrayList<List<ActionResult.InlineButton>>();
        keyboard.add(List.of(
                periodButton(ProgressPeriod.SEVEN_DAYS, model.period()),
                periodButton(ProgressPeriod.THIRTY_DAYS, model.period()),
                periodButton(ProgressPeriod.ALL_TIME, model.period())));
        for (var lesson : model.pageLessons()) {
            keyboard.add(List.of(lessonButton(lesson)));
        }
        ViewUtils.appendPaginationRow(keyboard, model.page(), model.totalPages(), Callbacks.PROGRESS_PAGE);
        keyboard.add(List.of(new ActionResult.InlineButton(Buttons.PROGRESS_PDF,
                createCallbackData(Callbacks.PROGRESS_PDF))));
        keyboard.add(List.of(new ActionResult.InlineButton(Buttons.BACK_TO_STUDENT,
                createCallbackData(Callbacks.PROGRESS_BACK))));
        return keyboard;
    }

    private static ActionResult.InlineButton periodButton(ProgressPeriod period, ProgressPeriod selected) {
        var label = (period == selected ? Buttons.SELECTED_MARK : "") + periodLabel(period);
        return new ActionResult.InlineButton(label,
                createCallbackData(Callbacks.PROGRESS_PERIOD, period.code()));
    }

    private static ActionResult.InlineButton lessonButton(ProgressLessonSummary lesson) {
        var label = ViewUtils.truncateButtonLabel((Glyphs.DATE + " %s · %d мин · %d слов").formatted(
                formatDate(lesson.startedAt()), lesson.durationMinutes(), lesson.wordCount()));
        return new ActionResult.InlineButton(label,
                createCallbackData(Callbacks.PROGRESS_LESSON, lesson.lessonId().value().toString()));
    }

    private static String learnedSection(List<ProgressWord> learnedWords) {
        if (learnedWords.isEmpty()) {
            return Messages.PROGRESS_LEARNED_EMPTY;
        }
        var lines = learnedWords.stream()
                .map(StudentProgressView::wordLine)
                .collect(Collectors.joining("\n"));
        return Messages.PROGRESS_LEARNED_HEADER.formatted(learnedWords.size()) + "\n" + lines;
    }

    private static String lessonsSection(List<ProgressLessonSummary> pageLessons, int page, int totalPages) {
        if (pageLessons.isEmpty()) {
            return Messages.PROGRESS_LESSONS_EMPTY;
        }
        var indicator = ViewUtils.pageIndicator(page, totalPages);
        var lines = pageLessons.stream()
                .map(lesson -> Messages.PROGRESS_LESSON_LINE.formatted(
                        formatDate(lesson.startedAt()), lesson.durationMinutes(), lesson.wordCount()))
                .collect(Collectors.joining("\n"));
        var body = indicator.isEmpty()
                ? Messages.PROGRESS_LESSONS_HEADER + "\n" + lines
                : indicator + "\n" + Messages.PROGRESS_LESSONS_HEADER + "\n" + lines;
        return body;
    }

    private static String wordLine(ProgressWord word) {
        return Messages.PROGRESS_WORD_LINE.formatted(
                word.value(), String.join(", ", word.translations()), posLabel(word.partOfSpeech()));
    }

    private static String posLabel(PartOfSpeech pos) {
        return switch (pos) {
            case NOUN -> "существительное";
            case VERB -> "глагол";
            case ADJECTIVE -> "прилагательное";
            case EXPRESSION -> "выражение";
        };
    }
}
