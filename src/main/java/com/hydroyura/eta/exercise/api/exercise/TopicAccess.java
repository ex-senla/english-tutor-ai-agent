package com.hydroyura.eta.exercise.api.exercise;

import com.hydroyura.eta.teacher.api.teacher.TeacherId;
import java.util.Set;

/**
 * Порт модели доступа FREE/PREMIUM к темам для других модулей (chatbot). Правило принимает один
 * компонент ({@code TopicAccessPolicy}); telegram-слой только отображает результат.
 */
public interface TopicAccess {

    /**
     * Уровни доступа, доступные эффективному плану преподавателя (администратор — {@code PREMIUM}).
     * Один запрос плана; используется для отметок 💎 в списках тем.
     *
     * @throws com.hydroyura.eta.teacher.api.teacher.TeacherNotFoundException если преподаватель не найден
     */
    Set<AccessTier> availableTiers(TeacherId teacherId);

    /** Tier «своей темы» (настройка {@code eta.exercise.access.custom-topic-tier}); для отметки кнопки. */
    AccessTier customTopicTier();

    /**
     * Проверяет право преподавателя на тему. Сначала доступность темы (для любого плана), затем план.
     *
     * @throws TopicUnavailableException  тема каталога неизвестна, не лист или не опубликована/не включена
     * @throws TopicAccessDeniedException план преподавателя не даёт нужный tier
     */
    void requireAccess(TeacherId teacherId, ExerciseTopic topic);
}
