package com.hydroyura.eta.exercise.domain.feedback;

import com.hydroyura.eta.exercise.api.exercise.ExerciseId;
import com.hydroyura.eta.exercise.api.exercise.FeedbackRating;
import java.util.List;
import java.util.Optional;

/**
 * Порт хранения оценок упражнений.
 *
 * <p>{@link #save(ExerciseFeedback)} семантически является upsert'ом: вставка или обновление
 * существующей строки по {@code exerciseId}, устойчиво к гонке двойного нажатия.</p>
 */
public interface ExerciseFeedbackRepository {

    Optional<ExerciseFeedback> findByExerciseId(ExerciseId exerciseId);

    ExerciseFeedback save(ExerciseFeedback feedback);

    List<ExerciseFeedbackEntry> findRecentByRating(FeedbackRating rating, int limit);

    List<ExerciseFeedbackAggregate> aggregateByTopicAndType();
}
