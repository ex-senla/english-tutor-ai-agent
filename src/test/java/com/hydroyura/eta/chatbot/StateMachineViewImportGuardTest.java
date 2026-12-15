package com.hydroyura.eta.chatbot;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Структурный гард импортных границ контракта default-responses (issue #129, design D2/D7 п.6):
 * routing-слой ({@code StateMachine}/{@code StateMachineConfig}) не импортирует
 * {@code chatbot.view} (включая {@code Messages}), а контракт фолбэка команд и его реализация
 * не зависят от {@code application}/{@code infrastructure}.
 *
 * <p>Учитываются только строки кода: комментарии и строковые литералы вырезаются.</p>
 */
class StateMachineViewImportGuardTest {

    private static final Path CHATBOT_MAIN = Path.of("src", "main", "java", "com", "hydroyura", "eta", "chatbot");

    private static final String VIEW_PACKAGE = "com.hydroyura.eta.chatbot.view";

    private static final String APPLICATION_PACKAGE = "com.hydroyura.eta.chatbot.application";

    private static final String INFRASTRUCTURE_PACKAGE = "com.hydroyura.eta.chatbot.infrastructure";

    @Test
    void stateMachineAndConfigMustNotImportView() throws IOException {
        var violations = new ArrayList<String>();

        for (var relativePath : List.of("application/statemachine/StateMachine.java",
                "application/config/StateMachineConfig.java")) {
            var file = CHATBOT_MAIN.resolve(relativePath);
            violations.addAll(violationsOf(file, Files.readString(file), VIEW_PACKAGE));
        }

        assertThat(violations)
                .as("routing-слой не должен зависеть от presentation-слоя:\n%s", String.join("\n", violations))
                .isEmpty();
    }

    @Test
    void responderContractAndImplementationMustNotDependOnApplicationOrInfrastructure() throws IOException {
        var violations = new ArrayList<String>();

        for (var relativePath : List.of("domain/action/UnmatchedCommandResponder.java",
                "domain/action/UnmatchedButtonResponder.java",
                "view/ContextualCommandResponder.java",
                "view/ContextualButtonResponder.java")) {
            var file = CHATBOT_MAIN.resolve(relativePath);
            var code = Files.readString(file);
            violations.addAll(violationsOf(file, code, APPLICATION_PACKAGE));
            violations.addAll(violationsOf(file, code, INFRASTRUCTURE_PACKAGE));
        }

        assertThat(violations)
                .as("контракт и реализация фолбэка команд не зависят от application/infrastructure:\n%s",
                        String.join("\n", violations))
                .isEmpty();
    }

    @Test
    void guardShouldDetectViewImportAndFullyQualifiedUsage() {
        var withImport = """
                package com.hydroyura.eta.chatbot.application.statemachine;

                import com.hydroyura.eta.chatbot.view.Messages;

                public class StateMachine {
                }
                """;
        var withStaticImport = """
                package com.hydroyura.eta.chatbot.application.statemachine;

                import static com.hydroyura.eta.chatbot.view.Messages.UNKNOWN_COMMAND;

                public class StateMachine {
                }
                """;
        var withFullyQualifiedUsage = """
                package com.hydroyura.eta.chatbot.application.statemachine;

                public class StateMachine {
                    private static final String HINT = com.hydroyura.eta.chatbot.view.Messages.UNKNOWN_COMMAND;
                }
                """;
        var withCommentAndLiteralOnly = """
                package com.hydroyura.eta.chatbot.application.statemachine;

                public class StateMachine {
                    // импорт com.hydroyura.eta.chatbot.view.Messages здесь не нужен: тексты приходят инъекцией
                    private static final String NOTE = "com.hydroyura.eta.chatbot.view.Messages";
                }
                """;
        var sample = Path.of("StateMachine.java");

        assertThat(violationsOf(sample, withImport, VIEW_PACKAGE))
                .singleElement()
                .asString()
                .contains("StateMachine.java");
        assertThat(violationsOf(sample, withStaticImport, VIEW_PACKAGE)).isNotEmpty();
        assertThat(violationsOf(sample, withFullyQualifiedUsage, VIEW_PACKAGE)).isNotEmpty();
        assertThat(violationsOf(sample, withCommentAndLiteralOnly, VIEW_PACKAGE)).isEmpty();
    }

    private static List<String> violationsOf(Path file, String source, String forbiddenPackage) {
        var violations = new ArrayList<String>();

        for (var line : stripCommentsAndLiterals(source).split("\n")) {
            var trimmed = line.strip();
            if (trimmed.startsWith("import ")) {
                if (trimmed.contains(forbiddenPackage + ".")) {
                    violations.add("import of " + forbiddenPackage + " in " + file);
                }
                continue;
            }
            if (trimmed.contains(forbiddenPackage + ".")) {
                violations.add("fully qualified usage of " + forbiddenPackage + " in " + file);
            }
        }

        return violations;
    }

    private static String stripCommentsAndLiterals(String source) {
        var out = new StringBuilder(source.length());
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
                        while (i + 2 < length && !(source.charAt(i) == '"' && source.charAt(i + 1) == '"'
                                && source.charAt(i + 2) == '"')) {
                            i++;
                        }
                        i = Math.min(length, i + 3);
                    } else if (current == '"' || current == '\'') {
                        var quote = current;
                        i++;
                        while (i < length && source.charAt(i) != quote) {
                            if (source.charAt(i) == '\\') {
                                i++;
                            }
                            i++;
                        }
                        i++;
                    } else {
                        out.append(current);
                        i++;
                    }
        }

        return out.toString();
    }
}
