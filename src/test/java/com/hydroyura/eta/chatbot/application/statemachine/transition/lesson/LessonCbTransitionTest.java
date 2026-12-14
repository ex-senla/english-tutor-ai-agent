package com.hydroyura.eta.chatbot.application.statemachine.transition.lesson;

import com.hydroyura.eta.chatbot.application.statemachine.transition.ActingTeacherResolver;
import com.hydroyura.eta.chatbot.domain.action.Action;
import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.chat.Chat;
import com.hydroyura.eta.chatbot.domain.chat.ChatId;
import com.hydroyura.eta.chatbot.domain.chat.ChatState;
import com.hydroyura.eta.dictionary.api.dictionary.DictionaryId;
import com.hydroyura.eta.dictionary.api.dictionary.FindWords;
import com.hydroyura.eta.dictionary.api.word.PartOfSpeech;
import com.hydroyura.eta.dictionary.api.word.WordInfoId;
import com.hydroyura.eta.dictionary.api.word.WordProjection;
import com.hydroyura.eta.dictionary.api.word.WordStatus;
import com.hydroyura.eta.student.api.lesson.ActiveLessonSummary;
import com.hydroyura.eta.student.api.lesson.EndLesson;
import com.hydroyura.eta.student.api.lesson.EndLessonCommand;
import com.hydroyura.eta.student.api.lesson.EndLessonResult;
import com.hydroyura.eta.student.api.lesson.FindActiveLesson;
import com.hydroyura.eta.student.api.lesson.LessonId;
import com.hydroyura.eta.student.api.student.StudentId;
import com.hydroyura.eta.student.api.student.StudentInfo;
import com.hydroyura.eta.student.api.student.StudentQuery;
import com.hydroyura.eta.teacher.api.teacher.FindTeacher;
import com.hydroyura.eta.teacher.api.teacher.TeacherDirectory;
import com.hydroyura.eta.teacher.api.teacher.TeacherId;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.ACTING_TEACHER_ID;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.ACTIVE_LESSON_ID;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.SELECTED_STUDENT_ID;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.SELECTED_STUDENT_NAME;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.WORD_VALUE;
import static com.hydroyura.eta.chatbot.view.Messages.LESSON_NOT_AVAILABLE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class LessonCbTransitionTest {

    private static final long CHAT_ID = 1L;

    private static final WordInfoId WORD_ID = WordInfoId.generate();

    @Test
    void resumeShouldMoveChatToInLessonWithCleanupAndClearedFlowKeys() {
        var f = new Fixture();
        var anna = f.seed(new Secret(StudentId.generate(), LessonId.generate(), "Анна"));
        var chat = chat(ChatState.ACTIVE);
        var acting = TeacherId.generate().value().toString();
        chat.put(ACTING_TEACHER_ID, acting);
        chat.put(WORD_VALUE, "house");

        var result = f.transition.transit(chat,
                Action.callback("lesson:resume:" + anna.lessonId().value(), 21));

        assertThat(chat.getState()).isEqualTo(ChatState.IN_LESSON);
        assertThat(chat.get(SELECTED_STUDENT_ID, String.class)).isEqualTo(anna.studentId().value().toString());
        assertThat(chat.get(SELECTED_STUDENT_NAME, String.class)).isEqualTo("Анна");
        assertThat(chat.get(ACTIVE_LESSON_ID, String.class)).isEqualTo(anna.lessonId().value().toString());
        assertThat(chat.get(ACTING_TEACHER_ID, String.class)).isEqualTo(acting);
        assertThat(chat.contextView()).doesNotContainKey(WORD_VALUE.getValue());
        assertThat(result).isInstanceOfSatisfying(ActionResult.TextWithReplyKeyboard.class, reply -> {
            assertThat(reply.text()).contains("Урок продолжен для Анна");
            assertThat(reply.cleanupMessageId()).isEqualTo(21);
        });
        verify(f.endLesson, never()).execute(any());
    }

    @Test
    void finishShouldEndLessonWithCleanupAndMoveToStudentOptions() {
        var f = new Fixture();
        var anna = f.seed(new Secret(StudentId.generate(), LessonId.generate(), "Анна"));
        var chat = chat(ChatState.ACTIVE);

        var result = f.transition.transit(chat,
                Action.callback("lesson:finish:" + anna.lessonId().value(), 22));

        verify(f.endLesson).execute(new EndLessonCommand(anna.lessonId()));
        assertThat(chat.getState()).isEqualTo(ChatState.STUDENT_OPTIONS);
        assertThat(chat.get(SELECTED_STUDENT_ID, String.class)).isEqualTo(anna.studentId().value().toString());
        assertThat(result).isInstanceOfSatisfying(ActionResult.TextWithInlineKeyboard.class, inline -> {
            assertThat(inline.text()).contains("🏁 Урок завершён!", "👤 Ученик: Анна", "📝 Слова: apple");
            assertThat(inline.keyboard()).hasSize(4);
            assertThat(inline.cleanupMessageId()).isEqualTo(22);
        });
    }

    @Test
    void shouldRespondLessonNotAvailableForFinishedOrForeignLesson() {
        var f = new Fixture();
        var chat = chat(ChatState.ACTIVE);
        var contextBefore = chat.contextView();

        for (var raw : List.of("lesson:resume:" + UUID.randomUUID(), "lesson:finish:" + UUID.randomUUID())) {
            var result = f.transition.transit(chat, Action.callback(raw, 5));

            assertThat(chat.getState()).isEqualTo(ChatState.ACTIVE);
            assertThat(chat.contextView()).isEqualTo(contextBefore);
            assertThat(result).isInstanceOfSatisfying(ActionResult.TextResponse.class, response -> assertThat(response
                    .text()).isEqualTo(LESSON_NOT_AVAILABLE));
        }
        verify(f.endLesson, never()).execute(any());
    }

    @Test
    void shouldRespondLessonNotAvailableForGarbagePayload() {
        var f = new Fixture();
        f.seed(new Secret(StudentId.generate(), LessonId.generate(), "Анна"));
        var chat = chat(ChatState.ACTIVE);

        var result = f.transition.transit(chat, Action.callback("lesson:resume:not-a-uuid", 5));

        assertThat(chat.getState()).isEqualTo(ChatState.ACTIVE);
        assertThat(result).isInstanceOfSatisfying(ActionResult.TextResponse.class, response -> assertThat(response
                .text()).isEqualTo(LESSON_NOT_AVAILABLE));
    }

    @Test
    void shouldRespondWithButtonsHintForUnknownSubAction() {
        var f = new Fixture();
        var anna = f.seed(new Secret(StudentId.generate(), LessonId.generate(), "Анна"));
        var chat = chat(ChatState.ACTIVE);

        var result = f.transition.transit(chat, Action.callback("lesson:foo:" + UUID.randomUUID(), 5));

        assertThat(chat.getState()).isEqualTo(ChatState.ACTIVE);
        assertThat(result).isInstanceOfSatisfying(ActionResult.TextResponse.class, response -> assertThat(response
                .text()).isEqualTo("Используйте кнопки ниже"));
        verify(f.endLesson, never()).execute(any());
    }

    @Test
    void shouldRespondWithButtonsHintForResumeWithoutArgument() {
        var f = new Fixture();
        f.seed(new Secret(StudentId.generate(), LessonId.generate(), "Анна"));
        var chat = chat(ChatState.ACTIVE);

        var result = f.transition.transit(chat, Action.callback("lesson:resume", 5));

        assertThat(chat.getState()).isEqualTo(ChatState.ACTIVE);
        assertThat(result).isInstanceOfSatisfying(ActionResult.TextResponse.class, response -> assertThat(response
                .text()).isEqualTo("Используйте кнопки ниже"));
    }

    @Test
    void shouldRespondLessonNotAvailableOnCorruptedActingTeacherIdWithoutException() {
        var f = new Fixture();
        var anna = f.seed(new Secret(StudentId.generate(), LessonId.generate(), "Анна"));
        var chat = chat(ChatState.ACTIVE);
        chat.put(ACTING_TEACHER_ID, "not-a-uuid");

        var result = f.transition.transit(chat,
                Action.callback("lesson:finish:" + anna.lessonId().value(), 5));

        assertThat(chat.getState()).isEqualTo(ChatState.ACTIVE);
        assertThat(result).isInstanceOfSatisfying(ActionResult.TextResponse.class, response -> assertThat(response
                .text()).isEqualTo(LESSON_NOT_AVAILABLE));
        verify(f.endLesson, never()).execute(any());
    }

    private Chat chat(ChatState state) {
        var chat = Chat.ofDefaults(new ChatId(CHAT_ID));
        chat.updateState(state);
        return chat;
    }

    private record Secret(StudentId studentId, LessonId lessonId, String name) {
    }

    private static final class Fixture {

        private final FindTeacher findTeacher = mock(FindTeacher.class);

        private final TeacherDirectory teacherDirectory = mock(TeacherDirectory.class);

        private final FindActiveLesson findActiveLesson = mock(FindActiveLesson.class);

        private final EndLesson endLesson = mock(EndLesson.class);

        private final StudentQuery studentQuery = mock(StudentQuery.class);

        private final FindWords findWords = mock(FindWords.class);

        private final ActiveLessonSupport support;

        private final LessonCbTransition transition;

        Fixture() {
            support = new ActiveLessonSupport(new ActingTeacherResolver(findTeacher, teacherDirectory),
                    findActiveLesson, endLesson, studentQuery, findWords);
            transition = new LessonCbTransition(support);
            var startedAt = Instant.parse("2026-12-14T10:00:00Z");
            when(endLesson.execute(any())).thenAnswer(invocation -> new EndLessonResult(startedAt,
                    startedAt.plusSeconds(600), Set.of(WORD_ID)));
            when(studentQuery.getDictionaryId(any())).thenReturn(Optional.of(DictionaryId.generate()));
            when(findWords.findByDictionaryId(any())).thenReturn(Set.of(
                    new WordProjection(WORD_ID, "apple", Set.of("яблоко"), PartOfSpeech.NOUN, WordStatus.NEW)));
            when(findTeacher.getStudentIds(anyLong())).thenReturn(Set.of());
            when(teacherDirectory.getStudentIds(any())).thenReturn(Set.of());
        }

        Secret seed(Secret secret) {
            var idSet = Set.of(secret.studentId());
            when(findTeacher.getStudentIds(anyLong())).thenReturn(idSet);
            when(teacherDirectory.getStudentIds(any())).thenReturn(idSet);
            when(findActiveLesson.findActiveByStudentIds(any())).thenReturn(List.of(
                    new ActiveLessonSummary(secret.lessonId(), secret.studentId(),
                            Instant.parse("2026-01-01T10:00:00Z"))));
            when(studentQuery.findStudentsByIds(any())).thenReturn(List.of(
                    new StudentInfo(secret.studentId(), secret.name())));
            return secret;
        }
    }
}
