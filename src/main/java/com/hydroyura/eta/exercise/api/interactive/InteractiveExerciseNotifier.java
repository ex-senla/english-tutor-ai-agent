package com.hydroyura.eta.exercise.api.interactive;

/**
 * Исходящий порт уведомлений учителю о событиях интерактивного упражнения.
 *
 * <p>Доставка best-effort: сбой отправки логируется вызывающей стороной и не откатывает
 * изменение состояния агрегата. Уведомления отправляются после успешной фиксации транзакции
 * (exactly-once относительно commit).</p>
 */
public interface InteractiveExerciseNotifier {

    void notifyStarted(Long teacherChatId, String studentName);

    void notifyCompleted(Long teacherChatId, String studentName, int scorePercent, boolean passed);
}
