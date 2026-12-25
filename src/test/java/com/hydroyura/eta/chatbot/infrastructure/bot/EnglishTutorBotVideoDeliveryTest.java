package com.hydroyura.eta.chatbot.infrastructure.bot;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.hydroyura.eta.chatbot.application.ChatService;
import com.hydroyura.eta.chatbot.application.statemachine.StateMachine;
import com.hydroyura.eta.chatbot.domain.action.Action;
import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.chat.Chat;
import com.hydroyura.eta.chatbot.domain.chat.ChatId;
import com.hydroyura.eta.chatbot.domain.chat.ChatState;
import com.hydroyura.eta.chatbot.domain.chat.ContextKey;
import com.hydroyura.eta.chatbot.view.Messages;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.slf4j.LoggerFactory;
import org.telegram.telegrambots.meta.api.methods.send.SendMessage;
import org.telegram.telegrambots.meta.api.methods.send.SendVideo;
import org.telegram.telegrambots.meta.api.methods.updatingmessages.DeleteMessage;
import org.telegram.telegrambots.meta.api.objects.Message;
import org.telegram.telegrambots.meta.api.objects.Update;
import org.telegram.telegrambots.meta.exceptions.TelegramApiException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Конвейер {@code EnglishTutorBot} для обучающих роликов (issue #113, design D2/D3/D12):
 * успешная доставка {@code SendVideo} по {@code file_id}, локальный fail-soft отказа Telegram API
 * (WARN + «Ролик временно недоступен», без {@code UNEXPECTED_ERROR} и re-render) и двойной сбой
 * (не доставлено и информационное сообщение).
 */
class EnglishTutorBotVideoDeliveryTest {

    private static final Long CHAT_ID = 777L;

    private static final String FILE_ID = "test-file-id-exercise";

    private static final String CAPTION = "🎬 Генерация упражнения: тип, тема, слова и PDF для ученика";

    private ResponseSender responseSender;

    private ChatService chatService;

    private UpdateParser updateParser;

    private StateMachine stateMachine;

    private Chat chat;

    private EnglishTutorBot bot;

    private ListAppender<ILoggingEvent> appender;

    @BeforeEach
    void setUp() throws Exception {
        responseSender = mock(ResponseSender.class);
        chatService = mock(ChatService.class);
        updateParser = mock(UpdateParser.class);
        stateMachine = mock(StateMachine.class);
        chat = Chat.ofDefaults(new ChatId(CHAT_ID));
        chat.updateState(ChatState.ACTIVE);
        chat.put(ContextKey.ACTIVE_INLINE_MENU_ID, 5);

        bot = new EnglishTutorBot("test-token", "test-bot", chatService, updateParser, new SendMessageConverter(),
                stateMachine, responseSender, new BotErrorMapper(), mock(BotHealthMetrics.class),
                mock(CommandMenuSynchronizer.class));

        when(chatService.getOrCreate(anyLong())).thenReturn(chat);
        when(updateParser.parseUpdate(any())).thenReturn(Optional.of(new Action.Input("hello")));
        when(responseSender.send(any(SendMessage.class))).thenReturn(message(100));

        appender = new ListAppender<>();
        appender.start();
        botLogger().addAppender(appender);
    }

    @AfterEach
    void tearDown() {
        botLogger().detachAppender(appender);
    }

    @Test
    void shouldDeliverVideoAndKeepActiveMenu() throws Exception {
        givenResult(new ActionResult.SendVideo(FILE_ID, CAPTION));

        bot.onUpdateReceived(textUpdate());

        var captor = ArgumentCaptor.forClass(SendVideo.class);
        verify(responseSender, times(1)).send(captor.capture());
        var sent = captor.getValue();
        assertThat(sent.getChatId()).isEqualTo(CHAT_ID.toString());
        assertThat(sent.getVideo().getAttachName()).isEqualTo(FILE_ID);
        assertThat(sent.getVideo().getNewMediaStream()).isNull();
        assertThat(sent.getVideo().getNewMediaFile()).isNull();
        assertThat(sent.getCaption()).isEqualTo(CAPTION);
        assertThat(sent.getParseMode()).isNullOrEmpty();

        verify(responseSender, never()).delete(any(DeleteMessage.class));
        verify(responseSender, never()).send(any(SendMessage.class));
        verify(stateMachine, never()).render(any());
        verify(chatService, times(1)).save(chat);
        assertThat(chat.get(ContextKey.ACTIVE_INLINE_MENU_ID, Integer.class)).isEqualTo(5);
        assertThat(chat.getState()).isEqualTo(ChatState.ACTIVE);
        assertThat(appender.list).noneMatch(event -> event.getLevel() == Level.ERROR);
    }

    @Test
    void shouldFailSoftWhenTelegramRejectsVideo() throws Exception {
        givenResult(new ActionResult.SendVideo(FILE_ID, CAPTION));
        doThrow(new TelegramApiException("video boom")).when(responseSender).send(any(SendVideo.class));

        assertThatCode(() -> bot.onUpdateReceived(textUpdate())).doesNotThrowAnyException();

        verify(responseSender, times(1)).send(any(SendVideo.class));
        var captor = ArgumentCaptor.forClass(SendMessage.class);
        verify(responseSender, times(1)).send(captor.capture());
        assertThat(captor.getValue().getText()).isEqualTo(Messages.VIDEO_UNAVAILABLE).contains(
                "Ролик временно недоступен");
        assertThat(captor.getValue().getChatId()).isEqualTo(CHAT_ID.toString());
        assertThat(captor.getValue().getText()).isNotEqualTo(Messages.UNEXPECTED_ERROR);

        verify(stateMachine, never()).render(any());
        verify(responseSender, never()).delete(any(DeleteMessage.class));
        verify(chatService, times(1)).save(chat);
        assertThat(chat.get(ContextKey.ACTIVE_INLINE_MENU_ID, Integer.class)).isEqualTo(5);
        assertThat(chat.getState()).isEqualTo(ChatState.ACTIVE);
        assertThat(chat.contextView()).containsEntry("activeInlineMenuId", 5);
        assertThat(appender.list).anySatisfy(event -> {
            assertThat(event.getLevel()).isEqualTo(Level.WARN);
            assertThat(event.getFormattedMessage()).contains("chatId=777").contains("failed to deliver learning video")
                    .contains("video boom");
        });
        assertThat(appender.list).noneMatch(event -> event.getLevel() == Level.ERROR);
    }

    @Test
    void shouldFailSoftWithoutExceptionWhenVideoNoticeAlsoFails() throws Exception {
        givenResult(new ActionResult.SendVideo(FILE_ID, CAPTION));
        doThrow(new TelegramApiException("video boom")).when(responseSender).send(any(SendVideo.class));
        doThrow(new TelegramApiException("notice boom")).when(responseSender).send(any(SendMessage.class));

        assertThatCode(() -> bot.onUpdateReceived(textUpdate())).doesNotThrowAnyException();

        verify(responseSender, times(1)).send(any(SendVideo.class));
        verify(responseSender, times(1)).send(any(SendMessage.class));
        verify(stateMachine, never()).render(any());
        verify(chatService, times(1)).save(chat);
        assertThat(chat.get(ContextKey.ACTIVE_INLINE_MENU_ID, Integer.class)).isEqualTo(5);
        assertThat(appender.list).anySatisfy(event -> {
            assertThat(event.getLevel()).isEqualTo(Level.WARN);
            assertThat(event.getFormattedMessage()).contains("failed to send video unavailable notice");
        });
        assertThat(appender.list).noneMatch(event -> event.getLevel() == Level.ERROR);
    }

    @Test
    void shouldDeliverInformationalUnavailableResponseWithoutDeleteOrRender() throws Exception {
        givenResult(new ActionResult.TextResponse(Messages.VIDEO_UNAVAILABLE));

        bot.onUpdateReceived(textUpdate());

        verify(responseSender, never()).send(any(SendVideo.class));
        verify(responseSender, never()).delete(any(DeleteMessage.class));
        verify(stateMachine, never()).render(any());
        var captor = ArgumentCaptor.forClass(SendMessage.class);
        verify(responseSender, times(1)).send(captor.capture());
        assertThat(captor.getValue().getText()).isEqualTo(Messages.VIDEO_UNAVAILABLE);
        assertThat(chat.get(ContextKey.ACTIVE_INLINE_MENU_ID, Integer.class)).isEqualTo(5);
        assertThat(appender.list).noneMatch(event -> event.getLevel() == Level.ERROR);
    }

    private void givenResult(ActionResult result) {
        when(stateMachine.applyAction(any(), any())).thenReturn(result);
    }

    private static Message message(int messageId) {
        var message = new Message();
        message.setMessageId(messageId);
        return message;
    }

    private static Logger botLogger() {
        return (Logger) LoggerFactory.getLogger(EnglishTutorBot.class);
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
