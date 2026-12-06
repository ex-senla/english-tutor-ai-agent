package com.hydroyura.eta.exercise.infrastructure.persistence;

import com.hydroyura.eta.exercise.domain.interactive.InteractiveStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "interactive_exercise")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class InteractiveExerciseJpa {

    @Id
    @Column(name = "id", nullable = false)
    UUID id;

    @Column(name = "exercise_id", nullable = false)
    UUID exerciseId;

    @Column(name = "dictionary_id", nullable = false)
    UUID dictionaryId;

    @Column(name = "teacher_chat_id", nullable = false)
    Long teacherChatId;

    @Column(name = "student_name", length = 255)
    String studentName;

    @Column(name = "token_hash", nullable = false, length = 64, unique = true)
    String tokenHash;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 16)
    InteractiveStatus status;

    @Column(name = "created_at", nullable = false)
    Instant createdAt;

    @Column(name = "expires_at", nullable = false)
    Instant expiresAt;

    @Column(name = "started_at")
    Instant startedAt;

    @Column(name = "completed_at")
    Instant completedAt;

    @Column(name = "attempts_used", nullable = false)
    int attemptsUsed;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "final_item_results")
    String finalItemResults;

    @Column(name = "score_percent")
    Integer scorePercent;

    @Column(name = "passed")
    Boolean passed;

    @Version
    @Column(name = "version", nullable = false)
    long version;
}
