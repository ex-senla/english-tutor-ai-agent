package com.hydroyura.eta.docs;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;

/**
 * Список документов под автоматической проверкой ({@code docs-under-test.txt}) и чтение их текста.
 * Пути — от корня репозитория (рабочий каталог surefire).
 */
final class DocsUnderTest {

    private static final String LIST_RESOURCE = "/docs-under-test.txt";

    private DocsUnderTest() {
    }

    static List<Path> documents() {
        try (var in = DocsUnderTest.class.getResourceAsStream(LIST_RESOURCE)) {
            Objects.requireNonNull(in, LIST_RESOURCE + " not found on test classpath");
            return new String(in.readAllBytes(), StandardCharsets.UTF_8).lines()
                    .map(String::trim)
                    .filter(line -> !line.isEmpty() && !line.startsWith("#"))
                    .map(Path::of)
                    .toList();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    static String read(String path) {
        try {
            return Files.readString(Path.of(path), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot read document " + path, e);
        }
    }

    static String read(Path path) {
        return read(path.toString());
    }
}
