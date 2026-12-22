package com.hydroyura.eta.exercise.application.validation;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * T-P4-05 / AC-V6: чистота слоя — пакеты {@code exercise.application} и {@code exercise.domain} не
 * импортируют {@code org.springframework.ai.*} (валидация и промпты не зависят от LLM-вендора; адаптер —
 * только в {@code infrastructure.ai}). Комментарии не учитываются.
 */
class ExerciseLayerPurityTest {

    private static final Path MAIN_JAVA = Path.of("src", "main", "java", "com", "hydroyura", "eta", "exercise");

    @Test
    void applicationAndDomainShouldNotImportSpringAi() throws IOException {
        var violations = new ArrayList<String>();
        for (var dir : List.of("application", "domain")) {
            for (var file : files(MAIN_JAVA.resolve(dir))) {
                var code = stripComments(Files.readString(file));
                if (code.contains("org.springframework.ai")) {
                    violations.add(file + ": org.springframework.ai");
                }
            }
        }

        assertThat(violations).as("spring.ai imports in exercise.application/domain").isEmpty();
    }

    private static List<Path> files(Path root) throws IOException {
        try (Stream<Path> paths = Files.walk(root)) {
            return paths.filter(Files::isRegularFile)
                    .filter(path -> path.toString().endsWith(".java"))
                    .sorted().toList();
        }
    }

    /** Убирает строковые литералы и комментарии, чтобы ссылки в javadoc/комментариях не считались импортом. */
    private static String stripComments(String source) {
        var out = new StringBuilder(source.length());
        var i = 0;
        var length = source.length();
        while (i < length) {
            var current = source.charAt(i);
            if (current == '"') {
                i = skipLiteral(source, i, '"');
            } else if (current == '/') {
                if (i + 1 < length && source.charAt(i + 1) == '/') {
                    while (i < length && source.charAt(i) != '\n') {
                        i++;
                    }
                } else if (i + 1 < length && source.charAt(i + 1) == '*') {
                    i += 2;
                    while (i + 1 < length && !(source.charAt(i) == '*' && source.charAt(i + 1) == '/')) {
                        i++;
                    }
                    i = Math.min(length, i + 2);
                } else {
                    out.append(current);
                    i++;
                }
            } else {
                out.append(current);
                i++;
            }
        }
        return out.toString();
    }

    private static int skipLiteral(String source, int start, char quote) {
        var i = start + 1;
        while (i < source.length()) {
            var current = source.charAt(i);
            if (current == '\\') {
                i += 2;
            } else if (current == quote) {
                return i + 1;
            } else {
                i++;
            }
        }
        return i;
    }
}
