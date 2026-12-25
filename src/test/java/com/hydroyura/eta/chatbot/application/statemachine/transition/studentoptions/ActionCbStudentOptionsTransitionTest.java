package com.hydroyura.eta.chatbot.application.statemachine.transition.studentoptions;

import com.hydroyura.eta.chatbot.application.config.properties.ChatbotPaginationProperties;
import com.hydroyura.eta.chatbot.application.statemachine.transition.ChatTeacherResolver;
import com.hydroyura.eta.chatbot.application.statemachine.transition.StudentOptionsSupport;
import com.hydroyura.eta.chatbot.application.statemachine.transition.StudentOptionsTestFixture;
import com.hydroyura.eta.chatbot.application.statemachine.transition.lesson.ActiveLessonSupport;
import com.hydroyura.eta.chatbot.application.statemachine.transition.studentdictionary.StudentDictionarySupport;
import com.hydroyura.eta.chatbot.domain.action.Action;
import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.chat.Chat;
import com.hydroyura.eta.chatbot.domain.chat.ChatId;
import com.hydroyura.eta.chatbot.domain.chat.ChatState;
import com.hydroyura.eta.chatbot.view.Buttons;
import com.hydroyura.eta.chatbot.view.Callbacks;
import com.hydroyura.eta.dictionary.api.dictionary.DictionaryId;
import com.hydroyura.eta.dictionary.api.dictionary.FindWords;
import com.hydroyura.eta.dictionary.api.word.PartOfSpeech;
import com.hydroyura.eta.dictionary.api.word.WordInfoId;
import com.hydroyura.eta.dictionary.api.word.WordProjection;
import com.hydroyura.eta.dictionary.api.word.WordStatus;
import com.hydroyura.eta.student.api.lesson.ActiveLessonAlreadyExistsException;
import com.hydroyura.eta.student.api.lesson.ActiveLessonSummary;
import com.hydroyura.eta.student.api.lesson.EndLesson;
import com.hydroyura.eta.student.api.lesson.FindActiveLesson;
import com.hydroyura.eta.student.api.lesson.LessonId;
import com.hydroyura.eta.student.api.lesson.StartLesson;
import com.hydroyura.eta.student.api.lesson.StartLessonCommand;
import com.hydroyura.eta.student.api.student.StudentId;
import com.hydroyura.eta.student.api.student.StudentInfo;
import com.hydroyura.eta.student.api.student.StudentQuery;
import com.hydroyura.eta.teacher.api.teacher.FindTeacher;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.ACTIVE_LESSON_ID;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.DICTIONARY_PAGE;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.SELECTED_STUDENT_ID;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.SELECTED_STUDENT_NAME;
import static com.hydroyura.eta.chatbot.view.Messages.LESSON_NOT_AVAILABLE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ActionCbStudentOptionsTransitionTest {

    @Test
    void shouldOpenDictionary() {
        var startLesson = mock(StartLesson.class);
        var findTeacher = mock(FindTeacher.class);
        var studentQuery = mock(StudentQuery.class);
        var findWords = mock(FindWords.class);

        var studentId = StudentId.generate();
        var dictionaryId = DictionaryId.generate();
        when(studentQuery.getDictionaryId(studentId)).thenReturn(Optional.of(dictionaryId));
        when(findWords.findByDictionaryId(dictionaryId)).thenReturn(Set.of(
                new WordProjection(WordInfoId.generate(), "apple", List.of("яблоко"), PartOfSpeech.NOUN,
                        WordStatus.NEW)));

        var studentDictionarySupport = new StudentDictionarySupport(studentQuery, findWords,
                new ChatbotPaginationProperties());
        var transition = new ActionCbStudentOptionsTransition(startLesson, resolver(findTeacher), studentQuery,
                studentDictionarySupport, mock(ActiveLessonSupport.class));

        var chat = studentOptionsChat(studentId, "Anna");

        var result = transition.transit(chat, Action.callback(Callbacks.ACTION + ":" + Callbacks.DICTIONARY, 1));

        assertThat(chat.getState()).isEqualTo(ChatState.STUDENT_DICTIONARY);
        assertThat(chat.get(DICTIONARY_PAGE, Integer.class)).isEqualTo(0);
        assertThat(result).isInstanceOf(ActionResult.EditMessageText.class);
    }

    @Test
    void shouldResumeActiveLessonWithoutStartingNewOne() {
        var startLesson = mock(StartLesson.class);
        var studentId = StudentId.generate();
        var lessonId = LessonId.generate();
        var activeLessonSupport = activeLessonSupport(studentId, "Anna", lessonId);
        var transition = new ActionCbStudentOptionsTransition(startLesson, resolver(mock(FindTeacher.class)),
                mock(StudentQuery.class), mock(StudentDictionarySupport.class), activeLessonSupport);
        var chat = studentOptionsChat(studentId, "Anna");

        var result = transition.transit(chat, Action.callback(Callbacks.ACTION + ":" + Callbacks.START_LESSON, 13));

        verify(startLesson, never()).execute(any());
        assertThat(chat.getState()).isEqualTo(ChatState.IN_LESSON);
        assertThat(chat.get(SELECTED_STUDENT_ID, String.class)).isEqualTo(studentId.value().toString());
        assertThat(chat.get(SELECTED_STUDENT_NAME, String.class)).isEqualTo("Anna");
        assertThat(chat.get(ACTIVE_LESSON_ID, String.class)).isEqualTo(lessonId.value().toString());
        assertThat(result).isInstanceOfSatisfying(ActionResult.TextWithReplyKeyboard.class, reply -> {
            assertThat(reply.text()).contains("Урок продолжен для Anna");
            assertThat(reply.keyboard()).containsExactly(List.of("🏁 Завершить урок"));
            assertThat(reply.cleanupMessageId()).isEqualTo(13);
        });
    }

    @Test
    void shouldResumeWhenStartLessonRacesWithExistingActiveLesson() {
        var startLesson = mock(StartLesson.class);
        var studentId = StudentId.generate();
        var lessonId = LessonId.generate();
        when(startLesson.execute(new StartLessonCommand(studentId, "Урок Anna")))
                .thenThrow(new ActiveLessonAlreadyExistsException(studentId.value().toString()));
        var activeLessonSupport = spy(activeLessonSupport(studentId, "Anna", lessonId));
        doReturn(List.of()).doReturn(List.of(
                new com.hydroyura.eta.chatbot.application.statemachine.transition.lesson.ActiveLesson(lessonId,
                        studentId, "Anna")))
                .when(activeLessonSupport).activeLessons(any());
        var transition = new ActionCbStudentOptionsTransition(startLesson, resolver(mock(FindTeacher.class)),
                mock(StudentQuery.class), mock(StudentDictionarySupport.class), activeLessonSupport);
        var chat = studentOptionsChat(studentId, "Anna");

        var result = transition.transit(chat, Action.callback(Callbacks.ACTION + ":" + Callbacks.START_LESSON, 3));

        assertThat(chat.getState()).isEqualTo(ChatState.IN_LESSON);
        assertThat(chat.get(ACTIVE_LESSON_ID, String.class)).isEqualTo(lessonId.value().toString());
        assertThat(result).isInstanceOf(ActionResult.TextWithReplyKeyboard.class);
    }

    @Test
    void shouldRespondLessonNotAvailableWhenRacedLessonDisappeared() {
        var startLesson = mock(StartLesson.class);
        var studentId = StudentId.generate();
        when(startLesson.execute(new StartLessonCommand(studentId, "Урок Anna")))
                .thenThrow(new ActiveLessonAlreadyExistsException(studentId.value().toString()));
        var activeLessonSupport = mock(ActiveLessonSupport.class);
        when(activeLessonSupport.activeLessonOf(any(), eq(studentId))).thenReturn(Optional.empty());
        var transition = new ActionCbStudentOptionsTransition(startLesson, resolver(mock(FindTeacher.class)),
                mock(StudentQuery.class), mock(StudentDictionarySupport.class), activeLessonSupport);
        var chat = studentOptionsChat(studentId, "Anna");

        var result = transition.transit(chat, Action.callback(Callbacks.ACTION + ":" + Callbacks.START_LESSON, 3));

        assertThat(chat.getState()).isEqualTo(ChatState.STUDENT_OPTIONS);
        assertThat(result).isInstanceOfSatisfying(ActionResult.TextResponse.class, response -> assertThat(response
                .text()).isEqualTo(LESSON_NOT_AVAILABLE));
    }

    @Test
    void shouldNotResumeForeignActiveLesson() {
        var startLesson = mock(StartLesson.class);
        var studentId = StudentId.generate();
        when(startLesson.execute(new StartLessonCommand(studentId, "Урок Anna")))
                .thenThrow(new ActiveLessonAlreadyExistsException(studentId.value().toString()));
        // активный урок ученика вне рамок действующего учителя не попадает в activeLessons(chat)
        var activeLessonSupport = mock(ActiveLessonSupport.class);
        when(activeLessonSupport.activeLessonOf(any(), eq(studentId))).thenReturn(Optional.empty());
        var transition = new ActionCbStudentOptionsTransition(startLesson, resolver(mock(FindTeacher.class)),
                mock(StudentQuery.class), mock(StudentDictionarySupport.class), activeLessonSupport);
        var chat = studentOptionsChat(studentId, "Anna");

        var result = transition.transit(chat, Action.callback(Callbacks.ACTION + ":" + Callbacks.START_LESSON, 3));

        assertThat(chat.getState()).isEqualTo(ChatState.STUDENT_OPTIONS);
        assertThat(result).isInstanceOfSatisfying(ActionResult.TextResponse.class, response -> assertThat(response
                .text()).isEqualTo(LESSON_NOT_AVAILABLE));
        verify(activeLessonSupport, never()).resume(any(), any(), any());
    }

    @Test
    void shouldStartNewLessonWhenNoActiveLesson() {
        var startLesson = mock(StartLesson.class);
        var studentId = StudentId.generate();
        var lessonId = LessonId.generate();
        when(startLesson.execute(new StartLessonCommand(studentId, "Урок Anna"))).thenReturn(lessonId);
        var activeLessonSupport = mock(ActiveLessonSupport.class);
        when(activeLessonSupport.activeLessonOf(any(), eq(studentId))).thenReturn(Optional.empty());
        var transition = new ActionCbStudentOptionsTransition(startLesson, resolver(mock(FindTeacher.class)),
                mock(StudentQuery.class), mock(StudentDictionarySupport.class), activeLessonSupport);
        var chat = studentOptionsChat(studentId, "Anna");

        var result = transition.transit(chat, Action.callback(Callbacks.ACTION + ":" + Callbacks.START_LESSON, 4));

        assertThat(chat.getState()).isEqualTo(ChatState.IN_LESSON);
        assertThat(chat.get(ACTIVE_LESSON_ID, String.class)).isEqualTo(lessonId.value().toString());
        assertThat(result).isInstanceOfSatisfying(ActionResult.TextWithReplyKeyboard.class, reply -> {
            assertThat(reply.text()).contains("Урок начат для Anna");
            assertThat(reply.cleanupMessageId()).isEqualTo(4);
        });
    }

    @ParameterizedTest
    @ValueSource(booleans = {true,
            false})
    void shouldRenderLabelMatchingStartLessonActionOnSameState(boolean hasActiveLesson) {
        var startLesson = mock(StartLesson.class);
        var studentId = StudentId.generate();
        var lessonId = LessonId.generate();
        var activeLessonSupport = activeLessonSupport(studentId, "Anna", lessonId, hasActiveLesson);
        var optionsSupport = new StudentOptionsSupport(activeLessonSupport, mock(StudentQuery.class),
                mock(com.hydroyura.eta.dictionary.api.dictionary.FindDueWords.class),
                java.time.Clock.systemUTC());
        var transition = new ActionCbStudentOptionsTransition(startLesson, resolver(mock(FindTeacher.class)),
                mock(StudentQuery.class), mock(StudentDictionarySupport.class), activeLessonSupport);
        var chat = studentOptionsChat(studentId, "Anna");
        when(startLesson.execute(new StartLessonCommand(studentId, "Урок Anna"))).thenReturn(LessonId.generate());

        var label = StudentOptionsTestFixture.lessonButtonLabel(optionsSupport.optionsFresh(chat, "Anna"));
        var result = transition.transit(chat, Action.callback(Callbacks.ACTION + ":" + Callbacks.START_LESSON, 5));

        assertThat(chat.getState()).isEqualTo(ChatState.IN_LESSON);
        if (hasActiveLesson) {
            assertThat(label).isEqualTo(Buttons.CONTINUE_LESSON);
            verify(startLesson, never()).execute(any());
            assertThat(result).isInstanceOfSatisfying(ActionResult.TextWithReplyKeyboard.class,
                    reply -> assertThat(reply.text()).contains("Урок продолжен для Anna"));
        } else {
            assertThat(label).isEqualTo(Buttons.START_LESSON);
            verify(startLesson).execute(new StartLessonCommand(studentId, "Урок Anna"));
            assertThat(result).isInstanceOfSatisfying(ActionResult.TextWithReplyKeyboard.class,
                    reply -> assertThat(reply.text()).contains("Урок начат для Anna"));
        }
    }

    private Chat studentOptionsChat(StudentId studentId, String name) {
        var chat = Chat.ofDefaults(new ChatId(1L));
        chat.updateState(ChatState.STUDENT_OPTIONS);
        chat.put(SELECTED_STUDENT_ID, studentId.value().toString());
        chat.put(SELECTED_STUDENT_NAME, name);
        return chat;
    }

    private ActiveLessonSupport activeLessonSupport(StudentId studentId, String name, LessonId lessonId) {
        return activeLessonSupport(studentId, name, lessonId, true);
    }

    private ActiveLessonSupport activeLessonSupport(StudentId studentId, String name, LessonId lessonId,
            boolean hasActiveLesson) {
        var resolver = mock(ChatTeacherResolver.class);
        var findActiveLesson = mock(FindActiveLesson.class);
        var endLesson = mock(EndLesson.class);
        var studentQuery = mock(StudentQuery.class);
        var findWords = mock(FindWords.class);
        when(resolver.studentIds(1L)).thenReturn(Set.of(studentId));
        when(findActiveLesson.findActiveByStudentIds(any())).thenReturn(hasActiveLesson
                ? List.of(new ActiveLessonSummary(lessonId, studentId, Instant.parse("2026-01-01T10:00:00Z")))
                : List.of());
        when(studentQuery.findStudentsByIds(any())).thenReturn(List.of(new StudentInfo(studentId, name)));
        return new ActiveLessonSupport(resolver, findActiveLesson, endLesson, studentQuery, findWords);
    }

    private ChatTeacherResolver resolver(FindTeacher findTeacher) {
        return new ChatTeacherResolver(findTeacher);
    }
}
