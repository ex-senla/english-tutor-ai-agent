package com.hydroyura.eta.shared.api;

/**
 * Framework-free-лексика бизнес-метрик LLM-вызовов (имена метрик, теги и значения причин).
 *
 * <p>Имена задаются в dot-нотации Micrometer; при экспорте Prometheus они
 * нормализуются в underscore-нотацию ({@code eta.llm.call} → {@code eta_llm_call_seconds_*}).
 * Значения причин сбоя — фиксированный словарь для кардинальности тегов.</p>
 */
public final class LlmMetrics {

    public static final String CALL_TIMER = "eta.llm.call";

    public static final String CALL_ERRORS = "eta.llm.call.errors";

    public static final String OPERATION_TAG = "operation";

    public static final String REASON_TAG = "reason";

    public static final String REASON_TRANSPORT = "transport";

    public static final String REASON_INVALID_RESPONSE = "invalid_response";

    private LlmMetrics() {
    }
}
