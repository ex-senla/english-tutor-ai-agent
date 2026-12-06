package com.hydroyura.eta.generator.application.usecase;

import java.time.Clock;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/**
 * Общие правила именования PDF-файлов: санитизация не-буквенно-цифровых символов и
 * детерминированный UTC-timestamp по часам приложения.
 */
final class PdfFileNames {

    private static final DateTimeFormatter TIMESTAMP_FORMAT =
            DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss-SSS");

    private PdfFileNames() {
    }

    static String sanitize(String value) {
        return value == null ? "" : value.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]+", "_");
    }

    static String timestamp(Clock clock) {
        return TIMESTAMP_FORMAT.withZone(clock.getZone()).format(clock.instant());
    }
}
