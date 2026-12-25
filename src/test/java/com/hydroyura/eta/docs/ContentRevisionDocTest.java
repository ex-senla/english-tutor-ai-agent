package com.hydroyura.eta.docs;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ContentRevisionDocTest {

    private static final String REVISION_DOC = "docs/exercise-content-revision.md";

    private static final List<String> REQUIRED_TESTS = List.of(
            "GrammarCatalogContentTest",
            "TopicSpecificationContentTest",
            "TopicSpecificationPurityTest",
            "ExerciseValidatorCorpusTest",
            "PromptLayersConsistencyTest",
            "PromptTypeResourcesTest",
            "DocumentationCatalogFactsTest");

    private static final List<String> REQUIRED_PROMPTS = List.of(
            "core.txt",
            "types/gap-fill.txt",
            "types/multiple-choice.txt",
            "topic-validation-system.txt");

    @Test
    void readmeShouldLinkToContentRevisionDocument() throws IOException {
        var readme = Files.readString(Path.of("docs", "README.md"));

        assertThat(readme).contains("exercise-content-revision.md");
    }

    @Test
    void documentShouldContainNumericAndUnscheduledTriggers() throws IOException {
        var text = Files.readString(Path.of(REVISION_DOC));

        assertThat(Pattern.compile("≥\\s*\\d+").matcher(text).find()).isTrue();
        assertThat(text).contains("%").contains("30");
        assertThat(text.toLowerCase()).contains("жалоб");
        assertThat(text).contains("CEFR");
        assertThat(text.toLowerCase()).contains("методик");
        assertThat(text.toLowerCase()).contains("промпт");
        assertThat(text.toLowerCase()).contains("валидатор");
    }

    @Test
    void documentShouldListRevisionObjects() throws IOException {
        var text = Files.readString(Path.of(REVISION_DOC));

        assertThat(text).contains("specs/<slug>.json").contains("answer-corpus/<slug>.txt");
        for (var prompt : REQUIRED_PROMPTS) {
            assertThat(text).as("prompt %s", prompt).contains(prompt);
        }
        assertThat(text).contains("ExerciseValidator").contains("ExerciseGenerationProperties");
        assertThat(text).contains("/admin").contains("eta.exercise.feedback");
    }

    @Test
    void documentShouldListMandatoryTestsAndCalibrationRun() throws IOException {
        var text = Files.readString(Path.of(REVISION_DOC));

        for (var testClass : REQUIRED_TESTS) {
            assertThat(text).as("test %s", testClass).contains(testClass);
        }
        assertThat(text).contains("docs/exercise-validation.md").contains("11");
    }

    @Test
    void documentShouldHaveRevisionJournalTableWithAtLeastOneEntry() throws IOException {
        var lines = Files.readString(Path.of(REVISION_DOC)).lines().toList();
        var headerIndex = -1;
        for (var i = 0; i < lines.size(); i++) {
            var line = lines.get(i);
            if (line.startsWith("|") && line.contains("Дата") && line.contains("Триггер")
                    && line.contains("Результат")) {
                headerIndex = i;
                break;
            }
        }
        assertThat(headerIndex).as("journal table header").isNotNegative();
        var headerCells = cells(lines.get(headerIndex));
        assertThat(headerCells).hasSize(4);
        assertThat(headerCells.get(2).toLowerCase()).containsAnyOf("файл", "изменённые файлы");

        var rows = 0;
        for (var i = headerIndex + 2; i < lines.size() && lines.get(i).startsWith("|"); i++) {
            var rowCells = cells(lines.get(i));
            assertThat(rowCells).hasSize(4);
            rows++;
        }
        assertThat(rows).as("journal entries").isGreaterThanOrEqualTo(1);
    }

    private static List<String> cells(String line) {
        var trimmed = line.trim();
        trimmed = trimmed.substring(1, trimmed.length() - 1);
        return List.of(trimmed.split("\\|", -1)).stream().map(String::trim).toList();
    }
}
