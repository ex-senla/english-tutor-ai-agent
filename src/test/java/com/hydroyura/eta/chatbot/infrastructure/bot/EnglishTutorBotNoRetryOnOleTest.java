package com.hydroyura.eta.chatbot.infrastructure.bot;

import com.hydroyura.eta.chatbot.application.ChatService;
import com.hydroyura.eta.chatbot.application.statemachine.StateMachine;
import com.hydroyura.eta.chatbot.domain.action.Action;
import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.chat.Chat;
import com.hydroyura.eta.chatbot.domain.chat.ChatId;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.OptimisticLockingFailureException;
import org.telegram.telegrambots.meta.api.objects.Message;
import org.telegram.telegrambots.meta.api.objects.Update;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Chat OLE прокидывается без повторного выполнения перехода стейт-машины (решение Q1=B).
 * Сайд-эффекты перехода уже закоммичены до сохранения chat — accepted v1-поведение.
 */
class EnglishTutorBotNoRetryOnOleTest {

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
                responseSender);

        when(chatService.getOrCreate(anyLong()))
                .thenReturn(Chat.ofDefaults(new ChatId(CHAT_ID)));
        when(updateParser.parseUpdate(any())).thenReturn(Optional.of(new Action.Input("ignored")));
        when(stateMachine.applyAction(any(), any())).thenReturn(new ActionResult.TextResponse("ok"));
        when(converter.convert(any(), any()))
                .thenReturn(org.telegram.telegrambots.meta.api.methods.send.SendMessage.builder()
                        .chatId(CHAT_ID.toString()).text("ok").build());
    }

    @Test
    void shouldApplyStateTransitionExactlyOnceWhenChatSaveFailsWithOle() {
        doThrow(new OptimisticLockingFailureException("conflict")).when(chatService).save(any());

        assertThatThrownBy(() -> bot.onUpdateReceived(textUpdate()))
                .isInstanceOf(OptimisticLockingFailureException.class);

        verify(stateMachine, times(1)).applyAction(any(), any());
    }

    private static Update textUpdate() {
        var message = new Message();
        message.setChat(chat(CHAT_ID));
        message.setText("hello");

        var update = new Update();
        update.setMessage(message);
        return update;
    }

    private static org.telegram.telegrambots.meta.api.objects.Chat chat(Long chatId) {
        var chat = new org.telegram.telegrambots.meta.api.objects.Chat();
        chat.setId(chatId);
        return chat;
    }
}
