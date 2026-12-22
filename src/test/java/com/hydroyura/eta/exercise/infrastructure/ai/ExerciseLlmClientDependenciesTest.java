package com.hydroyura.eta.exercise.infrastructure.ai;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Modifier;
import java.util.Arrays;
import org.junit.jupiter.api.Test;

/** T-P3-09 / X-2: адаптер LLM не зависит от каталога тем, политики доступа и типов упражнений. */
class ExerciseLlmClientDependenciesTest {

    @Test
    void adapterShouldNotDependOnCatalogAccessOrTypes() {
        var dependencyTypes = Arrays.stream(SpringAiExerciseLlmClient.class.getDeclaredConstructors())
                .flatMap(constructor -> Arrays.stream(constructor.getParameterTypes()))
                .map(Class::getName)
                .toList();
        var fieldTypes = Arrays.stream(SpringAiExerciseLlmClient.class.getDeclaredFields())
                .filter(field -> !Modifier.isStatic(field.getModifiers()))
                .map(field -> field.getType().getName())
                .toList();

        assertThat(dependencyTypes).isNotEmpty()
                .noneMatch(name -> name.contains(".exercise.application.topic.")
                        || name.contains(".exercise.application.access.")
                        || name.contains(".exercise.application.type.")
                        || name.contains(".exercise.application.prompt.")
                        || name.contains(".exercise.api.exercise.TopicAccess")
                        || name.contains(".exercise.api.exercise.ExerciseType")
                        || name.contains(".teacher."));
        assertThat(fieldTypes).containsExactlyInAnyOrderElementsOf(dependencyTypes);
    }
}
