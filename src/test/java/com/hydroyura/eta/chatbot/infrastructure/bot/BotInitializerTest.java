package com.hydroyura.eta.chatbot.infrastructure.bot;

import org.junit.jupiter.api.Test;
import org.telegram.telegrambots.meta.exceptions.TelegramApiException;
import org.telegram.telegrambots.meta.generics.BotSession;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Unit-тесты проводки старта {@link BotInitializer} (#148, design D8, test-plan W4–W6): порядок
 * {@code register(bot) → sessionStarted(session) → syncOnStartup()}, проброс ошибки регистрации
 * без сверки и отсутствие прямого {@code bot.execute(SetMyCommands)}.
 */
class BotInitializerTest {

    private final EnglishTutorBot bot = mock(EnglishTutorBot.class);

    private final BotRegistrar registrar = mock(BotRegistrar.class);

    private final BotHealthMetrics healthMetrics = mock(BotHealthMetrics.class);

    private final CommandMenuSynchronizer synchronizer = mock(CommandMenuSynchronizer.class);

    private final BotSession session = mock(BotSession.class);

    private final BotInitializer initializer = new BotInitializer(bot, registrar, healthMetrics, synchronizer);

    @Test
    void shouldRegisterBotThenRecordSessionThenSyncMenuOnStartup() throws Exception {
        when(registrar.register(bot)).thenReturn(session);

        initializer.init();

        var inOrder = inOrder(registrar, healthMetrics, synchronizer);
        inOrder.verify(registrar).register(bot);
        inOrder.verify(healthMetrics).sessionStarted(session);
        inOrder.verify(synchronizer).syncOnStartup();
        inOrder.verifyNoMoreInteractions();
        verifyNoInteractions(bot);
    }

    @Test
    void shouldPropagateRegistrationFailureWithoutSessionOrSync() throws Exception {
        when(registrar.register(bot)).thenThrow(new TelegramApiException("register boom"));

        assertThatThrownBy(initializer::init)
                .isInstanceOf(TelegramApiException.class)
                .hasMessage("register boom");

        verify(healthMetrics, never()).sessionStarted(any());
        verifyNoInteractions(synchronizer);
        verifyNoInteractions(bot);
    }

    @Test
    void shouldFinishSuccessfullyWhenSyncOnStartupDoesNotThrow() throws Exception {
        when(registrar.register(bot)).thenReturn(session);

        assertThatCode(initializer::init).doesNotThrowAnyException();

        verify(synchronizer).syncOnStartup();
    }
}
