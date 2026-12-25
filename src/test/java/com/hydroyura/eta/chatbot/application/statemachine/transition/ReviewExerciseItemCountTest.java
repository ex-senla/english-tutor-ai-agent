package com.hydroyura.eta.chatbot.application.statemachine.transition;

import com.hydroyura.eta.dictionary.api.word.WordInfoId;
import com.hydroyura.eta.exercise.api.exercise.CatalogTopic;
import com.hydroyura.eta.exercise.api.exercise.CustomTopic;
import com.hydroyura.eta.exercise.api.exercise.ReviewTopic;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ReviewExerciseItemCountTest {

    @Test
    void shouldReturnTwiceTheDueWordsForReviewTopic() {
        assertThat(ReviewExerciseItemCount.forCommand(ReviewTopic.INSTANCE, Set.of(WordInfoId.generate())))
                .isEqualTo(2);
        assertThat(ReviewExerciseItemCount.forCommand(ReviewTopic.INSTANCE,
                Set.of(WordInfoId.generate(), WordInfoId.generate())))
                .isEqualTo(4);
        var ten = java.util.stream.IntStream.range(0, 10)
                .mapToObj(i -> WordInfoId.generate())
                .collect(java.util.stream.Collectors.toSet());
        assertThat(ReviewExerciseItemCount.forCommand(ReviewTopic.INSTANCE, ten)).isEqualTo(20);
    }

    @Test
    void shouldReturnNullForRegularTopics() {
        assertThat(ReviewExerciseItemCount.forCommand(new CatalogTopic("present-simple"),
                Set.of(WordInfoId.generate()))).isNull();
        assertThat(ReviewExerciseItemCount.forCommand(new CustomTopic("Past Perfect"),
                Set.of(WordInfoId.generate()))).isNull();
    }

    @Test
    void shouldReturnNullForReviewTopicWithEmptySelection() {
        assertThat(ReviewExerciseItemCount.forCommand(ReviewTopic.INSTANCE, Set.of())).isNull();
    }
}
