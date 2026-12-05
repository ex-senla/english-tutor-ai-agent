package com.hydroyura.eta.testsupport;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/**
 * Структурный гард запрещённых конструкций в тестовом дереве: {@code @DirtiesContext},
 * {@code @Testcontainers}, {@code @Container} и создание {@code new PostgreSQLContainer}
 * вне singleton-холдера {@link TestPostgres}.
 *
 * <p>Сканирование не даёт ложных срабатываний: сначала вырезаются комментарии
 * (line/block/javadoc) и строковые/char-литералы, затем аннотации и сигнатуры матчатся
 * как токены с границами слов.</p>
 */
class TestInfrastructureGuardTest {

    private static final Path TEST_SOURCES = Path.of("src", "test", "java");

    private static final String POSTGRES_HOLDER = "TestPostgres.java";

    private static final String GUARD_FILE = "TestInfrastructureGuardTest.java";

    private static final Pattern DIRTIES_CONTEXT = Pattern.compile("(?<![A-Za-z0-9_])@DirtiesContext(?![A-Za-z0-9_])");

    private static final Pattern TESTCONTAINERS = Pattern.compile("(?<![A-Za-z0-9_])@Testcontainers(?![A-Za-z0-9_])");

    private static final Pattern CONTAINER = Pattern.compile("(?<![A-Za-z0-9_])@Container(?![A-Za-z0-9_])");

    private static final Pattern NEW_POSTGRES_CONTAINER =
            Pattern.compile("(?<![A-Za-z0-9_])new\\s+PostgreSQLContainer(?![A-Za-z0-9_])");

    @Test
    void shouldForbidDirtiesContextAndOwnContainers() throws IOException {
        var violations = new ArrayList<String>();

        for (Path file : testSources()) {
            var fileName = file.getFileName().toString();
            if (GUARD_FILE.equals(fileName)) {
                continue;
            }

            var code = stripCommentsAndStrings(Files.readString(file));

            if (DIRTIES_CONTEXT.matcher(code).find()) {
                violations.add(violation(file, "@DirtiesContext"));
            }
            if (TESTCONTAINERS.matcher(code).find()) {
                violations.add(violation(file, "@Testcontainers"));
            }
            if (CONTAINER.matcher(code).find()) {
                violations.add(violation(file, "@Container"));
            }
            if (!POSTGRES_HOLDER.equals(fileName) && NEW_POSTGRES_CONTAINER.matcher(code).find()) {
                violations.add(violation(file, "new PostgreSQLContainer"));
            }
        }

        assertThat(violations)
                .as("forbidden test infrastructure constructs found:\n%s", String.join("\n", violations))
                .isEmpty();
    }

    private static List<Path> testSources() throws IOException {
        try (var paths = Files.walk(TEST_SOURCES)) {
            return paths.filter(Files::isRegularFile)
                    .filter(path -> path.toString().endsWith(".java"))
                    .sorted()
                    .toList();
        }
    }

    private static String violation(Path file, String construct) {
        return construct + " in " + file;
    }

    private static String stripCommentsAndStrings(String source) {
        var out = new StringBuilder(source.length());
        int i = 0;
        int length = source.length();

        while (i < length) {
            char current = source.charAt(i);

            if (current == '/' && i + 1 < length && source.charAt(i + 1) == '/') {
                i += 2;
                while (i < length && source.charAt(i) != '\n') {
                    i++;
                }
            } else if (current == '/' && i + 1 < length && source.charAt(i + 1) == '*') {
                i += 2;
                while (i + 1 < length && !(source.charAt(i) == '*' && source.charAt(i + 1) == '/')) {
                    i++;
                }
                i = Math.min(length, i + 2);
            } else if (current == '"') {
                i = skipStringLiteral(source, i, '"');
            } else if (current == '\'') {
                i = skipStringLiteral(source, i, '\'');
            } else {
                out.append(current);
                i++;
            }
        }

        return out.toString();
    }

    private static int skipStringLiteral(String source, int start, char quote) {
        int i = start + 1;
        int length = source.length();
        while (i < length) {
            char current = source.charAt(i);
            if (current == '\\') {
                i += 2;
                continue;
            }
            if (current == quote) {
                return i + 1;
            }
            i++;
        }
        return i;
    }
}
