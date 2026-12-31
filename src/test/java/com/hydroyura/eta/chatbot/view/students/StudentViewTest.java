package com.hydroyura.eta.chatbot.view.students;

import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.view.Buttons;
import com.hydroyura.eta.chatbot.view.Callbacks;
import com.hydroyura.eta.chatbot.view.Messages;
import com.hydroyura.eta.dictionary.api.dictionary.DictionaryStats;
import com.hydroyura.eta.student.api.student.CefrLevel;
import com.hydroyura.eta.student.api.student.StudentDetails;
import com.hydroyura.eta.student.api.student.StudentId;
import com.hydroyura.eta.student.api.student.StudentInfo;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

class StudentViewTest {

    private static final String BACK_CALLBACK = Callbacks.BACK + ":" + Callbacks.MAIN;

    @Test
    void currentLevelMarkShouldBeExactAndNotReplyButton() {
        assertThat(Buttons.CURRENT_LEVEL_MARK).isEqualTo("\u2713 ");
        assertThat(Buttons.CURRENT_LEVEL_MARK).doesNotContain("\uFE0F");
        assertThat(Buttons.CURRENT_LEVEL_MARK.getBytes(StandardCharsets.UTF_8)).hasSize(4);
        assertThat(Buttons.CURRENT_LEVEL_MARK).isEqualTo(Buttons.CURRENT_LEVEL_MARK.strip() + " ");
        assertThat(Buttons.REPLY_BUTTONS).doesNotContain(Buttons.CURRENT_LEVEL_MARK).hasSize(6);
    }

    @Test
    void levelKeyboardWithBackShouldMarkCurrentLevelForB1() {
        var keyboard = StudentView.levelKeyboardWithBack(Optional.of(CefrLevel.B1));

        assertThat(labels(keyboard)).containsExactly("A1", "A2", "\u2713 B1", "B2", "C1", "C2", Buttons.BACK);
        assertThat(callbackData(keyboard)).containsExactly("level:A1", "level:A2", "level:B1", "level:B2",
                "level:C1", "level:C2", BACK_CALLBACK);
    }

    @ParameterizedTest
    @EnumSource(CefrLevel.class)
    void levelKeyboardWithBackShouldMarkExactlyCurrentLevelButton(CefrLevel current) {
        var keyboard = StudentView.levelKeyboardWithBack(Optional.of(current));

        assertThat(keyboard).extracting(List::size).containsExactly(3, 3, 1);
        var buttons = keyboard.stream().limit(2).flatMap(List::stream).toList();
        assertThat(buttons).hasSize(6);
        assertThat(buttons).filteredOn(button -> button.text().contains("\u2713")).hasSize(1);
        assertThat(buttons).allSatisfy(button -> {
            var code = button.callbackData().substring(Callbacks.LEVEL.length() + 1);
            assertThat(button.text()).isEqualTo(code.equals(current.code())
                    ? Buttons.CURRENT_LEVEL_MARK + code
                    : code);
        });
        assertThat(buttons.get(current.ordinal()).text()).isEqualTo(Buttons.CURRENT_LEVEL_MARK + current.code());
        assertThat(buttons.get(current.ordinal()).callbackData()).isEqualTo("level:" + current.code());
    }

    @Test
    void levelKeyboardWithBackWithoutCurrentLevelShouldHaveNoMarker() {
        var keyboard = StudentView.levelKeyboardWithBack(Optional.empty());

        assertThat(labels(keyboard)).containsExactly("A1", "A2", "B1", "B2", "C1", "C2", Buttons.BACK);
        assertThat(labels(keyboard)).noneMatch(label -> label.contains("\u2713"));
        assertThat(callbackData(keyboard)).containsExactly("level:A1", "level:A2", "level:B1", "level:B2",
                "level:C1", "level:C2", BACK_CALLBACK);
        assertThat(keyboard).extracting(List::size).containsExactly(3, 3, 1);
    }

    @Test
    void levelKeyboardForNewStudentShouldStayWithoutMarker() {
        var keyboard = StudentView.levelKeyboard();

        assertThat(keyboard).extracting(List::size).containsExactly(3, 3);
        assertThat(labels(keyboard)).containsExactly("A1", "A2", "B1", "B2", "C1", "C2");
        assertThat(callbackData(keyboard)).containsExactly("level:A1", "level:A2", "level:B1", "level:B2",
                "level:C1", "level:C2");
        assertThat(keyboard).isEqualTo(StudentView.levelKeyboard().subList(0, 2));
    }

