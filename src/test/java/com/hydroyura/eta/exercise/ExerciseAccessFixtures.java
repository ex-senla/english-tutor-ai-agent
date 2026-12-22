package com.hydroyura.eta.exercise;

import com.hydroyura.eta.exercise.api.exercise.AccessTier;
import com.hydroyura.eta.exercise.api.exercise.TopicAccess;
import com.hydroyura.eta.exercise.application.access.TopicAccessPolicy;
import com.hydroyura.eta.exercise.application.topic.GrammarTopicCatalog;
import com.hydroyura.eta.teacher.api.teacher.SubscriptionPlan;
import com.hydroyura.eta.teacher.api.teacher.TeacherId;

/**
 * Общие фикстуры модели доступа для unit-тестов модуля упражнений: преподаватель по умолчанию и
 * реальная {@link TopicAccessPolicy} с заданным планом (правило не мокается — тесты проверяют настоящее
 * решение).
 */
public final class ExerciseAccessFixtures {

    /** Преподаватель, от имени которого строятся команды генерации в тестах. */
    public static final TeacherId TEACHER_ID = TeacherId.generate();

    private ExerciseAccessFixtures() {
    }

    /** Политика с планом {@code PREMIUM} и tier «своей темы» {@code PREMIUM}: все видимые темы доступны. */
    public static TopicAccess premiumAccess(GrammarTopicCatalog catalog) {
        return accessFor(SubscriptionPlan.PREMIUM, catalog);
    }

    public static TopicAccessPolicy accessFor(SubscriptionPlan plan, GrammarTopicCatalog catalog) {
        return new TopicAccessPolicy(teacherId -> plan, catalog, AccessTier.PREMIUM);
    }
}
