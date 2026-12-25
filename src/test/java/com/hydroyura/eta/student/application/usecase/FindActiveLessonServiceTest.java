package com.hydroyura.eta.student.application.usecase;

import com.hydroyura.eta.student.api.lesson.ActiveLessonSummary;
import com.hydroyura.eta.student.api.lesson.FindActiveLesson;
import com.hydroyura.eta.student.api.lesson.LessonId;
import com.hydroyura.eta.student.api.student.StudentId;
import com.hydroyura.eta.student.domain.student.Lesson;
import com.hydroyura.eta.student.domain.student.LessonRepository;
import com.hydroyura.eta.student.domain.student.LessonStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class FindActiveLessonServiceTest {

    private FindActiveLesson findActiveLesson;

    private StubLessonRepository repository;

    @BeforeEach
    void setUp() {
        repository = new StubLessonRepository();
        findActiveLesson = new FindActiveLessonService(repository);
    }

    @Test
    void shouldReturnLessonIdWhenLessonIsActive() {
        var studentId = StudentId.generate();
        var lesson = Lesson.start(LessonId.generate(), studentId, "Test Lesson");
        repository.save(lesson);

        var result = findActiveLesson.findByStudentId(studentId);

        assertThat(result).isPresent();
        assertThat(result.get()).isEqualTo(lesson.getId());
    }

    @Test
    void shouldReturnEmptyWhenNoActiveLesson() {
        var studentId = StudentId.generate();

        var result = findActiveLesson.findByStudentId(studentId);

        assertThat(result).isEmpty();
    }

    @Test
    void shouldReturnEmptyWhenLessonIsEnded() {
        var studentId = StudentId.generate();
        var lesson = Lesson.start(LessonId.generate(), studentId, "Test Lesson");
        lesson.end();
        repository.save(lesson);

        var result = findActiveLesson.findByStudentId(studentId);

        assertThat(result).isEmpty();
    }

    @Test
    void shouldReturnTrueWhenActiveLessonExists() {
        var studentId = StudentId.generate();
        var lesson = Lesson.start(LessonId.generate(), studentId, "Test Lesson");
        repository.save(lesson);

        assertThat(findActiveLesson.existsByStudentId(studentId)).isTrue();
    }

    @Test
    void shouldReturnFalseWhenNoActiveLessonExists() {
        assertThat(findActiveLesson.existsByStudentId(StudentId.generate())).isFalse();
    }

    @Test
    void shouldReturnEmptyListWithoutCallingRepositoryForEmptyStudentSet() {
        var result = findActiveLesson.findActiveByStudentIds(Set.of());

        assertThat(result).isEmpty();
        assertThat(repository.findActiveSummariesCalls).isZero();
    }

    @Test
    void shouldDelegateToRepositoryAndPreserveOrder() {
        var firstStudent = StudentId.generate();
        var secondStudent = StudentId.generate();
        var firstLesson = Lesson.start(LessonId.generate(), firstStudent, "First");
        var secondLesson = Lesson.start(LessonId.generate(), secondStudent, "Second");
        repository.save(secondLesson);
        repository.save(firstLesson);
        repository.startedAtByLesson.put(firstLesson.getId(), java.time.Instant.parse("2026-01-01T10:00:00Z"));
        repository.startedAtByLesson.put(secondLesson.getId(), java.time.Instant.parse("2026-01-01T11:00:00Z"));

        var result = findActiveLesson.findActiveByStudentIds(Set.of(firstStudent, secondStudent));

        assertThat(repository.findActiveSummariesCalls).isEqualTo(1);
        assertThat(result).extracting(ActiveLessonSummary::lessonId)
                .containsExactly(firstLesson.getId(), secondLesson.getId());
        assertThat(result).extracting(ActiveLessonSummary::studentId)
                .containsExactly(firstStudent, secondStudent);
    }

    @Test
    void shouldRejectNullStudentSet() {
        assertThatThrownBy(() -> findActiveLesson.findActiveByStudentIds(null))
                .isInstanceOf(NullPointerException.class);
    }

    // --- stub ---

    static class StubLessonRepository implements LessonRepository {

        private final Map<LessonId, Lesson> store = new HashMap<>();

        private final Map<LessonId, java.time.Instant> startedAtByLesson = new HashMap<>();

        private int findActiveSummariesCalls;

        @Override
        public Lesson save(Lesson l) {
            store.put(l.getId(), l);
            return l;
        }

        @Override
        public Optional<Lesson> findById(LessonId id) {
            return Optional.ofNullable(store.get(id));
        }

        @Override
        public Optional<Lesson> findActiveByStudentId(StudentId sid) {
            return store.values().stream()
                    .filter(l -> l.getStudentId().equals(sid)
                            && l.getStatus() == com.hydroyura.eta.student.domain.student.LessonStatus.ACTIVE)
                    .findFirst();
        }

        @Override
        public boolean existsActiveByStudentId(StudentId studentId) {
            return findActiveByStudentId(studentId).isPresent();
        }

        @Override
        public List<ActiveLessonSummary> findActiveSummariesByStudentIds(Collection<StudentId> studentIds) {
            findActiveSummariesCalls++;
            return store.values().stream()
                    .filter(l -> l.getStatus() == LessonStatus.ACTIVE)
                    .filter(l -> studentIds.contains(l.getStudentId()))
                    .map(l -> new ActiveLessonSummary(l.getId(), l.getStudentId(),
                            startedAtByLesson.getOrDefault(l.getId(), l.getStartedAt())))
                    .sorted(Comparator.comparing(ActiveLessonSummary::startedAt))
                    .toList();
        }

        @Override
        public List<Lesson> findEndedByStudentId(StudentId studentId,
                java.util.Optional<java.time.Instant> from, java.time.Instant to) {
            return List.of();
        }

        @Override
        public Optional<Lesson> findEndedByIdAndStudentId(LessonId lessonId, StudentId studentId) {
            return Optional.empty();
        }
    }
}
