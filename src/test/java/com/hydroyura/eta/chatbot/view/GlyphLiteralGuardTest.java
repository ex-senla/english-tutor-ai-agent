package com.hydroyura.eta.chatbot.view;

import com.hydroyura.eta.shared.api.Glyphs;
import java.io.IOException;
import java.lang.reflect.Modifier;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Структурный гард запрета эмодзи-литералов вне каталога {@link Glyphs} (issue #108, design D8.2).
 *
 * <p>Сканирует строковые литералы (включая текстовые блоки) поверхности изменения после вырезания
 * комментариев ({@code //}, {@code /* … *}{@code /}, Javadoc) и шаблон
 * {@code interactive-result.html}. Эмодзи классифицируются предикатом
 * {@code Character.isEmoji}/{@code isExtendedPictographic} по code point, а не диапазонами блоков;
 * типографские знаки из белого списка нарушением не считаются. Без Spring-контекста.</p>
 */
class GlyphLiteralGuardTest {

    /** Не-эмодзи типографские символы, разрешённые в текстах (design D8.2/F1). */
    private static final Set<Integer> ALLOWED_NON_EMOJI = codePointsOf(
            "•…«»—–├└·☰↺✓○→");

    private static final Set<String> LEGACY_FORBIDDEN = Set.of(
            "◀", "▶️", "✔", "✔️", "●", "🧪", "🔁", "📬");

    private static final List<Path> SURFACE_ROOTS = List.of(
            Path.of("src", "main", "java", "com", "hydroyura", "eta", "chatbot"),
            Path.of("src", "main", "java", "com", "hydroyura", "eta", "exercise"),
            Path.of("src", "main", "java", "com", "hydroyura", "eta", "generator"));

    private static final Path INTERACTIVE_RESULT_TEMPLATE = Path.of("src", "main", "resources", "generator",
            "templates", "interactive-result.html");

    private static final Path MENU_COMMANDS = Path.of("src", "main", "java", "com", "hydroyura", "eta",
            "chatbot", "view", "MenuCommands.java");

    private static final Set<String> CATALOG_GLYPHS = catalogGlyphs();

    @Test
    void productionSurfaceShouldNotContainEmojiLiterals() throws IOException {
        var violations = new ArrayList<String>();

        for (var file : surfaceFiles()) {
            violations.addAll(withFile(file, violations(Files.readString(file))));
        }
        var html = Files.readString(INTERACTIVE_RESULT_TEMPLATE);
        violations.addAll(withFile(INTERACTIVE_RESULT_TEMPLATE, htmlViolations(html)));

        assertThat(violations)
                .as("эмодзи-литералы вне каталога Glyphs:\n%s", String.join("\n", violations))
                .isEmpty();
    }

    @Test
    void guardShouldDetectSyntheticLiterals() {
        assertThat(violations("\"🔙 x\"")).isNotEmpty();
        assertThat(violations("String a = \"🆕 Новое\";")).isNotEmpty();
        assertThat(violations("String a = \"📛 Существительное\";")).isNotEmpty();
        assertThat(violations("String a = \"🛡 Анна\";")).isNotEmpty();
        assertThat(violations("String a = \"\"\"\n🎯\n\"\"\";")).isNotEmpty();
    }

    @Test
    void guardShouldIgnoreCleanTextAndAllowlistTypographicSymbols() {
        assertThat(violations("")).isEmpty();
        assertThat(violations("\"текст\"")).isEmpty();
        assertThat(violations("String a = \"• … «» — ├ └ · ☰ ↺ ✓ ○ →\";")).isEmpty();
        assertThat(violations("String a = \"» → «\";")).isEmpty();
        assertThat(violations("String a = Glyphs.BACK + \" Назад\";")).isEmpty();
    }

    @Test
    void guardShouldRejectLegacyForbiddenForms() {
        for (var forbidden : LEGACY_FORBIDDEN) {
            assertThat(violations("String a = \"" + forbidden + " x\";"))
                    .as("устаревшая форма '%s'", forbidden).isNotEmpty();
        }
        assertThat(violations("String a = \"⚠ Без селектора\";")).isNotEmpty();
        assertThat(violations("String a = \"✍ Без селектора\";")).isNotEmpty();
    }

    @Test
    void guardShouldRejectSuffixMarkers() {
        assertThat(violations("String a = \"name\" + \" 🛡\";")).isNotEmpty();
        assertThat(violations("String a = \"Анна\" + \" ✓\";")).isNotEmpty();
    }

    @Test
    void commentsAndJavadocShouldBeExcluded() {
        var source = """
                package demo;

                /** Глиф 💎 в Javadoc не нарушение. */
                // и в строке-комментарии 🎓 тоже.
                public class Demo {
                    private static final String OK = "обычный текст → «цитата»";
                }
                """;

        assertThat(violations(source)).isEmpty();
    }

    @Test
    void interactiveResultTemplateShouldNotContainEmojiLiterals() throws IOException {
        var html = Files.readString(INTERACTIVE_RESULT_TEMPLATE);

        assertThat(htmlViolations(html)).isEmpty();
        assertThat(html).doesNotContain("✅", "❌");
        assertThat(htmlViolations("<li th:text='✅ Верно'>Верно</li>")).isNotEmpty();
    }

    @Test
    void menuCommandsAndPdfTemplatesShouldStayOutOfSurface() throws IOException {
        var files = surfaceFiles();

        assertThat(files).doesNotContain(MENU_COMMANDS);
        assertThat(files).noneMatch(path -> path.getFileName().toString().endsWith(".html"));
        assertThat(files).allMatch(path -> path.toString().endsWith(".java"));
    }

    private static List<Path> surfaceFiles() throws IOException {
        var files = new TreeSet<Path>();
        for (var root : SURFACE_ROOTS) {
            try (Stream<Path> paths = Files.walk(root)) {
                paths.filter(Files::isRegularFile)
                        .filter(path -> path.toString().endsWith(".java"))
                        .filter(path -> !path.equals(MENU_COMMANDS))
                        .forEach(files::add);
            }
        }
        return new ArrayList<>(files);
    }

    private static List<String> withFile(Path file, List<String> violations) {
        return violations.stream().map(violation -> file + ": " + violation).toList();
    }

    static List<String> violations(String source) {
        var violations = new ArrayList<String>();
        for (var literal : stringLiterals(source)) {
            checkLiteral(literal, violations);
        }
        return violations;
    }

    static List<String> htmlViolations(String html) {
        var violations = new ArrayList<String>();
        checkText(html, violations);
        return violations;
    }

    private static void checkLiteral(String literal, List<String> violations) {
        checkText(literal, violations);
        var stripped = literal.stripTrailing();
        for (var glyph : CATALOG_GLYPHS) {
            if (stripped.endsWith(glyph)) {
                violations.add("маркер каталога в конце строки: '" + snippet(literal) + "'");
                break;
            }
        }
    }

    private static void checkText(String text, List<String> violations) {
        for (var forbidden : LEGACY_FORBIDDEN) {
            if (text.contains(forbidden)) {
                violations.add("устаревшая форма '" + forbidden + "': '" + snippet(text) + "'");
            }
        }
        for (var i = 0; i < text.length();) {
            var codePoint = text.codePointAt(i);
            i += Character.charCount(codePoint);
            if (codePoint < 0x2000 || ALLOWED_NON_EMOJI.contains(codePoint)) {
                continue;
            }
            if (codePoint == 0xFE0F || codePoint == 0x200D) {
                continue;
            }
            if (isEmojiLike(codePoint) || isCatalogCodePoint(codePoint)) {
                violations.add("эмодзи-литерал вне Glyphs (U+%X): '%s'".formatted(codePoint, snippet(text)));
            }
        }
    }

    private static boolean isEmojiLike(int codePoint) {
        return Character.isEmoji(codePoint) || Character.isExtendedPictographic(codePoint);
    }

    private static boolean isCatalogCodePoint(int codePoint) {
        for (var glyph : CATALOG_GLYPHS) {
            if (glyph.codePoints().anyMatch(cp -> cp == codePoint && !ALLOWED_NON_EMOJI.contains(cp))) {
                return true;
            }
        }
        return false;
    }

    private static String snippet(String text) {
        var oneLine = text.replace("\n", "\\n");
        return oneLine.length() <= 80 ? oneLine : oneLine.substring(0, 80) + "…";
    }

    private static Set<String> catalogGlyphs() {
        var glyphs = new HashSet<String>();
        for (var field : Glyphs.class.getDeclaredFields()) {
            if (!Modifier.isStatic(field.getModifiers()) || field.getType() != String.class) {
                continue;
            }
            try {
                glyphs.add((String) field.get(null));
            } catch (IllegalAccessException exception) {
                throw new AssertionError(exception);
            }
        }
        return glyphs;
    }

    private static Set<Integer> codePointsOf(String text) {
        var result = new HashSet<Integer>();
        text.codePoints().forEach(result::add);
        return result;
    }

    static List<String> stringLiterals(String source) {
        var literals = new ArrayList<String>();
        var i = 0;
        var length = source.length();
        while (i < length) {
            var current = source.charAt(i);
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
            } else if (current == '"' && i + 2 < length && source.charAt(i + 1) == '"'
                    && source.charAt(i + 2) == '"') {
                        i += 3;
                        var literal = new StringBuilder();
                        while (i < length && !(source.charAt(i) == '"' && i + 2 < length
                                && source.charAt(i + 1) == '"' && source.charAt(i + 2) == '"')) {
                            var symbol = source.charAt(i);
                            if (symbol == '\\' && i + 1 < length) {
                                literal.append(symbol).append(source.charAt(i + 1));
                                i += 2;
                                continue;
                            }
                            literal.append(symbol);
                            i++;
                        }
                        i = Math.min(length, i + 3);
                        literals.add(literal.toString());
                    } else if (current == '"') {
                        i++;
                        var literal = new StringBuilder();
                        while (i < length && source.charAt(i) != '"') {
                            var symbol = source.charAt(i);
                            if (symbol == '\\' && i + 1 < length) {
                                literal.append(symbol).append(source.charAt(i + 1));
                                i += 2;
                                continue;
                            }
                            literal.append(symbol);
                            i++;
                        }
                        i++;
                        literals.add(literal.toString());
                    } else if (current == '\'') {
                        i++;
                        while (i < length && source.charAt(i) != '\'') {
                            if (source.charAt(i) == '\\') {
                                i++;
                            }
                            i++;
                        }
                        i++;
                    } else {
                        i++;
                    }
        }
        return literals;
    }
}
