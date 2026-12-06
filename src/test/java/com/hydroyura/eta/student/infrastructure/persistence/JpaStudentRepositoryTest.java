package com.hydroyura.eta.student.infrastructure.persistence;

import com.hydroyura.eta.student.api.student.CefrLevel;
import com.hydroyura.eta.student.api.student.StudentId;
import jakarta.persistence.EntityManager;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class JpaStudentRepositoryTest {

    private StudentDataRepository dataRepository;

    private JpaStudentRepository repository;

    @BeforeEach
    void setUp() {
        dataRepository = mock(StudentDataRepository.class);
        repository = new JpaStudentRepository(dataRepository, mock(EntityManager.class));
    }

    @Test
    void shouldReturnNonDeletedStudentFromFindById() {
        var id = StudentId.generate();
        when(dataRepository.findByIdAndDeletedFalse(id.value())).thenReturn(Optional.of(jpa(id.value(), false)));

        var result = repository.findById(id);

        assertThat(result).isPresent();
        assertThat(result.get().getId()).isEqualTo(id);
        assertThat(result.get().isDeleted()).isFalse();
    }

    @Test
    void shouldReturnEmptyFromFindByIdForDeletedStudent() {
        var id = StudentId.generate();
        when(dataRepository.findByIdAndDeletedFalse(id.value())).thenReturn(Optional.empty());

        assertThat(repository.findById(id)).isEmpty();
    }

    @Test
    void shouldReturnEmptyFromFindByIdForMissingStudent() {
        var id = StudentId.generate();
        when(dataRepository.findByIdAndDeletedFalse(id.value())).thenReturn(Optional.empty());

        assertThat(repository.findById(id)).isEmpty();
    }

    @Test
    void shouldReturnDeletedStudentFromFindByIdIncludingDeleted() {
        var id = StudentId.generate();
        when(dataRepository.findById(id.value())).thenReturn(Optional.of(jpa(id.value(), true)));

        var result = repository.findByIdIncludingDeleted(id);

        assertThat(result).isPresent();
        assertThat(result.get().getId()).isEqualTo(id);
        assertThat(result.get().isDeleted()).isTrue();
    }

    @Test
    void shouldReturnEmptyFromFindByIdIncludingDeletedForMissingStudent() {
        var id = StudentId.generate();
        when(dataRepository.findById(id.value())).thenReturn(Optional.empty());

        assertThat(repository.findByIdIncludingDeleted(id)).isEmpty();
    }

    private StudentJpa jpa(UUID id, boolean deleted) {
        var entity = new StudentJpa();
        entity.id = id;
        entity.dictionaryId = UUID.randomUUID();
        entity.name = "Иван";
        entity.cefrLevel = CefrLevel.B2;
        entity.deleted = deleted;
        entity.version = 0L;
        return entity;
    }
}
