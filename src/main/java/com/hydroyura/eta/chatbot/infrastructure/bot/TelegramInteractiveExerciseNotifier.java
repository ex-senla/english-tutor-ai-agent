package com.hydroyura.eta.chatbot.infrastructure.bot;

import com.hydroyura.eta.chatbot.application.notification.BotNotifier;
import com.hydroyura.eta.exercise.api.interactive.InteractiveExerciseNotifier;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;

import static com.hydroyura.eta.chatbot.view.Messages.EXERCISE_COMPLETED_NOTIFICATION;
import static com.hydroyura.eta.chatbot.view.Messages.EXERCISE_FAILED_LABEL;
import static com.hydroyura.eta.chatbot.view.Messages.EXERCISE_PASSED_LABEL;
import static com.hydroyura.eta.chatbot.view.Messages.EXERCISE_STARTED_NOTIFICATION;

/**
 * Telegram-адаптер {@link InteractiveExerciseNotifier} поверх push-механизма {@link BotNotifier}.
 * Помечен {@code @Primary} поверх безусловного no-op из конфигурации модуля {@code exercise}
 * (зеркало пары {@code noOpBotNotifier} / {@code TelegramBotNotifier}).
 */
@Component
@Primary
@RequiredArgsConstructor
@ConditionalOnProperty(name = "telegram.bot.enabled", havingValue = "true", matchIfMissing = true)
public class TelegramInteractiveExerciseNotifier implements InteractiveExerciseNotifier {

    private final BotNotifier botNotifier;

    @Override
    public void notifyStarted(Long teacherChatId, String studentName) {
        botNotifier.notify(teacherChatId, EXERCISE_STARTED_NOTIFICATION.formatted(studentName));
    }

    @Override
    public void notifyCompleted(Long teacherChatId, String studentName, int scorePercent, boolean passed) {
        botNotifier.notify(teacherChatId, EXERCISE_COMPLETED_NOTIFICATION.formatted(studentName, scorePercent,
                passed ? EXERCISE_PASSED_LABEL : EXERCISE_FAILED_LABEL));
    }
}
