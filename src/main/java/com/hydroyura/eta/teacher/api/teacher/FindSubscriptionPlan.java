package com.hydroyura.eta.teacher.api.teacher;

/**
 * Read-порт эффективного тарифного плана преподавателя.
 *
 * <p>Эффективный план: {@link SubscriptionPlan#PREMIUM} для администратора, иначе значение
 * {@code teacher.subscription_plan}. Выполняет один SQL-запрос (без загрузки агрегата и
 * студентов); смена плана в хранилище действует без перезапуска.</p>
 */
public interface FindSubscriptionPlan {

    /**
     * @throws TeacherNotFoundException если преподаватель не найден
     */
    SubscriptionPlan execute(TeacherId teacherId);
}
