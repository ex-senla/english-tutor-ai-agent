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
 * Структурный гард порядка слов урока (issue #138, design D13): в {@code src/main} модуля
 * {@code student} и в {@code ActiveLessonSupport} (модуль {@code chatbot}) инструкции, работающие
 * со словами урока ({@code wordInfoIds}, {@code getWordInfoIds}, {@code setWordInfoIds}), не должны
 * содержать преобразований в неупорядоченные коллекции: {@code Set.copyOf}, {@code Set.of},
 * {@code HashSet}, {@code TreeSet}, {@code toSet(}.
 *
 * <p>Сканер вырезает комментарии и строковые/char-литералы, затем делит код на инструкции по
 * {@code ;} — многострочные цепочки и статически импортированный {@code toSet()} ловятся,
 * {@code Collectors.toSet()} вне путей слов урока не срабатывает.</p>
 */
class LessonWordOrderGuardTest {

    private static final Path MAIN_SOURCES = Path.of("src", "main", "java", "com", "hydroyura", "eta");

    private static final Path ACTIVE_LESSON_SUPPORT = MAIN_SOURCES.resolve(
            Path.of("chatbot", "application", "statemachine", "transition", "lesson", "ActiveLessonSupport.java"));

    private static final Pattern LESSON_WORD_TOKEN =
            Pattern.compile("(?i)(?<![A-Za-z0-9_])[A-Za-z0-9_]*wordInfoIds[A-Za-z0-9_]*(?![A-Za-z0-9_])");

    private static final List<ForbiddenToken> FORBIDDEN = List.of(
            new ForbiddenToken("Set.copyOf", Pattern.compile("(?<![A-Za-z0-9_])Set\\s*\\.\\s*copyOf(?![A-Za-z0-9_])")),
            new ForbiddenToken("Set.of", Pattern.compile("(?<![A-Za-z0-9_])Set\\s*\\.\\s*of(?![A-Za-z0-9_])")),
            new ForbiddenToken("HashSet", Pattern.compile("(?<![A-Za-z0-9_])HashSet(?![A-Za-z0-9_])")),
            new ForbiddenToken("TreeSet", Pattern.compile("(?<![A-Za-z0-9_])TreeSet(?![A-Za-z0-9_])")),
            new ForbiddenToken("toSet(", Pattern.compile("(?<![A-Za-z0-9_])toSet\\s*\\(")));

    @Test
    void shouldForbidUnorderedCollectionsOnLessonWordPaths() throws IOException {
        var violations = new ArrayList<String>();
        for (var file : guardedSources()) {
            var source = Files.readString(file);
            for (var violation : scan(source)) {
                violations.add(file + ": " + violation);
            }
        }

        assertThat(violations)
                .as("неупорядоченные коллекции на путях слов урока:\n%s", String.join("\n", violations))
                .isEmpty();
    }

    @Test
    void scannerShouldDetectMultilineChain() {
        var source = """
                var wordInfoIds = domain.getWordInfoIds().stream()
                        .map(WordInfoId::value)
                        .collect(Collectors.toSet());
                """;

        assertThat(scan(source)).containsExactly("toSet(");
    }

    @Test
    void scannerShouldDetectStaticallyImportedToSet() {
        var source = """
                var wordInfoIds = domain.getWordInfoIds().stream()
                        .collect(toSet());
                """;

        assertThat(scan(source)).containsExactly("toSet(");
    }

    @Test
    void scannerShouldDetectSetCopyOfSetOfAndHashSet() {
        var copySource = """
                var wordInfoIds = Set.copyOf(Set.of("a", "b"));
                """;
        var hashSetSource = """
                var wordInfoIds = new HashSet<>(domain.getWordInfoIds());
                """;
        var treeSetSource = """
                var wordInfoIds = new TreeSet<>(domain.getWordInfoIds());
                """;

        assertThat(scan(copySource)).containsExactly("Set.copyOf", "Set.of");
        assertThat(scan(hashSetSource)).containsExactly("HashSet");
        assertThat(scan(treeSetSource)).containsExactly("TreeSet");
    }

    @Test
    void scannerShouldIgnoreSetOperationsWithoutLessonWordToken() {
        var source = """
                var studentIds = resolver.studentIds(chat.getId().chatId());
                var namesById = studentQuery.findStudentsByIds(summaries.stream()
                        .map(ActiveLessonSummary::studentId)
                        .collect(Collectors.toSet()))
                        .stream()
                        .collect(Collectors.toMap(StudentInfo::id, StudentInfo::name));
                var unique = Set.copyOf(studentIds);
                """;

        assertThat(scan(source)).isEmpty();
    }

    @Test
    void scannerShouldIgnoreCommentsAndStrings() {
        var source = """
                // wordInfoIds.stream().collect(Collectors.toSet())
                var message = "wordInfoIds Set.of HashSet TreeSet toSet(";
                """;

        assertThat(scan(source)).isEmpty();
    }

    private static List<Path> guardedSources() throws IOException {
        var files = new ArrayList<Path>();
        var studentRoot = MAIN_SOURCES.resolve("student");
        if (Files.exists(studentRoot)) {
            try (var paths = Files.walk(studentRoot)) {
                paths.filter(Files::isRegularFile)
                        .filter(path -> path.toString().endsWith(".java"))
                        .sorted()
                        .forEach(files::add);
            }
        }
        if (Files.exists(ACTIVE_LESSON_SUPPORT)) {
            files.add(ACTIVE_LESSON_SUPPORT);
        }
        return files;
    }

    static List<String> scan(String source) {
        var code = stripCommentsAndStrings(source);
        var violations = new ArrayList<String>();
        for (var statement : code.split(";")) {
            if (!LESSON_WORD_TOKEN.matcher(statement).find()) {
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
