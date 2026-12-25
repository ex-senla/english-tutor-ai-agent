package com.hydroyura.eta.exercise.application.usecase;

import com.hydroyura.eta.exercise.api.exercise.CatalogTopic;
import com.hydroyura.eta.exercise.api.exercise.CustomTopic;
import com.hydroyura.eta.exercise.api.exercise.ExerciseFeedbackOverview;
import com.hydroyura.eta.exercise.api.exercise.ExerciseFeedbackQuery;
import com.hydroyura.eta.exercise.api.exercise.ExerciseTopic;
import com.hydroyura.eta.exercise.api.exercise.ExerciseTopics;
import com.hydroyura.eta.exercise.api.exercise.NoTopic;
import com.hydroyura.eta.exercise.api.exercise.ReviewTopic;
import com.hydroyura.eta.exercise.api.exercise.ExerciseType;
import com.hydroyura.eta.exercise.api.exercise.FeedbackAggregateView;
import com.hydroyura.eta.exercise.api.exercise.FeedbackBadView;
import com.hydroyura.eta.exercise.api.exercise.FeedbackRating;
import com.hydroyura.eta.exercise.domain.feedback.ExerciseFeedbackRepository;
import java.util.Comparator;
import java.util.Objects;

/**
 * Витрина качества упражнений: последние 👎-оценки (≤ 10 от новых к старым), их общее число в БД и
 * полный агрегат по темам и типам с детерминированной сортировкой (доля 👎 убыв., затем тема, затем
 * тип). Отображаемое имя темы строится по полному каталогу (включая снятые с публикации темы) или
 * равно введённому тексту «своей темы»; slug вне каталога v2 возвращается как есть.
 */
public class ExerciseFeedbackQueryUseCase implements ExerciseFeedbackQuery {

    static final int RECENT_BAD_LIMIT = 10;

    private final ExerciseFeedbackRepository feedbackRepository;

    private final ExerciseTopics exerciseTopics;

    public ExerciseFeedbackQueryUseCase(ExerciseFeedbackRepository feedbackRepository,
            ExerciseTopics exerciseTopics) {
        this.feedbackRepository = Objects.requireNonNull(feedbackRepository, "feedbackRepository must not be null");
        this.exerciseTopics = Objects.requireNonNull(exerciseTopics, "exerciseTopics must not be null");
    }

    @Override
    public ExerciseFeedbackOverview overview() {
        var entries = feedbackRepository.findRecentByRating(FeedbackRating.BAD, RECENT_BAD_LIMIT);
        var totalBad = entries.isEmpty() ? 0L : entries.getFirst().totalForRating();
        var recentBad = entries.stream()
                .map(entry -> new FeedbackBadView(entry.exerciseId(), displayTopic(entry.topic()), entry.type(),
                        entry.ratedAt()))
                .toList();

        var aggregates = feedbackRepository.aggregateByTopicAndType().stream()
                .map(aggregate -> new AggregateRow(aggregate.topic(), displayTopic(aggregate.topic()),
                        aggregate.type(), aggregate.good(), aggregate.bad()))
                .sorted(AGGREGATE_ORDER)
                .map(row -> new FeedbackAggregateView(row.display(), row.type(), row.good(), row.bad()))
                .toList();

        return new ExerciseFeedbackOverview(recentBad, totalBad, aggregates);
    }

    private String displayTopic(ExerciseTopic topic) {
        return exerciseTopics.displayTopic(topic);
    }

    /**
     * Детерминированный порядок: доля 👎 по убыванию, затем {@code topicDisplay} лексикографически,
     * затем имя {@code ExerciseType}; при полном равенстве — по значению темы.
     */
    private static final Comparator<AggregateRow> AGGREGATE_ORDER = Comparator
            .comparingDouble(AggregateRow::badShare)
            .reversed()
            .thenComparing(AggregateRow::display)
            .thenComparing(row -> row.type().name())
            .thenComparing(row -> topicKey(row.topic()));

    private static String topicKey(ExerciseTopic topic) {
        return switch (topic) {
            case CatalogTopic catalog -> "c:" + catalog.slug();
            case CustomTopic custom -> "u:" + custom.name();
            case ReviewTopic ignored -> "r:review";
            case NoTopic ignored -> "n:none";
        };
    }

    private record AggregateRow(ExerciseTopic topic, String display, ExerciseType type, long good, long bad) {

        double badShare() {
            var total = good + bad;
            return total == 0 ? 0.0 : (double) bad / total;
        }
    }
}