    @ParameterizedTest
    @EnumSource(CefrLevel.class)
    void levelKeyboardWithBackLabelsShouldFitTelegramLimits(CefrLevel current) {
        var keyboard = StudentView.levelKeyboardWithBack(Optional.of(current));

        assertThat(labels(keyboard)).allSatisfy(label -> {
            assertThat(label.getBytes(StandardCharsets.UTF_8).length).isLessThanOrEqualTo(64);
            assertThat(label).doesNotContain("\uFE0F");
            assertThat(label).isEqualTo(label.strip());
            assertThat(label).doesNotContain("\u2713\u2713");
        });
        assertThat(labels(keyboard)).filteredOn(label -> label.contains("\u2713"))
                .allSatisfy(label -> assertThat(label).startsWith("\u2713 ").doesNotStartWith("\u2713  "));
    }

    @Test
    void levelKeyboardWithBackShouldBeDeterministicAndSideEffectFree() {
        var current = Optional.of(CefrLevel.C2);

        var first = StudentView.levelKeyboardWithBack(current);
        var second = StudentView.levelKeyboardWithBack(current);

        assertThat(first).isEqualTo(second);
        assertThat(current).contains(CefrLevel.C2);
        assertThat(StudentView.levelKeyboardWithBack(Optional.empty()))
                .isEqualTo(StudentView.levelKeyboardWithBack(Optional.empty()));
    }

    @Test
    void levelKeyboardsShouldExposeOnlyParameterizedWithBackFactory() throws Exception {
        var withBackMethods = java.util.Arrays.stream(StudentView.class.getDeclaredMethods())
                .filter(method -> method.getName().equals("levelKeyboardWithBack") && !method.isSynthetic())
                .toList();

        assertThat(withBackMethods).hasSize(1);
        assertThat(withBackMethods.get(0).getParameterTypes()).containsExactly(Optional.class);
        assertThat(Modifier.isPublic(withBackMethods.get(0).getModifiers())).isTrue();
        var levelKeyboardOptional = java.util.Arrays.stream(StudentView.class.getDeclaredMethods())
                .filter(method -> method.getName().equals("levelKeyboard")
                        && method.getParameterCount() == 1)
                .toList();
        assertThat(levelKeyboardOptional).hasSize(1);
        assertThat(Modifier.isPublic(levelKeyboardOptional.get(0).getModifiers())).isFalse();
        assertThat(StudentView.class.getDeclaredMethod("levelKeyboard")).isNotNull();
    }

    private static List<String> labels(List<List<ActionResult.InlineButton>> keyboard) {
        return keyboard.stream()
                .flatMap(List::stream)
                .map(ActionResult.InlineButton::text)
                .toList();
    }

    private static List<String> callbackData(List<List<ActionResult.InlineButton>> keyboard) {
        return keyboard.stream()
                .flatMap(List::stream)
                .map(ActionResult.InlineButton::callbackData)
                .toList();
    }

    @Test
    void continueLessonLabelShouldBeExactAndNotReplyButton() {
        assertThat(Buttons.CONTINUE_LESSON).isEqualTo("\u25B6 Продолжить урок");
        assertThat(Buttons.CONTINUE_LESSON).doesNotContain("\uFE0F");
        assertThat(Buttons.CONTINUE_LESSON).isEqualTo(Buttons.CONTINUE_LESSON.strip());
        assertThat(Buttons.CONTINUE_LESSON.getBytes(StandardCharsets.UTF_8).length).isLessThanOrEqualTo(64);
        assertThat(Buttons.REPLY_BUTTONS).doesNotContain(Buttons.CONTINUE_LESSON);
        assertThat(Buttons.START_LESSON).isEqualTo("\u25B6 Начать урок");
    }

    @Test
    void optionsKeyboardWithoutActiveLessonShouldKeepRowsAndStartLessonLabel() {
        var keyboard = StudentView.optionsKeyboard(false, 0);

        // 6 рядов: урок, детали, словарь, «к повторению сегодня (N)» (#102), упражнение, назад
        assertThat(keyboard).hasSize(6);
        assertThat(keyboard).containsExactly(
                List.of(new ActionResult.InlineButton(Buttons.START_LESSON, "action:startlesson")),
                List.of(new ActionResult.InlineButton(Buttons.DETAILS, "action:details")),
                List.of(new ActionResult.InlineButton(Buttons.DICTIONARY, "action:dictionary")),
                List.of(new ActionResult.InlineButton("🔔 К повторению сегодня (0)", "review:open")),
                List.of(new ActionResult.InlineButton(Buttons.EXERCISE, "action:exercise")),
                List.of(new ActionResult.InlineButton(Buttons.BACK, "action:back")));
        assertCallbacksWithinLimit(keyboard);
    }

