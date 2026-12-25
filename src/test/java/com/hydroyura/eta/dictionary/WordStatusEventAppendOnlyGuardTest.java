package com.hydroyura.eta.dictionary;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Структурный гард append-only журнала статусов слов (F7): в порту и JPA-адаптере журнала нет
 * методов/вызовов удаления и изменения ({@code delete*}/{@code update*}/{@code remove}) и
 * {@code @Modifying}-UPDATE/DELETE; адаптер пишет только через {@code EntityManager.persist}.
 */
class WordStatusEventAppendOnlyGuardTest {

    private static final Path DICTIONARY_MAIN = Path.of("src", "main", "java", "com", "hydroyura", "eta",
            "dictionary");

    private static final Pattern FORBIDDEN_METHOD = Pattern.compile("\\b(?:delete|update|remove)[A-Za-z0-9_]*\\s*\\(");

    private static final Pattern MODIFYING = Pattern.compile("@Modifying");

    private static final Pattern FORBIDDEN_SQL =
            Pattern.compile("(?i)\\b(?:delete\\s+from\\s+word_info_status_event|update\\s+word_info_status_event)\\b");

    private static final Pattern SETTER_ANNOTATION = Pattern.compile("@Setter|\\bset[A-Z][A-Za-z0-9_]*\\s*\\(");

    @Test
    void journalPortAndAdapterShouldStayAppendOnly() throws IOException {
        var files = journalSources();
        assertThat(files).as("файлы журнала статусов найдены").hasSizeGreaterThanOrEqualTo(3);

        var violations = new ArrayList<String>();
        for (var file : files) {
            var code = stripComments(Files.readString(file));
            if (FORBIDDEN_METHOD.matcher(code).find()) {
                violations.add(file + ": запрещённый метод delete/update/remove");
            }
            if (MODIFYING.matcher(code).find()) {
                violations.add(file + ": @Modifying-запрос над журналом");
            }
            if (FORBIDDEN_SQL.matcher(code).find()) {
                violations.add(file + ": запрещённый UPDATE/DELETE над word_info_status_event");
            }
            if (SETTER_ANNOTATION.matcher(code).find()) {
                violations.add(file + ": сеттер/мутация записи журнала");
            }
        }

        assertThat(violations).as("нарушения append-only журнала:\n%s", String.join("\n", violations)).isEmpty();
    }

    @Test
    void adapterShouldPersistOnlyThroughEntityManager() throws IOException {
        var adapter = DICTIONARY_MAIN.resolve(Path.of("infrastructure", "persistence",
                "JpaWordStatusEventRepository.java"));
        var code = stripComments(Files.readString(adapter));

        assertThat(code).contains("entityManager.persist(");
        assertThat(code).doesNotContain("JpaRepository", "CrudRepository", "dataRepository");
    }

    private static List<Path> journalSources() throws IOException {
        try (var paths = Files.walk(DICTIONARY_MAIN)) {
            return paths.filter(Files::isRegularFile)
                    .filter(path -> path.toString().endsWith(".java"))
                    .filter(path -> path.getFileName().toString().contains("WordStatusEvent"))
                    .sorted()
                    .toList();
        }
    }

    private static String stripComments(String source) {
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
            } else {
                out.append(current);
                i++;
            }
        }
        return out.toString();
    }
}
