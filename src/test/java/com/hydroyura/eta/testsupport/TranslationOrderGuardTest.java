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
 * Структурный гард порядка переводов (issue #136, design D11): в {@code src/main} модулей
 * {@code dictionary}, {@code chatbot}, {@code exercise}, {@code generator}, {@code teacher}
 * инструкции, работающие с переводами ({@code translation}/{@code translations}/
 * {@code getTranslations}/{@code WORD_TRANSLATIONS}), не должны содержать преобразований в
 * неупорядоченные коллекции: {@code Set.copyOf}, {@code Set.of}, {@code HashSet},
 * {@code TreeSet}, {@code toSet(}.
 *
 * <p>Сканер вырезает комментарии и строковые/char-литералы, затем делит код на инструкции по
 * {@code ;} — многострочные цепочки и статически импортированный {@code toSet()} ловятся,
 * {@code Collectors.toSet()} вне путей переводов не срабатывает.</p>
 */
class TranslationOrderGuardTest {

    private static final Path MAIN_SOURCES = Path.of("src", "main", "java", "com", "hydroyura", "eta");

    private static final List<String> MODULES = List.of("dictionary", "chatbot", "exercise", "generator", "teacher");

    private static final Pattern TRANSLATION_TOKEN =
            Pattern.compile("(?i)(?<![A-Za-z0-9_])[A-Za-z0-9_]*translation[A-Za-z0-9_]*(?![A-Za-z0-9_])");

    private static final List<ForbiddenToken> FORBIDDEN = List.of(
            new ForbiddenToken("Set.copyOf", Pattern.compile("(?<![A-Za-z0-9_])Set\\s*\\.\\s*copyOf(?![A-Za-z0-9_])")),
            new ForbiddenToken("Set.of", Pattern.compile("(?<![A-Za-z0-9_])Set\\s*\\.\\s*of(?![A-Za-z0-9_])")),
            new ForbiddenToken("HashSet", Pattern.compile("(?<![A-Za-z0-9_])HashSet(?![A-Za-z0-9_])")),
            new ForbiddenToken("TreeSet", Pattern.compile("(?<![A-Za-z0-9_])TreeSet(?![A-Za-z0-9_])")),
            new ForbiddenToken("toSet(", Pattern.compile("(?<![A-Za-z0-9_])toSet\\s*\\(")));

    @Test
    void shouldForbidUnorderedCollectionsOnTranslationPaths() throws IOException {
        var violations = new ArrayList<String>();
        for (var file : mainSources()) {
            var source = Files.readString(file);
            for (var violation : scan(source)) {
                violations.add(file + ": " + violation);
            }
        }

        assertThat(violations)
                .as("неупорядоченные коллекции на путях переводов:\n%s", String.join("\n", violations))
                .isEmpty();
    }

    @Test
    void scannerShouldDetectMultilineChain() {
        var source = """
                var translations = words.stream()
                        .map(WordData::translations)
                        .flatMap(List::stream)
                        .collect(Collectors.toSet());
                """;

        assertThat(scan(source)).containsExactly("toSet(");
    }

    @Test
    void scannerShouldDetectStaticallyImportedToSet() {
        var source = """
                var translations = values.stream()
                        .collect(toSet());
                """;

        assertThat(scan(source)).containsExactly("toSet(");
    }

    @Test
    void scannerShouldDetectSetOfOnTranslationPath() {
        var source = """
                var translations = Set.copyOf(Set.of("книга", "том"));
                """;

        assertThat(scan(source)).containsExactly("Set.copyOf", "Set.of");
    }

    @Test
    void scannerShouldIgnoreSetCopyOfWithoutTranslationToken() {
        var source = """
                var wordInfos = dictionary.getWordInfos().stream()
                        .collect(Collectors.toSet());
                var result = Set.copyOf(wordInfos);
                """;

        assertThat(scan(source)).isEmpty();
    }

    @Test
    void scannerShouldIgnoreCommentsAndStrings() {
        var source = """
                // translations.stream().collect(Collectors.toSet())
                var message = "translations Set.of HashSet";
                """;

        assertThat(scan(source)).isEmpty();
    }

    private static List<Path> mainSources() throws IOException {
        var files = new ArrayList<Path>();
        for (var module : MODULES) {
            var root = MAIN_SOURCES.resolve(module);
            if (!Files.exists(root)) {
                continue;
            }
            try (var paths = Files.walk(root)) {
                paths.filter(Files::isRegularFile)
                        .filter(path -> path.toString().endsWith(".java"))
                        .sorted()
                        .forEach(files::add);
            }
        }
        return files;
    }

    static List<String> scan(String source) {
        var code = stripCommentsAndStrings(source);
        var violations = new ArrayList<String>();
        for (var statement : code.split(";")) {
            if (!TRANSLATION_TOKEN.matcher(statement).find()) {
                continue;
            }
            for (var token : FORBIDDEN) {
                if (token.pattern().matcher(statement).find()) {
                    violations.add(token.label());
                }
            }
        }
        return violations;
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

    private record ForbiddenToken(String label, Pattern pattern) {
    }
}
