package com.hydroyura.eta.exercise.application.usecase;

import com.hydroyura.eta.exercise.api.exercise.CheckExerciseCommand;
import com.hydroyura.eta.exercise.api.exercise.CheckExerciseResult;
import com.hydroyura.eta.exercise.api.exercise.ExerciseDto;
import com.hydroyura.eta.exercise.api.exercise.ExerciseNotFoundException;
import com.hydroyura.eta.exercise.application.validation.AnswerNormalizer;
import com.hydroyura.eta.exercise.domain.exercise.ExerciseRepository;
import com.hydroyura.eta.shared.api.Glyphs;
import java.util.ArrayList;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.springframework.transaction.annotation.Transactional;

/**
 * Одна транзакционная попытка проверки ответа упражнения.
 */
@RequiredArgsConstructor
@Transactional
public class CheckExerciseAttempt {

    private final ExerciseRepository repository;

    public CheckExerciseResult execute(CheckExerciseCommand command) {
        Objects.requireNonNull(command, "command must not be null");

        var exercise = repository.findById(command.exerciseId())
                .orElseThrow(() -> new ExerciseNotFoundException(command.exerciseId()));

        exercise.markAnswered();

        var expectedAnswers = exercise.getExpectedAnswers();
        var userAnswers = command.answers();

        var feedbackLines = new ArrayList<String>();
        var itemResults = new ArrayList<Boolean>();
        var correct = userAnswers.size() == expectedAnswers.size();
        for (var i = 0; i < expectedAnswers.size(); i++) {
            var hasAnswer = i < userAnswers.size() && !userAnswers.get(i).isEmpty();
            var itemCorrect = hasAnswer
                    && AnswerNormalizer.equivalent(userAnswers.get(i), expectedAnswers.get(i));
            itemResults.add(itemCorrect);
            if (!itemCorrect) {
                correct = false;
            }
            feedbackLines.add((i + 1) + ") " + (itemCorrect ? Glyphs.VERDICT_CORRECT
                    : Glyphs.VERDICT_WRONG + " (ожидалось: " + expectedAnswers.get(i) + ")"));
        }

        if (correct) {
            exercise.markChecked();
        }

        repository.save(exercise);

        var dto = new ExerciseDto(
                exercise.getId(),
                exercise.getType(),
                exercise.getTopic(),
                exercise.getThematicTopic(),
                exercise.getContent(),
                exercise.getExpectedAnswers(),
                exercise.getItems(),
                exercise.getStatus()
        );

        return new CheckExerciseResult(correct, String.join("\n", feedbackLines), dto, itemResults);
    }
}
