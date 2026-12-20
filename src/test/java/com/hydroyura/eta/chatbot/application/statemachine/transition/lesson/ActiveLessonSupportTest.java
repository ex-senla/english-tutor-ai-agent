package com.hydroyura.eta.chatbot.application.statemachine.transition.lesson;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.hydroyura.eta.chatbot.application.statemachine.transition.ChatTeacherResolver;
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
import com.hydroyura.eta.exercise.api.exercise.ExerciseType;
import com.hydroyura.eta.shared.api.DomainException;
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
import com.hydroyura.eta.teacher.api.teacher.TeacherId;
import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;

import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.ACTIVE_LESSON_ID;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.ADMIN_SELECTED_TEACHER_ID;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.EXERCISE_TYPE;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.SELECTED_STUDENT_ID;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.SELECTED_STUDENT_NAME;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.SUPPORT_THREAD_ID;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.WORD_POS;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.WORD_TRANSLATIONS;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.WORD_VALUE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ActiveLessonSupportTest {

    private static final long CHAT_ID = 1L;

    private final FindTeacher findTeacher = mock(FindTeacher.class);

    private final FindActiveLesson findActiveLesson = mock(FindActiveLesson.class);

    private final EndLesson endLesson = mock(EndLesson.class);

    private final StudentQuery studentQuery = mock(StudentQuery.class);

    private final FindWords findWords = mock(FindWords.class);

    private final ChatTeacherResolver resolver = new ChatTeacherResolver(findTeacher);

    private final ActiveLessonSupport support = new ActiveLessonSupport(resolver, findActiveLesson, endLesson,
            studentQuery, findWords);

    @Test
    void shouldReturnActiveLessonsOfChatTeacherInRepositoryOrder() {
        var studentA = StudentId.generate();
        var studentB = StudentId.generate();
        var lessonA = LessonId.generate();
        var lessonB = LessonId.generate();
        when(findTeacher.getStudentIds(CHAT_ID)).thenReturn(Set.of(studentA, studentB));
        when(findActiveLesson.findActiveByStudentIds(Set.of(studentA, studentB))).thenReturn(List.of(
                new ActiveLessonSummary(lessonA, studentA, Instant.parse("2026-01-01T10:00:00Z")),
                new ActiveLessonSummary(lessonB, studentB, Instant.parse("2026-01-01T10:05:00Z"))));
        when(studentQuery.findStudentsByIds(Set.of(studentA, studentB))).thenReturn(List.of(
                new StudentInfo(studentB, "Борис"), new StudentInfo(studentA, "Анна")));

        var result = support.activeLessons(chat());

        assertThat(result).extracting(ActiveLesson::lessonId).containsExactly(lessonA, lessonB);
        assertThat(result).extracting(ActiveLesson::studentName).containsExactly("Анна", "Борис");
    }

    @Test
    void shouldSkipLessonOfDeletedStudentWithoutName() {
        var studentId = StudentId.generate();
        var lessonId = LessonId.generate();
        when(findTeacher.getStudentIds(CHAT_ID)).thenReturn(Set.of(studentId));
        when(findActiveLesson.findActiveByStudentIds(Set.of(studentId))).thenReturn(List.of(
                new ActiveLessonSummary(lessonId, studentId, Instant.parse("2026-01-01T10:00:00Z"))));
        when(studentQuery.findStudentsByIds(Set.of(studentId))).thenReturn(List.of());

        assertThat(support.activeLessons(chat())).isEmpty();
    }

    @Test
    void shouldNotQueryStudentNamesWhenNoActiveLessons() {
        var studentId = StudentId.generate();
        when(findTeacher.getStudentIds(CHAT_ID)).thenReturn(Set.of(studentId));
        when(findActiveLesson.findActiveByStudentIds(Set.of(studentId))).thenReturn(List.of());

        assertThat(support.activeLessons(chat())).isEmpty();
        verify(studentQuery, never()).findStudentsByIds(any());
    }

    @Test
    void shouldReturnEmptyListForChatWithoutTeacher() {
        when(findTeacher.getStudentIds(CHAT_ID)).thenReturn(Set.of());

        assertThat(support.activeLessons(chat())).isEmpty();
        verify(findActiveLesson, never()).findActiveByStudentIds(any());
    }

    @Test
    void resumeShouldSetLessonContextAndClearInterruptedFlowKeys() {
        var studentId = StudentId.generate();
        var lessonId = LessonId.generate();
        var chat = chat();
        chat.updateState(ChatState.AWAITING_TRANSLATION_CHOICE);
        chat.put(WORD_VALUE, "house");
        chat.put(WORD_POS, PartOfSpeech.NOUN);
        chat.putStringList(WORD_TRANSLATIONS, List.of("дом"));
        chat.put(EXERCISE_TYPE, ExerciseType.FILL_IN_THE_BLANK);
        chat.put(SUPPORT_THREAD_ID, UUID.randomUUID().toString());
        chat.put(ADMIN_SELECTED_TEACHER_ID, TeacherId.generate().value().toString());

        var result = support.resume(chat, new ActiveLesson(lessonId, studentId, "Анна"), 9);

        assertThat(chat.getState()).isEqualTo(ChatState.IN_LESSON);
        assertThat(chat.get(SELECTED_STUDENT_ID, String.class)).isEqualTo(studentId.value().toString());
        assertThat(chat.get(SELECTED_STUDENT_NAME, String.class)).isEqualTo("Анна");
        assertThat(chat.get(ACTIVE_LESSON_ID, String.class)).isEqualTo(lessonId.value().toString());
        assertThat(chat.contextView()).doesNotContainKeys(WORD_VALUE.getValue(), WORD_POS.getValue(),
                WORD_TRANSLATIONS.getValue(), EXERCISE_TYPE.getValue(), SUPPORT_THREAD_ID.getValue(),
                ADMIN_SELECTED_TEACHER_ID.getValue());
        assertThat(result).isInstanceOfSatisfying(ActionResult.TextWithReplyKeyboard.class, reply -> {
            assertThat(reply.text()).contains("Урок продолжен для Анна");
            assertThat(reply.keyboard()).containsExactly(List.of("🏁 Завершить урок"));
            assertThat(reply.cleanupMessageId()).isEqualTo(9);
        });
    }

    @Test
    void finishShouldEndLessonShowSummaryAndResetContext() {
        var studentId = StudentId.generate();
        var lessonId = LessonId.generate();
        var wordId = WordInfoId.generate();
        var dictionaryId = DictionaryId.generate();
        var startedAt = Instant.parse("2026-12-14T10:00:00Z");
        var chat = chat();
        chat.updateState(ChatState.IN_LESSON);
        chat.put(SELECTED_STUDENT_ID, StudentId.generate().value().toString());
        chat.put(WORD_VALUE, "house");
        chat.put(EXERCISE_TYPE, ExerciseType.FILL_IN_THE_BLANK);
        chat.put(SUPPORT_THREAD_ID, UUID.randomUUID().toString());

        when(endLesson.execute(new EndLessonCommand(lessonId))).thenReturn(
                new EndLessonResult(startedAt, startedAt.plusSeconds(1800), List.of(wordId)));
        when(studentQuery.getDictionaryId(studentId)).thenReturn(Optional.of(dictionaryId));
        when(findWords.findByDictionaryId(dictionaryId)).thenReturn(Set.of(
                new WordProjection(wordId, "apple", List.of("яблоко"), PartOfSpeech.NOUN, WordStatus.NEW),
                new WordProjection(WordInfoId.generate(), "other", List.of("другой"), PartOfSpeech.NOUN,
                        WordStatus.NEW)));

        var result = support.finish(chat, new ActiveLesson(lessonId, studentId, "Анна"), 11);

        verify(endLesson).execute(new EndLessonCommand(lessonId));
        assertThat(chat.getState()).isEqualTo(ChatState.STUDENT_OPTIONS);
        assertThat(chat.get(SELECTED_STUDENT_ID, String.class)).isEqualTo(studentId.value().toString());
        assertThat(chat.get(SELECTED_STUDENT_NAME, String.class)).isEqualTo("Анна");
        assertThat(chat.contextView()).doesNotContainKeys(WORD_VALUE.getValue(), EXERCISE_TYPE.getValue(),
                SUPPORT_THREAD_ID.getValue());
        assertThat(result).isInstanceOfSatisfying(ActionResult.TextWithInlineKeyboard.class, inline -> {
            assertThat(inline.text()).contains("🏁 Урок завершён!", "📅 Дата: 14.12.2026",
                    "⏱ Длительность: 30 мин.", "📝 Слова: apple", "👤 Ученик: Анна")
                    .doesNotContain("other");
            assertThat(inline.keyboard()).hasSize(4);
            assertThat(inline.cleanupMessageId()).isEqualTo(11);
        });
    }

    @Test
    void finishShouldListWordsInLessonOrderNotDictionaryOrder() {
        var house = WordInfoId.generate();
        var book = WordInfoId.generate();
        var dictionary = new LinkedHashSet<WordProjection>();
        dictionary.add(projection(WordInfoId.generate(), "apple"));
        dictionary.add(projection(book, "book"));
        dictionary.add(projection(WordInfoId.generate(), "cat"));
        dictionary.add(projection(house, "house"));

        assertThat(finishSummary(List.of(house, book), dictionary)).contains("📝 Слова: house, book");
    }

    @Test
    void finishShouldKeepNonAlphabeticalAdditionOrder() {
        var zebra = WordInfoId.generate();
        var apple = WordInfoId.generate();
        var book = WordInfoId.generate();
        var dictionary = new LinkedHashSet<WordProjection>();
        dictionary.add(projection(apple, "apple"));
        dictionary.add(projection(book, "book"));
        dictionary.add(projection(zebra, "zebra"));

        assertThat(finishSummary(List.of(zebra, apple, book), dictionary))
                .contains("📝 Слова: zebra, apple, book");
    }

    @Test
    void finishShouldShowDashForLessonWithoutWords() {
        assertThat(finishSummary(List.of(), Set.of())).contains("📝 Слова: —");
    }

    @Test
    void finishShouldSkipWordMissingFromDictionaryKeepingOrder() {
        var wordA = WordInfoId.generate();
        var wordB = WordInfoId.generate();
        var wordC = WordInfoId.generate();
        var dictionary = new LinkedHashSet<WordProjection>();
        dictionary.add(projection(wordC, "c"));
        dictionary.add(projection(wordA, "a"));

        assertThat(finishSummary(List.of(wordA, wordB, wordC), dictionary))
                .contains("📝 Слова: a, c");
    }

    @Test
    void finishShouldShowDashWhenAllLessonWordsMissingFromDictionary() {
        assertThat(finishSummary(List.of(WordInfoId.generate(), WordInfoId.generate()), Set.of()))
                .contains("📝 Слова: —");
    }

    @Test
    void finishShouldDeduplicateRepeatedWordsFromResult() {
        var wordA = WordInfoId.generate();
        var wordB = WordInfoId.generate();
        var dictionary = Set.of(projection(wordB, "b"), projection(wordA, "a"));

        assertThat(finishSummary(List.of(wordA, wordB, wordA), dictionary))
                .contains("📝 Слова: a, b");
    }

    @Test
    void finishShouldRenderIdenticalSummaryRegardlessOfDictionaryIterationOrder() {
        var house = WordInfoId.generate();
        var book = WordInfoId.generate();
        var firstOrder = new LinkedHashSet<WordProjection>();
        firstOrder.add(projection(book, "book"));
        firstOrder.add(projection(house, "house"));
        var secondOrder = new LinkedHashSet<WordProjection>();
        secondOrder.add(projection(house, "house"));
        secondOrder.add(projection(book, "book"));

        assertThat(finishSummary(List.of(house, book), firstOrder))
                .isEqualTo(finishSummary(List.of(house, book), secondOrder));
    }

    @Test
    void activeLessonOfShouldReturnOnlyRequestedStudentsLesson() {
        var studentA = StudentId.generate();
        var studentB = StudentId.generate();
        var foreign = StudentId.generate();
        var lessonA = LessonId.generate();
        var lessonB = LessonId.generate();
        when(findTeacher.getStudentIds(CHAT_ID)).thenReturn(Set.of(studentA, studentB));
        when(findActiveLesson.findActiveByStudentIds(any())).thenReturn(List.of(
                new ActiveLessonSummary(lessonA, studentA, Instant.parse("2026-01-01T10:00:00Z")),
                new ActiveLessonSummary(lessonB, studentB, Instant.parse("2026-01-01T10:05:00Z"))));
        when(studentQuery.findStudentsByIds(any())).thenReturn(List.of(
                new StudentInfo(studentA, "Анна"), new StudentInfo(studentB, "Борис")));
        var chat = chat();
        var contextBefore = chat.contextView();

        var found = support.activeLessonOf(chat, studentA);

        assertThat(found).isPresent();
        assertThat(found.get().lessonId()).isEqualTo(lessonA);
        assertThat(found.get().studentId()).isEqualTo(studentA);
        assertThat(found.get().studentName()).isEqualTo("Анна");
        assertThat(support.activeLessonOf(chat, foreign)).isEmpty();
        verify(findActiveLesson, times(2)).findActiveByStudentIds(any());
        assertThat(chat.contextView()).isEqualTo(contextBefore);
        assertThat(chat.getState()).isEqualTo(ChatState.INITIAL);
    }

    @Test
    void hasActiveLessonShouldBeTrueForSelectedStudentWithActiveLesson() {
        var studentId = seedActiveLesson("Анна");
        var chat = chat();
        chat.updateState(ChatState.STUDENT_OPTIONS);
        chat.put(SELECTED_STUDENT_ID, studentId.value().toString());
        chat.put(SELECTED_STUDENT_NAME, "Анна");
        var contextBefore = chat.contextView();

        assertThat(support.hasActiveLesson(chat)).isTrue();
        assertThat(chat.contextView()).isEqualTo(contextBefore);
        assertThat(chat.getState()).isEqualTo(ChatState.STUDENT_OPTIONS);
        verify(endLesson, never()).execute(any());
    }

    @Test
    void hasActiveLessonShouldBeFalseWhenNoActiveLessons() {
        var studentId = StudentId.generate();
        when(findTeacher.getStudentIds(CHAT_ID)).thenReturn(Set.of(studentId));
        when(findActiveLesson.findActiveByStudentIds(any())).thenReturn(List.of());
        var chat = chatWithSelected(studentId);
        var contextBefore = chat.contextView();

        assertThat(support.hasActiveLesson(chat)).isFalse();
        assertThat(chat.contextView()).isEqualTo(contextBefore);
        verify(studentQuery, never()).findStudentsByIds(any());
    }

    @Test
    void hasActiveLessonShouldBeFalseWhenOnlyAnotherStudentHasActiveLesson() {
        var selected = StudentId.generate();
        var other = StudentId.generate();
        var lessonOther = LessonId.generate();
        when(findTeacher.getStudentIds(CHAT_ID)).thenReturn(Set.of(selected, other));
        when(findActiveLesson.findActiveByStudentIds(any())).thenReturn(List.of(
                new ActiveLessonSummary(lessonOther, other, Instant.parse("2026-01-01T10:00:00Z"))));
        when(studentQuery.findStudentsByIds(any())).thenReturn(List.of(
                new StudentInfo(selected, "Анна"), new StudentInfo(other, "Борис")));
        var chat = chatWithSelected(selected);

        assertThat(support.hasActiveLesson(chat)).isFalse();
    }

    @Test
    void hasActiveLessonShouldBeFalseWhenTeacherHasNoStudents() {
        when(findTeacher.getStudentIds(CHAT_ID)).thenReturn(Set.of());
        var chat = chatWithSelected(StudentId.generate());

        assertThat(support.hasActiveLesson(chat)).isFalse();
        verify(findActiveLesson, never()).findActiveByStudentIds(any());
    }

    @Test
    void hasActiveLessonShouldQueryOnlyTeacherStudents() {
        var teacherStudent = StudentId.generate();
        var foreignStudent = StudentId.generate();
        when(findTeacher.getStudentIds(CHAT_ID)).thenReturn(Set.of(teacherStudent));
        when(findActiveLesson.findActiveByStudentIds(Set.of(teacherStudent))).thenReturn(List.of());
        var chat = chatWithSelected(foreignStudent);

        assertThat(support.hasActiveLesson(chat)).isFalse();
        verify(findActiveLesson).findActiveByStudentIds(Set.of(teacherStudent));
    }

    @Test
    void hasActiveLessonShouldBeFalseForDeletedSelectedStudent() {
        var studentId = StudentId.generate();
        var lessonId = LessonId.generate();
        when(findTeacher.getStudentIds(CHAT_ID)).thenReturn(Set.of(studentId));
        when(findActiveLesson.findActiveByStudentIds(any())).thenReturn(List.of(
                new ActiveLessonSummary(lessonId, studentId, Instant.parse("2026-01-01T10:00:00Z"))));
        when(studentQuery.findStudentsByIds(any())).thenReturn(List.of());

        assertThat(support.hasActiveLesson(chatWithSelected(studentId))).isFalse();
    }

    @Test
    void hasActiveLessonShouldBeFalseWithoutSelectedStudentIdInContext() {
        var chat = chat();
        var contextBefore = chat.contextView();

        assertThat(support.hasActiveLesson(chat)).isFalse();
        assertThat(chat.contextView()).isEqualTo(contextBefore);
        verify(findTeacher, never()).getStudentIds(any());
        verify(findActiveLesson, never()).findActiveByStudentIds(any());
    }

    @Test
    void hasActiveLessonShouldBeFalseForBlankOrNonUuidSelectedStudentId() {
        for (var raw : List.of("", "   ", "not-a-uuid")) {
            var chat = chat();
            chat.put(SELECTED_STUDENT_ID, raw);

            assertThat(support.hasActiveLesson(chat)).as("selectedStudentId='%s'", raw).isFalse();
        }
        verify(findTeacher, never()).getStudentIds(any());
        verify(findActiveLesson, never()).findActiveByStudentIds(any());
    }

    @Test
    void hasActiveLessonShouldBeFalseAndLogWarnForUnexpectedSelectedStudentIdType() {
        var chat = chat();
        chat.restoreContext(Map.of(SELECTED_STUDENT_ID.getValue(), 42));
        var appender = new ListAppender<ILoggingEvent>();
        appender.start();
        var logger = (Logger) LoggerFactory.getLogger(ActiveLessonSupport.class);
        logger.addAppender(appender);
        try {
            assertThat(support.hasActiveLesson(chat)).isFalse();
        } finally {
            logger.detachAppender(appender);
        }

        assertThat(appender.list).anySatisfy(event -> {
            assertThat(event.getLevel()).isEqualTo(Level.WARN);
            assertThat(event.getFormattedMessage()).contains(SELECTED_STUDENT_ID.getValue());
        });
        assertThat(chat.contextView()).containsEntry(SELECTED_STUDENT_ID.getValue(), 42);
        verify(findTeacher, never()).getStudentIds(any());
    }

    @Test
    void hasActiveLessonShouldReturnFalseAndLogWarnOnDomainException() {
        when(findTeacher.getStudentIds(CHAT_ID)).thenThrow(new DomainException("teacher resolver failure") {
        });
        var chat = chatWithSelected(StudentId.generate());
        var appender = new ListAppender<ILoggingEvent>();
        appender.start();
        var logger = (Logger) LoggerFactory.getLogger(ActiveLessonSupport.class);
        logger.addAppender(appender);
        try {
            assertThat(support.hasActiveLesson(chat)).isFalse();
        } finally {
            logger.detachAppender(appender);
        }

        assertThat(appender.list).anySatisfy(event -> assertThat(event.getLevel()).isEqualTo(Level.WARN));
        assertThat(chat.getState()).isEqualTo(ChatState.STUDENT_OPTIONS);
    }

    @Test
    void hasActiveLessonShouldPropagateNonDomainException() {
        when(findTeacher.getStudentIds(CHAT_ID)).thenThrow(new IllegalStateException("db down"));
        var chat = chatWithSelected(StudentId.generate());

        assertThatThrownBy(() -> support.hasActiveLesson(chat))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("db down");
    }

    private String finishSummary(List<WordInfoId> lessonWords, Set<WordProjection> dictionary) {
        var studentId = StudentId.generate();
        var lessonId = LessonId.generate();
        var dictionaryId = DictionaryId.generate();
        var startedAt = Instant.parse("2026-12-14T10:00:00Z");
        var chat = chat();
        chat.updateState(ChatState.IN_LESSON);
        when(endLesson.execute(any())).thenReturn(
                new EndLessonResult(startedAt, startedAt.plusSeconds(1800), lessonWords));
        when(studentQuery.getDictionaryId(studentId)).thenReturn(Optional.of(dictionaryId));
        when(findWords.findByDictionaryId(dictionaryId)).thenReturn(dictionary);

        var result = support.finish(chat, new ActiveLesson(lessonId, studentId, "Анна"), null);

        assertThat(result).isInstanceOf(ActionResult.TextWithInlineKeyboard.class);
        return ((ActionResult.TextWithInlineKeyboard) result).text();
    }

    private static WordProjection projection(WordInfoId id, String value) {
        return new WordProjection(id, value, List.of("перевод"), PartOfSpeech.NOUN, WordStatus.NEW);
    }

    private StudentId seedActiveLesson(String name) {
        var studentId = StudentId.generate();
        var lessonId = LessonId.generate();
        when(findTeacher.getStudentIds(CHAT_ID)).thenReturn(Set.of(studentId));
        when(findActiveLesson.findActiveByStudentIds(any())).thenReturn(List.of(
                new ActiveLessonSummary(lessonId, studentId, Instant.parse("2026-01-01T10:00:00Z"))));
        when(studentQuery.findStudentsByIds(any())).thenReturn(List.of(new StudentInfo(studentId, name)));
        return studentId;
    }

    private Chat chatWithSelected(StudentId studentId) {
        var chat = chat();
        chat.updateState(ChatState.STUDENT_OPTIONS);
        chat.put(SELECTED_STUDENT_ID, studentId.value().toString());
        chat.put(SELECTED_STUDENT_NAME, "Анна");
        return chat;
    }

    private Chat chat() {
        return Chat.ofDefaults(new ChatId(CHAT_ID));
    }
}
