package com.hydroyura.eta.chatbot.application.statemachine.transition;

import com.hydroyura.eta.dictionary.api.word.WordInfoId;
import com.hydroyura.eta.exercise.api.exercise.ExerciseTopic;
import com.hydroyura.eta.exercise.api.exercise.ReviewTopic;
import java.util.Objects;
import java.util.Set;

/**
 * Единственное место правила числа пунктов упражнения «на повторение» (issue #102, design D15/F9):
 * {@code 2 × dueCount} для {@link ReviewTopic} с непустым набором слов, иначе {@code null}
 * (обычный поток; защитный случай пустого набора — {@code null}, а не {@code 0}).
 */
public final class ReviewExerciseItemCount {

    private ReviewExerciseItemCount() {
    }

    public static Integer forCommand(ExerciseTopic topic, Set<WordInfoId> wordIds) {
        Objects.requireNonNull(topic, "topic must not be null");
        Objects.requireNonNull(wordIds, "wordIds must not be null");
        if (topic instanceof ReviewTopic && !wordIds.isEmpty()) {
            return 2 * wordIds.size();
        }
        return null;
    }
}
