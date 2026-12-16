package com.hydroyura.eta.teacher.application.usecase;

import com.hydroyura.eta.PostgresIntegrationTestBase;
import com.hydroyura.eta.student.api.student.StudentId;
import com.hydroyura.eta.teacher.api.teacher.IdentifierType;
import com.hydroyura.eta.teacher.api.teacher.TeacherDirectory;
import com.hydroyura.eta.teacher.api.teacher.TeacherId;
import com.hydroyura.eta.teacher.domain.teacher.Teacher;
import com.hydroyura.eta.teacher.domain.teacher.TeacherRepository;
import java.util.LinkedHashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import static org.assertj.core.api.Assertions.assertThat;

class TeacherDirectoryQueryCountTest extends PostgresIntegrationTestBase {

    @Autowired
    private TeacherRepository teacherRepository;

    @Autowired
    private TeacherDirectory teacherDirectory;

    @Test
    void shouldUseConstantQueriesForFindAll() {
        seedTeacher(100L, 3);
        seedTeacher(200L, 10);
        seedTeacher(300L, 1);

        clearSession();
        var smallWindow = measureWindow(() -> teacherDirectory.findAll());

        seedTeacher(400L, 20);
        seedTeacher(500L, 2);
        clearSession();
        var largeWindow = measureWindow(() -> teacherDirectory.findAll());

        assertThat(largeWindow.prepare()).isEqualTo(smallWindow.prepare());
        assertThat(largeWindow.queryExecution()).isEqualTo(smallWindow.queryExecution());
        assertThat(smallWindow.prepare()).isLessThanOrEqualTo(2);
        assertThat(smallWindow.lazyFetches()).isZero();
        assertThat(largeWindow.lazyFetches()).isZero();
    }

    @Test
    void shouldUseSingleQueryForFindTelegramChatId() {
        var teacher = seedTeacher(700L, 2);

        clearSession();
        var window = measureWindow(() -> teacherDirectory.findTelegramChatId(teacher.getId()));

        assertThat(window.prepare()).isLessThanOrEqualTo(2);
        assertThat(window.lazyFetches()).isZero();
    }

    @Test
    void shouldUseConstantQueriesForFindAllTelegramChats() {
        seedTeacher(1500L, 1);
        seedTeacher(1501L, 1);

        clearSession();
        var smallWindow = measureWindow(() -> teacherDirectory.findAllTelegramChats());

        for (long i = 1510L; i < 1510L + 20; i++) {
            seedTeacher(i, 1);
        }
        clearSession();
        var largeWindow = measureWindow(() -> teacherDirectory.findAllTelegramChats());

        assertThat(largeWindow.prepare()).isEqualTo(smallWindow.prepare());
        assertThat(largeWindow.queryExecution()).isEqualTo(smallWindow.queryExecution());
        assertThat(smallWindow.prepare()).isLessThanOrEqualTo(2);
        assertThat(smallWindow.lazyFetches()).isZero();
        assertThat(largeWindow.lazyFetches()).isZero();
    }

    @Test
    void shouldUseScalarQueryForGetStudentIds() {
        var teacher = seedTeacher(800L, 5);

        clearSession();
        var window = measureWindow(() -> teacherDirectory.getStudentIds(teacher.getId()));

        assertThat(window.prepare()).isLessThanOrEqualTo(2);
        assertThat(window.lazyFetches()).isZero();
    }

    @Test
    void shouldUseSingleQueryForFindById() {
        var target = seedTeacher(900L, 0);
        seedTeacher(1000L, 0);
        seedTeacher(1100L, 0);

        clearSession();
        var smallWindow = measureWindow(() -> teacherDirectory.findById(target.getId()));

        for (long i = 1200L; i < 1200L + 27; i++) {
            seedTeacher(i, 0);
        }
        clearSession();
        var largeWindow = measureWindow(() -> teacherDirectory.findById(target.getId()));

        assertThat(largeWindow.prepare()).isEqualTo(smallWindow.prepare());
        assertThat(largeWindow.queryExecution()).isEqualTo(smallWindow.queryExecution());
        assertThat(smallWindow.prepare()).isEqualTo(1);
        assertThat(smallWindow.lazyFetches()).isZero();
        assertThat(largeWindow.lazyFetches()).isZero();
    }

    @Test
    void shouldUseSingleInQueryForFindByIds() {
        var smallIds = new LinkedHashSet<TeacherId>();
        for (long i = 1300L; i < 1305L; i++) {
            smallIds.add(seedTeacher(i, 0).getId());
        }

        var largeIds = new LinkedHashSet<>(smallIds);
        for (long i = 1400L; i < 1420L; i++) {
            largeIds.add(seedTeacher(i, 0).getId());
        }
        var absent = TeacherId.generate();
        largeIds.add(absent);

        clearSession();
        var smallWindow = measureWindow(() -> teacherDirectory.findByIds(smallIds));
        clearSession();
        var largeWindow = measureWindow(() -> teacherDirectory.findByIds(largeIds));

        assertThat(largeWindow.prepare()).isEqualTo(smallWindow.prepare());
        assertThat(smallWindow.prepare()).isEqualTo(1);
        assertThat(smallWindow.lazyFetches()).isZero();
        assertThat(largeWindow.lazyFetches()).isZero();

        var result = teacherDirectory.findByIds(largeIds);
        assertThat(result).hasSize(25);
        assertThat(result).doesNotContainKey(absent);
        assertThat(result.keySet()).containsAll(smallIds);
    }

    @Test
    void shouldSkipQueryForEmptyFindByIds() {
        clearSession();
        var window = measureWindow(() -> teacherDirectory.findByIds(Set.of()));

        assertThat(window.prepare()).isZero();
    }

    private Teacher seedTeacher(Long chatId, int studentCount) {
        var teacher = Teacher.create(TeacherId.generate(), "Teacher" + chatId);
        teacher.getIdentifiers().put(IdentifierType.TELEGRAM, chatId);
        for (int i = 0; i < studentCount; i++) {
            teacher.addStudent(StudentId.generate());
        }
        teacherRepository.save(teacher);
        return teacher;
    }
}
