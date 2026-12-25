package com.hydroyura.eta.chatbot.view.students;

import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.chat.ProgressPeriod;
import com.hydroyura.eta.chatbot.view.Buttons;
import com.hydroyura.eta.chatbot.view.Callbacks;
import com.hydroyura.eta.chatbot.view.Messages;
import com.hydroyura.eta.dictionary.api.dictionary.DictionaryStats;
import com.hydroyura.eta.dictionary.api.word.PartOfSpeech;
import com.hydroyura.eta.student.api.lesson.LessonId;
import com.hydroyura.eta.student.api.student.CefrLevel;
import com.hydroyura.eta.student.api.student.LessonProgressDetails;
import com.hydroyura.eta.student.api.student.ProgressDynamics;
import com.hydroyura.eta.student.api.student.ProgressLessonSummary;
import com.hydroyura.eta.student.api.student.ProgressWord;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import static org.assertj.core.api.Assertions.assertThat;

class StudentProgressViewTest {

    private static final Instant FROM = Instant.parse("2026-11-22T00:00:00Z");

    private static final Instant TO = Instant.parse("2026-12-21T15:00:00Z");

    private static final LessonId LESSON_1 = new LessonId(UUID.fromString("00000000-0000-0000-0000-000000000201"));

    private static final LessonId LESSON_2 = new LessonId(UUID.fromString("00000000-0000-0000-0000-000000000202"));

    @Test
    void progressScreenShouldContainAllReportSectionsAndButtons() {
        var model = model(ProgressPeriod.THIRTY_DAYS, 1, 3, List.of(lesson(LESSON_1, 45, 3)),
                List.of(word("apple", "яблоко", "фрукт", PartOfSpeech.NOUN)));

        var result = StudentProgressView.progress(42, model);

        assertThat(result).isInstanceOfSatisfying(ActionResult.EditMessageText.class, edit -> {
            assertThat(edit.messageId()).isEqualTo(42);
            assertThat(edit.text())
                    .contains("Анна", "B1", "30 дней", "22.11.2026", "21.12.2026")
                    .contains("Добавлено за период: 3", "Выучено за период: 2")
                    .contains("Было → стало", "7 → 10", "1 → 3")
                    .contains("Уровень: B1")
                    .contains("apple — яблоко, фрукт (существительное)")
                    .contains(StudentProgressView.formatDate(Instant.parse("2026-12-21T10:00:00Z")))
                    .contains("45 мин", "3 слов")
                    .contains("Страница 2/3");
        });
        var keyboard = ((ActionResult.EditMessageText) result).keyboard();
        assertThat(keyboard.get(0)).hasSize(3);
        assertThat(labels(keyboard.get(0))).containsExactly(
                Buttons.PROGRESS_PERIOD_7_DAYS,
                Buttons.SELECTED_MARK + Buttons.PROGRESS_PERIOD_30_DAYS,
                Buttons.PROGRESS_PERIOD_ALL_TIME);
        assertThat(rowCallbacks(keyboard.get(0))).containsExactly("prperiod:7d", "prperiod:30d", "prperiod:all");
        assertThat(labels(keyboard.get(1))).hasSize(1);
        assertThat(rowCallbacks(keyboard.get(1))).containsExactly("prlesson:" + LESSON_1.value());
        assertThat(rowCallbacks(keyboard.get(2))).containsExactly("prpg:prev", "prpg:next");
        assertThat(rowCallbacks(keyboard.get(3))).containsExactly("prpdf");
        assertThat(labels(keyboard.get(3))).containsExactly(Buttons.PROGRESS_PDF);
        assertThat(rowCallbacks(keyboard.get(4))).containsExactly("prback");
        assertThat(labels(keyboard.get(4))).containsExactly(Buttons.BACK_TO_STUDENT);
    }

    @ParameterizedTest
    @EnumSource(ProgressPeriod.class)
    void exactlySelectedPresetShouldBeMarked(ProgressPeriod period) {
        var model = model(period, 0, 1, List.of(), List.of());

        var keyboard = ((ActionResult.EditMessageText) StudentProgressView.progress(1, model)).keyboard();
        var presetButtons = keyboard.get(0);

        assertThat(presetButtons).filteredOn(button -> button.text().contains(Buttons.SELECTED_MARK)).hasSize(1);
        var selected = presetButtons.stream()
                .filter(button -> button.text().startsWith(Buttons.SELECTED_MARK))
                .findFirst().orElseThrow();
        assertThat(selected.callbackData()).isEqualTo("prperiod:" + period.code());
    }

