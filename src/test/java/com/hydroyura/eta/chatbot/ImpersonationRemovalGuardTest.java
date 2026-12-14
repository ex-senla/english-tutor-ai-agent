package com.hydroyura.eta.chatbot;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Структурный гард удаления имперсонации (#149): в main-коде не должно остаться артефактов
 * режима работы от имени другого учителя — ни в коде, ни в комментариях.
 *
 * <p>Единственное исключение — legacy-значения enum {@code AdminAuditAction}, которые
 * сохраняются для чтения исторических строк {@code audit_log}.</p>
 */
class ImpersonationRemovalGuardTest {

    private static final Path MAIN_SOURCES = Path.of("src", "main", "java", "com", "hydroyura", "eta");

    private static final String AUDIT_ACTION_FILE = "audit/api/audit/AdminAuditAction.java";

    private static final String CHATBOT_PACKAGE_INFO = "chatbot/package-info.java";

    private static final List<String> FORBIDDEN_EVERYWHERE = List.of(
            "actingteacher",
            "работа от имени",
            "войти как учитель",
            "от имени",
            "adm:imp",
            "impersonate");

    private static final List<String> FORBIDDEN_EXCEPT_AUDIT_ACTION = List.of(
            "impersonat",
            "имперсон");

    @Test
    void shouldForbidImpersonationArtifactsInMainCode() throws IOException {
        var violations = new ArrayList<String>();

        for (Path file : mainSources()) {
            var normalizedPath = file.toString().replace('\\', '/');
            var code = Files.readString(file);
            var lower = code.toLowerCase(Locale.ROOT);

            for (var token : FORBIDDEN_EVERYWHERE) {
                if (lower.contains(token)) {
                    violations.add("\"" + token + "\" in " + file);
                }
            }

            if (!normalizedPath.endsWith(AUDIT_ACTION_FILE)) {
                for (var token : FORBIDDEN_EXCEPT_AUDIT_ACTION) {
                    if (lower.contains(token)) {
                        violations.add("\"" + token + "\" in " + file);
                    }
                }
            }

            if (normalizedPath.endsWith(CHATBOT_PACKAGE_INFO) && code.contains("\"audit ::")) {
                violations.add("\"audit ::\" dependency in " + file);
            }
        }

        assertThat(violations)
                .as("impersonation artifacts found in main code:\n%s", String.join("\n", violations))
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
}
