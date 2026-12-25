package com.hydroyura.eta.exercise.application.type;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/** AC «единый источник формата»: JSON-пример из файла типа разбирается и принимается контрактом своего типа. */
class PromptTypeResourcesTest {

    private static final String FORMAT_PREFIX = "Format:";

    static List<ExerciseTypeContract> contracts() {
        return List.of(new GapFillContract(), new MultipleChoiceContract(), new OpenClozeContract(),
                new SentenceTransformationContract());
    }

    @ParameterizedTest
    @MethodSource("contracts")
    void formatExampleInTypeFileShouldBeParsedAndAcceptedByItsOwnContract(ExerciseTypeContract contract)
            throws IOException {
        var example = formatExample(contract);

        var items = contract.parse(example);

        assertThat(items).hasSizeGreaterThanOrEqualTo(2);
        for (var i = 0; i < items.size(); i++) {
            assertThat(contract.validateItem(items.get(i), i)).isEmpty();
        }
        assertThat(contract.validateSet(items)).isEmpty();
    }

    static Stream<Arguments> contractPairs() {
        var all = contracts();
        return all.stream().flatMap(source -> all.stream()
                .filter(target -> target != source)
                .map(target -> Arguments.of(source.type(), target.type(), source, target)));
    }

    @ParameterizedTest(name = "{0} example rejected by {1}")
    @MethodSource("contractPairs")
    void formatExamplesShouldBeRejectedByEveryOtherLlmTypeContract(
            com.hydroyura.eta.exercise.api.exercise.ExerciseType sourceType,
            com.hydroyura.eta.exercise.api.exercise.ExerciseType targetType,
            ExerciseTypeContract source, ExerciseTypeContract target) throws IOException {
        var items = source.parse(formatExample(source));

        assertThat(rejects(target, items))
                .as("example of %s must be rejected by %s", sourceType, targetType)
                .isTrue();
    }

    @ParameterizedTest
    @MethodSource("contracts")
    void typeFileShouldDeclareExactlyOneFormatLine(ExerciseTypeContract contract) throws IOException {
        var formatLines = resource(contract.promptResource().orElseThrow()).lines()
                .filter(line -> line.startsWith(FORMAT_PREFIX)).toList();

        assertThat(formatLines).hasSize(1);
    }

    @Test
    void deterministicTypeShouldHaveNoPromptResource() {
        assertThat(new MatchingContract().promptResource()).isEmpty();
    }

    private static boolean rejects(ExerciseTypeContract contract, List<CandidateItem> items) {
        for (var i = 0; i < items.size(); i++) {
            if (!contract.validateItem(items.get(i), i).isEmpty()) {
                return true;
            }
        }
        return !contract.validateSet(items).isEmpty();
    }

    private static String formatExample(ExerciseTypeContract contract) throws IOException {
        return resource(contract.promptResource().orElseThrow()).lines()
                .filter(line -> line.startsWith(FORMAT_PREFIX))
                .map(line -> line.substring(FORMAT_PREFIX.length()).strip())
                .findFirst().orElseThrow();
    }

    private static String resource(String path) throws IOException {
        try (var in = PromptTypeResourcesTest.class.getResourceAsStream(path)) {
            assertThat(in).as("resource " + path).isNotNull();
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
