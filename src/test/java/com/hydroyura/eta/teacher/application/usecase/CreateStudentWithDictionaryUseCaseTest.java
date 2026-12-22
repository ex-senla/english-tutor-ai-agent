package com.hydroyura.eta.teacher.application.usecase;

import com.hydroyura.eta.dictionary.api.dictionary.CreateDictionary;
import com.hydroyura.eta.dictionary.api.dictionary.DictionaryId;
import com.hydroyura.eta.student.api.student.CefrLevel;
import com.hydroyura.eta.student.api.student.CreateStudent;
import com.hydroyura.eta.student.api.student.StudentId;
import com.hydroyura.eta.student.api.student.StudentDetails;
import com.hydroyura.eta.student.api.student.StudentInfo;
import com.hydroyura.eta.student.api.student.StudentQuery;
import com.hydroyura.eta.student.api.student.FindStudentByNameQuery;
import com.hydroyura.eta.student.api.student.SearchStudentsQuery;
import com.hydroyura.eta.student.api.student.StudentAlreadyExistsException;
import com.hydroyura.eta.student.api.student.StudentExistsByNameQuery;
import com.hydroyura.eta.student.domain.student.Student;
import com.hydroyura.eta.student.domain.student.StudentRepository;
import com.hydroyura.eta.teacher.api.teacher.CreateStudentWithDictionaryCommand;
import com.hydroyura.eta.teacher.api.teacher.TeacherId;
import com.hydroyura.eta.teacher.api.teacher.TeacherNotFoundException;
import com.hydroyura.eta.teacher.api.teacher.IdentifierType;
import com.hydroyura.eta.teacher.api.teacher.TeacherInfo;
import com.hydroyura.eta.teacher.api.teacher.TeacherTelegramChat;
import com.hydroyura.eta.teacher.domain.teacher.Teacher;
import com.hydroyura.eta.teacher.domain.teacher.TeacherRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CreateStudentWithDictionaryUseCaseTest {

    private CreateStudentWithDictionaryUseCase useCase;

    private StubTeacherRepository teacherRepository;

    private StubStudentRepository studentRepository;

    private StudentQuery studentQuery;

    @BeforeEach
    void setUp() {
        teacherRepository = new StubTeacherRepository();
        studentRepository = new StubStudentRepository();
        studentQuery = new StudentQuery() {

            public boolean existsByName(StudentExistsByNameQuery q) {
                return studentRepository.existsByNameInIds(q.studentIds(), q.name());
            }

            public Optional<StudentId> findByNameIn(FindStudentByNameQuery q) {
                return q.studentIds().stream().map(studentRepository::findById)
                        .flatMap(Optional::stream).filter(s -> s.getName().equalsIgnoreCase(q.name()))
                        .map(Student::getId).findFirst();
            }

            public Optional<com.hydroyura.eta.dictionary.api.dictionary.DictionaryId> getDictionaryId(StudentId sid) {
                return studentRepository.findById(sid).map(Student::getDictionaryId);
            }

            public Optional<CefrLevel> getCefrLevel(StudentId sid) {
                return studentRepository.findById(sid).map(Student::getLevel);
            }

            public java.util.List<StudentInfo> findStudentsByIds(Set<StudentId> ids) {
                return ids.stream()
                        .map(studentRepository::findById)
                        .flatMap(Optional::stream)
                        .map(s -> new StudentInfo(s.getId(), s.getName()))
                        .toList();
            }

            public Optional<StudentDetails> findStudentDetails(StudentId studentId) {
                return Optional.empty();
            }

            public List<StudentInfo> searchByNameFragment(SearchStudentsQuery query) {
                return List.of();
            }
        };

        var createDictionary = (CreateDictionary) cmd -> DictionaryId.generate();
        var createStudent = (CreateStudent) cmd -> {
            var id = StudentId.generate();
            studentRepository.save(Student.create(id, cmd.dictionaryId(), cmd.name(), cmd.level()));
            return id;
        };

        useCase = new CreateStudentWithDictionaryUseCase(
                new CreateStudentWithDictionaryAttempt(teacherRepository, studentQuery, createDictionary,
                        createStudent));
    }

    @Test
    void shouldCreateStudentAndAddToTeacher() {
        var teacherId = TeacherId.generate();
        var teacher = com.hydroyura.eta.teacher.domain.teacher.Teacher.create(teacherId, "John");
        teacher.getIdentifiers().put(com.hydroyura.eta.teacher.api.teacher.IdentifierType.TELEGRAM, 123L);
        teacherRepository.save(teacher);

        var cmd = new CreateStudentWithDictionaryCommand(teacherId, "Иван", "Словарь Ивана", CefrLevel.B1);
        var studentId = useCase.execute(cmd);

        assertThat(studentId).isNotNull();
        var savedTeacher = teacherRepository.findById(teacherId).orElseThrow();
        assertThat(savedTeacher.getStudentIds()).contains(studentId);
    }

    @Test
    void shouldThrowWhenTeacherNotFound() {
        var cmd = new CreateStudentWithDictionaryCommand(TeacherId.generate(), "Иван", "Словарь", CefrLevel.A2);

        assertThatThrownBy(() -> useCase.execute(cmd))
                .isInstanceOf(TeacherNotFoundException.class)
                .hasMessageContaining("Teacher not found");
    }

    @Test
    void shouldRejectDuplicateStudentName() {
        var teacherId = TeacherId.generate();
        var teacher = Teacher.create(teacherId, "John");
        teacher.getIdentifiers().put(IdentifierType.TELEGRAM, 123L);
        var existingStudent = Student.create(StudentId.generate(), DictionaryId.generate(), "Иван", CefrLevel.A2);
        studentRepository.save(existingStudent);
        teacher.addStudent(existingStudent.getId());
        teacherRepository.save(teacher);

        var cmd = new CreateStudentWithDictionaryCommand(teacherId, "Иван", "Словарь", CefrLevel.A2);

        assertThatThrownBy(() -> useCase.execute(cmd))
                .isInstanceOf(StudentAlreadyExistsException.class)
                .hasMessageContaining("already exists");
    }

    @Test
    void shouldAllowCreatingStudentWithDeletedStudentsName() {
        var teacherId = TeacherId.generate();
        var teacher = Teacher.create(teacherId, "John");
        teacher.getIdentifiers().put(IdentifierType.TELEGRAM, 123L);
        var deletedStudent = Student.create(StudentId.generate(), DictionaryId.generate(), "Anna", CefrLevel.A2);
        deletedStudent.markDeleted();
        studentRepository.save(deletedStudent);
        teacher.addStudent(deletedStudent.getId());
        teacherRepository.save(teacher);

        var newId = useCase.execute(new CreateStudentWithDictionaryCommand(teacherId, "Anna", "Словарь", CefrLevel.A2));

        assertThat(newId).isNotNull();
        var savedTeacher = teacherRepository.findById(teacherId).orElseThrow();
        assertThat(savedTeacher.getStudentIds()).contains(deletedStudent.getId(), newId);
    }

    @Test
    void shouldAllowCreatingStudentWithDeletedStudentsNameCaseInsensitive() {
        var teacherId = TeacherId.generate();
        var teacher = Teacher.create(teacherId, "John");
        teacher.getIdentifiers().put(IdentifierType.TELEGRAM, 123L);
        var deletedStudent = Student.create(StudentId.generate(), DictionaryId.generate(), "Anna", CefrLevel.A2);
        deletedStudent.markDeleted();
        studentRepository.save(deletedStudent);
        teacher.addStudent(deletedStudent.getId());
        teacherRepository.save(teacher);

        var newId = useCase.execute(new CreateStudentWithDictionaryCommand(teacherId, "anna", "Словарь", CefrLevel.A2));

        assertThat(newId).isNotNull();
    }

    // --- stub ---

    static class StubTeacherRepository implements TeacherRepository {

        private final Map<TeacherId, Teacher> store = new HashMap<>();

        @Override
        public Teacher save(Teacher t) {
            store.put(t.getId(), t);
            return t;
        }

        @Override
        public Optional<Teacher> findById(TeacherId id) {
            return Optional.ofNullable(store.get(id));
        }

        @Override
        public Optional<Teacher> findByIdentifier(IdentifierType type, Object value) {
            return store.values().stream().filter(t -> java.util.Objects.equals(value, t.getIdentifiers().get(type)))
                    .findFirst();
        }

        @Override
        public List<TeacherInfo> findAllInfos() {
            return store.values().stream()
                    .map(t -> new TeacherInfo(t.getId(), t.getName(), t.isAdmin()))
                    .toList();
        }

        @Override
        public Optional<TeacherInfo> findInfoById(TeacherId id) {
            return Optional.ofNullable(store.get(id))
                    .map(t -> new TeacherInfo(t.getId(), t.getName(), t.isAdmin()));
        }

        @Override
        public Map<TeacherId, TeacherInfo> findInfosByIds(Set<TeacherId> ids) {
            return store.values().stream()
                    .filter(t -> ids.contains(t.getId()))
                    .collect(java.util.stream.Collectors.toMap(Teacher::getId,
                            t -> new TeacherInfo(t.getId(), t.getName(), t.isAdmin())));
        }

        @Override
        public Optional<TeacherId> findIdByIdentifier(IdentifierType type, Object value) {
            return store.values().stream()
                    .filter(t -> java.util.Objects.equals(value, t.getIdentifiers().get(type)))
                    .map(Teacher::getId)
                    .findFirst();
        }

        @Override
        public Optional<Long> findTelegramChatId(TeacherId id) {
            return Optional.ofNullable(store.get(id))
                    .map(t -> (Long) t.getIdentifiers().get(IdentifierType.TELEGRAM));
        }

        @Override
        public List<TeacherTelegramChat> findAllTelegramChats() {
            return store.values().stream()
                    .filter(t -> t.getIdentifiers().get(IdentifierType.TELEGRAM) instanceof Long)
                    .map(t -> new TeacherTelegramChat(t.getId(),
                            (Long) t.getIdentifiers().get(IdentifierType.TELEGRAM), t.isAdmin()))
                    .toList();
        }

        @Override
        public Optional<com.hydroyura.eta.teacher.domain.teacher.TeacherSubscription> findSubscription(TeacherId id) {
            return Optional.empty();
        }

        @Override
        public Set<StudentId> findStudentIds(TeacherId id) {
            return Optional.ofNullable(store.get(id)).map(Teacher::getStudentIds).orElse(Set.of());
        }
    }

    static class StubStudentRepository implements StudentRepository {

        private final Map<StudentId, Student> store = new HashMap<>();

        @Override
        public Student save(Student s) {
            store.put(s.getId(), s);
            return s;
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
