package com.hydroyura.eta.exercise.application.usecase;

import com.hydroyura.eta.dictionary.api.dictionary.FindWords;
import com.hydroyura.eta.dictionary.api.dictionary.RecordWordReview;
import com.hydroyura.eta.dictionary.api.word.WordInfoId;
import com.hydroyura.eta.dictionary.api.word.WordProjection;
import com.hydroyura.eta.exercise.api.exercise.CheckExercise;
import com.hydroyura.eta.exercise.api.exercise.CheckExerciseCommand;
import com.hydroyura.eta.exercise.api.interactive.ExerciseResultPageModel;
import com.hydroyura.eta.exercise.api.interactive.InteractiveExerciseNotifier;
import com.hydroyura.eta.exercise.application.config.properties.InteractiveExerciseProperties;
import com.hydroyura.eta.exercise.domain.exercise.Exercise;
import com.hydroyura.eta.exercise.domain.exercise.ExerciseRepository;
import com.hydroyura.eta.exercise.domain.interactive.InteractiveExercise;
import com.hydroyura.eta.exercise.domain.interactive.InteractiveExerciseRepository;
import java.time.Clock;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Одна транзакционная попытка сабмита: окна TTL/времени/попыток проверяются до проверки
 * ответов; серверная проверка через {@link CheckExercise}; финальный сабмит = {@code COMPLETED}
 * + начисление повторений за верные пункты + уведомление «завершил» после commit.
 */
@Slf4j
@RequiredArgsConstructor
@Transactional
public class SubmitInteractiveExerciseAttempt {

    private final InteractiveExerciseRepository repository;

    private final ExerciseRepository exerciseRepository;

    private final CheckExercise checkExercise;

    private final FindWords findWords;

    private final RecordWordReview recordWordReview;

    private final InteractiveExerciseNotifier notifier;

    private final InteractiveExerciseProperties properties;

    private final Clock clock;

    public SubmitInteractiveExerciseResult attempt(String token, String tokenHash, Map<String, String> form) {
        Objects.requireNonNull(token, "token must not be null");
        Objects.requireNonNull(tokenHash, "tokenHash must not be null");
        Objects.requireNonNull(form, "form must not be null");

        var now = clock.instant();
        var interactive = repository.findByTokenHash(tokenHash).orElse(null);
        if (interactive == null || interactive.isTtlExpired(now)) {
            return SubmitInteractiveExerciseResult.linkInvalid();
        }

        if (interactive.isCompleted()) {
            return SubmitInteractiveExerciseResult.result(buildCompletedResult(interactive, token));
        }

        if (!interactive.hasStarted() || interactive.isWindowExpired(now, properties.getTimeLimit())) {
            return SubmitInteractiveExerciseResult.timeExpired();
        }

        var exercise = exerciseRepository.findById(interactive.getExerciseId())
                .orElseThrow(() -> new IllegalStateException("Exercise not found: " + interactive.getExerciseId()));

        var answers = extractAnswers(form, exercise.getItems().size());
        var checkResult = checkExercise.execute(new CheckExerciseCommand(exercise.getId(), answers));
        var itemResults = checkResult.itemResults();
        var correctCount = itemResults.stream().filter(Boolean.TRUE::equals).count();
        var total = itemResults.size();
        var scorePercent = total == 0 ? 0 : (int) (100 * correctCount / total);
        var passed = scorePercent >= properties.getPassThresholdPercent();

        var finalAttempt = interactive.recordAttempt(itemResults, scorePercent, passed,
                properties.getAttempts(), now);
        if (finalAttempt) {
            recordReview(interactive, exercise, itemResults);
            registerNotifyCompleted(interactive, scorePercent, passed);
        }
        repository.save(interactive);

        return SubmitInteractiveExerciseResult.result(
                buildAttemptResult(interactive, token, itemResults, scorePercent, passed, !finalAttempt));
    }

    private ExerciseResultPageModel buildCompletedResult(InteractiveExercise interactive, String token) {
        return new ExerciseResultPageModel(token, interactive.getFinalItemResults(),
                interactive.getScorePercent(), interactive.isPassed(), false,
                interactive.getAttemptsUsed(), properties.getAttempts());
    }

    private ExerciseResultPageModel buildAttemptResult(InteractiveExercise interactive, String token,
            List<Boolean> itemResults, int scorePercent, boolean passed, boolean canRetry) {
        return new ExerciseResultPageModel(token, itemResults, scorePercent, passed, canRetry,
                interactive.getAttemptsUsed(), properties.getAttempts());
    }

    private void recordReview(InteractiveExercise interactive, Exercise exercise, List<Boolean> itemResults) {
        var wordInfos = findWords.findByDictionaryIdAndWordIds(interactive.getDictionaryId(),
                exercise.getWordInfoIds());
        var correctIds = determineWordIds(exercise, itemResults, wordInfos, true);
        var incorrectIds = determineWordIds(exercise, itemResults, wordInfos, false);
        incorrectIds.removeAll(correctIds);
        if (!correctIds.isEmpty() || !incorrectIds.isEmpty()) {
            recordWordReview.execute(interactive.getDictionaryId(), correctIds, incorrectIds);
        }
    }

    private Set<WordInfoId> determineWordIds(Exercise exercise, List<Boolean> itemResults,
            Set<WordProjection> words, boolean correct) {
        var ids = new HashSet<WordInfoId>();
        for (var i = 0; i < exercise.getItems().size(); i++) {
            if (i >= itemResults.size()) {
                continue;
            }
            var answeredCorrectly = Boolean.TRUE.equals(itemResults.get(i));
            if (correct != answeredCorrectly) {
                continue;
            }
            var item = exercise.getItems().get(i);
            var combined = item.sentence() + " " + String.join(" ", item.options());
            for (var word : words) {
                if (containsWord(combined, word.value())) {
                    ids.add(word.id());
                }
            }
        }
        return ids;
    }

    private static boolean containsWord(String text, String word) {
        if (word == null || word.isBlank()) {
            return false;
        }
        var pattern = Pattern.compile("(?i)\\b" + Pattern.quote(word) + "\\b");
        return pattern.matcher(text).find();
    }

    private List<String> extractAnswers(Map<String, String> form, int itemCount) {
        var answers = new ArrayList<String>();
        for (var i = 0; i < itemCount; i++) {
            answers.add(form.getOrDefault("answer" + i, ""));
        }
        return answers;
    }

    private void registerNotifyCompleted(InteractiveExercise interactive, int scorePercent, boolean passed) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {

            @Override
            public void afterCommit() {
                try {
                    notifier.notifyCompleted(interactive.getTeacherChatId(), interactive.getStudentName(),
                            scorePercent, passed);
                } catch (RuntimeException e) {
                    log.warn("Failed to notify exercise completed for chatId={}: {}",
                            interactive.getTeacherChatId(), e.getMessage());
                }
            }
        });
    }
}
