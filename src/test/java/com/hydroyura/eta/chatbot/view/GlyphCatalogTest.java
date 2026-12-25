package com.hydroyura.eta.chatbot.view;

import com.hydroyura.eta.chatbot.view.util.ViewUtils;
import com.hydroyura.eta.shared.api.Glyphs;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import org.apache.commons.lang3.StringUtils;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Структурный гард каталога глифов (issue #108, design D8.1/C-1…C-12; пакет `chatbot.view` —
 * проверяет каталог вместе с `Buttons`/`ViewUtils`, #108 F-9).
 *
 * <p>Без Spring: проверяет правила палитры {@link Glyphs}, инвариант
 * {@code CURRENT_LEVEL_MARK}, отметку платного доступа и {@link Buttons#REPLY_BUTTONS}.</p>
 */
class GlyphCatalogTest {

    /** Явный перечень ролей каталога (design D2, включая роли серии #102/#103/#104/#106). */
    private static final Set<String> EXPECTED_ROLE_NAMES = Set.of(
            "MAIN_MENU", "TELEGRAM_MENU", "BACK", "CANCEL", "CONFIRM", "SUCCESS", "VERDICT_CORRECT",
            "WORD_LEARNED", "ERROR", "VERDICT_WRONG", "WARNING", "INFO", "PENDING", "SEARCH", "PAGE_PREV",
            "PAGE_NEXT", "SELECTED", "UNSELECTED", "PLAY", "LESSON_FINISH", "STUDENT", "TEACHER",
            "STUDENTS_LIST", "DICTIONARY", "EXERCISE", "TOPIC", "ACCOUNT", "SUPPORT", "ADMIN", "THREADS",
            "PREMIUM", "WORD_NEW", "WORD_IN_PROGRESS", "CHANGE", "ADD", "DETAILS", "DELETE", "WRITE", "SKIP",
            "EXPORT_PDF", "RESET", "NOTE", "REMARK", "STATS", "DATE", "DURATION", "LINK", "LOCK",
            "SUBSCRIPTIONS", "HELP", "GREETING", "TYPE_GAP_FILL", "TYPE_MULTIPLE_CHOICE", "TYPE_OPEN_CLOZE",
            "TYPE_SENTENCE_TRANSFORMATION", "TYPE_MATCHING", "REVIEW_DUE", "REVIEW_START", "PROGRESS",
            "RATING_GOOD", "RATING_BAD", "POS_NOUN", "POS_VERB", "POS_ADJECTIVE", "POS_EXPRESSION", "VIDEO");

    private static final Set<String> MARKER_ONLY_BUTTONS = Set.of(
            "PREMIUM_MARK", "SELECTED_MARK", "CURRENT_LEVEL_MARK", "PREV", "NEXT", "RESET");

    private static final Set<String> TEXT_ONLY_BUTTONS = Set.of(
            "PROGRESS_PERIOD_7_DAYS", "PROGRESS_PERIOD_30_DAYS", "PROGRESS_PERIOD_ALL_TIME");

    @Test
    void constantsShouldMatchExplicitRoleList() {
        assertThat(stringConstants().keySet()).containsExactlyInAnyOrderElementsOf(EXPECTED_ROLE_NAMES);
    }

    @Test
    void catalogShouldSatisfyRules() {
        var violations = catalogViolations(stringConstants(), Glyphs.SHARED_GLYPH_ROLES);

        assertThat(violations).as("нарушения каталога Glyphs").isEmpty();
    }

    @Test
    void everyConstantShouldBeSingleGlyphWithCanonicalForm() {
        for (var entry : stringConstants().entrySet()) {
            var value = entry.getValue();
            assertThat(value).as("константа %s", entry.getKey()).isNotBlank();
            var codePoints = value.codePoints().toArray();
            assertThat(codePoints).as("один глиф в %s", entry.getKey()).isNotEmpty();
            if (value.contains("\u200D")) {
                assertZwjSequence(entry.getKey(), value);
            } else {
                assertThat(codePoints.length).as("один code point в %s (%s)", entry.getKey(), value)
                        .isBetween(1, 2);
                if (codePoints.length == 2) {
                    assertThat(codePoints[1]).as("вторая кодовая точка %s — U+FE0F", entry.getKey())
                            .isEqualTo(0xFE0F);
                }
            }
        }
    }

    @Test
    void noTwoConstantsWithSameBaseInDifferentFe0fForms() {
        var byBase = new HashMap<String, Set<String>>();
        for (var entry : stringConstants().entrySet()) {
            var base = entry.getValue().replace("\uFE0F", "");
            byBase.computeIfAbsent(base, key -> new HashSet<>()).add(entry.getValue());
        }
        for (var group : byBase.values()) {
            assertThat(group).as("формы одного базового символа").hasSize(1);
        }
    }

    @Test
    void sharedGlyphRolesMustBeDeclaredAndComplete() {
        assertThat(Glyphs.SHARED_GLYPH_ROLES).doesNotHaveDuplicates();
        for (var roles : Glyphs.SHARED_GLYPH_ROLES) {
            assertThat(roles).as("набор совмещённых ролей").hasSizeGreaterThan(1);
            for (var role : roles) {
                assertThat(stringConstants()).as("роль %s в совмещении", role).containsKey(role);
            }
            var values = roles.stream().map(role -> stringConstants().get(role)).distinct().toList();
            assertThat(values).as("совмещённые роли %s должны иметь один глиф", roles).hasSize(1);
        }
    }

    @Test
    void currentLevelMarkShouldKeepInvariantWithoutFe0f() {
        assertThat(Buttons.CURRENT_LEVEL_MARK).isEqualTo(Glyphs.SELECTED + " ").isEqualTo("\u2713 ");
        assertThat(Buttons.CURRENT_LEVEL_MARK).doesNotContain("\uFE0F");
        assertThat(Buttons.CURRENT_LEVEL_MARK.getBytes(StandardCharsets.UTF_8)).hasSize(4);
    }

    @Test
    void premiumMarkShouldBeSingleGradientAndSurviveTruncation() {
        assertThat(Buttons.PREMIUM_MARK).isEqualTo(Glyphs.PREMIUM);
        assertThat(Buttons.premiumMarked("Тема")).isEqualTo(Glyphs.PREMIUM + " Тема");

        var longLabel = Buttons.premiumMarked("Tenses and Aspects: Present Perfect Continuous and Past Simple");
        var truncated = ViewUtils.truncateButtonLabel(longLabel);

        assertThat(truncated).startsWith(Glyphs.PREMIUM + " ").endsWith("…");
        assertThat(truncated.getBytes(StandardCharsets.UTF_8).length).isLessThanOrEqualTo(64);
    }

    @Test
    void replyButtonsShouldStaySixAndUseCatalogPrefixes() {
        assertThat(Buttons.REPLY_BUTTONS).hasSize(6);
        assertThat(Buttons.REPLY_BUTTONS).containsExactlyInAnyOrder(
                Glyphs.ADD + " Новый студент",
                Glyphs.STUDENTS_LIST + " Мои студенты",
                Glyphs.SEARCH + " Найти ученика",
                Glyphs.LESSON_FINISH + " Завершить урок",
                Glyphs.ACCOUNT + " Личный кабинет",
                Glyphs.ADMIN + " Админка");
        for (var label : Buttons.REPLY_BUTTONS) {
            assertThat(startsWithCatalogGlyphAndSpace(label)).as("подпись reply-кнопки '%s'", label).isTrue();
        }
    }

    @Test
    void paginationShouldDifferFromLessonPlayGlyphs() {
        assertThat(Buttons.PREV).isEqualTo(Glyphs.PAGE_PREV);
        assertThat(Buttons.NEXT).isEqualTo(Glyphs.PAGE_NEXT);
        assertThat(Buttons.PREV).isNotEqualTo(Glyphs.PLAY).isNotEqualTo(Glyphs.LESSON_FINISH);
        assertThat(Buttons.NEXT).isNotEqualTo(Glyphs.PLAY).isNotEqualTo(Glyphs.LESSON_FINISH);
    }

    @Test
    void buttonLabelsShouldStartWithSingleCatalogPrefixAndFitLimit() {
        for (var field : Buttons.class.getDeclaredFields()) {
            if (!Modifier.isStatic(field.getModifiers()) || field.getType() != String.class) {
                continue;
            }
            Object raw;
            try {
                raw = field.get(null);
            } catch (IllegalAccessException exception) {
                throw new AssertionError(exception);
            }
            var name = field.getName();
            var label = (String) raw;
            if (MARKER_ONLY_BUTTONS.contains(name) || TEXT_ONLY_BUTTONS.contains(name)) {
                continue;
            }
            assertThat(startsWithCatalogGlyphAndSpace(label)).as("подпись Buttons.%s: '%s'", name, label).isTrue();
            if (!label.contains("%")) {
                assertThat(label.getBytes(StandardCharsets.UTF_8).length)
                        .as("длина подписи Buttons.%s", name).isLessThanOrEqualTo(64);
            }
        }
    }

    @Test
    void catalogViolationsShouldRejectBrokenCatalogs() {
        var shared = List.of(Set.of("A", "B"));
        assertThat(catalogViolations(Map.of("A", "✅", "B", "✅"), shared)).isEmpty();

        assertThat(catalogViolations(Map.of("A", "✅", "B", "❌"), shared)).isEmpty();
        assertThat(catalogViolations(Map.of("A", ""), List.of())).isNotEmpty();
        assertThat(catalogViolations(Map.of("A", " "), List.of())).isNotEmpty();
        assertThat(catalogViolations(Map.of("A", "✅❌"), List.of())).isNotEmpty();
        assertThat(catalogViolations(Map.of("A", "⚠", "B", "⚠️"), List.of())).isNotEmpty();
        assertThat(catalogViolations(Map.of("A", "✅", "B", "✅"), List.of())).isNotEmpty();
        assertThat(catalogViolations(Map.of("A", "✅", "B", "✅", "C", "✅"), List.of(Set.of("A", "B"))))
                .isNotEmpty();
        assertThat(catalogViolations(Map.of("A", "✅"), List.of(Set.of("A", "MISSING")))).isNotEmpty();
    }

    static List<String> catalogViolations(Map<String, String> constants, List<Set<String>> sharedRoles) {
        var violations = new ArrayList<String>();

        var sharedNames = new HashSet<String>();
        var declaredGroups = new LinkedHashSet<Set<String>>();
        for (var roles : sharedRoles) {
            sharedNames.addAll(roles);
            declaredGroups.add(Set.copyOf(roles));
        }
        for (var role : sharedNames) {
            if (!constants.containsKey(role)) {
                violations.add("совмещённая роль отсутствует в каталоге: " + role);
            }
        }

        var byValue = new HashMap<String, Set<String>>();
        var byBase = new HashMap<String, Set<String>>();
        for (var entry : constants.entrySet()) {
            var name = entry.getKey();
            var value = entry.getValue();
            if (StringUtils.isBlank(value)) {
                violations.add("пустая константа: " + name);
                continue;
            }
            var codePoints = value.codePoints().toArray();
            if (value.contains("\u200D")) {
                if (hasMalformedZwj(value)) {
                    violations.add("некорректная ZWJ-последовательность: " + name);
                }
            } else if (codePoints.length > 2 || (codePoints.length == 2 && codePoints[1] != 0xFE0F)) {
                violations.add("не один глиф: " + name + " ('" + value + "')");
            }
            byValue.computeIfAbsent(value, key -> new TreeSet<>()).add(name);
            byBase.computeIfAbsent(value.replace("\uFE0F", ""), key -> new HashSet<>()).add(value);
        }

        for (var entry : byBase.entrySet()) {
            if (entry.getValue().size() > 1) {
                var forms = entry.getValue().stream()
                        .flatMap(value -> byValue.get(value).stream())
                        .sorted()
                        .toList();
                violations.add("дублирующие формы одного символа: " + forms);
            }
        }

        for (var entry : byValue.entrySet()) {
            if (entry.getValue().size() <= 1) {
                continue;
            }
            var group = Set.copyOf(entry.getValue());
            if (!declaredGroups.contains(group)) {
                violations.add("совмещение не объявлено в SHARED_GLYPH_ROLES: " + entry.getValue());
            }
        }
        return violations;
    }

    private static boolean hasMalformedZwj(String value) {
        var parts = value.split("\u200D", -1);
        if (parts.length < 2) {
            return true;
        }
        for (var part : parts) {
            if (part.isEmpty()) {
                return true;
            }
        }
        return false;
    }

    private static void assertZwjSequence(String name, String value) {
        var parts = value.split("\u200D", -1);
        assertThat(parts).as("части ZWJ-глифа %s", name).allSatisfy(part -> assertThat(part).isNotBlank());
        assertThat(value.codePoints().filter(cp -> cp == 0xFE0F).findAny())
                .as("ZWJ-глиф %s не содержит U+FE0F", name).isEmpty();
    }

    private static boolean startsWithCatalogGlyphAndSpace(String label) {
        return stringConstants().values().stream()
                .anyMatch(glyph -> label.equals(glyph) || label.startsWith(glyph + " "));
    }

    private static Map<String, String> stringConstants() {
        var result = new TreeMap<String, String>();
        for (var field : Glyphs.class.getDeclaredFields()) {
            if (!Modifier.isStatic(field.getModifiers()) || field.getType() != String.class) {
                continue;
            }
            try {
                result.put(field.getName(), (String) field.get(null));
            } catch (IllegalAccessException exception) {
                throw new AssertionError(exception);
            }
        }
        return result;
    }
}
