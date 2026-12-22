package com.hydroyura.eta.exercise.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import com.hydroyura.eta.dictionary.api.dictionary.DictionaryId;
import com.hydroyura.eta.dictionary.api.dictionary.FindWords;
import com.hydroyura.eta.exercise.ExerciseAccessFixtures;
import com.hydroyura.eta.exercise.api.exercise.CatalogTopic;
import com.hydroyura.eta.exercise.api.exercise.ExerciseType;
import com.hydroyura.eta.exercise.api.exercise.GenerateExerciseCommand;
import com.hydroyura.eta.exercise.application.config.properties.ExerciseGenerationProperties;
import com.hydroyura.eta.exercise.application.port.LlmCompletion;
import com.hydroyura.eta.exercise.application.port.LlmRequest;
import com.hydroyura.eta.exercise.application.prompt.PromptAssembler;
import com.hydroyura.eta.exercise.application.prompt.PromptResources;
import com.hydroyura.eta.exercise.application.topic.GrammarTopicCatalog;
import com.hydroyura.eta.exercise.application.type.CandidateItem;
import com.hydroyura.eta.exercise.application.type.ExerciseTypeContract;
import com.hydroyura.eta.exercise.application.type.ExerciseTypeContracts;
import com.hydroyura.eta.exercise.application.type.GapFillContract;
import com.hydroyura.eta.exercise.application.validation.ExerciseValidator;
import com.hydroyura.eta.exercise.application.validation.Violation;
import com.hydroyura.eta.exercise.domain.exercise.ExerciseRepository;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

/**
 * T-P3-08 / AC-T3: канарейка расширяемости. Тип с собственной схемой ответа, правилами промпта и отображением
 * (фикстурный контракт на месте {@code MULTIPLE_CHOICE}) проходит весь поток генерации через
 * {@link GenerateExerciseUseCase} без единой правки use case, каталога и политики доступа: тип целиком определяется
 * контрактом и файлом правил. Добавление настоящего типа — константа {@code ExerciseType} (метка, инструкция,
 * формат ответа) + контракт + файл правил + строка в UI выбора типа.
 */
class ExtensibilityCanaryTest {

    private static final GrammarTopicCatalog CATALOG = new GrammarTopicCatalog("/exercise/topics/grammar-topics.json");

    /** Фикстурный тип: вопрос с коротким ответом, схема {@code {"questions":[{"q","a"}]}}. */
    private static final class QuestionContract implements ExerciseTypeContract {

        private static final JsonMapper MAPPER = JsonMapper.builder().build();

        @Override
        public ExerciseType type() {
            return ExerciseType.MULTIPLE_CHOICE;
        }

        @Override
        public String promptResource() {
            return "/exercise/prompts/types/fixture-canary.txt";
        }

        @Override
        public List<CandidateItem> parse(String completionText) {
            var items = new ArrayList<CandidateItem>();
            for (var question : MAPPER.readTree(completionText).get("questions")) {
                items.add(new CandidateItem(question.get("q").asString(), List.of(), question.get("a").asString()));
            }
            return items;
        }

        @Override
        public List<Violation> validateItem(CandidateItem item, int itemIndex) {
            return List.of();
        }

        @Override
        public List<Violation> validateSet(List<CandidateItem> items) {
            return List.of();
        }

        @Override
        public String renderContent(List<CandidateItem> items) {
            return items.stream().map(item -> "Q: " + item.sentence()).reduce((a, b) -> a + "\n" + b).orElse("");
        }
    }

    @Test
    void fixtureTypeShouldPassTheWholeGenerationFlowWithoutChangesToUseCaseCatalogOrPolicy() {
        var requests = new ArrayList<LlmRequest>();
        var properties = new ExerciseGenerationProperties();
        properties.setSentenceCount(2);
        var contracts = new ExerciseTypeContracts(List.of(new GapFillContract(), new QuestionContract()));
        var draftService = new ExerciseDraftService(new PromptAssembler(new PromptResources(contracts), properties),
                request -> {
                    requests.add(request);
                    return new LlmCompletion(
                            "{\"questions\":[{\"q\":\"Does she like tea?\",\"a\":\"yes\"},"
                                    + "{\"q\":\"Do they work here?\",\"a\":\"no\"}]}");
                }, contracts, new ExerciseValidator(contracts, properties), properties, new SimpleMeterRegistry());
        var repository = mock(ExerciseRepository.class);
        var useCase = new GenerateExerciseUseCase(draftService, mock(FindWords.class), CATALOG,
                new PersistGeneratedExercise(repository), ExerciseAccessFixtures.premiumAccess(CATALOG));

        var dto = useCase.execute(new GenerateExerciseCommand(ExerciseAccessFixtures.TEACHER_ID,
                ExerciseType.MULTIPLE_CHOICE, new CatalogTopic("present-simple"), null, DictionaryId.generate(), "A2",
                Set.of()));

        assertThat(dto.content()).isEqualTo("Q: Does she like tea?\nQ: Do they work here?");
        assertThat(dto.expectedAnswers()).containsExactly("yes", "no");
        assertThat(dto.items()).extracting(item -> item.sentence())
                .containsExactly("Does she like tea?", "Do they work here?");
        assertThat(requests.getFirst().systemPrompt())
                .contains("FIXTURE RULES FOR THE EXTENSIBILITY CANARY")
                .contains("=== GRAMMAR TOPIC: Present Simple ===");
    }
}
