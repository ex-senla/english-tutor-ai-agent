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
import com.hydroyura.eta.chatbot.view.Messages;
import com.hydroyura.eta.shared.api.DomainException;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.slf4j.LoggerFactory;
import org.telegram.telegrambots.meta.api.methods.send.SendMessage;
import org.telegram.telegrambots.meta.api.objects.Message;
import org.telegram.telegrambots.meta.api.objects.Update;
import org.telegram.telegrambots.meta.exceptions.TelegramApiException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Политика обработки ошибок конвейера {@code EnglishTutorBot}: классификация (a)/(b)/(c),
 * уведомление константой {@code UNEXPECTED_ERROR} и однократный re-render при сбое отправки.
 */
class EnglishTutorBotErrorHandlingTest {

    private static final Long CHAT_ID = 777L;

    private ResponseSender responseSender;

    private ChatService chatService;

    private UpdateParser updateParser;

    private SendMessageConverter converter;

    private StateMachine stateMachine;

    private EnglishTutorBot bot;

    private ListAppender<ILoggingEvent> appender;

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

        when(chatService.getOrCreate(anyLong())).thenReturn(Chat.ofDefaults(new ChatId(CHAT_ID)));
        when(updateParser.parseUpdate(any())).thenReturn(Optional.of(new Action.Input("ignored")));
        when(stateMachine.applyAction(any(), any())).thenReturn(new ActionResult.TextResponse("ok"));
        when(converter.convert(any(), any())).thenReturn(sendMessage("ok"));

        appender = new ListAppender<>();
        appender.start();
        botLogger().addAppender(appender);
    }

    @AfterEach
    void tearDown() {
        botLogger().detachAppender(appender);
    }

    @Test
    void shouldReRenderOnceWhenPrimarySendFails() throws Exception {
        when(responseSender.send(any(SendMessage.class))).thenThrow(new TelegramApiException("send boom"));
        when(stateMachine.render(any())).thenReturn(new ActionResult.TextResponse("default-view"));

        assertThatCode(() -> bot.onUpdateReceived(textUpdate())).doesNotThrowAnyException();

        verify(stateMachine, times(1)).applyAction(any(), any());
        verify(stateMachine, times(1)).render(any());
        verify(responseSender, times(2)).send(any(SendMessage.class));
        assertThat(appender.list).anyMatch(event -> event.getLevel() == Level.WARN
                && event.getFormattedMessage().contains("Telegram send failure"));
    }

    @Test
    void shouldSendUnexpectedErrorOnDomainException() throws Exception {
        when(stateMachine.applyAction(any(), any())).thenThrow(new DomainException("secret-detail") {
        });

        assertThatCode(() -> bot.onUpdateReceived(textUpdate())).doesNotThrowAnyException();

        var captor = ArgumentCaptor.forClass(SendMessage.class);
        verify(responseSender, times(1)).send(captor.capture());
        assertThat(captor.getValue().getText()).isEqualTo(Messages.UNEXPECTED_ERROR);
        assertThat(captor.getValue().getChatId()).isEqualTo(CHAT_ID.toString());
        assertThat(captor.getValue().getText()).doesNotContain("secret-detail");

        verify(stateMachine, never()).render(any());
        assertThat(appender.list).anyMatch(event -> event.getLevel() == Level.WARN
                && event.getFormattedMessage().contains("domain error"));
    }

    @Test
    void shouldSendUnexpectedErrorOnUnexpectedException() throws Exception {
        when(stateMachine.applyAction(any(), any())).thenThrow(new IllegalStateException("boom"));

        assertThatCode(() -> bot.onUpdateReceived(textUpdate())).doesNotThrowAnyException();

        var captor = ArgumentCaptor.forClass(SendMessage.class);
        verify(responseSender, times(1)).send(captor.capture());
        assertThat(captor.getValue().getText()).isEqualTo(Messages.UNEXPECTED_ERROR);

        verify(stateMachine, never()).render(any());
        assertThat(appender.list).anyMatch(event -> event.getLevel() == Level.ERROR
                && event.getFormattedMessage().contains("chatId=777"));
    }

    @Test
    void shouldOnlyLogWhenExceptionOccursBeforeChatId() throws Exception {
        when(updateParser.parseUpdate(any())).thenThrow(new IllegalStateException("parse boom"));

        assertThatCode(() -> bot.onUpdateReceived(textUpdate())).doesNotThrowAnyException();

        verify(responseSender, never()).send(any(SendMessage.class));
        verify(stateMachine, never()).applyAction(any(), any());
        verify(stateMachine, never()).render(any());

        assertThat(appender.list).anyMatch(event -> event.getLevel() == Level.ERROR
                && event.getFormattedMessage().contains("chatId=null"));
        assertThat(appender.list).anyMatch(event -> event.getLevel() == Level.WARN
                && event.getFormattedMessage().contains("Cannot send error notice"));
    }

    @Test
    void shouldSkipReRenderWhenSendFailsBeforeChatLoaded() throws Exception {
        when(updateParser.parseUpdate(any())).thenReturn(Optional.empty());
        when(responseSender.send(any(SendMessage.class))).thenThrow(new TelegramApiException("hint boom"));

        assertThatCode(() -> bot.onUpdateReceived(nonTextUpdate())).doesNotThrowAnyException();

        verify(responseSender, times(1)).send(any(SendMessage.class));
        verify(stateMachine, never()).render(any());
        verify(chatService, never()).getOrCreate(anyLong());
        assertThat(appender.list).anyMatch(event -> event.getLevel() == Level.WARN
                && event.getFormattedMessage().contains("Cannot re-render"));
    }

    @Test
    void shouldNotLoopWhenErrorNoticeSendFails() throws Exception {
        when(stateMachine.applyAction(any(), any())).thenThrow(new DomainException("boom") {
        });
        when(responseSender.send(any(SendMessage.class))).thenThrow(new TelegramApiException("notice boom"));

        assertThatCode(() -> bot.onUpdateReceived(textUpdate())).doesNotThrowAnyException();

        verify(responseSender, times(1)).send(any(SendMessage.class));
        verify(stateMachine, never()).render(any());
        assertThat(appender.list).anyMatch(event -> event.getLevel() == Level.ERROR
                && event.getFormattedMessage().contains("failed to send error notice"));
    }

    private static Logger botLogger() {
        return (Logger) LoggerFactory.getLogger(EnglishTutorBot.class);
    }

    private static SendMessage sendMessage(String text) {
        return SendMessage.builder().chatId(CHAT_ID.toString()).text(text).build();
    }

    private static Update textUpdate() {
        var message = new Message();
        message.setChat(chat(CHAT_ID));
        message.setText("hello");

        var update = new Update();
        update.setMessage(message);
        return update;
    }

    private static Update nonTextUpdate() {
        var message = new Message();
        message.setChat(chat(CHAT_ID));
        message.setText(null);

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
