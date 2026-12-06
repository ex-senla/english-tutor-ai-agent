package com.hydroyura.eta.chatbot.infrastructure.bot;

import com.hydroyura.eta.chatbot.application.notification.BotNotifier;
import org.junit.jupiter.api.Test;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class TelegramInteractiveExerciseNotifierTest {

    private final BotNotifier botNotifier = mock(BotNotifier.class);

    private final TelegramInteractiveExerciseNotifier notifier =
            new TelegramInteractiveExerciseNotifier(botNotifier);

    @Test
    void shouldDelegateStartedNotification() {
        notifier.notifyStarted(1L, "Anna");

        verify(botNotifier).notify(1L, "✍️ Ученик Anna начал решать упражнение.");
    }

    @Test
    void shouldDelegateCompletedPassedNotification() {
        notifier.notifyCompleted(1L, "Anna", 80, true);

        verify(botNotifier).notify(1L, "🏁 Ученик Anna завершил упражнение: 80% — зачтено.");
    }

    @Test
    void shouldDelegateCompletedFailedNotification() {
        notifier.notifyCompleted(1L, "Anna", 40, false);

        verify(botNotifier).notify(1L, "🏁 Ученик Anna завершил упражнение: 40% — не зачтено.");
    }
}
