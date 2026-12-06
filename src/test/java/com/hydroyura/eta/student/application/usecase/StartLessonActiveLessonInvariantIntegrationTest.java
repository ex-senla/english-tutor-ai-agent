package com.hydroyura.eta.student.application.usecase;

import com.hydroyura.eta.PostgresIntegrationTestBase;
import com.hydroyura.eta.dictionary.api.dictionary.DictionaryId;
import com.hydroyura.eta.student.api.lesson.ActiveLessonAlreadyExistsException;
import com.hydroyura.eta.student.api.lesson.LessonId;
import com.hydroyura.eta.student.api.lesson.StartLesson;
import com.hydroyura.eta.student.api.lesson.StartLessonCommand;
import com.hydroyura.eta.student.api.student.CefrLevel;
import com.hydroyura.eta.student.api.student.StudentId;
import com.hydroyura.eta.student.domain.student.Lesson;
import com.hydroyura.eta.student.domain.student.LessonRepository;
import com.hydroyura.eta.student.domain.student.Student;
import com.hydroyura.eta.student.domain.student.StudentRepository;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class StartLessonActiveLessonInvariantIntegrationTest extends PostgresIntegrationTestBase {

    @Autowired
    private StudentRepository studentRepository;

    @Autowired
    private LessonRepository lessonRepository;

    @Autowired
    private StartLesson startLesson;

    @Test
    void shouldRejectSecondSequentialStartWhenActiveLessonExists() {
        var student = saveStudent();
        var cmd = new StartLessonCommand(student.getId(), "Lesson 1");

        startLesson.execute(cmd);
        assertThat(activeLessonCount(student.getId())).isEqualTo(1);

        assertThatThrownBy(() -> startLesson.execute(cmd))
                .isInstanceOf(ActiveLessonAlreadyExistsException.class);

        assertThat(activeLessonCount(student.getId())).isEqualTo(1);
    }

    @Test
    void shouldStartNewLessonAfterPreviousEnded() {
        var student = saveStudent();

        var ended = Lesson.start(LessonId.generate(), student.getId(), "Ended");
        ended.end();
        lessonRepository.save(ended);

        startLesson.execute(new StartLessonCommand(student.getId(), "Lesson 2"));

        assertThat(activeLessonCount(student.getId())).isEqualTo(1);
    }

    @Test
    void concurrentStartsShouldProduceExactlyOneActiveLesson() throws Exception {
        var student = saveStudent();
        var cmd = new StartLessonCommand(student.getId(), "Lesson");

        var success = new AtomicInteger();
        var failure = new AtomicInteger();

        var executor = Executors.newFixedThreadPool(2);
        try {
            var start = new CountDownLatch(1);
            Callable<Void> task = () -> {
                start.await();
                try {
                    startLesson.execute(cmd);
                    success.incrementAndGet();
                } catch (Exception e) {
                    failure.incrementAndGet();
                }
                return null;
            };

            var first = executor.submit(task);
            var second = executor.submit(task);
            start.countDown();
            first.get(20, TimeUnit.SECONDS);
            second.get(20, TimeUnit.SECONDS);
        } finally {
            executor.shutdownNow();
        }

        assertThat(success.get()).isEqualTo(1);
        assertThat(failure.get()).isEqualTo(1);
        assertThat(activeLessonCount(student.getId())).isEqualTo(1);
    }

    @Test
    void shouldRejectDirectInsertOfSecondActiveLesson() {
        var student = saveStudent();
        lessonRepository.save(Lesson.start(LessonId.generate(), student.getId(), "Lesson 1"));

        assertThatThrownBy(() -> jdbcTemplate.update(
                "INSERT INTO lesson (id, student_id, name, status, started_at, version) "
                        + "VALUES (?::uuid, ?::uuid, ?, 'ACTIVE', now(), 0)",
                UUID.randomUUID(), student.getId().value(), "Lesson 2"))
                .isInstanceOf(DataIntegrityViolationException.class);

        assertThat(activeLessonCount(student.getId())).isEqualTo(1);
    }

    private Student saveStudent() {
        var student = Student.create(StudentId.generate(), DictionaryId.generate(), "Иван", CefrLevel.A2);
        studentRepository.save(student);
        return student;
    }

    private int activeLessonCount(StudentId studentId) {
        return jdbcTemplate.queryForObject(
                "SELECT count(*) FROM lesson WHERE student_id = ? AND status = 'ACTIVE'",
                Integer.class, studentId.value());
    }
}
