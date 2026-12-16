package com.hydroyura.eta.chatbot.infrastructure.bot;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.telegram.telegrambots.meta.api.methods.commands.SetMyCommands;
import org.telegram.telegrambots.meta.exceptions.TelegramApiException;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit-тесты адаптера {@link TelegramCommandMenuSender} (#148, test-plan W1–W2): делегирование
 * {@code bot.execute} тем же экземпляром {@link SetMyCommands} и проброс
 * {@link TelegramApiException} по контракту порта.
 */
class TelegramCommandMenuSenderTest {

    @SuppressWarnings("unchecked")
    private final ObjectProvider<EnglishTutorBot> botProvider = mock(ObjectProvider.class);

    private final EnglishTutorBot bot = mock(EnglishTutorBot.class);

    private final TelegramCommandMenuSender sender = new TelegramCommandMenuSender(botProvider);

    @Test
    void shouldExecuteSameSetMyCommandsInstanceOnBot() throws Exception {
        when(botProvider.getObject()).thenReturn(bot);
        var command = SetMyCommands.builder().commands(BotCommands.defaultList()).build();

        sender.setMyCommands(command);

        verify(bot, times(1)).execute(command);
        verify(botProvider, times(1)).getObject();
    }

    @Test
    void shouldPropagateTelegramApiException() throws Exception {
        when(botProvider.getObject()).thenReturn(bot);
        var command = SetMyCommands.builder().commands(BotCommands.defaultList()).build();
        doThrow(new TelegramApiException("boom")).when(bot).execute(command);

        assertThatThrownBy(() -> sender.setMyCommands(command))
                .isInstanceOf(TelegramApiException.class)
                .hasMessage("boom");
    }
}
