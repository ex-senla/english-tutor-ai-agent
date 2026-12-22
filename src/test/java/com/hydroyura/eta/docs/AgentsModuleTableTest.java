package com.hydroyura.eta.docs;

import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.springframework.modulith.ApplicationModule;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Программная сверка (T-P2-13, F13): колонка «May depend on» таблицы модулей {@code AGENTS.md} для
 * {@code exercise} и {@code teacher} совпадает с {@code allowedDependencies} из их {@code package-info.java},
 * чтобы границы модулей и документация менялись одним изменением.
 */
class AgentsModuleTableTest {

    private static final Pattern ROW = Pattern.compile("^\\| `(\\w+)` \\| (.+?) \\| (.*) \\|$");

    private static final Pattern BACKTICK = Pattern.compile("`([^`]+)`");

    @Test
    void exerciseAndTeacherRowsShouldMatchAllowedDependenciesOfPackageInfo() throws Exception {
        for (var module : List.of("exercise", "teacher")) {
            var declared = new TreeSet<>(List.of(allowedDependencies(module)));
            var documented = new TreeSet<>(documentedDependencies(module));

            assertThat(documented).as("AGENTS.md row of module '%s'", module).isEqualTo(declared);
        }
    }

    @Test
    void exerciseShouldDependOnTeacherInBothPlaces() throws Exception {
        assertThat(allowedDependencies("exercise")).contains("teacher :: teacher");
        assertThat(documentedDependencies("exercise")).contains("teacher :: teacher");
    }

    private static String[] allowedDependencies(String module) throws ClassNotFoundException {
        var packageInfo = Class.forName("com.hydroyura.eta." + module + ".package-info");
        var annotation = packageInfo.getAnnotation(ApplicationModule.class);
        assertThat(annotation).as("@ApplicationModule on %s", module).isNotNull();
        return annotation.allowedDependencies();
    }

    private static List<String> documentedDependencies(String module) throws Exception {
        for (var line : java.nio.file.Files.readAllLines(java.nio.file.Path.of("AGENTS.md"))) {
            var row = ROW.matcher(line);
            if (row.matches() && row.group(1).equals(module)) {
                var result = new ArrayList<String>();
                var token = BACKTICK.matcher(row.group(2));
                while (token.find()) {
                    result.add(token.group(1));
                }
                return result;
            }
        }
        throw new AssertionError("No AGENTS.md table row for module " + module);
    }
}
