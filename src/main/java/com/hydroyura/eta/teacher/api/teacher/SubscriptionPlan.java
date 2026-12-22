package com.hydroyura.eta.teacher.api.teacher;

import lombok.extern.slf4j.Slf4j;

/**
 * Тарифный план преподавателя. Не путать с уровнем доступа темы ({@code AccessTier} модуля
 * упражнений): правило «какой план даёт какие tier» живёт в модуле упражнений.
 *
 * <p>План хранится строкой ({@code teacher.subscription_plan}); неизвестное или пустое значение
 * (например, {@code PRO}, записанное оператором) трактуется как {@link #FREE} с предупреждением в
 * журнале — fail-safe: ошибка данных не открывает платный функционал.</p>
 */
@Slf4j
public enum SubscriptionPlan {

    FREE,
    PREMIUM;

    /**
     * Разбирает значение колонки; {@code null}, пустое и неизвестное значение дают {@link #FREE}.
     * В журнал пишется только само значение колонки, без персональных данных.
     */
    public static SubscriptionPlan parse(String raw) {
        if (raw != null) {
            for (var plan : values()) {
                if (plan.name().equals(raw)) {
                    return plan;
                }
            }
        }
        log.warn("Unknown teacher subscription plan value '{}', treating as FREE", raw);
        return FREE;
    }
}
