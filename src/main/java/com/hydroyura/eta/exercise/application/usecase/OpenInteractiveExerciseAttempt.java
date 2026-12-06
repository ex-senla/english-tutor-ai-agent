package com.hydroyura.eta.exercise.application.usecase;

import com.hydroyura.eta.exercise.api.exercise.ExerciseTopics;
import com.hydroyura.eta.exercise.api.interactive.ExerciseItemViewModel;
import com.hydroyura.eta.exercise.api.interactive.ExerciseSolvePageModel;
import com.hydroyura.eta.exercise.api.interactive.InteractiveExerciseNotifier;
import com.hydroyura.eta.exercise.application.config.properties.InteractiveExerciseProperties;
import com.hydroyura.eta.exercise.domain.exercise.ExerciseRepository;
import com.hydroyura.eta.exercise.domain.interactive.InteractiveExercise;
import com.hydroyura.eta.exercise.domain.interactive.InteractiveExerciseRepository;
import java.time.Clock;
import java.util.ArrayList;
import java.util.Objects;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Одна транзакционная попытка открытия ссылки: резолв по хэшу токена, ленивая проверка TTL,
 * переход {@code PUBLISHED → IN_PROGRESS} при первом открытии, регистрация уведомления
 * «начал» после commit и построение студенческой модели решения без ожидаемых ответов.
 */
@Slf4j
@RequiredArgsConstructor
@Transactional
public class OpenInteractiveExerciseAttempt {

    private final InteractiveExerciseRepository repository;

    private final ExerciseRepository exerciseRepository;

    private final ExerciseTopics exerciseTopics;

    private final InteractiveExerciseNotifier notifier;

    private final InteractiveExerciseProperties properties;

    private final Clock clock;

    public Optional<ExerciseSolvePageModel> attempt(String token, String tokenHash) {
        Objects.requireNonNull(token, "token must not be null");
        Objects.requireNonNull(tokenHash, "tokenHash must not be null");

        var now = clock.instant();
        var interactive = repository.findByTokenHash(tokenHash).orElse(null);
        if (interactive == null || interactive.isTtlExpired(now)) {
            return Optional.empty();
        }

        var exercise = exerciseRepository.findById(interactive.getExerciseId())
                .orElseThrow(() -> new IllegalStateException("Exercise not found: " + interactive.getExerciseId()));

        var started = interactive.start(now);
        if (started) {
            repository.save(interactive);
            registerNotifyStarted(interactive);
        }

        return Optional.of(buildModel(token, interactive, exercise));
    }

    private ExerciseSolvePageModel buildModel(String token, InteractiveExercise interactive,
            com.hydroyura.eta.exercise.domain.exercise.Exercise exercise) {
        var items = new ArrayList<ExerciseItemViewModel>();
        for (var i = 0; i < exercise.getItems().size(); i++) {
            var item = exercise.getItems().get(i);
            items.add(new ExerciseItemViewModel(i, item.sentence(), item.options()));
        }

        var attemptsRemaining = Math.max(0, properties.getAttempts() - interactive.getAttemptsUsed());
        var timeLimitMinutes = properties.getTimeLimit().toMinutes();

        return new ExerciseSolvePageModel(token, exercise.getType().name(),
                exerciseTopics.displayTopic(exercise.getTopic()), exercise.getThematicTopic(), items,
                attemptsRemaining, timeLimitMinutes);
    }

    private void registerNotifyStarted(InteractiveExercise interactive) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {

            @Override
            public void afterCommit() {
                try {
                    notifier.notifyStarted(interactive.getTeacherChatId(), interactive.getStudentName());
                } catch (RuntimeException e) {
                    log.warn("Failed to notify exercise started for chatId={}: {}",
                            interactive.getTeacherChatId(), e.getMessage());
                }
            }
        });
    }
}
