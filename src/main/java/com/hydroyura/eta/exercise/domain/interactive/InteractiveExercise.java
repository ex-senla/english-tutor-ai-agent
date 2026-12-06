package com.hydroyura.eta.exercise.domain.interactive;

import com.hydroyura.eta.dictionary.api.dictionary.DictionaryId;
import com.hydroyura.eta.exercise.api.exercise.ExerciseId;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import lombok.Getter;
import org.jmolecules.ddd.annotation.Association;
import org.jmolecules.ddd.annotation.Entity;
import org.jmolecules.ddd.annotation.Identity;

/**
 * Интерактивное упражнение, опубликованное по защищённой ссылке.
 *
 * <p>Агрегат владеет состоянием публикации/решения: {@code PUBLISHED → IN_PROGRESS →
 * COMPLETED}. Истечение TTL ссылки и окна решения — вычисляемые условия по
 * {@code expiresAt}/{@code startedAt}, а не хранимое состояние.</p>
 */
@Getter
@Entity
public class InteractiveExercise {

    @Identity
    private InteractiveExerciseId id;

    @Association
    private ExerciseId exerciseId;

    @Association
    private DictionaryId dictionaryId;

    private Long teacherChatId;

    private String studentName;

    private String tokenHash;

    private Instant createdAt;

    private Instant expiresAt;

    private Instant startedAt;

    private Instant completedAt;

    private InteractiveStatus status;

    private int attemptsUsed;

    private List<Boolean> finalItemResults = new ArrayList<>();

    private int scorePercent;

    private boolean passed;

    private long version;

    private InteractiveExercise() {
    }

    public static InteractiveExercise publish(InteractiveExerciseId id, ExerciseId exerciseId,
            DictionaryId dictionaryId, Long teacherChatId, String studentName, String tokenHash,
            Instant createdAt, Instant expiresAt) {
        Objects.requireNonNull(id, "id must not be null");
        Objects.requireNonNull(exerciseId, "exerciseId must not be null");
        Objects.requireNonNull(dictionaryId, "dictionaryId must not be null");
        Objects.requireNonNull(teacherChatId, "teacherChatId must not be null");
        Objects.requireNonNull(tokenHash, "tokenHash must not be null");
        Objects.requireNonNull(createdAt, "createdAt must not be null");
        Objects.requireNonNull(expiresAt, "expiresAt must not be null");

        var exercise = new InteractiveExercise();
        exercise.id = id;
        exercise.exerciseId = exerciseId;
        exercise.dictionaryId = dictionaryId;
        exercise.teacherChatId = teacherChatId;
        exercise.studentName = studentName == null ? "" : studentName;
        exercise.tokenHash = tokenHash;
        exercise.createdAt = createdAt;
        exercise.expiresAt = expiresAt;
        exercise.status = InteractiveStatus.PUBLISHED;
        return exercise;
    }

    /**
     * Восстанавливает агрегат из персистентного состояния (шов JPA-маппера).
     */
    public static InteractiveExercise restore(InteractiveExerciseId id, ExerciseId exerciseId,
            DictionaryId dictionaryId, Long teacherChatId, String studentName, String tokenHash,
            Instant createdAt, Instant expiresAt, Instant startedAt, Instant completedAt,
            InteractiveStatus status, int attemptsUsed, List<Boolean> finalItemResults,
            int scorePercent, boolean passed, long version) {
        var exercise = publish(id, exerciseId, dictionaryId, teacherChatId, studentName, tokenHash,
                createdAt, expiresAt);
        exercise.startedAt = startedAt;
        exercise.completedAt = completedAt;
        exercise.status = Objects.requireNonNull(status, "status must not be null");
        exercise.attemptsUsed = attemptsUsed;
        exercise.finalItemResults = new ArrayList<>(
                finalItemResults == null ? List.of() : finalItemResults);
        exercise.scorePercent = scorePercent;
        exercise.passed = passed;
        exercise.version = version;
        return exercise;
    }

    /**
     * Фиксирует первое открытие ссылки. Возвращает {@code true} только при реальном переходе
     * {@code PUBLISHED → IN_PROGRESS}; повторные вызовы идемпотентны.
     */
    public boolean start(Instant now) {
        Objects.requireNonNull(now, "now must not be null");
        if (status != InteractiveStatus.PUBLISHED) {
            return false;
        }
        startedAt = now;
        status = InteractiveStatus.IN_PROGRESS;
        return true;
    }

    public boolean isTtlExpired(Instant now) {
        Objects.requireNonNull(now, "now must not be null");
        return !now.isBefore(expiresAt);
    }

    public boolean hasStarted() {
        return startedAt != null;
    }

    public boolean isWindowExpired(Instant now, Duration timeLimit) {
        Objects.requireNonNull(now, "now must not be null");
        Objects.requireNonNull(timeLimit, "timeLimit must not be null");
        return startedAt == null || !now.isBefore(startedAt.plus(timeLimit));
    }

    public boolean isCompleted() {
        return status == InteractiveStatus.COMPLETED;
    }

    /**
     * Регистрирует одну принятую попытку. Возвращает {@code true}, если попытка финальная
     * (зачёт либо исчерпание лимита попыток) — тогда фиксируются итоговые вердикты, процент,
     * признак зачёта и {@code COMPLETED}; промежуточная неудачная попытка только инкрементирует
     * {@code attemptsUsed} и оставляет статус {@code IN_PROGRESS}.
     */
    public boolean recordAttempt(List<Boolean> itemResults, int scorePercent, boolean passed,
            int attemptsLimit, Instant completedAt) {
        Objects.requireNonNull(itemResults, "itemResults must not be null");
        Objects.requireNonNull(completedAt, "completedAt must not be null");
        attemptsUsed += 1;
        var finalAttempt = passed || attemptsUsed >= attemptsLimit;
        if (finalAttempt) {
            this.finalItemResults = new ArrayList<>(itemResults);
            this.scorePercent = scorePercent;
            this.passed = passed;
            this.completedAt = completedAt;
            this.status = InteractiveStatus.COMPLETED;
        }
        return finalAttempt;
    }

    public List<Boolean> getFinalItemResults() {
        return Collections.unmodifiableList(finalItemResults);
    }
}
