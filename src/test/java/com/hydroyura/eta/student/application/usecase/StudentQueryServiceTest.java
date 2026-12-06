package com.hydroyura.eta.student.application.usecase;

import com.hydroyura.eta.dictionary.api.dictionary.DictionaryId;
import com.hydroyura.eta.dictionary.api.dictionary.DictionaryStats;
import com.hydroyura.eta.dictionary.api.dictionary.FindWords;
import com.hydroyura.eta.student.api.lesson.FindActiveLesson;
import com.hydroyura.eta.student.api.student.CefrLevel;
import com.hydroyura.eta.student.api.student.SearchStudentsQuery;
import com.hydroyura.eta.student.api.student.StudentId;
import com.hydroyura.eta.student.api.student.StudentInfo;
import com.hydroyura.eta.student.domain.student.Student;
import com.hydroyura.eta.student.domain.student.StudentRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class StudentQueryServiceTest {

    private StudentQueryService service;

    private StubStudentRepository repository;

    @BeforeEach
    void setUp() {
        repository = new StubStudentRepository();
        var findWords = mock(FindWords.class);
        var findActiveLesson = mock(FindActiveLesson.class);
        when(findWords.getStats(any())).thenReturn(new DictionaryStats(3, 1, 1, 1));
        when(findActiveLesson.existsByStudentId(any())).thenReturn(false);
        service = new StudentQueryService(repository, findWords, findActiveLesson);
    }

    @Test
    void shouldReturnCefrLevel() {
        var student = Student.create(StudentId.generate(), DictionaryId.generate(), "Иван", CefrLevel.B1);
        repository.save(student);

        assertThat(service.getCefrLevel(student.getId())).contains(CefrLevel.B1);
    }

    @Test
    void shouldReturnEmptyCefrLevelWhenStudentMissing() {
        assertThat(service.getCefrLevel(StudentId.generate())).isEmpty();
    }

    @Test
    void shouldIncludeLevelInStudentDetails() {
        var student = Student.create(StudentId.generate(), DictionaryId.generate(), "Иван", CefrLevel.C1);
        repository.save(student);

        var details = service.findStudentDetails(student.getId()).orElseThrow();

        assertThat(details.name()).isEqualTo("Иван");
        assertThat(details.level()).isEqualTo(CefrLevel.C1);
    }

    @Test
    void shouldSearchByNameFragmentCaseInsensitive() {
        var anna = saveStudent("Anna");
        var joan = saveStudent("Joan");
        var tom = saveStudent("Tom");

        var result = service.searchByNameFragment(
                new SearchStudentsQuery(Set.of(anna, joan, tom), "AN"));

        assertThat(result).extracting(StudentInfo::name).containsExactlyInAnyOrder("Anna", "Joan");
        assertThat(result).extracting(StudentInfo::name).doesNotContain("Tom");
    }

    @Test
    void shouldExcludeForeignStudentIds() {
        var anna = saveStudent("Anna");
        var foreign = saveStudent("Bob");

        var result = service.searchByNameFragment(new SearchStudentsQuery(Set.of(anna), "b"));

        assertThat(result).isEmpty();
        assertThat(repository.findById(foreign)).isPresent();
    }

    @Test
    void shouldReturnStableNameOrder() {
        var aaron = saveStudent("Aaron");
        var alice = saveStudent("alice");
        var anna = saveStudent("ANNA");

        var result = service.searchByNameFragment(
                new SearchStudentsQuery(Set.of(anna, alice, aaron), "a"));

        assertThat(result).extracting(StudentInfo::name)
                .containsExactly("Aaron", "alice", "ANNA");
    }

    @Test
    void shouldReturnEmptyWithoutRepositoryAccessForBlankOrEmptySearch() {
        var repository = mock(StudentRepository.class);
        var service = new StudentQueryService(repository, mock(FindWords.class), mock(FindActiveLesson.class));

        assertThat(service.searchByNameFragment(
                new SearchStudentsQuery(Set.of(StudentId.generate()), null))).isEmpty();
        assertThat(service.searchByNameFragment(
                new SearchStudentsQuery(Set.of(StudentId.generate()), "   "))).isEmpty();
        assertThat(service.searchByNameFragment(
                new SearchStudentsQuery(Set.of(), "an"))).isEmpty();

        verifyNoInteractions(repository);
    }

    private StudentId saveStudent(String name) {
        var student = Student.create(StudentId.generate(), DictionaryId.generate(), name, CefrLevel.B1);
        repository.save(student);
        return student.getId();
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
            return ids.stream().map(store::get).anyMatch(s -> s != null && s.getName().equalsIgnoreCase(name));
        }

        @Override
        public java.util.List<Student> findAllActiveByIds(Set<StudentId> ids) {
            return ids.stream().map(store::get)
                    .filter(java.util.Objects::nonNull)
                    .filter(s -> !s.isDeleted())
                    .toList();
        }

        @Override
        public java.util.List<StudentInfo> searchActiveByNameFragment(Set<StudentId> ids, String fragment) {
            var lower = fragment == null ? "" : fragment.toLowerCase();
            return ids.stream().map(store::get)
                    .filter(java.util.Objects::nonNull)
                    .filter(s -> !s.isDeleted())
                    .filter(s -> s.getName().toLowerCase().contains(lower))
                    .map(s -> new StudentInfo(s.getId(), s.getName()))
                    .toList();
        }
    }
}
