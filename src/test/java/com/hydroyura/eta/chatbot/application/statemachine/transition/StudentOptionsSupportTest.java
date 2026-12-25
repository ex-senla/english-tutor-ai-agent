package com.hydroyura.eta.chatbot.application.statemachine.transition;

import com.hydroyura.eta.chatbot.application.statemachine.transition.lesson.ActiveLessonSupport;
import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.chat.Chat;
import com.hydroyura.eta.chatbot.domain.chat.ChatId;
import com.hydroyura.eta.chatbot.domain.chat.ChatState;
import com.hydroyura.eta.chatbot.view.Buttons;
import com.hydroyura.eta.chatbot.view.students.StudentView;
import com.hydroyura.eta.dictionary.api.dictionary.DictionaryId;
import com.hydroyura.eta.dictionary.api.dictionary.FindDueWords;
import com.hydroyura.eta.dictionary.api.word.DueWords;
import com.hydroyura.eta.dictionary.api.word.PartOfSpeech;
import com.hydroyura.eta.dictionary.api.word.ReviewWordProjection;
import com.hydroyura.eta.dictionary.api.word.WordInfoId;
import com.hydroyura.eta.dictionary.api.word.WordStatus;
import com.hydroyura.eta.student.api.lesson.LessonId;
import com.hydroyura.eta.student.api.student.StudentId;
import com.hydroyura.eta.student.api.student.StudentQuery;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.SELECTED_STUDENT_ID;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class StudentOptionsSupportTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 3, 10);

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-03-10T23:30:00Z"), ZoneOffset.UTC);

    @Test
    void optionsShouldPassMessageIdNameAndActiveLessonFlag() {
        var activeLessonSupport = mock(ActiveLessonSupport.class);
        var chat = chat();
        when(activeLessonSupport.hasActiveLesson(chat)).thenReturn(true);
        var support = support(activeLessonSupport, mock(StudentQuery.class), mock(FindDueWords.class));

        var result = support.options(chat, 5, "Анна");

        assertThat(result).isInstanceOfSatisfying(ActionResult.EditMessageText.class, edit -> {
            assertThat(edit.messageId()).isEqualTo(5);
            assertThat(edit.text()).isEqualTo("🧑‍🎓 Ученик: Анна");
            assertThat(edit.keyboard()).isEqualTo(StudentView.optionsKeyboard(true, 0));
        });
        verify(activeLessonSupport).hasActiveLesson(chat);
    }

    @Test
    void optionsShouldUseStartLessonLabelWithoutActiveLesson() {
        var activeLessonSupport = mock(ActiveLessonSupport.class);
        var chat = chat();
        when(activeLessonSupport.hasActiveLesson(chat)).thenReturn(false);
        var support = support(activeLessonSupport, mock(StudentQuery.class), mock(FindDueWords.class));

        var result = support.options(chat, 5, "Анна");

        assertThat(StudentOptionsTestFixture.lessonButtonLabel(result)).isEqualTo(Buttons.START_LESSON);
        verify(activeLessonSupport).hasActiveLesson(chat);
    }

    @Test
    void optionsFreshShouldUseDynamicLabel() {
        var activeLessonSupport = mock(ActiveLessonSupport.class);
        var chat = chat();
        when(activeLessonSupport.hasActiveLesson(chat)).thenReturn(true);
        var support = support(activeLessonSupport, mock(StudentQuery.class), mock(FindDueWords.class));

        var result = support.optionsFresh(chat, "Анна");

        assertThat(result).isInstanceOfSatisfying(ActionResult.TextWithInlineKeyboard.class, inline -> {
            assertThat(inline.text()).isEqualTo("🧑‍🎓 Ученик: Анна");
            assertThat(inline.cleanupMessageId()).isNull();
        });
        assertThat(StudentOptionsTestFixture.lessonButtonLabel(result)).isEqualTo(Buttons.CONTINUE_LESSON);
        verify(activeLessonSupport).hasActiveLesson(chat);
    }

    @Test
    void keyboardShouldUseDynamicLabelAndReviewButton() {
        var activeLessonSupport = mock(ActiveLessonSupport.class);
        var chat = chat();
        when(activeLessonSupport.hasActiveLesson(chat)).thenReturn(true);
        var support = support(activeLessonSupport, mock(StudentQuery.class), mock(FindDueWords.class));

        var keyboard = support.keyboard(chat);

        assertThat(keyboard).hasSize(6);
        assertThat(keyboard.get(0)).containsExactly(
                new ActionResult.InlineButton(Buttons.CONTINUE_LESSON, "action:startlesson"));
        assertThat(keyboard.get(3)).containsExactly(
                new ActionResult.InlineButton(Buttons.REVIEW_DUE.formatted(0), "review:open"));
        verify(activeLessonSupport).hasActiveLesson(chat);
    }

    @Test
    void renderShouldNotMutateChatStateOrContext() {
        var studentId = StudentId.generate();
        var support = StudentOptionsTestFixture.chat(1L)
                .student(studentId, "Анна")
                .activeLesson(studentId, LessonId.generate())
                .dueCount(studentId, 3)
                .build();
        var chat = chat();
        chat.put(SELECTED_STUDENT_ID, studentId.value().toString());
        var contextBefore = chat.contextView();

        var result = support.optionsFresh(chat, "Анна");

        assertThat(StudentOptionsTestFixture.lessonButtonLabel(result)).isEqualTo(Buttons.CONTINUE_LESSON);
        assertThat(StudentOptionsTestFixture.keyboardOf(result).get(3).get(0).text())
                .isEqualTo(Buttons.REVIEW_DUE.formatted(3));
        assertThat(chat.contextView()).isEqualTo(contextBefore);
        assertThat(chat.getState()).isEqualTo(ChatState.STUDENT_OPTIONS);
    }

    @Test
    void shouldRenderDueCountInReviewButton() {
        var studentId = StudentId.generate();
        var studentQuery = mock(StudentQuery.class);
        var dictionaryId = DictionaryId.generate();
        var findDueWords = mock(FindDueWords.class);
        when(studentQuery.getDictionaryId(studentId)).thenReturn(Optional.of(dictionaryId));
        when(findDueWords.execute(dictionaryId, TODAY)).thenReturn(new DueWords(
                List.of(projection("apple"), projection("run"), projection("book")), 3));
        var activeLessonSupport = mock(ActiveLessonSupport.class);
        var chat = chat();
        chat.put(SELECTED_STUDENT_ID, studentId.value().toString());
        var support = support(activeLessonSupport, studentQuery, findDueWords);

        var result = support.optionsFresh(chat, "Анна");

        assertThat(StudentOptionsTestFixture.keyboardOf(result).get(3).get(0).text())
                .isEqualTo(Buttons.REVIEW_DUE.formatted(3));
        verify(findDueWords).execute(dictionaryId, TODAY);
    }

    @Test
    void shouldRenderZeroWhenNoDueWords() {
        var studentId = StudentId.generate();
        var studentQuery = mock(StudentQuery.class);
        var dictionaryId = DictionaryId.generate();
        var findDueWords = mock(FindDueWords.class);
        when(studentQuery.getDictionaryId(studentId)).thenReturn(Optional.of(dictionaryId));
        when(findDueWords.execute(any(), any())).thenReturn(new DueWords(List.of(), 0));
        var chat = chat();
        chat.put(SELECTED_STUDENT_ID, studentId.value().toString());
        var support = support(mock(ActiveLessonSupport.class), studentQuery, findDueWords);

        var result = support.optionsFresh(chat, "Анна");

        assertThat(StudentOptionsTestFixture.keyboardOf(result).get(3).get(0).text())
                .isEqualTo(Buttons.REVIEW_DUE.formatted(0));
    }

    @Test
    void shouldNotQueryDictionaryOrDueWordsWithoutSelectedStudent() {
        var studentQuery = mock(StudentQuery.class);
        var findDueWords = mock(FindDueWords.class);
        var support = support(mock(ActiveLessonSupport.class), studentQuery, findDueWords);

        assertThat(support.dueCount(chat())).isZero();
        verifyNoInteractions(studentQuery, findDueWords);
    }

    @Test
    void shouldReturnZeroWhenStudentHasNoDictionary() {
        var studentId = StudentId.generate();
        var studentQuery = mock(StudentQuery.class);
        var findDueWords = mock(FindDueWords.class);
        when(studentQuery.getDictionaryId(studentId)).thenReturn(Optional.empty());
        var chat = chat();
        chat.put(SELECTED_STUDENT_ID, studentId.value().toString());
        var support = support(mock(ActiveLessonSupport.class), studentQuery, findDueWords);

        assertThat(support.dueCount(chat)).isZero();
        verifyNoInteractions(findDueWords);
    }

    @Test
    void renderShouldFallBackToStartLessonWithoutSelectedStudentId() {
        var support = StudentOptionsTestFixture.chat(1L).build();
        var chat = chat();

        var result = support.optionsFresh(chat, "Анна");

        assertThat(StudentOptionsTestFixture.lessonButtonLabel(result)).isEqualTo(Buttons.START_LESSON);
        assertThat(chat.contextView()).isEmpty();
    }

    @Test
    void renderShouldFallBackToStartLessonForInvalidSelectedStudentId() {
        var studentQuery = mock(StudentQuery.class);
        var findDueWords = mock(FindDueWords.class);
        var support = support(mock(ActiveLessonSupport.class), studentQuery, findDueWords);
        var chat = chat();
        chat.put(SELECTED_STUDENT_ID, "not-a-uuid");

        var result = support.keyboard(chat);

        assertThat(result.get(0)).containsExactly(
                new ActionResult.InlineButton(Buttons.START_LESSON, "action:startlesson"));
        assertThat(chat.contextView()).containsEntry(SELECTED_STUDENT_ID.getValue(), "not-a-uuid");
        verifyNoInteractions(studentQuery, findDueWords);
    }

    @Test
    void renderShouldFallBackToStartLessonForUnexpectedSelectedStudentIdType() {
        var support = StudentOptionsTestFixture.chat(1L).build();
        var chat = chat();
        chat.restoreContext(Map.of(SELECTED_STUDENT_ID.getValue(), 42));

        var result = support.optionsFresh(chat, "Анна");

        assertThat(StudentOptionsTestFixture.lessonButtonLabel(result)).isEqualTo(Buttons.START_LESSON);
        assertThat(chat.contextView()).containsEntry(SELECTED_STUDENT_ID.getValue(), 42);
    }

    private static StudentOptionsSupport support(ActiveLessonSupport activeLessonSupport,
            StudentQuery studentQuery, FindDueWords findDueWords) {
        return new StudentOptionsSupport(activeLessonSupport, studentQuery, findDueWords, CLOCK);
    }

    private static ReviewWordProjection projection(String value) {
        return new ReviewWordProjection(WordInfoId.generate(), value, List.of("перевод"), PartOfSpeech.NOUN,
                WordStatus.NEW, TODAY);
    }

    private static Chat chat() {
        var chat = Chat.ofDefaults(new ChatId(1L));
        chat.updateState(ChatState.STUDENT_OPTIONS);
        return chat;
    }
}
