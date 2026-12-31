package com.hydroyura.eta.chatbot;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Структурный гард типизированного контекста чата: в main-коде модуля {@code chatbot}
 * не должно остаться прямого доступа к {@code getContext()}, строковых литералов ключей
 * контекста вне {@link com.hydroyura.eta.chatbot.domain.chat.ContextKey} и unchecked-кастов
 * значений контекста вне {@link com.hydroyura.eta.chatbot.domain.chat.Chat}.
 */
class ChatbotContextGuardTest {

    private static final Path MAIN_SOURCES = Path.of("src", "main", "java", "com", "hydroyura", "eta", "chatbot");

    private static final String CONTEXT_KEY_FILE = "ContextKey.java";

    private static final String CHAT_FILE = "Chat.java";

    private static final String CONTEXT_JSON_FILE = "ChatContextJson.java";

    private static final String JPA_MAPPER_FILE = "ChatJpaMapper.java";

    private static final String[] CONTEXT_KEY_VALUES = {
            "activeLessonId",
            "exerciseId",
            "exerciseTopic",
            "exerciseThematicTopic",
            "exerciseType",
            "topicSearchQuery",
            "topicPage",
            "topicNode",
            "topicCanonicalName",
            "topicMatchedSlug",
            "selectedStudentId",
            "selectedStudentName",
            "studentDeleteConfirmation",
            "teacherName",
            "pendingStudentName",
            "wordPos",
            "wordValue",
            "wordTranslations",
            "dictionaryPage",
            "wordSelection",
            "wordFilter",
            "selectionPage",
            "supportThreadId",
            "adminSelectedTeacherId",
            "adminSelectedTeacherName",
            "progressPeriod",
            "progressPage",
            "activeInlineMenuId"
    };

    private static final List<Pattern> UNCHECKED_CONTEXT_CASTS = List.of(
            Pattern.compile("\\(String\\)\\s*chat\\."),
            Pattern.compile("\\(Integer\\)\\s*chat\\."),
            Pattern.compile("\\(List<String>\\)"),
            Pattern.compile("\\(Set<String>\\)"),
            Pattern.compile("\\(Set<\\?>\\)"),
            Pattern.compile("\\(PartOfSpeech\\)\\s*chat\\."),
            Pattern.compile("\\(ExerciseId\\)\\s*chat\\."),
            Pattern.compile("\\(ExerciseType\\)\\s*chat\\."),
            Pattern.compile("\\(ExerciseTopic\\)\\s*chat\\."));

    @Test
    void shouldForbidRawContextAccessAndKeyHardcodingInMainChatbotCode() throws IOException {
        var violations = new ArrayList<String>();

        for (Path file : mainSources()) {
            var fileName = file.getFileName().toString();
            var code = stripComments(Files.readString(file));

            if (!JPA_MAPPER_FILE.equals(fileName) && code.contains("getContext()")) {
                violations.add(violation(file, "getContext()"));
            }

            if (!CONTEXT_KEY_FILE.equals(fileName)) {
                for (var keyValue : CONTEXT_KEY_VALUES) {
                    if (code.contains("\"" + keyValue + "\"")) {
                        violations.add(violation(file, "hardcoded context key \"" + keyValue + "\""));
                    }
                }
            }

            if (!CHAT_FILE.equals(fileName) && !CONTEXT_JSON_FILE.equals(fileName)) {
                for (var pattern : UNCHECKED_CONTEXT_CASTS) {
                    if (pattern.matcher(code).find()) {
                        violations.add(violation(file, "unchecked context cast matching " + pattern.pattern()));
                    }
                }
            }
        }

        assertThat(violations)
                .as("forbidden chatbot context constructs found:\n%s", String.join("\n", violations))
                .isEmpty();
    }

    private static List<Path> mainSources() throws IOException {
        try (var paths = Files.walk(MAIN_SOURCES)) {
            return paths.filter(Files::isRegularFile)
                    .filter(path -> path.toString().endsWith(".java"))
                    .sorted()
                    .toList();
        }
    }

    private static String violation(Path file, String construct) {
        return construct + " in " + file;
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
