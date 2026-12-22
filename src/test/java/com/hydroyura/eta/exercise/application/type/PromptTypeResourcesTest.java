package com.hydroyura.eta.exercise.application.type;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

/** AC «единый источник формата»: JSON-пример из файла типа разбирается и принимается контрактом своего типа. */
class PromptTypeResourcesTest {

    private static final String FORMAT_PREFIX = "Format:";

    static List<ExerciseTypeContract> contracts() {
        return List.of(new GapFillContract(), new MultipleChoiceContract());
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

    @Test
    void formatExamplesShouldBeRejectedByTheOtherTypesContract() throws IOException {
        var gapFill = new GapFillContract();
        var multipleChoice = new MultipleChoiceContract();

        assertThat(multipleChoice.validateItem(gapFill.parse(formatExample(gapFill)).getFirst(), 0)).isNotEmpty();
        assertThat(gapFill.validateItem(multipleChoice.parse(formatExample(multipleChoice)).getFirst(), 0))
                .isNotEmpty();
    }

    @ParameterizedTest
    @MethodSource("contracts")
    void typeFileShouldDeclareExactlyOneFormatLine(ExerciseTypeContract contract) throws IOException {
        var formatLines = resource(contract.promptResource()).lines()
                .filter(line -> line.startsWith(FORMAT_PREFIX)).toList();

        assertThat(formatLines).hasSize(1);
    }

    private static String formatExample(ExerciseTypeContract contract) throws IOException {
        return resource(contract.promptResource()).lines()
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
