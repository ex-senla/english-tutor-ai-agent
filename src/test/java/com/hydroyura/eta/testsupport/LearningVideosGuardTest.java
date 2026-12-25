package com.hydroyura.eta.testsupport;

import com.hydroyura.eta.chatbot.view.Messages;
import com.hydroyura.eta.chatbot.view.videos.VideoTopic;
import java.io.IOException;
import java.lang.reflect.Modifier;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Структурный гард обучающих роликов (issue #113, AC-3/AC-23, findings F6): без Spring, детерминированно.
 *
 * <ol>
 * <li>в дереве репозитория (кроме {@code .git} и {@code target}) нет видеофайлов
 * {@code *.mp4}, {@code *.mov}, {@code *.webm}, {@code *.mkv}, {@code *.avi};</li>
 * <li>в исходниках {@code src/main} (код без комментариев/строк и отдельно строковые литералы)
 * нет {@code SendVideoNote} и {@code video_note};</li>
 * <li>в каталоге {@link VideoTopic}, видео-константах {@link Messages#VIDEO_UNAVAILABLE}/
 * {@link Messages#VIDEOS_MENU}/caption и блоке {@code eta.chatbot.videos} в
 * {@code application.yaml} нет {@code http://}, {@code https://}, {@code data:video}.</li>
 * </ol>
 */
class LearningVideosGuardTest {

    private static final Path PROJECT_ROOT = Path.of(".");

    private static final Path MAIN_ROOT = Path.of("src", "main");

    private static final Path APPLICATION_YAML = Path.of("src", "main", "resources", "application.yaml");

    private static final List<String> EXCLUDED_DIRS = List.of(".git", "target");

    private static final List<String> VIDEO_EXTENSIONS = List.of(".mp4", ".mov", ".webm", ".mkv", ".avi");

    private static final List<String> FORBIDDEN_IN_MAIN = List.of("SendVideoNote", "video_note");

    private static final List<String> FORBIDDEN_LINKS = List.of("http://", "https://", "data:video");

    private static final String VIDEO_PROPERTIES_BLOCK = "    videos:";

    @Test
    void repositoryShouldNotContainVideoFiles() throws IOException {
        var violations = new ArrayList<String>();

        Files.walkFileTree(PROJECT_ROOT, new SimpleFileVisitor<>() {

            @Override
            public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs) {
                var name = dir.getFileName() == null ? "" : dir.getFileName().toString();
                return EXCLUDED_DIRS.contains(name) ? FileVisitResult.SKIP_SUBTREE : FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) {
                var lowerName = file.getFileName().toString().toLowerCase(Locale.ROOT);
                if (VIDEO_EXTENSIONS.stream().anyMatch(lowerName::endsWith)) {
                    violations.add(file.toString());
                }
                return FileVisitResult.CONTINUE;
            }
        });

        assertThat(violations).as("видеофайлы в дереве репозитория:\n%s", String.join("\n", violations)).isEmpty();
    }

    @Test
    void mainSourcesShouldNotContainVideoNoteReferences() throws IOException {
        var violations = new ArrayList<String>();

        for (var file : mainFiles()) {
            var content = Files.readString(file);
            if (file.toString().endsWith(".java")) {
                var code = stripCommentsAndStrings(content);
                for (var forbidden : FORBIDDEN_IN_MAIN) {
                    if (code.contains(forbidden)) {
                        violations.add(forbidden + " в коде " + file);
                    }
                }
                for (var literal : stringLiterals(content)) {
                    for (var forbidden : FORBIDDEN_IN_MAIN) {
                        if (literal.contains(forbidden)) {
                            violations.add(forbidden + " в строке " + file);
                        }
                    }
                }
            } else {
                for (var forbidden : FORBIDDEN_IN_MAIN) {
                    if (content.contains(forbidden)) {
                        violations.add(forbidden + " в " + file);
                    }
                }
            }
        }

        assertThat(violations).as("ссылки на video_note в src/main:\n%s", String.join("\n", violations)).isEmpty();
    }

    @Test
    void videoCatalogTextsAndConfigShouldNotContainLinksOrDataUris() throws IOException {
        var values = new ArrayList<String>();
        for (var topic : VideoTopic.values()) {
            values.add(topic.buttonLabel());
            values.add(topic.caption());
        }
        values.add(Messages.VIDEOS_MENU);
        values.add(Messages.VIDEO_UNAVAILABLE);
        values.addAll(messagesVideoConstants());
        values.add(applicationYamlVideoBlock());

        var violations = new ArrayList<String>();
        for (var value : values) {
            for (var forbidden : FORBIDDEN_LINKS) {
                if (value.contains(forbidden)) {
                    violations.add("'%s' содержит '%s'".formatted(value, forbidden));
                }
            }
        }

        assertThat(violations).as("ссылки/data-uri в роликах:\n%s", String.join("\n", violations)).isEmpty();
    }

    private static List<Path> mainFiles() throws IOException {
        var files = new ArrayList<Path>();
        try (var paths = Files.walk(MAIN_ROOT)) {
            paths.filter(Files::isRegularFile)
                    .filter(path -> {
                        var name = path.getFileName().toString();
                        return path.toString().endsWith(".java") || name.endsWith(".yaml") || name.endsWith(".yml")
                                || name.endsWith(".properties") || name.endsWith(".txt") || name.endsWith(".html")
                                || name.endsWith(".json") || name.endsWith(".xml");
                    })
                    .sorted()
                    .forEach(files::add);
        }
        return files;
    }

    private static List<String> messagesVideoConstants() {
        var values = new ArrayList<String>();
        for (var field : Messages.class.getDeclaredFields()) {
            if (!Modifier.isStatic(field.getModifiers()) || field.getType() != String.class) {
                continue;
            }
            if (!field.getName().startsWith("VIDEO")) {
                continue;
            }
            try {
                values.add((String) field.get(null));
            } catch (IllegalAccessException exception) {
                throw new AssertionError(exception);
            }
        }
        return values;
    }

    private static String applicationYamlVideoBlock() throws IOException {
        var lines = Files.readAllLines(APPLICATION_YAML);
        var block = new StringBuilder();
        var inside = false;
        for (var line : lines) {
            if (line.equals(VIDEO_PROPERTIES_BLOCK)) {
                inside = true;
                block.append(line).append('\n');
                continue;
            }
            if (inside) {
                if (line.isBlank() || line.startsWith("      ")) {
                    block.append(line).append('\n');
                } else {
                    break;
                }
            }
        }
        assertThat(block.toString()).as("блок eta.chatbot.videos в application.yaml")
                .contains("file-ids:");
        return block.toString();
    }

    private static String stripCommentsAndStrings(String source) {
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
            } else if (current == '"' || current == '\'') {
                i = skipLiteral(source, i, current);
            } else {
                out.append(current);
                i++;
            }
        }

        return out.toString();
    }

    private static List<String> stringLiterals(String source) {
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
            } else if (current == '"') {
                var end = skipLiteral(source, i, '"');
                literals.add(source.substring(i + 1, Math.max(i + 1, end - 1)));
                i = end;
            } else if (current == '\'') {
                i = skipLiteral(source, i, '\'');
            } else {
                i++;
            }
        }
        return literals;
    }

    private static int skipLiteral(String source, int start, char quote) {
        var i = start + 1;
        var length = source.length();
        while (i < length) {
            var current = source.charAt(i);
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

    @Test
    void guardShouldRecogniseVideoFilesAndLinks() {
        Set<String> extensions = Set.copyOf(VIDEO_EXTENSIONS);

        assertThat(extensions).anyMatch("movie.mp4"::endsWith);
        assertThat(extensions).anyMatch("clip.MOV".toLowerCase(Locale.ROOT)::endsWith);
        assertThat(FORBIDDEN_LINKS).anyMatch("https://example.com/clip"::contains);
        assertThat(FORBIDDEN_LINKS).anyMatch("data:video/mp4;base64"::contains);
    }
}
