package com.hydroyura.eta.exercise.infrastructure.persistence;

import com.hydroyura.eta.exercise.api.exercise.CatalogTopic;
import com.hydroyura.eta.exercise.api.exercise.CustomTopic;
import com.hydroyura.eta.exercise.api.exercise.ExerciseId;
import com.hydroyura.eta.exercise.api.exercise.ExerciseTopic;
import com.hydroyura.eta.exercise.api.exercise.NoTopic;
import com.hydroyura.eta.exercise.api.exercise.ReviewTopic;
import com.hydroyura.eta.exercise.api.exercise.ExerciseType;
import com.hydroyura.eta.exercise.api.exercise.FeedbackRating;
import com.hydroyura.eta.exercise.domain.feedback.ExerciseFeedback;
import com.hydroyura.eta.exercise.domain.feedback.ExerciseFeedbackAggregate;
import com.hydroyura.eta.exercise.domain.feedback.ExerciseFeedbackEntry;
import com.hydroyura.eta.exercise.domain.feedback.ExerciseFeedbackRepository;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class JpaExerciseFeedbackRepository implements ExerciseFeedbackRepository {

    private final ExerciseFeedbackDataRepository dataRepository;

    private final ExerciseFeedbackJpaMapper mapper = new ExerciseFeedbackJpaMapper();

    public JpaExerciseFeedbackRepository(ExerciseFeedbackDataRepository dataRepository) {
        this.dataRepository = dataRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<ExerciseFeedback> findByExerciseId(ExerciseId exerciseId) {
        Objects.requireNonNull(exerciseId, "exerciseId must not be null");
        return dataRepository.findById(exerciseId.value()).map(mapper::toDomain);
    }

    @Override
    @Transactional
    public ExerciseFeedback save(ExerciseFeedback feedback) {
        Objects.requireNonNull(feedback, "feedback must not be null");
        dataRepository.upsert(
                feedback.getExerciseId().value(),
                feedback.getTeacherId().value(),
                feedback.getRating().name(),
                feedback.getRatedAt().atOffset(ZoneOffset.UTC));
        return feedback;
    }

    @Override
    @Transactional(readOnly = true)
    public List<ExerciseFeedbackEntry> findRecentByRating(FeedbackRating rating, int limit) {
        Objects.requireNonNull(rating, "rating must not be null");
        return dataRepository.findRecentByRating(rating.name(), limit).stream()
                .map(row -> new ExerciseFeedbackEntry(
                        new ExerciseId(row.getExerciseId()),
                        rating,
                        Objects.requireNonNull(row.getRatedAt(), "ratedAt must not be null"),
                        ExerciseType.valueOf(row.getExerciseType()),
                        readTopic(row.getTopicKind(), row.getTopic()),
                        row.getTotalBad()))
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<ExerciseFeedbackAggregate> aggregateByTopicAndType() {
        return dataRepository.aggregateByTopicAndType().stream()
                .map(row -> new ExerciseFeedbackAggregate(
                        readTopic(row.getTopicKind(), row.getTopic()),
                        ExerciseType.valueOf(row.getExerciseType()),
                        row.getGood(),
                        row.getBad()))
                .toList();
    }

    private static ExerciseTopic readTopic(String kind, String topic) {
        var topicKind = kind == null ? TopicKind.CUSTOM : TopicKind.valueOf(kind.toUpperCase(Locale.ROOT));
        return switch (topicKind) {
            case CATALOG -> new CatalogTopic(topic);
            case CUSTOM -> new CustomTopic(topic);
            case REVIEW -> ReviewTopic.INSTANCE;
            case NONE -> NoTopic.INSTANCE;
        };
    }
}
