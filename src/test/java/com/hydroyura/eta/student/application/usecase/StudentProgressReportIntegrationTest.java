package com.hydroyura.eta.student.application.usecase;

import com.hydroyura.eta.PostgresIntegrationTestBase;
import com.hydroyura.eta.dictionary.api.dictionary.DictionaryStats;
import com.hydroyura.eta.student.api.lesson.LessonId;
import com.hydroyura.eta.student.api.student.CefrLevel;
import com.hydroyura.eta.student.api.student.FindStudentProgress;
import com.hydroyura.eta.student.api.student.FindStudentProgressQuery;
import com.hydroyura.eta.student.api.student.ProgressLessonSummary;
import com.hydroyura.eta.student.api.student.StudentId;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Интеграционные проверки read-модели отчёта о прогрессе ученика (issue #104, test-plan §3.9).
 */
class StudentProgressReportIntegrationTest extends PostgresIntegrationTestBase {

    private static final Instant FROM = Instant.parse("2026-01-10T00:00:00Z");

    private static final Instant TO = Instant.parse("2026-01-17T00:00:00Z");

    private static final UUID LESSON_BEFORE = UUID.fromString("00000000-0000-0000-0000-000000000101");

    private static final UUID LESSON_INSIDE = UUID.fromString("00000000-0000-0000-0000-000000000102");

    private static final UUID LESSON_ACTIVE = UUID.fromString("00000000-0000-0000-0000-000000000103");

    private static final UUID LESSON_TIE_LOW = UUID.fromString("00000000-0000-0000-0000-000000000104");

    private static final UUID LESSON_TIE_HIGH = UUID.fromString("00000000-0000-0000-0000-000000000105");

    @Autowired
    private FindStudentProgress findStudentProgress;

    @Test
    void reportShouldContainEndedLessonsInPeriodWithDeterministicOrderAndWordCounts() {
        var dictionaryId = seedDictionary("Dict");
        var foreignDictionaryId = seedDictionary("Foreign");
        var studentId = seedStudent(dictionaryId, "Анна", "B1", false);

        var wordA = seedWord(dictionaryId, "alpha", "альфа", 3, 3, FROM.minusSeconds(3600));
        var wordB = seedWord(dictionaryId, "beta", "бета", 3, 0, FROM);
        var wordC = seedWord(dictionaryId, "gamma", "гамма", 3, 1, FROM.plusSeconds(3600));
        var foreign = seedWord(foreignDictionaryId, "foreign", "чужое", 3, 3, FROM);
        var broken = UUID.randomUUID();

        seedEvent(wordA, "LEARNED", FROM.plusSeconds(600));
        seedEvent(wordB, "LEARNED", FROM.plusSeconds(1200));
        seedEvent(wordB, "NEW", FROM.plusSeconds(1800));
        seedEvent(wordC, "NEW", FROM.plusSeconds(60));
        seedEvent(wordC, "IN_PROGRESS", FROM.minusSeconds(600));

        seedLesson(LESSON_BEFORE, studentId, "ENDED", FROM.minusSeconds(7200), FROM.minusSeconds(5400));
        seedLessonWord(LESSON_BEFORE, wordA, 0);

        seedLesson(LESSON_INSIDE, studentId, "ENDED", FROM.plusSeconds(3600), FROM.plusSeconds(3600 + 45 * 60));
        seedLessonWord(LESSON_INSIDE, wordA, 0);
        seedLessonWord(LESSON_INSIDE, broken, 1);
        seedLessonWord(LESSON_INSIDE, foreign, 2);

        seedLesson(LESSON_ACTIVE, studentId, "ACTIVE", FROM.plusSeconds(60), null);
        seedLessonWord(LESSON_ACTIVE, wordA, 0);

        seedLesson(LESSON_TIE_LOW, studentId, "ENDED", FROM.plusSeconds(7200), null);
        seedLessonWord(LESSON_TIE_LOW, wordC, 0);
        seedLessonWord(LESSON_TIE_LOW, wordA, 1);

        seedLesson(LESSON_TIE_HIGH, studentId, "ENDED", FROM.plusSeconds(7200),
                FROM.plusSeconds(7200 - 60));
        seedLessonWord(LESSON_TIE_HIGH, wordB, 0);

        var report = findStudentProgress.findReport(
                new FindStudentProgressQuery(studentId, Optional.of(FROM), TO)).orElseThrow();

        assertThat(report.studentName()).isEqualTo("Анна");
        assertThat(report.level()).isEqualTo(CefrLevel.B1);
        assertThat(report.from()).contains(FROM);
        assertThat(report.to()).isEqualTo(TO);
        assertThat(report.dynamics().totalWords()).isEqualTo(3);
        assertThat(report.dynamics().addedInPeriod()).isEqualTo(2);
        assertThat(report.dynamics().learnedInPeriod()).isEqualTo(2);
        assertThat(report.dynamics().current()).isEqualTo(new DictionaryStats(3, 1, 1, 1));
        assertThat(report.learnedWords()).extracting(word -> word.value())
                .containsExactly("alpha", "beta");
        assertThat(report.learnedWords().get(0).translations()).containsExactly("альфа");

        assertThat(report.lessons()).extracting(ProgressLessonSummary::lessonId)
                .containsExactly(new LessonId(LESSON_TIE_HIGH), new LessonId(LESSON_TIE_LOW),
                        new LessonId(LESSON_INSIDE));
        var inside = report.lessons().get(2);
        assertThat(inside.durationMinutes()).isEqualTo(45);
        assertThat(inside.wordCount()).isEqualTo(1);
        assertThat(inside.words()).extracting(word -> word.value()).containsExactly("alpha");
        var tieLow = report.lessons().get(1);
        assertThat(tieLow.durationMinutes()).isZero();
        assertThat(tieLow.words()).extracting(word -> word.value()).containsExactly("gamma", "alpha");
        var tieHigh = report.lessons().get(0);
        assertThat(tieHigh.durationMinutes()).isZero();
        assertThat(tieHigh.wordCount()).isEqualTo(1);
        assertThat(tieHigh.words()).extracting(word -> word.value()).containsExactly("beta");
    }

    @Test
    void allTimeShouldHaveZeroStartSliceAndIncludeAllEndedLessons() {
        var dictionaryId = seedDictionary("Dict");
        var studentId = seedStudent(dictionaryId, "Анна", "A2", false);
        var word = seedWord(dictionaryId, "alpha", "альфа", 3, 3, FROM.minusSeconds(86400));
        seedEvent(word, "LEARNED", FROM.minusSeconds(3600));
        seedLesson(LESSON_BEFORE, studentId, "ENDED", FROM.minusSeconds(7200), FROM.minusSeconds(5400));
        seedLessonWord(LESSON_BEFORE, word, 0);
        seedLesson(LESSON_INSIDE, studentId, "ENDED", FROM.plusSeconds(3600), FROM.plusSeconds(5400));
        seedLessonWord(LESSON_INSIDE, word, 0);

        var report = findStudentProgress.findReport(
                new FindStudentProgressQuery(studentId, Optional.empty(), TO)).orElseThrow();

        assertThat(report.dynamics().atStart()).isEqualTo(new DictionaryStats(0, 0, 0, 0));
        assertThat(report.dynamics().addedInPeriod()).isEqualTo(1);
        assertThat(report.dynamics().learnedInPeriod()).isEqualTo(1);
        assertThat(report.lessons()).hasSize(2);
        assertThat(report.learnedWords()).hasSize(1);
    }

    @Test
    void emptyPeriodAndStudentWithoutWordsShouldReturnZerosWithoutErrors() {
        var dictionaryId = seedDictionary("Empty");
        var studentId = seedStudent(dictionaryId, "Пустая", "A1", false);

        var report = findStudentProgress.findReport(
                new FindStudentProgressQuery(studentId, Optional.of(FROM), TO)).orElseThrow();

        assertThat(report.dynamics().totalWords()).isZero();
        assertThat(report.dynamics().addedInPeriod()).isZero();
        assertThat(report.dynamics().learnedInPeriod()).isZero();
        assertThat(report.dynamics().current()).isEqualTo(new DictionaryStats(0, 0, 0, 0));
        assertThat(report.dynamics().atStart()).isEqualTo(new DictionaryStats(0, 0, 0, 0));
        assertThat(report.learnedWords()).isEmpty();
        assertThat(report.lessons()).isEmpty();
    }

    @Test
    void deletedOrUnknownStudentShouldReturnEmpty() {
        var dictionaryId = seedDictionary("Dict");
        var deletedId = seedStudent(dictionaryId, "Удалённая", "B1", true);
        seedLesson(LESSON_INSIDE, deletedId, "ENDED", FROM.plusSeconds(60), FROM.plusSeconds(3600));

        assertThat(findStudentProgress.findReport(
                new FindStudentProgressQuery(deletedId, Optional.of(FROM), TO))).isEmpty();
        assertThat(findStudentProgress.findLesson(deletedId, new LessonId(LESSON_INSIDE))).isEmpty();
        assertThat(findStudentProgress.findReport(
                new FindStudentProgressQuery(StudentId.generate(), Optional.of(FROM), TO))).isEmpty();
    }

    @Test
    void findLessonShouldReturnEndedLessonOfStudentInPositionOrderAndSkipBrokenLinks() {
        var dictionaryId = seedDictionary("Dict");
        var studentId = seedStudent(dictionaryId, "Анна", "B1", false);
        var otherStudentId = seedStudent(dictionaryId, "Борис", "B1", false);
        var zebra = seedWord(dictionaryId, "zebra", "зебра", 3, 0, FROM);
        var apple = seedWord(dictionaryId, "apple", "яблоко", 2, 0, FROM);
        var broken = UUID.randomUUID();

        seedLesson(LESSON_INSIDE, studentId, "ENDED", FROM.plusSeconds(60), FROM.plusSeconds(60 + 30 * 60));
        seedLessonWord(LESSON_INSIDE, zebra, 0);
        seedLessonWord(LESSON_INSIDE, broken, 1);
        seedLessonWord(LESSON_INSIDE, apple, 2);
        seedLesson(LESSON_ACTIVE, studentId, "ACTIVE", FROM.plusSeconds(120), null);
        seedLessonWord(LESSON_ACTIVE, apple, 0);
        seedLesson(LESSON_TIE_LOW, otherStudentId, "ENDED", FROM.plusSeconds(60), FROM.plusSeconds(3600));
        seedLessonWord(LESSON_TIE_LOW, apple, 0);

        var details = findStudentProgress.findLesson(studentId, new LessonId(LESSON_INSIDE)).orElseThrow();

        assertThat(details.lessonId()).isEqualTo(new LessonId(LESSON_INSIDE));
        assertThat(details.durationMinutes()).isEqualTo(30);
        assertThat(details.words()).extracting(word -> word.value()).containsExactly("zebra", "apple");
        assertThat(details.words().get(0).translations()).containsExactly("зебра");

        assertThat(findStudentProgress.findLesson(studentId, new LessonId(LESSON_ACTIVE))).isEmpty();
        assertThat(findStudentProgress.findLesson(studentId, new LessonId(LESSON_TIE_LOW))).isEmpty();
        assertThat(findStudentProgress.findLesson(studentId, new LessonId(UUID.randomUUID()))).isEmpty();
        assertThat(findStudentProgress.findLesson(StudentId.generate(), new LessonId(LESSON_INSIDE))).isEmpty();
    }

    private UUID seedDictionary(String name) {
        var id = UUID.randomUUID();
        jdbcTemplate.update("INSERT INTO dictionary (id, name, version) VALUES (?, ?, 0)", id, name);
        return id;
    }

    private StudentId seedStudent(UUID dictionaryId, String name, String level, boolean deleted) {
        var id = UUID.randomUUID();
        jdbcTemplate.update("""
                INSERT INTO student (id, dictionary_id, name, cefr_level, deleted, version)
                VALUES (?, ?, ?, ?, ?, 0)
                """, id, dictionaryId, name, level, deleted);
        return new StudentId(id);
    }

    private UUID seedWord(UUID dictionaryId, String value, String translation, int target, int current,
            Instant createdAt) {
        var id = UUID.randomUUID();
        jdbcTemplate.update("""
                INSERT INTO word_info (id, dictionary_id, word_value, part_of_speech, target_repetitions,
                        current_repetitions, reset_count, created_at, next_review_at)
                VALUES (?, ?, ?, 'NOUN', ?, ?, 0, ?, (CURRENT_TIMESTAMP AT TIME ZONE 'UTC')::date)
                """, id, dictionaryId, value, target, current, timestamptz(createdAt));
        var position = 0;
        for (var part : translation.split(",")) {
            jdbcTemplate.update(
                    "INSERT INTO word_info_translation (word_info_id, translation, position) VALUES (?, ?, ?)",
                    id, part, position++);
        }
        return id;
    }

    private void seedEvent(UUID wordId, String status, Instant occurredAt) {
        jdbcTemplate.update(
                "INSERT INTO word_info_status_event (word_info_id, status, occurred_at) VALUES (?, ?, ?)",
                wordId, status, timestamptz(occurredAt));
    }

    private void seedLesson(UUID lessonId, StudentId studentId, String status, Instant startedAt, Instant endedAt) {
        jdbcTemplate.update("""
                INSERT INTO lesson (id, student_id, name, status, started_at, ended_at, version)
                VALUES (?, ?, 'Lesson', ?, ?, ?, 0)
                """, lessonId, studentId.value(), status, timestamptz(startedAt),
                endedAt == null ? null : timestamptz(endedAt));
    }

    private void seedLessonWord(UUID lessonId, UUID wordId, int position) {
        jdbcTemplate.update(
                "INSERT INTO lesson_word_info (lesson_id, word_info_id, position) VALUES (?, ?, ?)",
                lessonId, wordId, position);
    }

    private static OffsetDateTime timestamptz(Instant instant) {
        return OffsetDateTime.ofInstant(instant, ZoneOffset.UTC);
    }
}
