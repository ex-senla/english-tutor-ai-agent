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
import java.util.List;
import java.util.Set;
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
        var lesson = newLesson();
        lesson.addWord(WordInfoId.generate());
        lesson.addWord(WordInfoId.generate());
        lessonRepository.save(lesson);

        var before = lessonWords(lesson.getId());

        clearStatistics();
        var loaded = lessonRepository.findById(lesson.getId()).orElseThrow();
        loaded.end();
        lessonRepository.save(loaded);

        assertThat(statistics().getCollectionRecreateCount()).isZero();
        assertThat(lessonWords(lesson.getId())).containsExactlyInAnyOrderElementsOf(before);
    }

    @Test
    void addingWordShouldInsertExactlyOneRow() {
        var lesson = newLesson();
        lesson.addWord(WordInfoId.generate());
        lessonRepository.save(lesson);

        var before = lessonWords(lesson.getId());
        var newWord = WordInfoId.generate();

        clearStatistics();
        var loaded = lessonRepository.findById(lesson.getId()).orElseThrow();
        loaded.addWord(newWord);
        lessonRepository.save(loaded);

        assertThat(statistics().getCollectionRecreateCount()).isZero();
        assertThat(lessonWords(lesson.getId())).hasSize(before.size() + 1).contains(newWord.value());
    }

    @Test
    void removingWordShouldDeleteExactlyOneRow() {
        var wordA = WordInfoId.generate();
        var wordB = WordInfoId.generate();
        var lesson = newLesson();
        lesson.addWord(wordA);
        lesson.addWord(wordB);
        lessonRepository.save(lesson);

        var loaded = lessonRepository.findById(lesson.getId()).orElseThrow();
        var fewer = Lesson.restore(loaded.getId(), loaded.getStudentId(), loaded.getName(), Set.of(wordA),
                loaded.getStatus(), loaded.getStartedAt(), loaded.getEndedAt());
        lessonRepository.save(fewer);

        assertThat(lessonWords(lesson.getId())).containsExactly(wordA.value());
    }

    private List<UUID> lessonWords(LessonId lessonId) {
        return jdbcTemplate.queryForList(
                "SELECT word_info_id FROM lesson_word_info WHERE lesson_id = ? ORDER BY word_info_id",
                UUID.class, lessonId.value());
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
