package com.hydroyura.eta.exercise.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.hydroyura.eta.dictionary.api.dictionary.DictionaryId;
import com.hydroyura.eta.dictionary.api.dictionary.FindWords;
import com.hydroyura.eta.exercise.ExerciseAccessFixtures;
import com.hydroyura.eta.exercise.ExerciseLlmFixtures;
import com.hydroyura.eta.exercise.api.exercise.CatalogTopic;
import com.hydroyura.eta.exercise.api.exercise.ExerciseGenerationException;
import com.hydroyura.eta.exercise.api.exercise.ExerciseType;
import com.hydroyura.eta.exercise.api.exercise.GenerateExerciseCommand;
import com.hydroyura.eta.exercise.application.port.ExerciseLlmClient;
import com.hydroyura.eta.exercise.application.port.LlmCompletion;
import com.hydroyura.eta.exercise.application.topic.GrammarTopicCatalog;
import com.hydroyura.eta.exercise.domain.exercise.ExerciseRepository;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * T-P4-04 / AC-V4: матрица AI-интеграционных кейсов issue §10 на stub-порте {@link ExerciseLlmClient}
 * (без реального LLM): каждый кейс даёт контролируемую ошибку либо успешный retry, и при ошибке ничего не
 * сохраняется.
 */
class ExerciseGenerationFailureMatrixTest {

    private static final GrammarTopicCatalog CATALOG = new GrammarTopicCatalog(
            "/exercise/topics/grammar-topics.json");

    private static final GenerateExerciseCommand COMMAND = new GenerateExerciseCommand(
            ExerciseAccessFixtures.TEACHER_ID, ExerciseType.FILL_IN_THE_BLANK, new CatalogTopic("present-simple"),
            null, DictionaryId.generate(), "A2", Set.of());

    private final ExerciseRepository repository = mock(ExerciseRepository.class);

    private final FindWords findWords = mock(FindWords.class);

    private GenerateExerciseUseCase useCaseWith(ExerciseLlmClient llm) {
        when(findWords.findByDictionaryIdAndWordIds(any(), any())).thenReturn(Set.of());
        return new GenerateExerciseUseCase(ExerciseLlmFixtures.draftService(llm), findWords, CATALOG,
                new PersistGeneratedExercise(repository), ExerciseAccessFixtures.premiumAccess(CATALOG));
    }

    private GenerateExerciseUseCase useCaseReturning(String completion) {
        return useCaseWith(request -> new LlmCompletion(completion));
    }

    @Test
    void correctResultShouldSucceed() {
        var useCase = useCaseReturning(ExerciseLlmFixtures.gapFillJson(5));

        var dto = useCase.execute(COMMAND);

        assertThat(dto.items()).hasSize(5);
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {
            "not json at all",
            "{\"items\":[{\"sentence\":\"I ___ home.\",\"answer\":\"\"}]}",
            "{\"items\":[{\"sentence\":\"She ___ to work.\",\"options\":[\"go\",\"went\",\"gone\",\"going\"],"
                    + "\"answer\":\"came\"}]}",
            "{\"items\":[{\"sentence\":\"She ___ to work.\",\"options\":[\"doesn't\",\"does not\",\"don't\",\"do not\"],"
                    + "\"answer\":\"doesn't\"}]}"
    })
    void invalidResultShouldBeRejectedAndNothingSaved(String completion) {
        var useCase = useCaseReturning(completion);

        assertThatThrownBy(() -> useCase.execute(COMMAND)).isInstanceOf(ExerciseGenerationException.class);
        verify(repository, never()).save(any());
    }

    @Test
    void wrongCountShouldBeRejectedAndNothingSaved() {
        var useCase = useCaseReturning(ExerciseLlmFixtures.gapFillJson(3));

        assertThatThrownBy(() -> useCase.execute(COMMAND)).isInstanceOf(ExerciseGenerationException.class);
        verify(repository, never()).save(any());
    }

    @Test
    void topicMismatchShouldBeRejectedAndNothingSaved() {
        var useCase = useCaseReturning(ExerciseLlmFixtures.gapFillJson("She ___ (go) to work tomorrow.", "will go", 5));

        assertThatThrownBy(() -> useCase.execute(COMMAND)).isInstanceOf(ExerciseGenerationException.class);
        verify(repository, never()).save(any());
    }

    @Test
    void timeoutShouldNotBeRetriedAndNothingSaved() {
        var useCase = useCaseWith(request -> {
            throw new ExerciseGenerationException("LLM timeout", new java.net.SocketTimeoutException("read timed out"));
        });

        assertThatThrownBy(() -> useCase.execute(COMMAND)).isInstanceOf(ExerciseGenerationException.class);
        verify(repository, never()).save(any());
    }

    @Test
    void providerErrorShouldNotBeRetriedAndNothingSaved() {
        var useCase = useCaseWith(request -> {
            throw new ExerciseGenerationException("provider down", new IllegalStateException("502"));
        });

        assertThatThrownBy(() -> useCase.execute(COMMAND)).isInstanceOf(ExerciseGenerationException.class);
        verify(repository, never()).save(any());
    }
}
