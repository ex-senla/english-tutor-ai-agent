package com.hydroyura.eta.exercise.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.hydroyura.eta.dictionary.api.dictionary.DictionaryId;
import com.hydroyura.eta.exercise.ExerciseAccessFixtures;
import com.hydroyura.eta.exercise.ExerciseLlmFixtures;
import com.hydroyura.eta.exercise.api.exercise.CatalogTopic;
import com.hydroyura.eta.exercise.api.exercise.ExerciseGenerationException;
import com.hydroyura.eta.exercise.api.exercise.ExerciseType;
import com.hydroyura.eta.exercise.api.exercise.GenerateExerciseCommand;
import com.hydroyura.eta.exercise.api.exercise.InsufficientMatchingPairsException;
import com.hydroyura.eta.exercise.api.exercise.NoTopic;
import com.hydroyura.eta.exercise.application.port.ExerciseLlmClient;
import com.hydroyura.eta.exercise.application.port.WordData;
import com.hydroyura.eta.exercise.application.topic.GrammarTopicCatalog;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Issue #103, D3: единая точка сборки черновика (LLM ↔ детерминированная). */
class ExerciseDraftComposerTest {

    private static final GrammarTopicCatalog CATALOG = new GrammarTopicCatalog("/exercise/topics/grammar-topics.json");

    private static Set<WordData> matchingWords(int count) {
        var words = new LinkedHashSet<WordData>();
        for (var i = 1; i <= count; i++) {
            words.add(new WordData("word" + i, List.of("перевод" + i), "NOUN"));
        }
        return words;
    }

    @Test
    void llmTypeShouldResolveTopicAndCallDraftService() {
        var llm = mock(ExerciseLlmClient.class);
        when(llm.complete(any())).thenReturn(ExerciseLlmFixtures.completion(ExerciseType.FILL_IN_THE_BLANK, 5));
        var composer = ExerciseLlmFixtures.composer(llm, CATALOG);

        var draft = composer.compose(new GenerateExerciseCommand(ExerciseAccessFixtures.TEACHER_ID,
                ExerciseType.FILL_IN_THE_BLANK, new CatalogTopic("present-simple"), null, DictionaryId.generate(),
                "B1", Set.of()), Set.of());

        assertThat(draft.items()).hasSize(5);
        verify(llm).complete(any());
    }

    @Test
    void deterministicTypeShouldComposeWithoutCallingLlm() {
        var llm = mock(ExerciseLlmClient.class);
        var composer = ExerciseLlmFixtures.composer(llm, CATALOG);

        var draft = composer.compose(new GenerateExerciseCommand(ExerciseAccessFixtures.TEACHER_ID,
                ExerciseType.MATCHING, NoTopic.INSTANCE, null, DictionaryId.generate(), "B1", Set.of()),
                matchingWords(5));

        assertThat(draft.items()).hasSize(5);
        assertThat(draft.expectedAnswers()).containsExactlyInAnyOrder("перевод1", "перевод2", "перевод3",
                "перевод4", "перевод5");
        assertThat(draft.content()).startsWith("1. word1\nA) ");
        org.mockito.Mockito.verifyNoInteractions(llm);
    }

    @Test
    void deterministicTypeShouldPropagateInsufficientMatchingPairs() {
        var composer = ExerciseLlmFixtures.composer(mock(ExerciseLlmClient.class), CATALOG);

        assertThatThrownBy(() -> composer.compose(new GenerateExerciseCommand(ExerciseAccessFixtures.TEACHER_ID,
                ExerciseType.MATCHING, NoTopic.INSTANCE, null, DictionaryId.generate(), "B1", Set.of()),
                matchingWords(3)))
                .isInstanceOf(InsufficientMatchingPairsException.class)
                .isInstanceOfSatisfying(InsufficientMatchingPairsException.class, e -> {
                    assertThat(e.availablePairs()).isEqualTo(3);
                    assertThat(e.requiredPairs()).isEqualTo(4);
                });
    }

    @Test
    void noTopicShouldNotBeAcceptedForLlmType() {
        var composer = ExerciseLlmFixtures.composer(mock(ExerciseLlmClient.class), CATALOG);

        assertThatThrownBy(() -> composer.compose(new GenerateExerciseCommand(ExerciseAccessFixtures.TEACHER_ID,
                ExerciseType.FILL_IN_THE_BLANK, NoTopic.INSTANCE, null, DictionaryId.generate(), "B1", Set.of()),
                Set.of()))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void deterministicValidSetShouldPassValidation() {
        var registry = new SimpleMeterRegistry();
        var llm = mock(ExerciseLlmClient.class);
        var composer = ExerciseLlmFixtures.composer(ExerciseLlmFixtures.draftService(llm, registry), CATALOG);

        var draft = composer.compose(new GenerateExerciseCommand(ExerciseAccessFixtures.TEACHER_ID,
                ExerciseType.MATCHING, NoTopic.INSTANCE, null, DictionaryId.generate(), "A1", Set.of()),
                matchingWords(6));

        assertThat(draft.items()).hasSize(6);
        assertThat(registry.find("eta.llm.call").meters()).isEmpty();
        assertThat(registry.find("eta.llm.call.errors").meters()).isEmpty();
        org.mockito.Mockito.verifyNoInteractions(llm);
    }

    @Test
    void deterministicSetWithDuplicateTranslationsShouldThrowInsufficientPairs() {
        var composer = ExerciseLlmFixtures.composer(mock(ExerciseLlmClient.class), CATALOG);
        var duplicateWords = new LinkedHashSet<WordData>();
        for (var i = 1; i <= 4; i++) {
            duplicateWords.add(new WordData("word" + i, List.of("один"), "NOUN"));
        }

        assertThatThrownBy(() -> composer.compose(new GenerateExerciseCommand(
                ExerciseAccessFixtures.TEACHER_ID, ExerciseType.MATCHING, NoTopic.INSTANCE, null,
                DictionaryId.generate(), "A1", Set.of()), duplicateWords))
                .isInstanceOf(ExerciseGenerationException.class)
                .isInstanceOfSatisfying(InsufficientMatchingPairsException.class, e -> assertThat(e.availablePairs())
                        .isZero());
    }
}
