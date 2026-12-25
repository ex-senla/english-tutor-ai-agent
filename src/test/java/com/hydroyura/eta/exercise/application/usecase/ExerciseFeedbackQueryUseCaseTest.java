package com.hydroyura.eta.exercise.application.usecase;

import com.hydroyura.eta.exercise.api.exercise.CatalogTopic;
import com.hydroyura.eta.exercise.api.exercise.CustomTopic;
import com.hydroyura.eta.exercise.api.exercise.ExerciseId;
import com.hydroyura.eta.exercise.api.exercise.ExerciseType;
import com.hydroyura.eta.exercise.api.exercise.FeedbackRating;
import com.hydroyura.eta.exercise.application.topic.GrammarTopicCatalog;
import com.hydroyura.eta.exercise.domain.feedback.ExerciseFeedbackAggregate;
import com.hydroyura.eta.exercise.domain.feedback.ExerciseFeedbackEntry;
import com.hydroyura.eta.exercise.domain.feedback.ExerciseFeedbackRepository;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ExerciseFeedbackQueryUseCaseTest {

    private static final GrammarTopicCatalog CATALOG = new GrammarTopicCatalog("/exercise/topics/grammar-topics.json");

    private static final Instant T1 = Instant.parse("2026-01-01T10:00:00Z");

    private ExerciseFeedbackRepository feedbackRepository;

    private ExerciseFeedbackQueryUseCase useCase;

    @BeforeEach
    void setUp() {
        feedbackRepository = mock(ExerciseFeedbackRepository.class);
        useCase = new ExerciseFeedbackQueryUseCase(feedbackRepository, CATALOG);
    }

    @Test
    void shouldReturnRecentBadWithTotalAndResolvedTopicNames() {
        var badId = ExerciseId.generate();
        var entries = new ArrayList<ExerciseFeedbackEntry>();
        for (var i = 0; i < 10; i++) {
            entries.add(new ExerciseFeedbackEntry(ExerciseId.generate(), FeedbackRating.BAD,
                    T1.minusSeconds(i), ExerciseType.FILL_IN_THE_BLANK, new CatalogTopic("present-simple"), 15L));
        }
        entries.set(0, new ExerciseFeedbackEntry(badId, FeedbackRating.BAD, T1, ExerciseType.MULTIPLE_CHOICE,
                new CustomTopic("Travel"), 15L));
        entries.set(1, new ExerciseFeedbackEntry(ExerciseId.generate(), FeedbackRating.BAD, T1.minusSeconds(1),
                ExerciseType.FILL_IN_THE_BLANK, new CatalogTopic("wh-questions"), 15L));
        when(feedbackRepository.findRecentByRating(FeedbackRating.BAD, 10)).thenReturn(entries);
        when(feedbackRepository.aggregateByTopicAndType()).thenReturn(List.of());

        var overview = useCase.overview();

        verify(feedbackRepository).findRecentByRating(FeedbackRating.BAD, 10);
        assertThat(overview.totalBad()).isEqualTo(15L);
        assertThat(overview.recentBad()).hasSize(10);
        assertThat(overview.recentBad().get(0))
                .isEqualTo(new com.hydroyura.eta.exercise.api.exercise.FeedbackBadView(badId, "Travel",
                        ExerciseType.MULTIPLE_CHOICE, T1));
        // тема-черновик отображается путём по полному каталогу, а не slug
        assertThat(overview.recentBad().get(1).topicDisplay())
                .isEqualTo("Sentence Structure › Questions › Wh-questions");
        assertThat(overview.recentBad().get(2).topicDisplay()).isEqualTo(
                "Tenses and Aspects › Present › Present Simple");
    }

    @Test
    void shouldReturnZeroTotalBadAndEmptyListsWhenNoFeedback() {
        when(feedbackRepository.findRecentByRating(FeedbackRating.BAD, 10)).thenReturn(List.of());
        when(feedbackRepository.aggregateByTopicAndType()).thenReturn(List.of());

        var overview = useCase.overview();

        assertThat(overview.recentBad()).isEmpty();
        assertThat(overview.aggregates()).isEmpty();
        assertThat(overview.totalBad()).isZero();
    }

    @Test
    void unknownCatalogSlugShouldFallBackToSlugWithoutException() {
        var unknownId = ExerciseId.generate();
        when(feedbackRepository.findRecentByRating(FeedbackRating.BAD, 10)).thenReturn(List.of(
                new ExerciseFeedbackEntry(unknownId, FeedbackRating.BAD, T1, ExerciseType.FILL_IN_THE_BLANK,
                        new CatalogTopic("legacy-v1-topic"), 1L)));
        when(feedbackRepository.aggregateByTopicAndType()).thenReturn(List.of());

        var overview = useCase.overview();

        assertThat(overview.recentBad()).singleElement()
                .extracting(com.hydroyura.eta.exercise.api.exercise.FeedbackBadView::topicDisplay)
                .isEqualTo("legacy-v1-topic");
        assertThat(overview.totalBad()).isEqualTo(1L);
    }

    @Test
    void shouldSortAggregatesByBadShareDescThenTopicThenType() {
        when(feedbackRepository.findRecentByRating(FeedbackRating.BAD, 10)).thenReturn(List.of());
        when(feedbackRepository.aggregateByTopicAndType()).thenReturn(List.of(
                new ExerciseFeedbackAggregate(new CatalogTopic("past-simple"), ExerciseType.FILL_IN_THE_BLANK, 2, 1),
                new ExerciseFeedbackAggregate(new CatalogTopic("present-simple"), ExerciseType.MULTIPLE_CHOICE, 1, 2),
                new ExerciseFeedbackAggregate(new CatalogTopic("present-continuous"),
                        ExerciseType.FILL_IN_THE_BLANK, 0, 1)));

        var overview = useCase.overview();

        assertThat(overview.aggregates()).extracting(a -> a.type() + "|" + a.topicDisplay())
                .containsExactly(
                        "FILL_IN_THE_BLANK|Tenses and Aspects › Present › Present Continuous",
                        "MULTIPLE_CHOICE|Tenses and Aspects › Present › Present Simple",
                        "FILL_IN_THE_BLANK|Tenses and Aspects › Past › Past Simple");
    }

    @Test
    void equalBadSharesShouldTieBreakByTopicDisplayThenType() {
        when(feedbackRepository.findRecentByRating(FeedbackRating.BAD, 10)).thenReturn(List.of());
        when(feedbackRepository.aggregateByTopicAndType()).thenReturn(List.of(
                new ExerciseFeedbackAggregate(new CatalogTopic("present-simple"), ExerciseType.MULTIPLE_CHOICE, 1, 1),
                new ExerciseFeedbackAggregate(new CatalogTopic("past-simple"), ExerciseType.FILL_IN_THE_BLANK, 2, 2),
                new ExerciseFeedbackAggregate(new CatalogTopic("past-simple"), ExerciseType.MULTIPLE_CHOICE, 1, 1)));

        var overview = useCase.overview();

        // 1/2 == 2/4: сначала по теме (Past Simple раньше Present Simple), затем по типу
        assertThat(overview.aggregates()).extracting(a -> a.type() + "|" + a.topicDisplay())
                .containsExactly(
                        "FILL_IN_THE_BLANK|Tenses and Aspects › Past › Past Simple",
                        "MULTIPLE_CHOICE|Tenses and Aspects › Past › Past Simple",
                        "MULTIPLE_CHOICE|Tenses and Aspects › Present › Present Simple");
    }

    @Test
    void aggregatesShouldResolveCustomAndUnknownTopics() {
        when(feedbackRepository.findRecentByRating(FeedbackRating.BAD, 10)).thenReturn(List.of());
        when(feedbackRepository.aggregateByTopicAndType()).thenReturn(List.of(
                new ExerciseFeedbackAggregate(new CustomTopic("Sport"), ExerciseType.FILL_IN_THE_BLANK, 1, 0),
                new ExerciseFeedbackAggregate(new CatalogTopic("legacy-v1-topic"), ExerciseType.FILL_IN_THE_BLANK,
                        0, 0)));

        var overview = useCase.overview();

        assertThat(overview.aggregates()).extracting(a -> a.topicDisplay())
                .containsExactlyInAnyOrder("Sport", "legacy-v1-topic");
    }
}
