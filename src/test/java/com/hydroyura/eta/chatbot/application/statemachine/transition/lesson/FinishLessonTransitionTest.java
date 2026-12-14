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
import com.hydroyura.eta.exercise.api.exercise.CatalogTopic;
import com.hydroyura.eta.exercise.api.exercise.ExerciseId;
import com.hydroyura.eta.exercise.api.exercise.ExerciseType;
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
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.ACTING_TEACHER_ID;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.ACTIVE_LESSON_ID;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.ADMIN_SELECTED_TEACHER_ID;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.ADMIN_SELECTED_TEACHER_NAME;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.DICTIONARY_PAGE;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.EXERCISE_ID;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.EXERCISE_TOPIC;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.EXERCISE_TYPE;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.PENDING_STUDENT_NAME;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.SELECTED_STUDENT_ID;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.SELECTED_STUDENT_NAME;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.SUPPORT_THREAD_ID;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.WORD_POS;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.WORD_TRANSLATIONS;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.WORD_VALUE;
import static com.hydroyura.eta.chatbot.view.Messages.CHOOSE_LESSON_TO_FINISH;
import static com.hydroyura.eta.chatbot.view.Messages.NO_ACTIVE_LESSON;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class FinishLessonTransitionTest {

    private static final long CHAT_ID = 1L;

    private static final WordInfoId WORD_ID = WordInfoId.generate();

    @Test
    void shouldFinishSelectedStudentLessonFromEveryLessonState() {
        var lessonStates = List.of(ChatState.IN_LESSON, ChatState.AWAITING_POS,
                ChatState.AWAITING_TRANSLATION_CHOICE, ChatState.AWAITING_MANUAL_TRANSLATION,
                ChatState.AWAITING_DEDUP);

        for (var state : lessonStates) {
            var f = new Fixture();
            var anna = f.seed(new Seed(StudentId.generate(), LessonId.generate(), "Анна"));
            var other = f.seed(new Seed(StudentId.generate(), LessonId.generate(), "Борис"));
            var chat = chat(state);
            chat.put(ACTING_TEACHER_ID, TeacherId.generate().value().toString());
            chat.put(SELECTED_STUDENT_ID, anna.studentId().value().toString());
            chat.put(SELECTED_STUDENT_NAME, "Анна");
            chat.put(WORD_VALUE, "house");
            chat.put(WORD_POS, PartOfSpeech.NOUN);
            chat.putStringList(WORD_TRANSLATIONS, List.of("дом"));

            var result = f.transition.transit(chat, new Action.Command("/finishlesson"));

            verify(f.endLesson).execute(new EndLessonCommand(anna.lessonId()));
            verify(f.endLesson, never()).execute(new EndLessonCommand(other.lessonId()));
            assertThat(chat.getState()).as("state after finish from %s", state)
                    .isEqualTo(ChatState.STUDENT_OPTIONS);
            assertThat(chat.get(SELECTED_STUDENT_ID, String.class)).isEqualTo(anna.studentId().value().toString());
            assertThat(chat.get(SELECTED_STUDENT_NAME, String.class)).isEqualTo("Анна");
            assertThat(chat.get(ACTING_TEACHER_ID, String.class)).isNotNull();
            assertThat(chat.contextView()).doesNotContainKeys(WORD_VALUE.getValue(), WORD_POS.getValue(),
                    WORD_TRANSLATIONS.getValue());
            assertThat(result).isInstanceOf(ActionResult.TextWithInlineKeyboard.class);
        }
    }

    @Test
    void shouldFinishSingleActiveLessonFromScreensOutsideLesson() {
        var states = List.of(ChatState.ACTIVE, ChatState.STUDENTS_LIST, ChatState.STUDENT_OPTIONS,
                ChatState.STUDENT_DETAILS, ChatState.SUPPORT, ChatState.ACCOUNT, ChatState.ADMIN_MENU);

        for (var state : states) {
            var f = new Fixture();
            var anna = f.seed(new Seed(StudentId.generate(), LessonId.generate(), "Анна"));
            var chat = chat(state);

            var result = f.transition.transit(chat, new Action.Command("/finishlesson"));

            verify(f.endLesson).execute(new EndLessonCommand(anna.lessonId()));
            assertThat(chat.getState()).as("state after finish from %s", state)
                    .isEqualTo(ChatState.STUDENT_OPTIONS);
            assertThat(result).isInstanceOf(ActionResult.TextWithInlineKeyboard.class);
        }
    }

    @Test
    void shouldFinishAnnaAndClearExerciseFlowKeysFromAwaitingExerciseTopic() {
        var f = new Fixture();
        var anna = f.seed(new Seed(StudentId.generate(), LessonId.generate(), "Анна"));
        f.seed(new Seed(StudentId.generate(), LessonId.generate(), "Борис"));
        // единственный активный урок — у Анны (настраиваем список только с Анной)
        f.activateOnly(anna);

        var borisId = StudentId.generate();
        var chat = chat(ChatState.AWAITING_EXERCISE_TOPIC);
        var actingTeacherId = TeacherId.generate().value().toString();
        chat.put(ACTING_TEACHER_ID, actingTeacherId);
        chat.put(SELECTED_STUDENT_ID, borisId.value().toString());
        chat.put(SELECTED_STUDENT_NAME, "Борис");
        chat.put(EXERCISE_TYPE, ExerciseType.FILL_IN_THE_BLANK);
        chat.put(EXERCISE_TOPIC, new CatalogTopic("present-simple"));
        chat.put(EXERCISE_ID, ExerciseId.generate());
        chat.put(PENDING_STUDENT_NAME, "Новый");
        chat.put(DICTIONARY_PAGE, 2);
        chat.put(SUPPORT_THREAD_ID, UUID.randomUUID().toString());
        chat.put(ADMIN_SELECTED_TEACHER_ID, TeacherId.generate().value().toString());
        chat.put(ADMIN_SELECTED_TEACHER_NAME, "TeacherB");
        chat.putStringSet(com.hydroyura.eta.chatbot.domain.chat.ContextKey.WORD_SELECTION,
                Set.of(UUID.randomUUID().toString()));

        var result = f.transition.transit(chat, new Action.Command("/finishlesson"));

        verify(f.endLesson).execute(new EndLessonCommand(anna.lessonId()));
        assertThat(chat.getState()).isEqualTo(ChatState.STUDENT_OPTIONS);
        assertThat(chat.get(SELECTED_STUDENT_ID, String.class)).isEqualTo(anna.studentId().value().toString());
        assertThat(chat.get(SELECTED_STUDENT_NAME, String.class)).isEqualTo("Анна");
        assertThat(chat.get(ACTING_TEACHER_ID, String.class)).isEqualTo(actingTeacherId);
        assertThat(chat.contextView()).doesNotContainKeys(EXERCISE_TYPE.getValue(), EXERCISE_TOPIC.getValue(),
                EXERCISE_ID.getValue(), PENDING_STUDENT_NAME.getValue(), DICTIONARY_PAGE.getValue(),
                SUPPORT_THREAD_ID.getValue(), ADMIN_SELECTED_TEACHER_ID.getValue(),
                ADMIN_SELECTED_TEACHER_NAME.getValue(),
                com.hydroyura.eta.chatbot.domain.chat.ContextKey.WORD_SELECTION.getValue(),
                ACTIVE_LESSON_ID.getValue());
        assertThat(result).isInstanceOfSatisfying(ActionResult.TextWithInlineKeyboard.class, inline -> assertThat(inline
                .text()).contains("👤 Ученик: Анна", "📝 Слова: apple"));
    }

    @Test
    void shouldRespondNoActiveLessonWithoutChangingStateOrContext() {
        var states = List.of(ChatState.ACTIVE, ChatState.STUDENTS_LIST, ChatState.STUDENT_DETAILS,
                ChatState.SUPPORT, ChatState.ACCOUNT, ChatState.ADMIN_MENU, ChatState.AWAITING_POS);

        for (var state : states) {
            var f = new Fixture();
            var chat = chat(state);
            chat.put(SELECTED_STUDENT_ID, StudentId.generate().value().toString());
            chat.put(WORD_VALUE, "house");
            var contextBefore = chat.contextView();

            var result = f.transition.transit(chat, new Action.Command("/finishlesson"));

            assertThat(chat.getState()).as("state unchanged from %s", state).isEqualTo(state);
            assertThat(chat.contextView()).isEqualTo(contextBefore);
            verify(f.endLesson, never()).execute(any());
            assertThat(result).isInstanceOfSatisfying(ActionResult.TextResponse.class, response -> assertThat(response
                    .text()).isEqualTo(NO_ACTIVE_LESSON));
        }
    }

    @Test
    void shouldShowChoiceScreenWithoutFinishingOrTouchingContextForTwoLessons() {
        var f = new Fixture();
        f.seed(new Seed(StudentId.generate(), LessonId.generate(), "Анна"));
        f.seed(new Seed(StudentId.generate(), LessonId.generate(), "Борис"));

        var chat = chat(ChatState.AWAITING_EXERCISE_TOPIC);
        chat.put(SELECTED_STUDENT_ID, StudentId.generate().value().toString());
        chat.put(SELECTED_STUDENT_NAME, "Борис");
        chat.put(EXERCISE_TYPE, ExerciseType.FILL_IN_THE_BLANK);
        var contextBefore = chat.contextView();

        var result = f.transition.transit(chat, new Action.Command("/finishlesson"));

        verify(f.endLesson, never()).execute(any());
        assertThat(chat.getState()).isEqualTo(ChatState.AWAITING_EXERCISE_TOPIC);
        assertThat(chat.contextView()).isEqualTo(contextBefore);
        assertThat(result).isInstanceOfSatisfying(ActionResult.TextWithInlineKeyboard.class, inline -> {
            assertThat(inline.text()).isEqualTo(CHOOSE_LESSON_TO_FINISH);
            assertThat(inline.keyboard()).hasSize(2);
            assertThat(inline.keyboard().get(0)).extracting(ActionResult.InlineButton::text)
                    .containsExactly("🏁 Завершить · Анна");
            assertThat(inline.keyboard().get(1)).extracting(ActionResult.InlineButton::text)
                    .containsExactly("🏁 Завершить · Борис");
        });
    }

    @Test
    void shouldIgnoreStaleSelectedStudentOutsideLessonStates() {
        var f = new Fixture();
        var anna = f.seed(new Seed(StudentId.generate(), LessonId.generate(), "Анна"));
        var boris = f.seed(new Seed(StudentId.generate(), LessonId.generate(), "Борис"));

        var chat = chat(ChatState.ACTIVE);
        chat.put(SELECTED_STUDENT_ID, anna.studentId().value().toString());

        var result = f.transition.transit(chat, new Action.Command("/finishlesson"));

        verify(f.endLesson, never()).execute(any());
        assertThat(chat.getState()).isEqualTo(ChatState.ACTIVE);
        assertThat(result).isInstanceOfSatisfying(ActionResult.TextWithInlineKeyboard.class, inline -> assertThat(inline
                .text()).isEqualTo(CHOOSE_LESSON_TO_FINISH));
    }

    @Test
    void shouldSkipForeignSelectedStudentAndFinishOwnSingleLesson() {
        var f = new Fixture();
        var anna = f.seed(new Seed(StudentId.generate(), LessonId.generate(), "Анна"));

        var chat = chat(ChatState.ACTIVE);
        chat.put(SELECTED_STUDENT_ID, StudentId.generate().value().toString());

        f.transition.transit(chat, new Action.Command("/finishlesson"));

        verify(f.endLesson).execute(new EndLessonCommand(anna.lessonId()));
        assertThat(chat.get(SELECTED_STUDENT_ID, String.class)).isEqualTo(anna.studentId().value().toString());
    }

    @Test
    void shouldRespondNoActiveLessonForForeignSelectedStudentWithNoOwnLessonsInLessonState() {
        var f = new Fixture();
        var chat = chat(ChatState.AWAITING_TRANSLATION_CHOICE);
        chat.put(SELECTED_STUDENT_ID, StudentId.generate().value().toString());

        var result = f.transition.transit(chat, new Action.Command("/finishlesson"));

        verify(f.endLesson, never()).execute(any());
        assertThat(chat.getState()).isEqualTo(ChatState.AWAITING_TRANSLATION_CHOICE);
        assertThat(result).isInstanceOfSatisfying(ActionResult.TextResponse.class, response -> assertThat(response
                .text()).isEqualTo(NO_ACTIVE_LESSON));
    }

    @Test
    void shouldRespondNoActiveLessonForUnregisteredChatInAwaitingRegistrationName() {
        var f = new Fixture();
        var chat = chat(ChatState.AWAITING_REGISTRATION_NAME);

        var result = f.transition.transit(chat, new Action.Command("/finishlesson"));

        assertThat(chat.getState()).isEqualTo(ChatState.AWAITING_REGISTRATION_NAME);
        assertThat(result).isInstanceOfSatisfying(ActionResult.TextResponse.class, response -> assertThat(response
                .text()).isEqualTo(NO_ACTIVE_LESSON));
        verify(f.endLesson, never()).execute(any());

        var buttonResult = f.transition.transit(chat, new Action.Button("🏁 Завершить урок"));

        assertThat(chat.getState()).isEqualTo(ChatState.AWAITING_REGISTRATION_NAME);
        assertThat(buttonResult).isInstanceOfSatisfying(ActionResult.TextResponse.class, response -> assertThat(response
                .text()).isEqualTo(NO_ACTIVE_LESSON));
        verify(f.endLesson, never()).execute(any());
    }

    @Test
    void shouldRespondNoActiveLessonOnCorruptedActingTeacherIdWithoutException() {
        var f = new Fixture();
        var chat = chat(ChatState.ACTIVE);
        chat.put(ACTING_TEACHER_ID, "not-a-uuid");

        var result = f.transition.transit(chat, new Action.Command("/finishlesson"));

        assertThat(chat.getState()).isEqualTo(ChatState.ACTIVE);
        assertThat(result).isInstanceOfSatisfying(ActionResult.TextResponse.class, response -> assertThat(response
                .text()).isEqualTo(NO_ACTIVE_LESSON));
    }

    private Chat chat(ChatState state) {
        var chat = Chat.ofDefaults(new ChatId(CHAT_ID));
        chat.updateState(state);
        return chat;
    }

    private record Seed(StudentId studentId, LessonId lessonId, String name) {
    }

    private static final class Fixture {

        private final FindTeacher findTeacher = mock(FindTeacher.class);

        private final TeacherDirectory teacherDirectory = mock(TeacherDirectory.class);

        private final FindActiveLesson findActiveLesson = mock(FindActiveLesson.class);

        private final EndLesson endLesson = mock(EndLesson.class);

        private final StudentQuery studentQuery = mock(StudentQuery.class);

        private final FindWords findWords = mock(FindWords.class);

        private final ActiveLessonSupport support;

        private final FinishLessonTransition transition;

        private final List<Seed> seeds = new ArrayList<>();

        Fixture() {
            support = new ActiveLessonSupport(new ActingTeacherResolver(findTeacher, teacherDirectory),
                    findActiveLesson, endLesson, studentQuery, findWords);
            transition = new FinishLessonTransition(support);
            var startedAt = Instant.parse("2026-12-14T10:00:00Z");
            when(endLesson.execute(any())).thenAnswer(invocation -> new EndLessonResult(startedAt,
                    startedAt.plusSeconds(600), Set.of(WORD_ID)));
            when(studentQuery.getDictionaryId(any())).thenReturn(Optional.of(DictionaryId.generate()));
            when(findWords.findByDictionaryId(any())).thenReturn(Set.of(
                    new WordProjection(WORD_ID, "apple", Set.of("яблоко"), PartOfSpeech.NOUN, WordStatus.NEW)));
            when(findTeacher.getStudentIds(anyLong())).thenReturn(Set.of());
            when(teacherDirectory.getStudentIds(any())).thenReturn(Set.of());
        }

        Seed seed(Seed seed) {
            seeds.add(seed);
            applySeeds(seeds);
            return seed;
        }

        void activateOnly(Seed only) {
            applySeeds(List.of(only));
        }

        private void applySeeds(List<Seed> active) {
            var ids = new LinkedHashSet<StudentId>();
            var summaries = new ArrayList<ActiveLessonSummary>();
            var infos = new ArrayList<StudentInfo>();
            var startedAt = Instant.parse("2026-01-01T10:00:00Z");
            for (var seed : active) {
                ids.add(seed.studentId());
                summaries.add(new ActiveLessonSummary(seed.lessonId(), seed.studentId(), startedAt));
                infos.add(new StudentInfo(seed.studentId(), seed.name()));
                startedAt = startedAt.plusSeconds(60);
            }
            var idSet = Set.copyOf(ids);
            when(findTeacher.getStudentIds(anyLong())).thenReturn(idSet);
            when(teacherDirectory.getStudentIds(any())).thenReturn(idSet);
            when(findActiveLesson.findActiveByStudentIds(any())).thenReturn(summaries);
            when(studentQuery.findStudentsByIds(any())).thenReturn(infos);
        }
    }
}
