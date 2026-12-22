package com.hydroyura.eta.exercise.application.validation;

import java.util.Locale;

/**
 * Детерминированная нормализация ответов и предложений, общая для валидации результата генерации
 * (проверка дубликатов и {@code answerMustNotMatch}) и проверки ответов ученика (D4).
 *
 * <p>{@link #normalize(String)} — {@code trim}, {@code lowercase}, сжатие пробелов, типографский
 * апостроф {@code ’ → '}, срез конечных {@code .?!}. {@link #equivalenceKey(String)} дополнительно
 * раскрывает однозначные стяжения ({@code n't}, {@code 'm}, {@code 're}, {@code 've}, {@code 'll},
 * {@code won't → will not}, {@code can't → can not}, {@code cannot → can not}, {@code shan't →
 * shall not}); {@code 's} и {@code 'd} не раскрываются (неоднозначны: {@code he's} может быть и
 * {@code he is}, и {@code he has}).</p>
 */
public final class AnswerNormalizer {

    private AnswerNormalizer() {
    }

    public static String normalize(String value) {
        if (value == null) {
            return "";
        }
        var result = value.trim().toLowerCase(Locale.ROOT);
        result = result.replace('\u2019', '\'');
        result = result.replaceAll("\\s+", " ");
        return stripTrailingPunctuation(result);
    }

    /** Ключ эквивалентности ответа: нормализация + раскрытие однозначных стяжений. */
    public static String equivalenceKey(String value) {
        return expandContractions(normalize(value));
    }

    public static boolean equivalent(String a, String b) {
        return equivalenceKey(a).equals(equivalenceKey(b));
    }

    /** Число слов в свободном тексте (по пробелам). */
    public static int wordCount(String value) {
        var normalized = normalize(value);
        if (normalized.isEmpty()) {
            return 0;
        }
        return normalized.split("\\s+").length;
    }

    private static String stripTrailingPunctuation(String value) {
        var end = value.length();
        while (end > 0 && isSentenceEndPunctuation(value.charAt(end - 1))) {
            end--;
        }
        return value.substring(0, end).trim();
    }

    private static boolean isSentenceEndPunctuation(char c) {
        return c == '.' || c == '?' || c == '!';
    }

    /** Раскрывает однозначные стяжения по D4; {@code 's} и {@code 'd} не трогаются. */
    static String expandContractions(String normalized) {
        var result = normalized;
        result = result.replaceAll("\\bwon't\\b", "will not");
        result = result.replaceAll("\\bcan't\\b", "can not");
        result = result.replaceAll("\\bcannot\\b", "can not");
        result = result.replaceAll("\\bshan't\\b", "shall not");
        result = result.replaceAll("\\b(\\w+)n't\\b", "$1 not");
        result = result.replaceAll("\\b(\\w+)'m\\b", "$1 am");
        result = result.replaceAll("\\b(\\w+)'re\\b", "$1 are");
        result = result.replaceAll("\\b(\\w+)'ve\\b", "$1 have");
        result = result.replaceAll("\\b(\\w+)'ll\\b", "$1 will");
        return result.replaceAll("\\s+", " ").trim();
    }
}
