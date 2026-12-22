package com.hydroyura.eta.exercise.application.type;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Named;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/** T-P3-03: разбор ответа LLM одинаков для обоих контрактов (общая схема items → CandidateItem). */
class ExerciseTypeContractParseTest {

    private static final String VALID = "{\"items\":[{\"sentence\":\"She ___ (go) to work.\",\"answer\":\"goes\"}]}";

    static Stream<Named<ExerciseTypeContract>> contracts() {
        return Stream.of(Named.of("gap fill", new GapFillContract()),
                Named.of("multiple choice", new MultipleChoiceContract()));
    }

    static Stream<Arguments> wellFormedVariants() {
        return contracts().flatMap(contract -> Stream.of(
                Arguments.of(contract, "plain", VALID),
                Arguments.of(contract, "json fence", "```json\n" + VALID + "\n```"),
                Arguments.of(contract, "bare fence", "```\n" + VALID + "\n```"),
                Arguments.of(contract, "text before and after", "Here is the exercise:\n" + VALID + "\nHope it helps!"),
                Arguments.of(contract, "BOM and whitespace", "\uFEFF  \n" + VALID + "\n  "),
                Arguments.of(contract, "unknown extra keys are ignored",
                        "{\"title\":\"x\",\"items\":[{\"sentence\":\"She ___ (go) to work.\","
                                + "\"answer\":\"goes\",\"explanation\":\"3rd person\"}]}")));
    }

    @ParameterizedTest(name = "{0}: {1}")
    @MethodSource("wellFormedVariants")
    void shouldParseWellFormedVariants(ExerciseTypeContract contract, String variant, String text) {
        var items = contract.parse(text);

        assertThat(items).containsExactly(new CandidateItem("She ___ (go) to work.", List.of(), "goes"));
    }

    static Stream<Arguments> malformed() {
        return contracts().flatMap(contract -> Stream.of(
                Arguments.of(contract, "null", null),
                Arguments.of(contract, "empty", ""),
                Arguments.of(contract, "plain prose", "I cannot help with that."),
                Arguments.of(contract, "truncated JSON", "{\"items\":[{\"sentence\":\"She ___"),
                Arguments.of(contract, "root is an array", "[{\"sentence\":\"a\",\"answer\":\"b\"}]"),
                Arguments.of(contract, "no items key", "{\"exercises\":[]}"),
                Arguments.of(contract, "items is not an array", "{\"items\":{\"sentence\":\"a\"}}"),
                Arguments.of(contract, "items element is not an object", "{\"items\":[\"She goes\"]}"),
                Arguments.of(contract, "sentence is not a string", "{\"items\":[{\"sentence\":5,\"answer\":\"b\"}]}"),
                Arguments.of(contract, "answer is not a string",
                        "{\"items\":[{\"sentence\":\"a ___\",\"answer\":[\"b\"]}]}"),
                Arguments.of(contract, "options is not an array",
                        "{\"items\":[{\"sentence\":\"a ___\",\"options\":\"x\",\"answer\":\"b\"}]}"),
                Arguments.of(contract, "option is not a string",
                        "{\"items\":[{\"sentence\":\"a ___\",\"options\":[\"x\",2],\"answer\":\"b\"}]}")));
    }

    @ParameterizedTest(name = "{0}: {1}")
    @MethodSource("malformed")
    void shouldRejectMalformedResponses(ExerciseTypeContract contract, String variant, String text) {
        assertThatThrownBy(() -> contract.parse(text)).isInstanceOf(LlmResponseFormatException.class);
    }

    @ParameterizedTest
    @MethodSource("contracts")
    void shouldParseEmptyItemsArrayAndLetStructureCheckReportIt(ExerciseTypeContract contract) {
        var items = contract.parse("{\"items\":[]}");

        assertThat(items).isEmpty();
        assertThat(contract.checkStructure(items)).containsExactly("the response contains no items");
    }

    @ParameterizedTest
    @MethodSource("contracts")
    void shouldTreatMissingFieldsAsBlankSoStructureCheckRejectsThem(ExerciseTypeContract contract) {
        var items = contract.parse("{\"items\":[{\"sentence\":\"I ___ home.\"}]}");

        assertThat(items).containsExactly(new CandidateItem("I ___ home.", List.of(), ""));
        assertThat(contract.checkStructure(items)).anyMatch(problem -> problem.contains("answer is blank"));
    }
}
