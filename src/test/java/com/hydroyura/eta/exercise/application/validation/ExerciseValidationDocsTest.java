package com.hydroyura.eta.exercise.application.validation;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/**
 * T-P4-08 / AC-D1: программная сверка документа {@code docs/exercise-validation.md} с реестром кодов —
 * список кодов нарушений в документе == {@link ViolationCode}. При добавлении/переименовании кода тест
 * ломается, если документ не обновлён.
 */
class ExerciseValidationDocsTest {

    private static final String DOCUMENT = "docs/exercise-validation.md";

    private static final String CODES_HEADING = "## 2. Коды нарушений (enum ViolationCode)";

    private static final Pattern CODE_TOKEN = Pattern.compile("`([A-Z][A-Z0-9_]+)`");

    @Test
    void documentShouldListExactlyTheViolationCodes() throws IOException {
        var document = Files.readString(Path.of(DOCUMENT));
        var documented = codesInSection(document);

        var actual = new HashSet<String>();
        for (var code : ViolationCode.values()) {
            actual.add(code.name());
        }

        assertThat(documented).as("violation codes listed in " + DOCUMENT)
                .containsExactlyInAnyOrderElementsOf(actual);
    }

    private static Set<String> codesInSection(String document) {
        var start = document.indexOf(CODES_HEADING);
        assertThat(start).as("heading '%s'", CODES_HEADING).isNotNegative();
        var next = document.indexOf("\n## ", start + CODES_HEADING.length());
        var section = next < 0 ? document.substring(start) : document.substring(start, next);

        var codes = new HashSet<String>();
        var matcher = CODE_TOKEN.matcher(section);
        while (matcher.find()) {
            codes.add(matcher.group(1));
        }
        return codes;
    }
}