    @Test
    void optionsKeyboardShouldRenderDueCountInReviewButton() {
        var keyboard = StudentView.optionsKeyboard(false, 3);

        assertThat(keyboard.get(3)).containsExactly(
                new ActionResult.InlineButton("🔔 К повторению сегодня (3)", "review:open"));
    }

    @Test
    void optionsKeyboardWithActiveLessonShouldOnlyChangeFirstButtonLabel() {
        var keyboard = StudentView.optionsKeyboard(true, 0);
        var withoutLesson = StudentView.optionsKeyboard(false, 0);

        assertThat(keyboard).hasSize(6);
        assertThat(keyboard.get(0)).containsExactly(
                new ActionResult.InlineButton(Buttons.CONTINUE_LESSON, "action:startlesson"));
        assertThat(keyboard.subList(1, keyboard.size())).isEqualTo(withoutLesson.subList(1, withoutLesson.size()));
        assertCallbacksWithinLimit(keyboard);
    }

    @Test
    void optionsShouldRenderKeyboardByFlag() {
        var withLesson = (ActionResult.EditMessageText) StudentView.options(1, "Анна", true, 2);
        var withoutLesson = (ActionResult.EditMessageText) StudentView.options(1, "Анна", false, 0);

        assertThat(withLesson.messageId()).isEqualTo(1);
        assertThat(withLesson.text()).isEqualTo("🧑‍🎓 Ученик: Анна");
        assertThat(withLesson.keyboard()).isEqualTo(StudentView.optionsKeyboard(true, 2));
        assertThat(withoutLesson.keyboard()).isEqualTo(StudentView.optionsKeyboard(false, 0));
    }

    @Test
    void optionsFreshShouldRenderKeyboardByFlag() {
        var withLesson = (ActionResult.TextWithInlineKeyboard) StudentView.optionsFresh("Анна", true, 1);
        var withoutLesson = (ActionResult.TextWithInlineKeyboard) StudentView.optionsFresh("Анна", false, 0);

        assertThat(withLesson.text()).isEqualTo("🧑‍🎓 Ученик: Анна");
        assertThat(withLesson.cleanupMessageId()).isNull();
        assertThat(withLesson.keyboard()).isEqualTo(StudentView.optionsKeyboard(true, 1));
        assertThat(withoutLesson.keyboard()).isEqualTo(StudentView.optionsKeyboard(false, 0));
    }

    private static void assertCallbacksWithinLimit(List<List<ActionResult.InlineButton>> keyboard) {
        var callbacks = keyboard.stream().flatMap(List::stream).map(ActionResult.InlineButton::callbackData).toList();
        assertThat(callbacks).allSatisfy(data -> assertThat(data.getBytes(StandardCharsets.UTF_8).length)
                .isLessThanOrEqualTo(64));
        assertThat(callbacks).allMatch(data -> data.startsWith(Callbacks.ACTION) || data.startsWith(Callbacks.REVIEW));
    }

    @Test
    void detailsShouldLabelEachCounterAndOnlyShowActiveLessonWhenPresent() {
        var stats = new DictionaryStats(6, 3, 2, 1);
        var idle = (ActionResult.EditMessageText) StudentView.studentDetails(42,
                new StudentDetails("Анна", stats, false, CefrLevel.B1));
        var active = (ActionResult.EditMessageText) StudentView.studentDetails(42,
                new StudentDetails("Анна", stats, true, CefrLevel.B1));

        assertThat(idle.text()).contains("Анна", "Уровень: B1", "Словарь: всего 6", "Новые: 3",
                "В процессе: 2", "Выучено: 1").doesNotContain("Активный урок:");
        assertThat(active.text()).isEqualTo(idle.text() + "\n\n▶ Активный урок: есть");
        assertThat(idle.messageId()).isEqualTo(42);
        assertThat(active.messageId()).isEqualTo(idle.messageId());
        assertThat(active.keyboard()).isEqualTo(idle.keyboard());
        assertThat(labels(idle.keyboard())).containsExactly(Buttons.CHANGE_LEVEL, Buttons.PROGRESS,
                Buttons.DELETE_STUDENT, Buttons.BACK);
    }