    @Test
    void emptyPeriodShouldShowEmptyStatesWithoutLessonOrPaginationButtons() {
        var model = model(ProgressPeriod.ALL_TIME, 0, 0, List.of(), List.of());

        var result = (ActionResult.EditMessageText) StudentProgressView.progress(7, model);
        var keyboard = result.keyboard();

        assertThat(result.text())
                .contains("за всё время")
                .contains("Выучено за период: 0")
                .contains("За период уроков нет")
                .doesNotContain("22.11.2026");
        assertThat(callbacks(keyboard)).doesNotContain("prpg:prev", "prpg:next");
        assertThat(callbacks(keyboard)).noneMatch(data -> data.startsWith("prlesson:"));
        assertThat(callbacks(keyboard)).contains("prperiod:7d", "prperiod:30d", "prperiod:all", "prpdf", "prback");
    }

    @Test
    void paginationRowShouldAppearOnlyWhenMultiplePages() {
        var singlePage = (ActionResult.EditMessageText) StudentProgressView.progress(1,
                model(ProgressPeriod.SEVEN_DAYS, 0, 1, List.of(lesson(LESSON_1, 10, 1)), List.of(word("apple",
                        "яблоко", "фрукт", PartOfSpeech.NOUN))));
        var multiPage = (ActionResult.EditMessageText) StudentProgressView.progress(1,
                model(ProgressPeriod.SEVEN_DAYS, 1, 3, List.of(lesson(LESSON_1, 10, 1)), List.of()));

        assertThat(callbacks(singlePage.keyboard())).doesNotContain("prpg:prev", "prpg:next");
        assertThat(callbacks(multiPage.keyboard())).contains("prpg:prev", "prpg:next");
    }

    @Test
    void lessonButtonLabelShouldBeTruncatedAndCallbackShouldStayWithinTelegramLimits() {
        var lesson = new ProgressLessonSummary(LESSON_1, Instant.parse("2026-12-21T10:00:00Z"),
                Instant.parse("2026-12-21T10:45:00Z"), Long.MAX_VALUE, Integer.MAX_VALUE,
                List.of());
        var model = model(ProgressPeriod.SEVEN_DAYS, 0, 1, List.of(lesson), List.of());

        var keyboard = ((ActionResult.EditMessageText) StudentProgressView.progress(1, model)).keyboard();
        var lessonButton = keyboard.get(1).get(0);

        assertThat(lessonButton.text().getBytes(StandardCharsets.UTF_8).length).isLessThanOrEqualTo(64);
        assertThat(lessonButton.text()).endsWith("…");
        assertThat(lessonButton.callbackData().getBytes(StandardCharsets.UTF_8).length).isLessThanOrEqualTo(64);
        assertThat(lessonButton.callbackData()).isEqualTo("prlesson:" + LESSON_1.value());
    }

    @Test
    void emptyLearnedWordsOrLessonsCombinationsShouldRender() {
        var lessonsOnly = (ActionResult.EditMessageText) StudentProgressView.progress(1,
                model(ProgressPeriod.THIRTY_DAYS, 0, 1, List.of(lesson(LESSON_1, 30, 2)), List.of()));
        var learnedOnly = (ActionResult.EditMessageText) StudentProgressView.progress(1,
                model(ProgressPeriod.THIRTY_DAYS, 0, 1, List.of(),
                        List.of(word("apple", "яблоко", "фрукт", PartOfSpeech.NOUN))));

        assertThat(lessonsOnly.text()).contains("Выучено за период: 0").doesNotContain("За период уроков нет");
        assertThat(learnedOnly.text()).contains("За период уроков нет")
                .contains("apple — яблоко, фрукт (существительное)");
    }

