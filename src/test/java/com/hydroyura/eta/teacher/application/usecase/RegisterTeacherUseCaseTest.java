package com.hydroyura.eta.teacher.application.usecase;

import com.hydroyura.eta.shared.api.DomainException;
import com.hydroyura.eta.student.api.student.StudentId;
import com.hydroyura.eta.teacher.api.teacher.IdentifierType;
import com.hydroyura.eta.teacher.api.teacher.RegisterTeacherCommand;
import com.hydroyura.eta.teacher.api.teacher.TeacherAlreadyExistsException;
import com.hydroyura.eta.teacher.api.teacher.TeacherId;
import com.hydroyura.eta.teacher.api.teacher.TeacherInfo;
import com.hydroyura.eta.teacher.api.teacher.TeacherTelegramChat;
import com.hydroyura.eta.teacher.application.event.TeacherRegisteredEvent;
import com.hydroyura.eta.teacher.domain.teacher.Teacher;
import com.hydroyura.eta.teacher.domain.teacher.TeacherRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

class RegisterTeacherUseCaseTest {

    private RegisterTeacherUseCase useCase;

    private StubTeacherRepository repository;

    private ApplicationEventPublisher eventPublisher;

    @BeforeEach
    void setUp() {
        repository = new StubTeacherRepository();
        eventPublisher = mock(ApplicationEventPublisher.class);
        useCase = new RegisterTeacherUseCase(repository, eventPublisher);
    }

    @Test
    void shouldRegisterTeacher() {
        var id = useCase.execute(new RegisterTeacherCommand(123L, "John"));

        assertThat(id).isNotNull();
        var saved = repository.findById(id).orElseThrow();
        assertThat(saved.getName()).isEqualTo("John");
        assertThat((Long) saved.getIdentifiers().get(IdentifierType.TELEGRAM)).isEqualTo(123L);
    }

    @Test
    void shouldPublishRegistrationEventWithTeacherId() {
        var id = useCase.execute(new RegisterTeacherCommand(123L, "John"));

        var captor = ArgumentCaptor.forClass(TeacherRegisteredEvent.class);
        verify(eventPublisher).publishEvent(captor.capture());
        assertThat(captor.getValue().teacherId()).isEqualTo(id);
    }

    @Test
    void shouldRejectDuplicateTelegramChatId() {
        var existing = Teacher.create(TeacherId.generate(), "John");
        existing.getIdentifiers().put(IdentifierType.TELEGRAM, 123L);
        repository.save(existing);
        var savesBefore = repository.saveCalls;

        var thrown = catchThrowable(() -> useCase.execute(new RegisterTeacherCommand(123L, "Jane")));

        assertThat(thrown)
                .isInstanceOf(TeacherAlreadyExistsException.class)
                .isInstanceOf(DomainException.class)
                .hasMessageContaining("123");
        assertThat(repository.saveCalls).isEqualTo(savesBefore);
        verify(eventPublisher, never()).publishEvent(any());
    }

    @Test
    void shouldRejectBlankName() {
        var thrown = catchThrowable(() -> useCase.execute(new RegisterTeacherCommand(123L, "  ")));

        assertThat(thrown)
                .isInstanceOf(IllegalArgumentException.class)
                .isNotInstanceOf(TeacherAlreadyExistsException.class)
                .hasMessageContaining("blank");
        assertThat(repository.saveCalls).isZero();
        verify(eventPublisher, never()).publishEvent(any());
    }

    @Test
    void shouldRejectNullName() {
        var thrown = catchThrowable(() -> useCase.execute(new RegisterTeacherCommand(123L, null)));

        assertThat(thrown)
                .isInstanceOf(NullPointerException.class)
                .isNotInstanceOf(TeacherAlreadyExistsException.class);
        assertThat(repository.saveCalls).isZero();
        verify(eventPublisher, never()).publishEvent(any());
    }

    // --- stub ---

    static class StubTeacherRepository implements TeacherRepository {

        private final Map<TeacherId, Teacher> store = new HashMap<>();

        private int saveCalls;

        @Override
        public Teacher save(Teacher t) {
            saveCalls++;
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
}
