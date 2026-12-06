package com.hydroyura.eta.student.infrastructure.persistence;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface StudentDataRepository extends JpaRepository<StudentJpa, UUID> {

    Optional<StudentJpa> findByIdAndDeletedFalse(UUID id);

    List<StudentJpa> findByIdInAndDeletedFalse(Collection<UUID> ids);

    List<StudentJpa> findByIdInAndDeletedFalseAndNameContainingIgnoreCase(Collection<UUID> ids, String fragment);

    boolean existsByIdInAndDeletedFalseAndNameIgnoreCase(Collection<UUID> ids, String name);
}