    @Test
    void lessonDetailShouldShowDateDurationAndOrderedWordsWithBackButton() {
        var details = new LessonProgressDetails(LESSON_1, Instant.parse("2026-12-21T10:00:00Z"),
                Instant.parse("2026-12-21T10:45:00Z"), 45,
                List.of(new ProgressWord("zebra", List.of("зебра"), PartOfSpeech.NOUN),
                        new ProgressWord("apple", List.of("яблоко", "фрукт"), PartOfSpeech.NOUN)));

        var result = StudentProgressView.lessonDetail(42, details);

        assertThat(result).isInstanceOfSatisfying(ActionResult.EditMessageText.class, edit -> {
            assertThat(edit.messageId()).isEqualTo(42);
            assertThat(edit.text())
                    .contains(StudentProgressView.formatDate(Instant.parse("2026-12-21T10:00:00Z")))
                    .contains("45 мин")
                    .contains("zebra — зебра (существительное)\napple — яблоко, фрукт (существительное)");
            assertThat(edit.keyboard()).hasSize(1);
            assertThat(edit.keyboard().get(0)).containsExactly(new ActionResult.InlineButton(Buttons.BACK_TO_STUDENT,
                    Callbacks.PROGRESS_BACK));
        });
    }

    @Test
    void lessonDetailWithEmptyWordsShouldShowEmptyStateAndBackButton() {
        var details = new LessonProgressDetails(LESSON_1, Instant.parse("2026-12-21T10:00:00Z"),
                Instant.parse("2026-12-21T10:10:00Z"), 10, List.of());

        var result = (ActionResult.EditMessageText) StudentProgressView.lessonDetail(1, details);

        assertThat(result.text()).contains(Messages.PROGRESS_LESSON_DETAIL_EMPTY);
        assertThat(result.keyboard()).hasSize(1);
    }

    @Test
    void newButtonsShouldRespectTelegramLimitsAndStayInlineOnly() {
        for (var label : List.of(Buttons.PROGRESS, Buttons.PROGRESS_PDF,
                Buttons.PROGRESS_PERIOD_7_DAYS, Buttons.PROGRESS_PERIOD_30_DAYS,
                Buttons.PROGRESS_PERIOD_ALL_TIME)) {
            assertThat(label.getBytes(StandardCharsets.UTF_8).length).isLessThanOrEqualTo(64);
            assertThat(Buttons.REPLY_BUTTONS).doesNotContain(label);
        }
        assertThat(Buttons.REPLY_BUTTONS).hasSize(6);
        assertThat(Buttons.PROGRESS).isEqualTo("📈 Прогресс");
        assertThat(Buttons.PROGRESS_PDF).isEqualTo("📄 PDF");
        assertThat(Buttons.SELECTED_MARK).isEqualTo("\u2713 ");
    }

    private static ProgressScreenModel model(ProgressPeriod period, int page, int totalPages,
            List<ProgressLessonSummary> lessons, List<ProgressWord> learnedWords) {
        var dynamics = new ProgressDynamics(10, 3, 2, new DictionaryStats(10, 3, 4, 3),
                new DictionaryStats(7, 4, 2, 1));
        var from = period == ProgressPeriod.ALL_TIME ? Optional.<Instant>empty() : Optional.of(FROM);
        return new ProgressScreenModel("Анна", CefrLevel.B1, period, from, TO, dynamics, learnedWords,
                lessons, page, totalPages);
    }

    private static ProgressLessonSummary lesson(LessonId id, long minutes, int wordCount) {
        return new ProgressLessonSummary(id, Instant.parse("2026-12-21T10:00:00Z"),
                Instant.parse("2026-12-21T10:45:00Z"), minutes, wordCount, List.of());
    }

    private static ProgressWord word(String value, String firstTranslation, String secondTranslation,
            PartOfSpeech pos) {
        return new ProgressWord(value, List.of(firstTranslation, secondTranslation), pos);
    }

    private static List<String> labels(List<ActionResult.InlineButton> buttons) {
        return buttons.stream().map(ActionResult.InlineButton::text).toList();
    }

    private static List<String> rowCallbacks(List<ActionResult.InlineButton> buttons) {
        return buttons.stream().map(ActionResult.InlineButton::callbackData).toList();
    }

    private static List<String> callbacks(List<List<ActionResult.InlineButton>> keyboard) {
        var result = new ArrayList<String>();
        for (var row : keyboard) {
            for (var button : row) {
                result.add(button.callbackData());
            }
        }
        return result;
    }
}
