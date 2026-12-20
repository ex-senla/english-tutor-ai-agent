package com.hydroyura.eta.student.infrastructure.persistence;

import com.hydroyura.eta.PostgresIntegrationTestBase;
import com.hydroyura.eta.dictionary.api.dictionary.DictionaryId;
import com.hydroyura.eta.dictionary.api.word.WordInfoId;
import com.hydroyura.eta.student.api.lesson.EndLesson;
import com.hydroyura.eta.student.api.lesson.EndLessonCommand;
import com.hydroyura.eta.student.api.lesson.LessonId;
import com.hydroyura.eta.student.api.lesson.StartLesson;
import com.hydroyura.eta.student.api.lesson.StartLessonCommand;
import com.hydroyura.eta.student.api.student.CefrLevel;
import com.hydroyura.eta.student.api.student.StudentId;
import com.hydroyura.eta.student.domain.student.Lesson;
import com.hydroyura.eta.student.domain.student.LessonRepository;
import com.hydroyura.eta.student.domain.student.LessonStatus;
import com.hydroyura.eta.student.domain.student.Student;
import com.hydroyura.eta.student.domain.student.StudentRepository;
import java.sql.SQLException;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class StudentLessonPersistenceRoundTripTest extends PostgresIntegrationTestBase {

    @Autowired
    private StudentRepository studentRepository;

    @Autowired
    private LessonRepository lessonRepository;

    @Autowired
    private StartLesson startLesson;

    @Autowired
    private EndLesson endLesson;

    @Test
    void shouldRoundTripStudentIncludingDeletedFlag() {
        var student = Student.create(StudentId.generate(), DictionaryId.generate(), "Иван", CefrLevel.B2);
        studentRepository.save(student);

        var loaded = studentRepository.findById(student.getId()).orElseThrow();
        assertThat(loaded.getName()).isEqualTo("Иван");
        assertThat(loaded.getLevel()).isEqualTo(CefrLevel.B2);
        assertThat(loaded.getDictionaryId()).isEqualTo(student.getDictionaryId());
        assertThat(loaded.isDeleted()).isFalse();

        loaded.markDeleted();
        studentRepository.save(loaded);

        assertThat(studentRepository.findById(student.getId())).isEmpty();

        var deleted = studentRepository.findByIdIncludingDeleted(student.getId()).orElseThrow();
        assertThat(deleted.isDeleted()).isTrue();
    }

    @Test
    void shouldRoundTripLessonWithWordsInAdditionOrder() {
        var studentId = StudentId.generate();
        studentRepository.save(Student.create(studentId, DictionaryId.generate(), "Иван", CefrLevel.A2));
        var wordA = WordInfoId.generate();
        var wordB = WordInfoId.generate();
        var wordC = WordInfoId.generate();

        var lesson = Lesson.start(LessonId.generate(), studentId, "Lesson 1");
        lesson.addWord(wordA);
        lesson.addWord(wordB);
        lesson.addWord(wordC);
        lessonRepository.save(lesson);

        clearSession();
        var active = lessonRepository.findActiveByStudentId(studentId).orElseThrow();
        assertThat(active.getId()).isEqualTo(lesson.getId());
        assertThat(active.getWordInfoIds()).containsExactly(wordA, wordB, wordC);
        assertThat(orderedWordIds(lesson.getId())).containsExactly(wordA.value(), wordB.value(), wordC.value());
        assertThat(orderedPositions(lesson.getId())).containsExactly(0, 1, 2);

        active.end();
        lessonRepository.save(active);

        clearSession();
        var ended = lessonRepository.findById(lesson.getId()).orElseThrow();
        assertThat(ended.getStatus()).isEqualTo(LessonStatus.ENDED);
        assertThat(ended.getEndedAt()).isNotNull();
        assertThat(ended.getStartedAt()).isEqualTo(active.getStartedAt());
        assertThat(ended.getWordInfoIds()).containsExactly(wordA, wordB, wordC);

        assertThat(lessonRepository.findActiveByStudentId(studentId)).isEmpty();
    }

    @Test
    void shouldReadWordsInPositionOrderEvenWhenRowsWereReordered() {
        var studentId = StudentId.generate();
        studentRepository.save(Student.create(studentId, DictionaryId.generate(), "Иван", CefrLevel.A2));
        var wordA = WordInfoId.generate();
        var wordB = WordInfoId.generate();
        var wordC = WordInfoId.generate();
        var lesson = Lesson.start(LessonId.generate(), studentId, "Lesson 1");
        lesson.addWord(wordA);
        lesson.addWord(wordB);
        lesson.addWord(wordC);
        lessonRepository.save(lesson);

        updatePosition(lesson.getId(), wordA, 0);
        updatePosition(lesson.getId(), wordB, 2);
        updatePosition(lesson.getId(), wordC, 1);

        clearSession();
        assertThat(lessonRepository.findById(lesson.getId()).orElseThrow().getWordInfoIds())
                .containsExactly(wordA, wordC, wordB);

        clearSession();
        assertThat(lessonRepository.findActiveByStudentId(studentId).orElseThrow().getWordInfoIds())
                .containsExactly(wordA, wordC, wordB);
    }

    @Test
    void endLessonResultOrderShouldMatchDatabasePositionOrder() {
        var studentId = StudentId.generate();
        studentRepository.save(Student.create(studentId, DictionaryId.generate(), "Иван", CefrLevel.A2));
        var wordZebra = WordInfoId.generate();
        var wordApple = WordInfoId.generate();
        var wordBook = WordInfoId.generate();
        var lesson = Lesson.start(LessonId.generate(), studentId, "Lesson 1");
        lesson.addWord(wordZebra);
        lesson.addWord(wordApple);
        lesson.addWord(wordBook);
        lessonRepository.save(lesson);

        clearSession();
        var result = endLesson.execute(new EndLessonCommand(lesson.getId()));

        assertThat(result.wordInfoIds()).containsExactly(wordZebra, wordApple, wordBook);
        assertThat(result.wordInfoIds().stream().map(WordInfoId::value).toList())
                .isEqualTo(orderedWordIds(lesson.getId()));
    }

    @Test
    void shouldRejectDuplicateLessonWordInsertByPrimaryKey() {
        var studentId = StudentId.generate();
        studentRepository.save(Student.create(studentId, DictionaryId.generate(), "Иван", CefrLevel.A2));
        var wordA = WordInfoId.generate();
        var lesson = Lesson.start(LessonId.generate(), studentId, "Lesson 1");
        lesson.addWord(wordA);
        lessonRepository.save(lesson);

        assertThatThrownBy(() -> jdbcTemplate.update(
                "INSERT INTO lesson_word_info (lesson_id, word_info_id, position) VALUES (?, ?, ?)",
                lesson.getId().value(), wordA.value(), 1))
                .isInstanceOf(DataIntegrityViolationException.class)
                .satisfies(e -> assertThat(sqlState(e)).isEqualTo("23505"));
    }

    @Test
    void shouldPersistNewLessonCreatedByStartLessonUseCaseAndThenAddedWords() {
        var student = Student.create(StudentId.generate(), DictionaryId.generate(), "Иван", CefrLevel.A2);
        studentRepository.save(student);

        var lessonId = startLesson.execute(new StartLessonCommand(student.getId(), "Lesson 1"));

        clearSession();
        var created = lessonRepository.findActiveByStudentId(student.getId()).orElseThrow();
        assertThat(created.getId()).isEqualTo(lessonId);
        assertThat(created.getWordInfoIds()).isEmpty();

        var wordA = WordInfoId.generate();
        var wordB = WordInfoId.generate();
        created.addWord(wordA);
        created.addWord(wordB);
        lessonRepository.save(created);

        clearSession();
        assertThat(lessonRepository.findById(lessonId).orElseThrow().getWordInfoIds())
                .containsExactly(wordA, wordB);
        assertThat(orderedWordIds(lessonId)).containsExactly(wordA.value(), wordB.value());
        assertThat(orderedPositions(lessonId)).containsExactly(0, 1);
    }

    private void updatePosition(LessonId lessonId, WordInfoId wordId, int position) {
        var updated = jdbcTemplate.update(
                "UPDATE lesson_word_info SET position = ? WHERE lesson_id = ? AND word_info_id = ?",
                position, lessonId.value(), wordId.value());
        assertThat(updated).isEqualTo(1);
    }

    private List<UUID> orderedWordIds(LessonId lessonId) {
        return jdbcTemplate.queryForList(
                "SELECT word_info_id FROM lesson_word_info WHERE lesson_id = ? ORDER BY position",
                UUID.class, lessonId.value());
    }

    private List<Integer> orderedPositions(LessonId lessonId) {
        return jdbcTemplate.queryForList(
                "SELECT position FROM lesson_word_info WHERE lesson_id = ? ORDER BY position",
                Integer.class, lessonId.value());
    }

    private static String sqlState(Throwable throwable) {
        for (var current = throwable; current != null; current = current.getCause()) {
            if (current instanceof SQLException sql && sql.getSQLState() != null) {
                return sql.getSQLState();
            }
        }
        return null;
    }
}
