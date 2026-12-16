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
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class StudentViewTest {

    @Test
    void continueLessonLabelShouldBeExactAndNotReplyButton() {
        assertThat(Buttons.CONTINUE_LESSON).isEqualTo("\u25B6 Продолжить урок");
        assertThat(Buttons.CONTINUE_LESSON).doesNotContain("\uFE0F");
        assertThat(Buttons.CONTINUE_LESSON).isEqualTo(Buttons.CONTINUE_LESSON.strip());
        assertThat(Buttons.CONTINUE_LESSON.getBytes(StandardCharsets.UTF_8).length).isLessThanOrEqualTo(64);
        assertThat(Buttons.REPLY_BUTTONS).doesNotContain(Buttons.CONTINUE_LESSON);
        assertThat(Buttons.START_LESSON).isEqualTo("\u25B6 Start Lesson");
    }

    @Test
    void optionsKeyboardWithoutActiveLessonShouldKeepFiveRowsAndStartLessonLabel() {
        var keyboard = StudentView.optionsKeyboard(false);

        assertThat(keyboard).hasSize(5);
        assertThat(keyboard).containsExactly(
                List.of(new ActionResult.InlineButton(Buttons.START_LESSON, "action:startlesson")),
                List.of(new ActionResult.InlineButton(Buttons.DETAILS, "action:details")),
                List.of(new ActionResult.InlineButton(Buttons.DICTIONARY, "action:dictionary")),
                List.of(new ActionResult.InlineButton(Buttons.EXERCISE, "action:exercise")),
                List.of(new ActionResult.InlineButton(Buttons.BACK, "action:back")));
        assertCallbacksWithinLimit(keyboard);
    }

    @Test
    void optionsKeyboardWithActiveLessonShouldOnlyChangeFirstButtonLabel() {
        var keyboard = StudentView.optionsKeyboard(true);
        var withoutLesson = StudentView.optionsKeyboard(false);

        assertThat(keyboard).hasSize(5);
        assertThat(keyboard.get(0)).containsExactly(
                new ActionResult.InlineButton(Buttons.CONTINUE_LESSON, "action:startlesson"));
        assertThat(keyboard.subList(1, keyboard.size())).isEqualTo(withoutLesson.subList(1, withoutLesson.size()));
        assertCallbacksWithinLimit(keyboard);
    }

    @Test
    void optionsShouldRenderKeyboardByFlag() {
        var withLesson = (ActionResult.EditMessageText) StudentView.options(1, "Анна", true);
        var withoutLesson = (ActionResult.EditMessageText) StudentView.options(1, "Анна", false);

        assertThat(withLesson.messageId()).isEqualTo(1);
        assertThat(withLesson.text()).isEqualTo("Ученик: Анна");
        assertThat(withLesson.keyboard()).isEqualTo(StudentView.optionsKeyboard(true));
        assertThat(withoutLesson.keyboard()).isEqualTo(StudentView.optionsKeyboard(false));
    }

    @Test
    void optionsFreshShouldRenderKeyboardByFlag() {
        var withLesson = (ActionResult.TextWithInlineKeyboard) StudentView.optionsFresh("Анна", true);
        var withoutLesson = (ActionResult.TextWithInlineKeyboard) StudentView.optionsFresh("Анна", false);

        assertThat(withLesson.text()).isEqualTo("Ученик: Анна");
        assertThat(withLesson.cleanupMessageId()).isNull();
        assertThat(withLesson.keyboard()).isEqualTo(StudentView.optionsKeyboard(true));
        assertThat(withoutLesson.keyboard()).isEqualTo(StudentView.optionsKeyboard(false));
    }

    private static void assertCallbacksWithinLimit(List<List<ActionResult.InlineButton>> keyboard) {
        var callbacks = keyboard.stream().flatMap(List::stream).map(ActionResult.InlineButton::callbackData).toList();
        assertThat(callbacks).allSatisfy(data -> assertThat(data.getBytes(StandardCharsets.UTF_8).length)
                .isLessThanOrEqualTo(64));
        assertThat(callbacks).allMatch(data -> data.startsWith(Callbacks.ACTION));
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
    void deleteConfirmationShouldContainNameAndButtons() {
        var result = StudentView.deleteConfirmation(42, "Anna");
        var edit = (ActionResult.EditMessageText) result;

        assertThat(edit.text()).contains("Anna");
        var buttons = edit.keyboard().stream().flatMap(List::stream).toList();
        assertThat(buttons).extracting(ActionResult.InlineButton::text)
                .containsExactly(Buttons.DELETE_CONFIRM, Buttons.DELETE_CANCEL);
        assertThat(buttons.get(0).callbackData()).isEqualTo(Callbacks.STUDENT_DELETE_CONFIRM);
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
