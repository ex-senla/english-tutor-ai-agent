package com.hydroyura.eta.exercise.application.topic;

import com.hydroyura.eta.exercise.ExerciseAccessFixtures;
import com.hydroyura.eta.exercise.ExerciseLlmFixtures;
import com.hydroyura.eta.dictionary.api.dictionary.DictionaryId;
import com.hydroyura.eta.dictionary.api.dictionary.FindWords;
import com.hydroyura.eta.exercise.api.exercise.CatalogTopic;
import com.hydroyura.eta.exercise.api.exercise.ExerciseType;
import com.hydroyura.eta.exercise.api.exercise.GenerateExerciseCommand;
import com.hydroyura.eta.exercise.application.usecase.GenerateExerciseUseCase;
import com.hydroyura.eta.exercise.application.usecase.PersistGeneratedExercise;
import com.hydroyura.eta.exercise.domain.exercise.ExerciseRepository;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Расширяемость данными (C-11, AC-C7): добавление листа с полной спецификацией и
 * {@code published ∧ enabled} делает тему видимой и принимаемой генерацией без правок Java-кода;
 * удаление спецификации валит старт. Фикстуры {@code v2/add-topic*}.
 */
class AddTopicWithoutCodeTest {

    private static final String WITH_SPEC = "/exercise/topics/v2/add-topic/grammar-topics.json";

    private static final String WITHOUT_SPEC = "/exercise/topics/v2/add-topic-without-spec/grammar-topics.json";

    @Test
    void newTopicShouldBeVisibleSearchableAndHaveSpecificationWithoutCodeChanges() {
        var catalog = new GrammarTopicCatalog(WITH_SPEC);

        assertThat(catalog.children("basics")).extracting(t -> t.slug()).containsExactly("existing-topic",
                "brand-new-topic");
        assertThat(catalog.search("brand new")).extracting(t -> t.slug()).containsExactly("brand-new-topic");
        assertThat(catalog.findSelectable("brand-new-topic")).isPresent();
        assertThat(catalog.topicSpec("brand-new-topic")).isPresent();
        assertThat(catalog.find("brand-new-topic").orElseThrow().cefrLevels()).containsExactly("A2", "B1");
    }

    @Test
    void generationShouldAcceptNewTopic() {
        var catalog = new GrammarTopicCatalog(WITH_SPEC);
        var findWords = mock(FindWords.class);
        when(findWords.findByDictionaryIdAndWordIds(any(), any())).thenReturn(Set.of());
        var useCase = new GenerateExerciseUseCase(
                ExerciseLlmFixtures.draftService(
                        request -> ExerciseLlmFixtures.completion(ExerciseType.FILL_IN_THE_BLANK, 5)),
                findWords, catalog, new PersistGeneratedExercise(mock(ExerciseRepository.class)),
                ExerciseAccessFixtures.premiumAccess(catalog));

        var dto = useCase.execute(new GenerateExerciseCommand(ExerciseAccessFixtures.TEACHER_ID,
                ExerciseType.FILL_IN_THE_BLANK,
                new CatalogTopic("brand-new-topic"), null, DictionaryId.generate(), "A2", Set.of()));

        assertThat(dto.topic()).isEqualTo(new CatalogTopic("brand-new-topic"));
    }

    @Test
    void removingSpecificationShouldFailStartup() {
        assertThatThrownBy(() -> new GrammarTopicCatalog(WITHOUT_SPEC))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("brand-new-topic")
                .hasMessageContaining("no specification file");
    }
}
