package com.hydroyura.eta.student.infrastructure.persistence;

import com.hydroyura.eta.PostgresIntegrationTestBase;
import com.hydroyura.eta.dictionary.api.dictionary.DictionaryId;
import com.hydroyura.eta.dictionary.api.word.WordInfoId;
import com.hydroyura.eta.student.api.lesson.ActiveLessonSummary;
import com.hydroyura.eta.student.api.lesson.FindActiveLesson;
import com.hydroyura.eta.student.api.lesson.LessonId;
import com.hydroyura.eta.student.api.student.CefrLevel;
import com.hydroyura.eta.student.api.student.StudentId;
import com.hydroyura.eta.student.domain.student.Lesson;
import com.hydroyura.eta.student.domain.student.LessonRepository;
import com.hydroyura.eta.student.domain.student.LessonStatus;
import com.hydroyura.eta.student.domain.student.Student;
import com.hydroyura.eta.student.domain.student.StudentRepository;
import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Интеграционный тест проекции активных уроков набора учеников (design D4):
 * фильтр по набору и статусу, сортировка {@code startedAt ASC}, один SQL-запрос без
 * выборки слов урока.
 */
class JpaLessonRepositoryActiveSummariesIntegrationTest extends PostgresIntegrationTestBase {

    @Autowired
    private StudentRepository studentRepository;

    @Autowired
    private LessonRepository lessonRepository;

    @Autowired
    private FindActiveLesson findActiveLesson;

    @Test
    void shouldReturnOnlyActiveLessonsOfRequestedStudentsOrderedByStartedAt() {
        var studentA = saveStudent("Anna");
        var studentB = saveStudent("Boris");
        var studentC = saveStudent("Clara");

        var startedA = Instant.parse("2026-01-01T10:00:00Z");
        var startedB = Instant.parse("2026-01-01T09:00:00Z");
        var startedC = Instant.parse("2026-01-01T11:00:00Z");
        var lessonA = seedLesson(studentA, LessonStatus.ACTIVE, startedA);
        seedLesson(studentB, LessonStatus.ENDED, startedB);
        var lessonC = seedLesson(studentC, LessonStatus.ACTIVE, startedC);

        clearSession();
        var resultForAB = findActiveLesson.findActiveByStudentIds(Set.of(studentA, studentB));

        assertThat(resultForAB).hasSize(1);
        assertThat(resultForAB.get(0).lessonId()).isEqualTo(lessonA);
        assertThat(resultForAB.get(0).studentId()).isEqualTo(studentA);
        assertThat(resultForAB.get(0).startedAt()).isEqualTo(startedA);

        clearSession();
        var resultForAC = findActiveLesson.findActiveByStudentIds(Set.of(studentA, studentC));

        assertThat(resultForAC).extracting(ActiveLessonSummary::lessonId)
                .containsExactly(lessonA, lessonC);
    }

    @Test
    void shouldUseSingleSqlQueryWithoutLoadingLessonWords() {
        var small = seedActiveLessons(5);
        var large = seedActiveLessons(15);

        clearSession();
        var smallWindow = measureWindow(() -> findActiveLesson.findActiveByStudentIds(small));
        clearSession();
        var largeWindow = measureWindow(() -> findActiveLesson.findActiveByStudentIds(large));

        assertThat(smallWindow.prepare()).isEqualTo(1);
        assertThat(largeWindow.prepare()).isEqualTo(smallWindow.prepare());
        assertThat(largeWindow.queryExecution()).isEqualTo(smallWindow.queryExecution());
        assertThat(smallWindow.lazyFetches()).isZero();
        assertThat(largeWindow.lazyFetches()).isZero();
    }

    private StudentId saveStudent(String name) {
        var student = Student.create(StudentId.generate(), DictionaryId.generate(), name, CefrLevel.A2);
        studentRepository.save(student);
        return student.getId();
    }

    private LessonId seedLesson(StudentId studentId, LessonStatus status, Instant startedAt) {
        var endedAt = status == LessonStatus.ENDED ? startedAt.plusSeconds(60) : null;
        var lesson = Lesson.restore(LessonId.generate(), studentId, "Lesson", List.of(WordInfoId.generate()), status,
                startedAt, endedAt);
        lessonRepository.save(lesson);
        return lesson.getId();
    }

    private Set<StudentId> seedActiveLessons(int count) {
        var ids = new LinkedHashSet<StudentId>();
        var base = Instant.parse("2026-01-01T10:00:00Z");
        for (int i = 0; i < count; i++) {
            var studentId = saveStudent("Student" + i);
            seedLesson(studentId, LessonStatus.ACTIVE, base.plusSeconds(i));
            ids.add(studentId);
        }
        return ids;
    }
}
