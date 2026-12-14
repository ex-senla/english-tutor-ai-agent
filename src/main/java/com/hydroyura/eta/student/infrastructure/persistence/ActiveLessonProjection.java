package com.hydroyura.eta.student.infrastructure.persistence;

import java.time.Instant;
import java.util.UUID;

/**
 * Внутренняя конструктор-проекция JPQL для активных уроков набора учеников.
 * В домен не протекает: маппится в api-record в {@link JpaLessonRepository}.
 */
record ActiveLessonProjection(UUID lessonId, UUID studentId, Instant startedAt) {
}
