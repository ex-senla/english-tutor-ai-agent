package com.hydroyura.eta.chatbot.application.progress;

import java.time.Instant;
import java.util.Optional;

/**
 * Границы периода отчёта о прогрессе: {@code from} включительно (пусто для «Всё время»),
 * {@code to} — момент формирования отчёта.
 */
public record ProgressRange(Optional<Instant> from, Instant to) {
}
