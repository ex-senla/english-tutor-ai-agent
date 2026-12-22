package com.hydroyura.eta.teacher.infrastructure.persistence;

import com.hydroyura.eta.PostgresIntegrationTestBase;
import com.hydroyura.eta.student.api.student.CefrLevel;
import com.hydroyura.eta.student.api.student.StudentAlreadyExistsException;
import com.hydroyura.eta.student.api.student.StudentId;
import com.hydroyura.eta.teacher.api.teacher.CreateStudentWithDictionary;
import com.hydroyura.eta.teacher.api.teacher.CreateStudentWithDictionaryCommand;
import com.hydroyura.eta.teacher.api.teacher.IdentifierType;
import com.hydroyura.eta.teacher.api.teacher.TeacherId;
import com.hydroyura.eta.teacher.domain.teacher.Teacher;
import com.hydroyura.eta.teacher.domain.teacher.TeacherRepository;
import java.util.List;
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

class TeacherOptimisticLockingIntegrationTest extends PostgresIntegrationTestBase {

    @Autowired
    private TeacherRepository repository;

    @Autowired
    private CreateStudentWithDictionary createStudentWithDictionary;

    @Test
    void shouldIncrementTeacherVersionByOneOnUpdate() {
        var teacher = teacher();
        repository.save(teacher);

        var before = version(teacher.getId());

        var loaded = repository.findById(teacher.getId()).orElseThrow();
        loaded.completeOnboarding();
        repository.save(loaded);

        assertThat(version(teacher.getId())).isEqualTo(before + 1);
    }

    @Test
    void manualPlanUpdateShouldNotBumpVersionOrCauseConflictAndShouldSurviveSave() {
        var teacher = teacher();
        repository.save(teacher);
        var before = version(teacher.getId());
        var loaded = repository.findById(teacher.getId()).orElseThrow();

        jdbcTemplate.update("UPDATE teacher SET subscription_plan = 'PREMIUM' WHERE id = ?", teacher.getId().value());
        loaded.completeOnboarding();
        repository.save(loaded);

        assertThat(version(teacher.getId())).isEqualTo(before + 1);
        assertThat(jdbcTemplate.queryForObject("SELECT subscription_plan FROM teacher WHERE id = ?", String.class,
                teacher.getId().value())).isEqualTo("PREMIUM");
    }

    @Test
    void concurrentModificationShouldBeDetectedAsOptimisticLockingFailure() {
        var teacher = teacher();
        repository.save(teacher);

        var definition = new DefaultTransactionDefinition();
        definition.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);

        var statusA = transactionManager.getTransaction(definition);
        var snapshotA = repository.findById(teacher.getId()).orElseThrow();
        snapshotA.completeOnboarding();
        repository.save(snapshotA);

        var statusB = transactionManager.getTransaction(definition);
        var snapshotB = repository.findById(teacher.getId()).orElseThrow();
        snapshotB.addStudent(StudentId.generate());
        repository.save(snapshotB);
        transactionManager.commit(statusB);

        assertThatThrownBy(() -> transactionManager.commit(statusA))
                .isInstanceOf(OptimisticLockingFailureException.class);
    }

    @Test
    void concurrentSameNameStudentCreationShouldProduceExactlyOnePair() throws Exception {
        var teacher = teacher();
        repository.save(teacher);

        var executor = Executors.newFixedThreadPool(2);
        try {
            var start = new CountDownLatch(1);
            Callable<Object> create = () -> {
                start.await();
                try {
                    return createStudentWithDictionary.execute(
                            new CreateStudentWithDictionaryCommand(teacher.getId(), "Иван", "Словарь", CefrLevel.B1));
                } catch (Exception e) {
                    return e;
                }
            };

            var first = executor.submit(create);
            var second = executor.submit(create);
            start.countDown();
            var results = List.of(first.get(20, TimeUnit.SECONDS), second.get(20, TimeUnit.SECONDS));

            assertThat(results).filteredOn(r -> r instanceof StudentId).hasSize(1);
            assertThat(results).filteredOn(r -> r instanceof StudentAlreadyExistsException).hasSize(1);
        } finally {
            executor.shutdownNow();
        }

        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM dictionary", Integer.class)).isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM student", Integer.class)).isEqualTo(1);
        assertThat(repository.findById(teacher.getId()).orElseThrow().getStudentIds()).hasSize(1);
    }

    @Test
    void unchangedSaveShouldNotRecreateTeacherStudents() {
        var teacher = teacher();
        teacher.addStudent(StudentId.generate());
        teacher.addStudent(StudentId.generate());
        repository.save(teacher);

        var before = studentIds(teacher.getId());

        clearStatistics();
        var loaded = repository.findById(teacher.getId()).orElseThrow();
        loaded.completeOnboarding();
        repository.save(loaded);

        assertThat(statistics().getCollectionRecreateCount()).isZero();
        assertThat(studentIds(teacher.getId())).containsExactlyInAnyOrderElementsOf(before);
    }

    @Test
    void addingStudentShouldInsertExactlyOneRow() {
        var teacher = teacher();
        teacher.addStudent(StudentId.generate());
        repository.save(teacher);

        var before = studentIds(teacher.getId());
        var newStudent = StudentId.generate();

        clearStatistics();
        var loaded = repository.findById(teacher.getId()).orElseThrow();
        loaded.addStudent(newStudent);
        repository.save(loaded);

        assertThat(statistics().getCollectionRecreateCount()).isZero();
        assertThat(studentIds(teacher.getId())).hasSize(before.size() + 1).contains(newStudent.value());
    }

    @Test
    void removingStudentShouldDeleteExactlyOneRow() {
        var keep = StudentId.generate();
        var remove = StudentId.generate();
        var teacher = teacher();
        teacher.addStudent(keep);
        teacher.addStudent(remove);
        repository.save(teacher);

        var loaded = repository.findById(teacher.getId()).orElseThrow();
        var fewer = Teacher.reconstitute(loaded.getId(), loaded.getName(), loaded.isAdmin(),
                loaded.isOnboardingCompleted());
        fewer.addStudent(keep);
        repository.save(fewer);

        assertThat(studentIds(teacher.getId())).containsExactly(keep.value());
    }

    private List<UUID> studentIds(TeacherId teacherId) {
        return jdbcTemplate.queryForList(
                "SELECT student_id FROM teacher_student WHERE teacher_id = ? ORDER BY student_id",
                UUID.class, teacherId.value());
    }

    private Long version(TeacherId teacherId) {
        return jdbcTemplate.queryForObject(
                "SELECT version FROM teacher WHERE id = ?", Long.class, teacherId.value());
    }

    private Teacher teacher() {
        var teacher = Teacher.create(TeacherId.generate(), "John");
        teacher.getIdentifiers().put(IdentifierType.TELEGRAM, 123L);
        return teacher;
    }
}
