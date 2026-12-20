package com.hydroyura.eta.chatbot.infrastructure.bot;

import com.hydroyura.eta.chatbot.application.ChatService;
import com.hydroyura.eta.chatbot.application.statemachine.StateMachine;
import com.hydroyura.eta.chatbot.view.Messages;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.telegram.telegrambots.meta.api.methods.send.SendMessage;
import org.telegram.telegrambots.meta.api.objects.CallbackQuery;
import org.telegram.telegrambots.meta.api.objects.Chat;
import org.telegram.telegrambots.meta.api.objects.Message;
import org.telegram.telegrambots.meta.api.objects.Update;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Политика {@code EnglishTutorBot} для не-текстовых апдейтов (issue #69): один ответ-подсказка,
 * без вызова машины состояний и без записи чата; callback без сообщения завершается безопасно.
 */
class EnglishTutorBotNonTextUpdateTest {

    private static final Long CHAT_ID = 777L;

    private ResponseSender responseSender;

    private ChatService chatService;

    private UpdateParser updateParser;

    private SendMessageConverter converter;

    private StateMachine stateMachine;

    private EnglishTutorBot bot;

    @BeforeEach
    void setUp() {
        responseSender = mock(ResponseSender.class);
        chatService = mock(ChatService.class);
        updateParser = mock(UpdateParser.class);
        converter = mock(SendMessageConverter.class);
        stateMachine = mock(StateMachine.class);

        bot = new EnglishTutorBot("test-token", "test-bot", chatService, updateParser, converter, stateMachine,
                responseSender, new BotErrorMapper(), mock(BotHealthMetrics.class), mock(
                        CommandMenuSynchronizer.class));
    }

    @Test
    void shouldSendSingleHintAndSkipStateMachineOnNonTextMessage() throws Exception {
        when(updateParser.parseUpdate(any())).thenReturn(Optional.empty());

        bot.onUpdateReceived(nonTextMessageUpdate());

        var captor = ArgumentCaptor.forClass(SendMessage.class);
        verify(responseSender, times(1)).send(captor.capture());
        var sent = captor.getValue();
        assertThat(sent.getText()).isEqualTo(Messages.PLEASE_SEND_TEXT);
        assertThat(sent.getChatId()).isEqualTo(CHAT_ID.toString());

        verify(stateMachine, never()).applyAction(any(), any());
        verify(chatService, never()).getOrCreate(anyLong());
        verify(chatService, never()).save(any());
    }

    @Test
    void shouldAnswerCallbackAndSkipPipelineOnCallbackWithoutMessage() throws Exception {
        bot.onUpdateReceived(callbackNullMessageUpdate("test-callback-id"));

        verify(responseSender).answerCallbackQuery("test-callback-id");
        verify(stateMachine, never()).applyAction(any(), any());
        verify(chatService, never()).getOrCreate(anyLong());
        verify(chatService, never()).save(any());
        verify(responseSender, never()).send(any(SendMessage.class));
        verify(updateParser, never()).parseUpdate(any());
    }

    @Test
    void shouldSkipCallbackWithoutMessageAndBlankId() throws Exception {
        bot.onUpdateReceived(callbackNullMessageUpdate(null));

        verify(responseSender, never()).answerCallbackQuery(any());
        verify(stateMachine, never()).applyAction(any(), any());
        verify(chatService, never()).getOrCreate(anyLong());
        verify(chatService, never()).save(any());
        verify(responseSender, never()).send(any(SendMessage.class));
    }

    private static Update nonTextMessageUpdate() {
        var message = new Message();
        message.setChat(chat(CHAT_ID));
        message.setText(null);

        var update = new Update();
        update.setMessage(message);
        return update;
    }

    private static Update callbackNullMessageUpdate(String callbackQueryId) {
        var callbackQuery = new CallbackQuery();
        callbackQuery.setId(callbackQueryId);
        callbackQuery.setData("student:123");

        var update = new Update();
        update.setCallbackQuery(callbackQuery);
        return update;
    }

    private static Chat chat(Long chatId) {
        var chat = new Chat();
        chat.setId(chatId);
        return chat;
    }
}
