package com.hydroyura.eta.exercise.application.usecase;

import com.hydroyura.eta.exercise.api.exercise.ExerciseDto;
import com.hydroyura.eta.exercise.api.exercise.ExerciseId;
import com.hydroyura.eta.exercise.api.exercise.FindExercise;
import com.hydroyura.eta.exercise.domain.exercise.Exercise;
import com.hydroyura.eta.exercise.domain.exercise.ExerciseRepository;
import java.util.Objects;
import java.util.Optional;

public class FindExerciseUseCase implements FindExercise {

    private final ExerciseRepository repository;

    public FindExerciseUseCase(ExerciseRepository repository) {
        this.repository = Objects.requireNonNull(repository, "repository must not be null");
    }

    @Override
    public Optional<ExerciseDto> findById(ExerciseId id) {
        Objects.requireNonNull(id, "id must not be null");
        return repository.findById(id).map(this::toDto);
    }

    private ExerciseDto toDto(Exercise exercise) {
        return new ExerciseDto(exercise.getId(), exercise.getType(), exercise.getTopic(),
                exercise.getThematicTopic(), exercise.getContent(), exercise.getExpectedAnswers(),
                exercise.getItems(), exercise.getStatus());
    }
}
