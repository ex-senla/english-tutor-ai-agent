package com.hydroyura.eta.chatbot;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Структурный гард флоу чата: тип {@link com.hydroyura.eta.chatbot.domain.chat.ChatFlow}
 * и вызовы {@code getFlow()} не должны встречаться в main-коде модуля {@code chatbot}
 * за пределами пакета {@code domain/chat} (флоу — чистая метаданная состояния).
 */
class ChatFlowGuardTest {

    private static final Path MAIN_SOURCES = Path.of("src", "main", "java", "com", "hydroyura", "eta", "chatbot");

    private static final String FLOW_PACKAGE = "/domain/chat/";

    @Test
    void shouldForbidChatFlowUsageOutsideDomainChat() throws IOException {
        var violations = new ArrayList<String>();

        for (Path file : mainSources()) {
            if (file.toString().replace('\\', '/').contains(FLOW_PACKAGE)) {
                continue;
            }

            var code = stripComments(Files.readString(file));

            if (code.contains("ChatFlow")) {
                violations.add("ChatFlow in " + file);
            }
            if (code.contains("getFlow()")) {
                violations.add("getFlow() in " + file);
            }
        }

        assertThat(violations)
                .as("ChatFlow usage outside chatbot/domain/chat found:\n%s", String.join("\n", violations))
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
