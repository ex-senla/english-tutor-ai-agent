package com.hydroyura.eta.exercise.application.prompt;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * T-P3-11: устаревшие ресурсы и классы старого конвейера удалены — слой темы строится только из спецификаций,
 * отдельных текстовых промптов на тему и на тип «с плейсхолдерами» больше нет.
 */
class PromptFragmentsRemovedTest {

    @ParameterizedTest
    @ValueSource(strings = {"/exercise/topics/prompts/present-simple.txt",
            "/exercise/topics/prompts/second-conditional.txt",
            "/exercise/examples.MD",
            "/exercise/prompts/fill-in-blank-system.txt",
            "/exercise/prompts/multiple-choice-system.txt"})
    void obsoleteResourcesShouldBeGone(String resource) {
        assertThat(PromptFragmentsRemovedTest.class.getResource(resource)).as(resource).isNull();
    }

    @Test
    void topicPromptDirectoryShouldNotExistInSources() {
        assertThat(Path.of("src", "main", "resources", "exercise", "topics", "prompts")).doesNotExist();
    }

    @ParameterizedTest
    @ValueSource(strings = {"com.hydroyura.eta.exercise.infrastructure.ai.AiExerciseItem",
            "com.hydroyura.eta.exercise.infrastructure.ai.AiExerciseResponse",
            "com.hydroyura.eta.exercise.infrastructure.ai.SpringAiExerciseGenerator",
            "com.hydroyura.eta.exercise.application.port.ExerciseGenerator"})
    void oldGenerationClassesShouldBeGone(String className) {
        assertThatThrownBy(() -> Class.forName(className)).isInstanceOf(ClassNotFoundException.class);
    }

    @Test
    void obsoleteTestsShouldBeGone() {
        for (var test : List.of("FreeTopicPromptContractTest", "PromptFragmentsResourcesTest")) {
            assertThat(Path.of("src", "test", "java", "com", "hydroyura", "eta", "exercise", "application", "topic",
                    test + ".java")).as(test).doesNotExist();
        }
        assertThat(Files.exists(Path.of("src", "test", "java", "com", "hydroyura", "eta", "exercise",
                "infrastructure", "ai", "SpringAiExerciseGeneratorTest.java"))).isFalse();
    }
}
