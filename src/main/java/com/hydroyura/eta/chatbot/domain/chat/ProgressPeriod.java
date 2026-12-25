package com.hydroyura.eta.chatbot.domain.chat;

import java.util.Optional;

/**
 * Пресеты периода отчёта о прогрессе ученика (чистый домен, без Spring).
 */
public enum ProgressPeriod {

    SEVEN_DAYS("7d"),
    THIRTY_DAYS("30d"),
    ALL_TIME("all");

    private final String code;

    ProgressPeriod(String code) {
        this.code = code;
    }

    public String code() {
        return code;
    }

    /**
     * Восстанавливает пресет по коду callback-контекста; неизвестное/пустое значение — пусто.
     */
    public static Optional<ProgressPeriod> fromCode(String code) {
        if (code == null || code.isBlank()) {
            return Optional.empty();
        }
        for (var period : values()) {
            if (period.code.equals(code)) {
                return Optional.of(period);
            }
        }
        return Optional.empty();
    }
}
