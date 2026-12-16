package com.hydroyura.eta.chatbot.infrastructure.bot;

import com.hydroyura.eta.chatbot.application.ChatService;
import com.hydroyura.eta.chatbot.application.statemachine.StateMachine;
import com.hydroyura.eta.chatbot.domain.action.Action;
import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.telegram.telegrambots.meta.api.methods.send.SendMessage;
import org.telegram.telegrambots.meta.api.methods.updatingmessages.DeleteMessage;
import org.telegram.telegrambots.meta.api.objects.Message;
import org.telegram.telegrambots.meta.api.objects.Update;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Конвейер {@code EnglishTutorBot}: сигнал {@code WithCleanup} ортогонален типу разметки —
 * {@code TextWithInlineKeyboard} с {@code cleanupMessageId} удаляет устаревшее сообщение до
 * доставки ответа (design D7).
 */
class EnglishTutorBotInlineCleanupTest {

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

        when(chatService.getOrCreate(anyLong()))
                .thenReturn(mock(com.hydroyura.eta.chatbot.domain.chat.Chat.class));
        when(updateParser.parseUpdate(any())).thenReturn(Optional.of(new Action.Input("hello")));
        when(converter.convert(any(), any()))
                .thenReturn(SendMessage.builder().chatId(CHAT_ID.toString()).text("menu").build());
    }

    @Test
    void shouldDeleteCleanupMessageBeforeSendingInlineResponse() throws Exception {
        when(stateMachine.applyAction(any(), any())).thenReturn(new ActionResult.TextWithInlineKeyboard(
                "Главное меню", List.of(List.of(new ActionResult.InlineButton("▶ Продолжить · Анна",
                        "lesson:resume:1"))), 42));

        bot.onUpdateReceived(textUpdate());

        InOrder order = inOrder(responseSender);
        order.verify(responseSender).delete(any(DeleteMessage.class));
        order.verify(responseSender).send(any(SendMessage.class));

        var deletedIds = new ArrayList<Integer>();
        var deleteCaptor = org.mockito.ArgumentCaptor.forClass(DeleteMessage.class);
        verify(responseSender).delete(deleteCaptor.capture());
        deleteCaptor.getAllValues().forEach(delete -> deletedIds.add(delete.getMessageId()));
        assertThat(deletedIds).containsExactly(42);
    }

    @Test
    void shouldNotDeleteMessageWhenInlineResponseHasNoCleanup() throws Exception {
        when(stateMachine.applyAction(any(), any())).thenReturn(new ActionResult.TextWithInlineKeyboard(
                "Главное меню", List.of()));

        bot.onUpdateReceived(textUpdate());

        verify(responseSender, never()).delete(any(DeleteMessage.class));
        verify(responseSender).send(any(SendMessage.class));
    }

    private static Update textUpdate() {
        var message = new Message();
        message.setMessageId(1);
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
