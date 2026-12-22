package com.hydroyura.eta.teacher.domain.teacher;

import com.hydroyura.eta.teacher.api.teacher.SubscriptionPlan;
import java.util.Objects;

/**
 * Тарифное состояние преподавателя для чтения: признак администратора и план из хранилища.
 * Не часть агрегата {@link Teacher}: план меняется только вне домена (вручную, до монетизации).
 *
 * @param admin      признак администратора
 * @param storedPlan план из колонки {@code teacher.subscription_plan} (уже разобранный, fail-safe FREE)
 */
public record TeacherSubscription(boolean admin, SubscriptionPlan storedPlan) {

    public TeacherSubscription {
        Objects.requireNonNull(storedPlan, "storedPlan must not be null");
    }

    /** Эффективный план: администратор всегда {@link SubscriptionPlan#PREMIUM}. */
    public SubscriptionPlan effectivePlan() {
        return admin ? SubscriptionPlan.PREMIUM : storedPlan;
    }
}
