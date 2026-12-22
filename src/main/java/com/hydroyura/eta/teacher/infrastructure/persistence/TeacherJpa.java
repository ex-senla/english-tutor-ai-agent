package com.hydroyura.eta.teacher.infrastructure.persistence;

import jakarta.persistence.CascadeType;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.util.HashSet;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "teacher")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class TeacherJpa {

    @Id
    @Column(name = "id", nullable = false)
    UUID id;

    @Column(name = "name", nullable = false)
    String name;

    @Column(name = "admin", nullable = false)
    boolean admin;

    @Column(name = "onboarding_completed", nullable = false)
    boolean onboardingCompleted;

    /**
     * Тарифный план (read-only для приложения, design D1/F9): колонка не входит ни в INSERT (значение
     * даёт {@code DEFAULT 'FREE'}), ни в UPDATE, поэтому ручная выдача {@code PREMIUM} SQL не
     * откатывается сохранением агрегата. Строка, а не enum: неизвестное значение не ломает загрузку.
     */
    @Column(name = "subscription_plan", insertable = false, updatable = false)
    String subscriptionPlan;

    @Version
    @Column(name = "version", nullable = false)
    long version;

    @OneToMany(mappedBy = "teacher", cascade = CascadeType.ALL, orphanRemoval = true)
    Set<TeacherIdentifierJpa> identifiers = new HashSet<>();

    @ElementCollection(fetch = FetchType.LAZY)
    @CollectionTable(name = "teacher_student", joinColumns = @JoinColumn(name = "teacher_id"))
    @Column(name = "student_id", nullable = false)
    Set<UUID> studentIds = new HashSet<>();

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof TeacherJpa other)) {
            return false;
        }
        return id != null && Objects.equals(id, other.id);
    }

    @Override
    public int hashCode() {
        return id == null ? 0 : id.hashCode();
    }
}
