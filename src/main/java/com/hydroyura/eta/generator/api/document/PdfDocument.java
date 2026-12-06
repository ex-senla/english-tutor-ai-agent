package com.hydroyura.eta.generator.api.document;

import java.util.Objects;

/**
 * Нейтральный PDF-документ: имя файла и содержимое.
 */
public record PdfDocument(String fileName, byte[] content) {

    public PdfDocument {
        Objects.requireNonNull(fileName, "fileName must not be null");
        Objects.requireNonNull(content, "content must not be null");
    }
}
