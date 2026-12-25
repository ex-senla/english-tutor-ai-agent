package com.hydroyura.eta.student.application.usecase;

import com.hydroyura.eta.dictionary.api.dictionary.DictionaryId;
import com.hydroyura.eta.dictionary.api.word.WordInfoId;
import com.hydroyura.eta.student.api.lesson.*;
import com.hydroyura.eta.student.api.student.CefrLevel;
import com.hydroyura.eta.student.domain.student.Lesson;
import com.hydroyura.eta.student.domain.student.LessonRepository;
import com.hydroyura.eta.student.api.student.StudentId;
import com.hydroyura.eta.student.domain.student.Student;
import com.hydroyura.eta.student.domain.student.StudentRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class LessonUseCasesTest {

    private StartLessonUseCase startLesson;

    private AddWordToLessonUseCase addWordToLesson;

    private EndLessonUseCase endLesson;

    private StubLessonRepository repository;

    private StubStudentRepository studentRepository;

    @BeforeEach
    void setUp() {
        repository = new StubLessonRepository();
        studentRepository = new StubStudentRepository();
        startLesson = new StartLessonUseCase(studentRepository, repository);
        addWordToLesson = new AddWordToLessonUseCase(new AddWordToLessonAttempt(repository));
        endLesson = new EndLessonUseCase(new EndLessonAttempt(repository));
    }

    @Test
    void shouldFullLessonLifecycle() {
        var student = Student.create(StudentId.generate(), DictionaryId.generate(), "Иван", CefrLevel.A2);
        studentRepository.save(student);

        // start
        var lessonId = startLesson.execute(
                new StartLessonCommand(student.getId(), "Lesson 1"));

        assertThat(lessonId).isNotNull();

        // add word
        addWordToLesson.execute(new AddWordToLessonCommand(lessonId, WordInfoId.generate()));

        var lesson = repository.findById(lessonId).orElseThrow();
        assertThat(lesson.getWordInfoIds()).hasSize(1);

        // end
        endLesson.execute(new EndLessonCommand(lessonId));

        lesson = repository.findById(lessonId).orElseThrow();
        assertThat(lesson.getStatus()).isEqualTo(
                com.hydroyura.eta.student.domain.student.LessonStatus.ENDED);
    }

    @Test
    void endLessonShouldReturnWordsInAdditionOrder() {
        var student = Student.create(StudentId.generate(), DictionaryId.generate(), "Иван", CefrLevel.A2);
        studentRepository.save(student);
        var lessonId = startLesson.execute(new StartLessonCommand(student.getId(), "Lesson 1"));
        var wordA = WordInfoId.generate();
        var wordB = WordInfoId.generate();
        var wordC = WordInfoId.generate();
        addWordToLesson.execute(new AddWordToLessonCommand(lessonId, wordA));
        addWordToLesson.execute(new AddWordToLessonCommand(lessonId, wordB));
        addWordToLesson.execute(new AddWordToLessonCommand(lessonId, wordC));

        var result = endLesson.execute(new EndLessonCommand(lessonId));

        assertThat(result.wordInfoIds()).containsExactly(wordA, wordB, wordC);
        assertThat(result.wordInfoIds()).isInstanceOf(List.class).isNotInstanceOf(Set.class);
    }

    @Test
    void shouldThrowWhenEndingAlreadyEndedLesson() {
        var student = Student.create(StudentId.generate(), DictionaryId.generate(), "Иван", CefrLevel.A2);
        studentRepository.save(student);
        var lessonId = startLesson.execute(new StartLessonCommand(student.getId(), "Lesson 1"));
        endLesson.execute(new EndLessonCommand(lessonId));

        assertThatThrownBy(() -> endLesson.execute(new EndLessonCommand(lessonId)))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void shouldThrowWhenAddingWordToMissingLesson() {
        var lessonId = LessonId.generate();

        assertThatThrownBy(() -> addWordToLesson.execute(
                new AddWordToLessonCommand(lessonId, WordInfoId.generate())))
                .isInstanceOf(LessonNotFoundException.class)
                .hasMessageContaining("Lesson not found");
    }

    @Test
    void shouldThrowWhenEndingMissingLesson() {
        var lessonId = LessonId.generate();

        assertThatThrownBy(() -> endLesson.execute(new EndLessonCommand(lessonId)))
                .isInstanceOf(LessonNotFoundException.class)
                .hasMessageContaining("Lesson not found");
    }

    // --- stubs ---

    static class StubLessonRepository implements LessonRepository {

        private final Map<LessonId, Lesson> store = new HashMap<>();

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
            return Optional.empty();
        }

        @Override
        public boolean existsActiveByStudentId(StudentId studentId) {
            return findActiveByStudentId(studentId).isPresent();
        }

        @Override
        public List<ActiveLessonSummary> findActiveSummariesByStudentIds(Collection<StudentId> studentIds) {
            return List.of();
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

    static class StubStudentRepository implements StudentRepository {

        private final Map<StudentId, Student> store = new HashMap<>();

        @Override
        public Student save(Student student) {
            store.put(student.getId(), student);
            return student;
        }

        @Override
        public Optional<Student> findById(StudentId id) {
            return Optional.ofNullable(store.get(id)).filter(s -> !s.isDeleted());
        }

        @Override
        public Optional<Student> findByIdIncludingDeleted(StudentId id) {
            return Optional.ofNullable(store.get(id));
        }

        @Override
        public boolean existsByNameInIds(Set<StudentId> ids, String name) {
            return ids.stream().map(store::get)
                    .anyMatch(s -> s != null && !s.isDeleted() && s.getName().equalsIgnoreCase(name));
        }

        @Override
        public java.util.List<Student> findAllActiveByIds(Set<StudentId> ids) {
            return ids.stream().map(store::get)
                    .filter(java.util.Objects::nonNull)
                    .filter(s -> !s.isDeleted())
                    .toList();
        }

        @Override
        public java.util.List<com.hydroyura.eta.student.api.student.StudentInfo> searchActiveByNameFragment(
                Set<StudentId> ids, String fragment) {
            var lower = fragment == null ? "" : fragment.toLowerCase();
            return ids.stream().map(store::get)
                    .filter(java.util.Objects::nonNull)
                    .filter(s -> !s.isDeleted())
                    .filter(s -> s.getName().toLowerCase().contains(lower))
                    .map(s -> new com.hydroyura.eta.student.api.student.StudentInfo(s.getId(), s.getName()))
                    .toList();
        }
    }
}
