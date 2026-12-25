package com.hydroyura.eta.student.application.usecase;

import com.hydroyura.eta.PostgresIntegrationTestBase;
import com.hydroyura.eta.chatbot.application.progress.ProgressPeriods;
import com.hydroyura.eta.chatbot.application.statemachine.transition.studentprogress.PdfCbStudentProgressTransition;
import com.hydroyura.eta.chatbot.domain.action.Action;
import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.chat.Chat;
import com.hydroyura.eta.chatbot.domain.chat.ChatId;
import com.hydroyura.eta.chatbot.domain.chat.ChatState;
import com.hydroyura.eta.chatbot.domain.chat.ProgressPeriod;
import com.hydroyura.eta.dictionary.api.dictionary.DictionaryId;
import com.hydroyura.eta.dictionary.api.dictionary.FindWordProgress;
import com.hydroyura.eta.dictionary.api.dictionary.WordProgressQuery;
import com.hydroyura.eta.generator.api.document.GenerateProgressPdf;
import com.hydroyura.eta.student.api.lesson.LessonId;
import com.hydroyura.eta.student.api.student.FindStudentProgress;
import com.hydroyura.eta.student.api.student.FindStudentProgressQuery;
import com.hydroyura.eta.student.api.student.StudentId;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.PROGRESS_PERIOD;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.SELECTED_STUDENT_ID;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * N+1-гард read-путей отчёта о прогрессе ученика и детализации урока (issue #104, design D4/D11).
 */
class StudentProgressNoNPlusOneTest extends PostgresIntegrationTestBase {

    @Autowired
    private FindStudentProgress findStudentProgress;

    @Autowired
    private FindWordProgress findWordProgress;

    @Autowired
    private GenerateProgressPdf generateProgressPdf;

    @Autowired
    private ProgressPeriods progressPeriods;

    @Test
    void findReportShouldUseConstantQueriesForDifferentLessonAndWordCounts() {
        var small = seedStudentWithLessons(1, 2);
        var large = seedStudentWithLessons(6, 12);
        var now = Instant.now();
        var from = now.minusSeconds(30L * 24 * 3600);

        clearSession();
        var smallWindow = measureWindow(() -> assertThat(findStudentProgress.findReport(
                new FindStudentProgressQuery(small.studentId(), Optional.of(from), now))).isPresent());
        clearSession();
        var largeWindow = measureWindow(() -> assertThat(findStudentProgress.findReport(
                new FindStudentProgressQuery(large.studentId(), Optional.of(from), now))).isPresent());

        assertThat(largeWindow.prepare()).isEqualTo(smallWindow.prepare());
        assertThat(largeWindow.queryExecution()).isEqualTo(smallWindow.queryExecution());
        assertThat(smallWindow.prepare()).isLessThanOrEqualTo(8);
        assertThat(smallWindow.lazyFetches()).isZero();
        assertThat(largeWindow.lazyFetches()).isZero();
    }

    @Test
    void findLessonShouldUseConstantQueriesForDifferentWordCounts() {
        var small = seedStudentWithLessons(1, 2);
        var large = seedStudentWithLessons(1, 12);

        clearSession();
        var smallWindow = measureWindow(() -> assertThat(
                findStudentProgress.findLesson(small.studentId(), small.firstLessonId())).isPresent());
        clearSession();
        var largeWindow = measureWindow(() -> assertThat(
                findStudentProgress.findLesson(large.studentId(), large.firstLessonId())).isPresent());

        assertThat(largeWindow.prepare()).isEqualTo(smallWindow.prepare());
        assertThat(largeWindow.queryExecution()).isEqualTo(smallWindow.queryExecution());
        assertThat(smallWindow.prepare()).isLessThanOrEqualTo(3);
        assertThat(smallWindow.lazyFetches()).isZero();
        assertThat(largeWindow.lazyFetches()).isZero();
    }

    @Test
    void allTimeReportShouldNotQueryStartSlice() {
        var fixture = seedStudentWithLessons(3, 5);
        var now = Instant.now();
        var from = now.minusSeconds(30L * 24 * 3600);

        clearSession();
        var periodWindow = measureWindow(() -> assertThat(findStudentProgress.findReport(
                new FindStudentProgressQuery(fixture.studentId(), Optional.of(from), now))).isPresent());
        clearSession();
        var allTimeWindow = measureWindow(() -> assertThat(findStudentProgress.findReport(
                new FindStudentProgressQuery(fixture.studentId(), Optional.empty(), now))).isPresent());

        assertThat(allTimeWindow.prepare()).isLessThanOrEqualTo(periodWindow.prepare());
        assertThat(periodWindow.prepare()).isLessThanOrEqualTo(8);
        assertThat(allTimeWindow.prepare()).isLessThanOrEqualTo(8);
        assertThat(periodWindow.lazyFetches()).isZero();
        assertThat(allTimeWindow.lazyFetches()).isZero();
    }

    @Test
    void pdfPathShouldUseConstantQueriesIndependentOfReportSize() {
        var small = seedStudentWithLessons(1, 2);
        var large = seedStudentWithLessons(6, 12);
        var transition = new PdfCbStudentProgressTransition(findStudentProgress, generateProgressPdf,
                progressPeriods);

        clearSession();
        var smallWindow = measureWindow(() -> assertThat(transition.transit(chat(small.studentId()),
                Action.callback("prpdf", 1))).isInstanceOf(ActionResult.SendDocument.class));
        clearSession();
        var largeWindow = measureWindow(() -> assertThat(transition.transit(chat(large.studentId()),
                Action.callback("prpdf", 1))).isInstanceOf(ActionResult.SendDocument.class));

        assertThat(largeWindow.prepare()).isEqualTo(smallWindow.prepare());
        assertThat(smallWindow.prepare()).isLessThanOrEqualTo(8);
        assertThat(smallWindow.lazyFetches()).isZero();
        assertThat(largeWindow.lazyFetches()).isZero();
    }

    @Test
    void findWordProgressShouldNotDependOnDictionarySize() {
        var small = seedStudentWithLessons(1, 2);
        var large = seedStudentWithLessons(6, 12);
        var now = Instant.now();
        var from = now.minusSeconds(30L * 24 * 3600);

        clearSession();
        var smallWindow = measureWindow(() -> findWordProgress.findProgress(
                new WordProgressQuery(small.dictionaryId(), Optional.of(from), now)));
        clearSession();
        var largeWindow = measureWindow(() -> findWordProgress.findProgress(
                new WordProgressQuery(large.dictionaryId(), Optional.of(from), now)));

        assertThat(largeWindow.prepare()).isEqualTo(smallWindow.prepare());
        assertThat(smallWindow.prepare()).isLessThanOrEqualTo(4);
        assertThat(smallWindow.lazyFetches()).isZero();
        assertThat(largeWindow.lazyFetches()).isZero();
    }

    private static Chat chat(StudentId studentId) {
        var chat = Chat.ofDefaults(new ChatId(1L));
        chat.updateState(ChatState.STUDENT_PROGRESS);
        chat.put(SELECTED_STUDENT_ID, studentId.value().toString());
        chat.put(PROGRESS_PERIOD, ProgressPeriod.THIRTY_DAYS);
        return chat;
    }

    private Fixture seedStudentWithLessons(int lessonCount, int wordsPerLesson) {
        var dictionaryId = UUID.randomUUID();
        jdbcTemplate.update("INSERT INTO dictionary (id, name, version) VALUES (?, ?, 0)", dictionaryId, "Dict");
        var studentId = UUID.randomUUID();
        jdbcTemplate.update("""
                INSERT INTO student (id, dictionary_id, name, cefr_level, deleted, version)
                VALUES (?, ?, 'Student', 'B1', false, 0)
                """, studentId, dictionaryId);

        var base = Instant.now().minusSeconds(2L * 24 * 3600);
        var wordIds = new ArrayList<UUID>();
        for (int i = 0; i < lessonCount * wordsPerLesson; i++) {
            var wordId = UUID.randomUUID();
            wordIds.add(wordId);
            jdbcTemplate.update("""
                    INSERT INTO word_info (id, dictionary_id, word_value, part_of_speech, target_repetitions,
                            current_repetitions, reset_count, created_at, next_review_at)
                    VALUES (?, ?, ?, 'NOUN', 3, 3, 0, ?, (CURRENT_TIMESTAMP AT TIME ZONE 'UTC')::date)
                    """, wordId, dictionaryId, "word" + i, timestamptz(base));
            jdbcTemplate.update(
                    "INSERT INTO word_info_translation (word_info_id, translation, position) VALUES (?, ?, 0)",
                    wordId, "перевод" + i);
            jdbcTemplate.update(
                    "INSERT INTO word_info_status_event (word_info_id, status, occurred_at) VALUES (?, 'LEARNED', ?)",
                    wordId, timestamptz(base.plusSeconds(60 + i)));
        }

        UUID firstLessonId = null;
        for (int lessonIndex = 0; lessonIndex < lessonCount; lessonIndex++) {
            var lessonId = UUID.randomUUID();
            if (firstLessonId == null) {
                firstLessonId = lessonId;
            }
            var startedAt = base.plusSeconds(3600L + lessonIndex * 600L);
            jdbcTemplate.update("""
                    INSERT INTO lesson (id, student_id, name, status, started_at, ended_at, version)
                    VALUES (?, ?, 'Lesson', 'ENDED', ?, ?, 0)
                    """, lessonId, studentId, timestamptz(startedAt),
                    timestamptz(startedAt.plusSeconds(30 * 60)));
            for (int wordIndex = 0; wordIndex < wordsPerLesson; wordIndex++) {
                var wordId = wordIds.get(lessonIndex * wordsPerLesson + wordIndex);
                jdbcTemplate.update(
                        "INSERT INTO lesson_word_info (lesson_id, word_info_id, position) VALUES (?, ?, ?)",
                        lessonId, wordId, wordIndex);
            }
        }
        return new Fixture(new StudentId(studentId), new DictionaryId(dictionaryId), new LessonId(firstLessonId));
    }

    private static OffsetDateTime timestamptz(Instant instant) {
        return OffsetDateTime.ofInstant(instant, ZoneOffset.UTC);
    }

    private record Fixture(StudentId studentId, DictionaryId dictionaryId, LessonId firstLessonId) {
    }
}