    @Test
    void detailsKeyboardShouldContainDeleteButton() {
        var details = new StudentDetails("Anna", new DictionaryStats(0, 0, 0, 0), false, CefrLevel.B1);

        var result = StudentView.studentDetails(1, details);
        var keyboard = ((ActionResult.EditMessageText) result).keyboard();

        var deleteButton = keyboard.stream()
                .flatMap(List::stream)
                .filter(b -> b.text().equals(Buttons.DELETE_STUDENT))
                .findFirst()
                .orElseThrow();

        assertThat(deleteButton.callbackData()).isEqualTo(Callbacks.STUDENT_DELETE);
    }

    @Test
    void detailsKeyboardShouldContainProgressButtonInOrder() {
        var details = new StudentDetails("Anna", new DictionaryStats(0, 0, 0, 0), false, CefrLevel.B1);

        var result = StudentView.studentDetails(1, details);
        var keyboard = ((ActionResult.EditMessageText) result).keyboard();

        assertThat(labels(keyboard)).containsExactly(Buttons.CHANGE_LEVEL, Buttons.PROGRESS,
                Buttons.DELETE_STUDENT, Buttons.BACK);
        assertThat(callbackData(keyboard)).containsExactly(Callbacks.LEVEL_CHANGE, Callbacks.PROGRESS,
                Callbacks.STUDENT_DELETE, Callbacks.DETAILS + ":" + Callbacks.BACK);
        assertThat(callbackData(keyboard)).allSatisfy(data -> assertThat(data)
                .hasSizeLessThanOrEqualTo(64));
    }

    @Test
    void deleteConfirmationShouldContainNameAndButtons() {
        var token = "00000000-0000-4000-8000-000000000001";
        var result = StudentView.deleteConfirmation(42, "Anna", token);
        var edit = (ActionResult.EditMessageText) result;

        assertThat(edit.text()).contains("Anna");
        var buttons = edit.keyboard().stream().flatMap(List::stream).toList();
        assertThat(buttons).extracting(ActionResult.InlineButton::text)
                .containsExactly(Buttons.DELETE_CONFIRM, Buttons.DELETE_CANCEL);
        assertThat(buttons.get(0).callbackData()).isEqualTo(Callbacks.STUDENT_DELETE_CONFIRM + ":" + token);
        assertThat(buttons.get(1).callbackData()).isEqualTo(Callbacks.BACK + ":" + Callbacks.MAIN);
    }

    @Test
    void deletedStudentsListShouldShowEmptyMessageWithoutKeyboard() {
        var result = StudentView.deletedStudentsList(1, List.of());
        var edit = (ActionResult.EditMessageText) result;

        assertThat(edit.text()).isEqualTo(Messages.NO_STUDENTS);
        assertThat(edit.keyboard()).isEmpty();
    }

    @Test
    void deletedStudentsListShouldShowRemainingStudents() {
        var student = new StudentInfo(StudentId.generate(), "Bob");

        var result = StudentView.deletedStudentsList(1, List.of(student));
        var edit = (ActionResult.EditMessageText) result;

        assertThat(edit.text()).isEqualTo(Messages.STUDENT_DELETED);
        var buttons = edit.keyboard().stream().flatMap(List::stream).toList();
        assertThat(buttons).extracting(ActionResult.InlineButton::text).contains("Bob", Buttons.BACK);
    }

    @Test
    void studentNotFoundOrDeletedShouldShowMessageAndList() {
        var student = new StudentInfo(StudentId.generate(), "Bob");

        var result = StudentView.studentNotFoundOrDeleted(1, List.of(student));
        var edit = (ActionResult.EditMessageText) result;

        assertThat(edit.text()).isEqualTo(Messages.STUDENT_NOT_FOUND_OR_DELETED);
        assertThat(edit.keyboard()).isNotEmpty();
    }

    @Test
    void studentsListMenuShouldContainNewStudentButton() {
        var student = new StudentInfo(StudentId.generate(), "Bob");

        var result = StudentView.studentsListMenu(List.of(student));
        var keyboard = ((ActionResult.TextWithInlineKeyboard) result).keyboard();

        var newStudentButton = keyboard.stream()
                .flatMap(List::stream)
                .filter(b -> b.text().equals(Buttons.NEW_STUDENT))
                .findFirst()
                .orElseThrow();

        assertThat(newStudentButton.callbackData()).isEqualTo(Callbacks.NEW_STUDENT);
    }
}
