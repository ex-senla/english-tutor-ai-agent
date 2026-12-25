package com.hydroyura.eta.exercise.application.type;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * T-P3-08 / AC-T3 / D20: ветвления по конкретному {@code ExerciseType} допустимы только в описании типа
 * ({@code ExerciseType}), контрактах типов и в UI-соответствии типов в chatbot (выбор типа и подпись в ревью).
 * Шаблоны и ресурсы промптов не сравнивают имена типов. Новый тип не должен требовать правок общего потока.
 */
class ExerciseTypeBranchingGuardTest {

    private static final Path MAIN_JAVA = Path.of("src", "main", "java");

    private static final Path MAIN_RESOURCES = Path.of("src", "main", "resources");

    /** Файлы, где упоминание конкретных значений типа допустимо по дизайну. */
    private static final Set<String> ALLOWED = Set.of(
            "exercise/api/exercise/ExerciseType.java",
            "exercise/application/type/GapFillContract.java",
            "exercise/application/type/MultipleChoiceContract.java",
            "exercise/application/type/OpenClozeContract.java",
            "exercise/application/type/SentenceTransformationContract.java",
            "exercise/application/type/MatchingContract.java",
            // UI выбора типа в боте: callback ↔ тип
            "chatbot/application/statemachine/transition/awaitingexercisetype/ExerciseCbAwaitingExerciseTypeTransition.java",
            // UI: эмодзи-подпись типа в сообщении ревью
            "chatbot/view/exercise/ExerciseReviewView.java");

    private static final Pattern TYPE_CONSTANT_REFERENCE =
            Pattern.compile(
                    "\\bExerciseType\\s*\\.\\s*(?:FILL_IN_THE_BLANK|MULTIPLE_CHOICE|MATCHING|SENTENCE_TRANSFORMATION|OPEN_CLOZE)\\b");

    private static final Pattern CASE_LABEL =
            Pattern.compile(
                    "\\bcase\\s+(?:ExerciseType\\s*\\.\\s*)?(?:FILL_IN_THE_BLANK|MULTIPLE_CHOICE|MATCHING|SENTENCE_TRANSFORMATION|OPEN_CLOZE)\\b");

    private static final Pattern TYPE_NAME_LITERAL =
            Pattern.compile(
                    "[\"'](?:FILL_IN_THE_BLANK|MULTIPLE_CHOICE|MATCHING|SENTENCE_TRANSFORMATION|OPEN_CLOZE)[\"']");

    private static final Pattern TYPE_COMPARISON =
            Pattern.compile("[!=]=\\s*ExerciseType\\b|\\.equals\\(\\s*ExerciseType\\b|\\btype\\s*==\\s*'");

    private static final Pattern RESOURCE_TYPE_BRANCH =
            Pattern.compile("FILL_IN_THE_BLANK|MULTIPLE_CHOICE|MATCHING|SENTENCE_TRANSFORMATION|OPEN_CLOZE"
                    + "|\\btype\\s*==|\\$\\{type\\b");

    @Test
    void javaSourcesShouldNotBranchOnConcreteExerciseTypeOutsideAllowedFiles() throws IOException {
        var violations = new ArrayList<String>();
        for (var file : files(MAIN_JAVA, ".java")) {
            var relative = MAIN_JAVA.relativize(file).toString().replace('\\', '/');
            var relativeToRoot = relative.substring(relative.indexOf("eta/") + "eta/".length());
            if (ALLOWED.contains(relativeToRoot)) {
                continue;
            }
            var code = stripComments(Files.readString(file));
            for (var pattern : List.of(TYPE_CONSTANT_REFERENCE, CASE_LABEL, TYPE_NAME_LITERAL, TYPE_COMPARISON)) {
                var matcher = pattern.matcher(code);
                if (matcher.find()) {
                    violations.add(relativeToRoot + ": '" + matcher.group().strip() + "'");
                }
            }
        }

        assertThat(violations).as("branching on concrete exercise type outside the allowed files").isEmpty();
    }

    @Test
    void allowedFilesShouldExist() {
        for (var allowed : ALLOWED) {
            assertThat(MAIN_JAVA.resolve("com/hydroyura/eta").resolve(allowed)).as(allowed).exists();
        }
    }

    @Test
    void templatesAndPromptResourcesShouldNotBranchOnTypeNames() throws IOException {
        var violations = new ArrayList<String>();
        for (var dir : List.of(MAIN_RESOURCES.resolve("generator"), MAIN_RESOURCES.resolve("exercise"))) {
            for (var file : files(dir, null)) {
                var name = file.getFileName().toString();
                if (name.endsWith(".ttf") || name.endsWith(".json")) {
                    continue;
                }
                var matcher = RESOURCE_TYPE_BRANCH.matcher(Files.readString(file));
                if (matcher.find()) {
                    violations.add(MAIN_RESOURCES.relativize(file) + ": '" + matcher.group() + "'");
                }
            }
        }

        assertThat(violations).as("type-name branching in templates/prompts").isEmpty();
    }

    private static List<Path> files(Path root, String suffix) throws IOException {
        try (Stream<Path> paths = Files.walk(root)) {
            return paths.filter(Files::isRegularFile)
                    .filter(path -> suffix == null || path.toString().endsWith(suffix))
                    .sorted().toList();
        }
    }

    private static String stripComments(String source) {
        var out = new StringBuilder(source.length());
        var i = 0;
        var length = source.length();
        while (i < length) {
            var current = source.charAt(i);
            if (current == '"' || current == '\'') {
                var end = skipLiteral(source, i, current);
                out.append(source, i, end);
                i = end;
            } else if (current == '/' && i + 1 < length && source.charAt(i + 1) == '/') {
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
