package com.hydroyura.eta.teacher.infrastructure.persistence;

import java.util.UUID;

/**
 * Конструкторная JPQL-проекция для чтения тарифа: id, признак admin и сырое значение
 * {@code subscription_plan} (строкой — неизвестное значение не ломает чтение).
 */
public record TeacherPlanRow(UUID id, boolean admin, String subscriptionPlan) {
}
