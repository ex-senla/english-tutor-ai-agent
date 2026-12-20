package com.hydroyura.eta.student.infrastructure.persistence;

import com.hydroyura.eta.PostgresIntegrationTestBase;
import com.hydroyura.eta.dictionary.api.dictionary.DictionaryId;
import com.hydroyura.eta.dictionary.api.word.WordInfoId;
import com.hydroyura.eta.student.api.lesson.AddWordToLesson;
import com.hydroyura.eta.student.api.lesson.AddWordToLessonCommand;
import com.hydroyura.eta.student.api.lesson.LessonId;
import com.hydroyura.eta.student.api.student.CefrLevel;
import com.hydroyura.eta.student.api.student.StudentId;
import com.hydroyura.eta.student.domain.student.Lesson;
import com.hydroyura.eta.student.domain.student.LessonRepository;
import com.hydroyura.eta.student.domain.student.Student;
import com.hydroyura.eta.student.domain.student.StudentRepository;
import com.hydroyura.eta.testsupport.SqlStatementRecorder;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.DefaultTransactionDefinition;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class StudentLessonOptimisticLockingIntegrationTest extends PostgresIntegrationTestBase {

    @Autowired
    private StudentRepository studentRepository;

    @Autowired
    private LessonRepository lessonRepository;

    @Autowired
    private AddWordToLesson addWordToLesson;

    @Test
    void shouldIncrementStudentVersionByOneOnUpdate() {
        var student = Student.create(StudentId.generate(), DictionaryId.generate(), "Иван", CefrLevel.A2);
        studentRepository.save(student);

        var before = version("student", student.getId().value());

        var loaded = studentRepository.findById(student.getId()).orElseThrow();
        loaded.changeLevel(CefrLevel.B2);
        studentRepository.save(loaded);

        var after = version("student", student.getId().value());
        assertThat(after).isEqualTo(before + 1);
    }

    @Test
    void shouldIncrementLessonVersionByOneOnUpdate() {
        var lesson = newLesson();
        lessonRepository.save(lesson);

        var before = version("lesson", lesson.getId().value());

        var loaded = lessonRepository.findById(lesson.getId()).orElseThrow();
        loaded.addWord(WordInfoId.generate());
        lessonRepository.save(loaded);

        var after = version("lesson", lesson.getId().value());
        assertThat(after).isEqualTo(before + 1);
    }

    @Test
    void shouldIncrementLessonVersionByOneOnEnd() {
        var lesson = newLesson();
        lesson.addWord(WordInfoId.generate());
        lessonRepository.save(lesson);

        var before = version("lesson", lesson.getId().value());

        var loaded = lessonRepository.findById(lesson.getId()).orElseThrow();
        loaded.end();
        lessonRepository.save(loaded);

        var after = version("lesson", lesson.getId().value());
        assertThat(after).isEqualTo(before + 1);
    }

    @Test
    void shouldIncrementLessonVersionByOneOnUnchangedSave() {
        var lesson = newLesson();
        lessonRepository.save(lesson);

        var before = version("lesson", lesson.getId().value());

        var loaded = lessonRepository.findById(lesson.getId()).orElseThrow();
        lessonRepository.save(loaded);

        var after = version("lesson", lesson.getId().value());
        assertThat(after).isEqualTo(before + 1);
    }

    @Test
    void concurrentLessonWordAddsShouldNotLoseUpdates() throws Exception {
        var lesson = newLesson();
        lessonRepository.save(lesson);
        var wordA = WordInfoId.generate();
        var wordB = WordInfoId.generate();

        var executor = Executors.newFixedThreadPool(2);
        try {
            var start = new CountDownLatch(1);
            Callable<Void> addA = () -> {
                start.await();
                addWordToLesson.execute(new AddWordToLessonCommand(lesson.getId(), wordA));
                return null;
            };
            Callable<Void> addB = () -> {
                start.await();
                addWordToLesson.execute(new AddWordToLessonCommand(lesson.getId(), wordB));
                return null;
            };

            var first = executor.submit(addA);
            var second = executor.submit(addB);
            start.countDown();
            first.get(20, TimeUnit.SECONDS);
            second.get(20, TimeUnit.SECONDS);
        } finally {
            executor.shutdownNow();
        }

        var wordIds = jdbcTemplate.queryForList(
                "SELECT word_info_id FROM lesson_word_info WHERE lesson_id = ?", UUID.class, lesson.getId().value());
        assertThat(wordIds).containsExactlyInAnyOrder(wordA.value(), wordB.value());
        var positions = jdbcTemplate.queryForList(
                "SELECT position FROM lesson_word_info WHERE lesson_id = ? ORDER BY position",
                Integer.class, lesson.getId().value());
        assertThat(positions).containsExactly(0, 1);
    }

    @Test
    void concurrentStudentModificationShouldBeDetected() {
        var student = Student.create(StudentId.generate(), DictionaryId.generate(), "Иван", CefrLevel.A2);
        studentRepository.save(student);

        var definition = new DefaultTransactionDefinition();
        definition.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);

        var statusA = transactionManager.getTransaction(definition);
        var snapshotA = studentRepository.findById(student.getId()).orElseThrow();
        snapshotA.changeLevel(CefrLevel.B1);
        studentRepository.save(snapshotA);

        var statusB = transactionManager.getTransaction(definition);
        var snapshotB = studentRepository.findById(student.getId()).orElseThrow();
        snapshotB.changeLevel(CefrLevel.C1);
        studentRepository.save(snapshotB);
        transactionManager.commit(statusB);

        assertThatThrownBy(() -> transactionManager.commit(statusA))
                .isInstanceOf(OptimisticLockingFailureException.class);
    }

    @Test
    void unchangedSaveShouldNotRecreateLessonWords() {
        var wordA = WordInfoId.generate();
        var wordB = WordInfoId.generate();
        var lesson = newLesson();
        lesson.addWord(wordA);
        lesson.addWord(wordB);
        lessonRepository.save(lesson);
        var before = positionsByWord(lesson.getId());

        clearStatistics();
        var loaded = lessonRepository.findById(lesson.getId()).orElseThrow();
        SqlStatementRecorder.start();
        try {
            loaded.end();
            lessonRepository.save(loaded);
        } finally {
            SqlStatementRecorder.stop();
        }

        assertThat(SqlStatementRecorder.dmlOn("lesson_word_info")).isEmpty();
        assertThat(statistics().getCollectionRecreateCount()).isZero();
        var after = positionsByWord(lesson.getId());
        assertThat(after).isEqualTo(before);
        assertThat(after.keySet()).containsExactly(wordA.value(), wordB.value());
    }

    @Test
    void addingWordShouldInsertExactlyOneRow() {
        var wordA = WordInfoId.generate();
        var wordB = WordInfoId.generate();
        var lesson = newLesson();
        lesson.addWord(wordA);
        lesson.addWord(wordB);
        lessonRepository.save(lesson);
        var before = positionsByWord(lesson.getId());
        var newWord = WordInfoId.generate();

        clearStatistics();
        var loaded = lessonRepository.findById(lesson.getId()).orElseThrow();
        SqlStatementRecorder.start();
        try {
            loaded.addWord(newWord);
            lessonRepository.save(loaded);
        } finally {
            SqlStatementRecorder.stop();
        }

        var dml = SqlStatementRecorder.dmlOn("lesson_word_info");
        assertThat(dml).hasSize(1);
        assertThat(dml.get(0)).startsWith("insert into lesson_word_info");
        assertThat(statistics().getCollectionRecreateCount()).isZero();
        var after = positionsByWord(lesson.getId());
        assertThat(after.keySet()).containsExactly(wordA.value(), wordB.value(), newWord.value());
        assertThat(after).containsEntry(wordA.value(), 0)
                .containsEntry(wordB.value(), 1)
                .containsEntry(newWord.value(), 2);
        assertThat(before).containsEntry(wordA.value(), 0).containsEntry(wordB.value(), 1);

        clearSession();
        assertThat(lessonRepository.findById(lesson.getId()).orElseThrow().getWordInfoIds())
                .containsExactly(wordA, wordB, newWord);
    }

    @Test
    void removingWordFromMiddleShouldDeleteExactlyOneRowAndShiftPositions() {
        var wordA = WordInfoId.generate();
        var wordB = WordInfoId.generate();
        var wordC = WordInfoId.generate();
        var lesson = newLesson();
        lesson.addWord(wordA);
        lesson.addWord(wordB);
        lesson.addWord(wordC);
        lessonRepository.save(lesson);
        var before = positionsByWord(lesson.getId());

        clearStatistics();
        var loaded = lessonRepository.findById(lesson.getId()).orElseThrow();
        SqlStatementRecorder.start();
        try {
            var fewer = Lesson.restore(loaded.getId(), loaded.getStudentId(), loaded.getName(),
                    List.of(wordA, wordC), loaded.getStatus(), loaded.getStartedAt(), loaded.getEndedAt());
            lessonRepository.save(fewer);
        } finally {
            SqlStatementRecorder.stop();
        }

        var dml = SqlStatementRecorder.dmlOn("lesson_word_info");
        var deletes = dml.stream().filter(sql -> sql.startsWith("delete from lesson_word_info")).toList();
        var inserts = dml.stream().filter(sql -> sql.startsWith("insert into lesson_word_info")).toList();
        var updates = dml.stream().filter(sql -> sql.startsWith("update lesson_word_info")).toList();
        assertThat(deletes).hasSize(1);
        assertThat(inserts).isEmpty();
        assertThat(updates).hasSize(1);
        assertThat(updates.get(0)).contains("set position=")
                .doesNotContain("set word_info_id")
                .doesNotContain("set lesson_id");
        assertThat(statistics().getCollectionRecreateCount()).isZero();

        var after = positionsByWord(lesson.getId());
        assertThat(after.keySet()).containsExactly(wordA.value(), wordC.value());
        assertThat(after).containsEntry(wordA.value(), 0).containsEntry(wordC.value(), 1);
        assertThat(before).containsEntry(wordA.value(), 0)
                .containsEntry(wordB.value(), 1)
                .containsEntry(wordC.value(), 2);

        clearSession();
        assertThat(lessonRepository.findById(lesson.getId()).orElseThrow().getWordInfoIds())
                .containsExactly(wordA, wordC);
    }

    @Test
    void reorderingWordsShouldUpdateOnlyPositions() {
        var wordA = WordInfoId.generate();
        var wordB = WordInfoId.generate();
        var lesson = newLesson();
        lesson.addWord(wordA);
        lesson.addWord(wordB);
        lessonRepository.save(lesson);
        var before = positionsByWord(lesson.getId());

        clearStatistics();
        var loaded = lessonRepository.findById(lesson.getId()).orElseThrow();
        SqlStatementRecorder.start();
        try {
            var reordered = Lesson.restore(loaded.getId(), loaded.getStudentId(), loaded.getName(),
                    List.of(wordB, wordA), loaded.getStatus(), loaded.getStartedAt(), loaded.getEndedAt());
            lessonRepository.save(reordered);
        } finally {
            SqlStatementRecorder.stop();
        }

        var dml = SqlStatementRecorder.dmlOn("lesson_word_info");
        assertThat(dml).noneMatch(sql -> sql.startsWith("insert into lesson_word_info")
                || sql.startsWith("delete from lesson_word_info"));
        assertThat(dml).hasSize(2);
        assertThat(dml).allMatch(sql -> sql.startsWith("update lesson_word_info")
                && sql.contains("set position=")
                && !sql.contains("set word_info_id")
                && !sql.contains("set lesson_id"));
        assertThat(statistics().getCollectionRecreateCount()).isZero();

        var after = positionsByWord(lesson.getId());
        assertThat(after.keySet()).containsExactly(wordB.value(), wordA.value());
        assertThat(after).containsEntry(wordB.value(), 0).containsEntry(wordA.value(), 1);
        assertThat(after.keySet()).containsExactlyInAnyOrderElementsOf(before.keySet());

        clearSession();
        assertThat(lessonRepository.findById(lesson.getId()).orElseThrow().getWordInfoIds())
                .containsExactly(wordB, wordA);
    }

    @Test
    void mixedReorderInsertAndDeleteShouldKeepPositionsAndPrimaryKeys() {
        var wordA = WordInfoId.generate();
        var wordB = WordInfoId.generate();
        var wordC = WordInfoId.generate();
        var wordD = WordInfoId.generate();
        var lesson = newLesson();
        lesson.addWord(wordA);
        lesson.addWord(wordB);
        lesson.addWord(wordC);
        lessonRepository.save(lesson);
        var before = positionsByWord(lesson.getId());

        clearStatistics();
        var loaded = lessonRepository.findById(lesson.getId()).orElseThrow();
        SqlStatementRecorder.start();
        try {
            var changed = Lesson.restore(loaded.getId(), loaded.getStudentId(), loaded.getName(),
                    List.of(wordC, wordA, wordD), loaded.getStatus(), loaded.getStartedAt(), loaded.getEndedAt());
            lessonRepository.save(changed);
        } finally {
            SqlStatementRecorder.stop();
        }

        var dml = SqlStatementRecorder.dmlOn("lesson_word_info");
        var deletes = dml.stream().filter(sql -> sql.startsWith("delete from lesson_word_info")).toList();
        var inserts = dml.stream().filter(sql -> sql.startsWith("insert into lesson_word_info")).toList();
        var updates = dml.stream().filter(sql -> sql.startsWith("update lesson_word_info")).toList();
        assertThat(deletes).hasSize(1);
        assertThat(inserts).hasSize(1);
        assertThat(updates).hasSize(2);
        assertThat(updates).allMatch(sql -> sql.contains("set position=")
                && !sql.contains("set word_info_id")
                && !sql.contains("set lesson_id"));
        assertThat(statistics().getCollectionRecreateCount()).isZero();

        var after = positionsByWord(lesson.getId());
        assertThat(after.keySet()).containsExactly(wordC.value(), wordA.value(), wordD.value());
        assertThat(after).containsEntry(wordC.value(), 0)
                .containsEntry(wordA.value(), 1)
                .containsEntry(wordD.value(), 2);
        assertThat(after.keySet()).doesNotContain(wordB.value());
        assertThat(before.keySet()).contains(wordA.value(), wordB.value(), wordC.value());

        clearSession();
        assertThat(lessonRepository.findById(lesson.getId()).orElseThrow().getWordInfoIds())
                .containsExactly(wordC, wordA, wordD);
    }

    @Test
    void removingTwoWordsAndAddingOneShouldDeleteOnlyRemovedRows() {
        var wordA = WordInfoId.generate();
        var wordB = WordInfoId.generate();
        var wordC = WordInfoId.generate();
        var wordD = WordInfoId.generate();
        var lesson = newLesson();
        lesson.addWord(wordA);
        lesson.addWord(wordB);
        lesson.addWord(wordC);
        lessonRepository.save(lesson);

        clearStatistics();
        var loaded = lessonRepository.findById(lesson.getId()).orElseThrow();
        SqlStatementRecorder.start();
        try {
            var changed = Lesson.restore(loaded.getId(), loaded.getStudentId(), loaded.getName(),
                    List.of(wordA, wordD), loaded.getStatus(), loaded.getStartedAt(), loaded.getEndedAt());
            lessonRepository.save(changed);
        } finally {
            SqlStatementRecorder.stop();
        }

        var dml = SqlStatementRecorder.dmlOn("lesson_word_info");
        assertThat(dml.stream().filter(sql -> sql.startsWith("delete from lesson_word_info"))).hasSize(2);
        assertThat(dml.stream().filter(sql -> sql.startsWith("insert into lesson_word_info"))).hasSize(1);
        assertThat(dml.stream().filter(sql -> sql.startsWith("update lesson_word_info"))).isEmpty();

        var after = positionsByWord(lesson.getId());
        assertThat(after.keySet()).containsExactly(wordA.value(), wordD.value());
        assertThat(after).containsEntry(wordA.value(), 0).containsEntry(wordD.value(), 1);

        clearSession();
        assertThat(lessonRepository.findById(lesson.getId()).orElseThrow().getWordInfoIds())
                .containsExactly(wordA, wordD);
    }

    private Map<UUID, Integer> positionsByWord(LessonId lessonId) {
        var positions = new LinkedHashMap<UUID, Integer>();
        jdbcTemplate.query(
                "SELECT word_info_id, position FROM lesson_word_info WHERE lesson_id = ? ORDER BY position",
                rs -> {
                    positions.put(rs.getObject("word_info_id", UUID.class), rs.getInt("position"));
                },
                lessonId.value());
        return positions;
    }

    private Long version(String table, UUID id) {
        return jdbcTemplate.queryForObject(
                "SELECT version FROM " + table + " WHERE id = ?", Long.class, id);
    }

    private Lesson newLesson() {
        var student = Student.create(StudentId.generate(), DictionaryId.generate(), "Иван", CefrLevel.A2);
        studentRepository.save(student);
        return Lesson.start(LessonId.generate(), student.getId(), "Lesson");
    }
}
