package com.hydroyura.eta.chatbot.infrastructure.bot;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.hydroyura.eta.chatbot.application.ChatService;
import com.hydroyura.eta.chatbot.application.statemachine.StateMachine;
import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.chat.Chat;
import com.hydroyura.eta.chatbot.domain.chat.ChatId;
import com.hydroyura.eta.chatbot.domain.chat.ChatState;
import com.hydroyura.eta.chatbot.view.Buttons;
import com.hydroyura.eta.chatbot.view.Messages;
import com.hydroyura.eta.shared.api.DomainException;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.slf4j.LoggerFactory;
import org.telegram.telegrambots.meta.api.methods.send.SendMessage;
import org.telegram.telegrambots.meta.api.objects.CallbackQuery;
import org.telegram.telegrambots.meta.api.objects.ChatMemberUpdated;
import org.telegram.telegrambots.meta.api.objects.Message;
import org.telegram.telegrambots.meta.api.objects.MessageEntity;
import org.telegram.telegrambots.meta.api.objects.Update;
import org.telegram.telegrambots.meta.api.objects.chatmember.ChatMember;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Unit-тесты хука {@code /start} в {@link EnglishTutorBot} (#148, design D7, test-plan B1–B8):
 * синхронизация меню выполняется ровно один раз после доставки ответа на точный {@code /start},
 * на прочих апдейтах не выполняется; {@code /start@bot} и {@code /start payload} — принятое
 * ограничение (F6).
 */
class EnglishTutorBotCommandMenuSyncTest {

    private static final Long CHAT_ID = 777L;

    private ResponseSender responseSender;

    private ChatService chatService;

    private SendMessageConverter converter;

    private StateMachine stateMachine;

    private CommandMenuSynchronizer synchronizer;

    private EnglishTutorBot bot;

    private ListAppender<ILoggingEvent> appender;

    @BeforeEach
    void setUp() {
        responseSender = mock(ResponseSender.class);
        chatService = mock(ChatService.class);
        converter = mock(SendMessageConverter.class);
        stateMachine = mock(StateMachine.class);
        synchronizer = mock(CommandMenuSynchronizer.class);

        bot = new EnglishTutorBot("test-token", "test-bot", chatService, new UpdateParser(), converter,
                stateMachine, responseSender, new BotErrorMapper(), mock(BotHealthMetrics.class), synchronizer);

        when(chatService.getOrCreate(anyLong())).thenReturn(Chat.ofDefaults(new ChatId(CHAT_ID)));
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
    void startShouldSyncChatMenuOnceAfterResponseDelivery() throws Exception {
        bot.onUpdateReceived(commandUpdate("/start"));

        var inOrder = inOrder(responseSender, synchronizer);
        inOrder.verify(responseSender).send(any(SendMessage.class));
        inOrder.verify(synchronizer).syncChat(CHAT_ID);
        inOrder.verifyNoMoreInteractions();
        assertThat(appender.list).noneMatch(event -> event.getLevel() == Level.ERROR);
    }

    @Test
    void startInInitialStateShouldSyncChatMenuOnce() throws Exception {
        var chat = Chat.ofDefaults(new ChatId(CHAT_ID));
        when(chatService.getOrCreate(anyLong())).thenReturn(chat);

        bot.onUpdateReceived(commandUpdate("/start"));

        verify(synchronizer, times(1)).syncChat(CHAT_ID);
        assertThat(chat.getState()).isEqualTo(ChatState.INITIAL);
    }

    @Test
    void startShouldNotSyncWhenStateMachineFails() throws Exception {
        when(stateMachine.applyAction(any(), any())).thenThrow(new DomainException("boom") {
        });

        assertThatCode(() -> bot.onUpdateReceived(commandUpdate("/start"))).doesNotThrowAnyException();

        verifyNoInteractions(synchronizer);
        verify(stateMachine, never()).render(any());
    }

    @Test
    void nonStartCommandsShouldNotSyncMenu() throws Exception {
        for (var command : List.of("/find", "/new", "/list", "/account", "/help", "/cancel", "/finishlesson",
                "/support", "/register", "/admin")) {
            bot.onUpdateReceived(commandUpdate(command));
        }

        verifyNoInteractions(synchronizer);
        verify(responseSender, times(10)).send(any(SendMessage.class));
    }

    @Test
    void callbackShouldNotSyncMenu() throws Exception {
        bot.onUpdateReceived(callbackUpdate("action:details"));

        verifyNoInteractions(synchronizer);
    }

    @Test
    void inputShouldNotSyncMenu() throws Exception {
        bot.onUpdateReceived(textUpdate("hello"));

        verifyNoInteractions(synchronizer);
    }

    @Test
    void buttonShouldNotSyncMenu() throws Exception {
        bot.onUpdateReceived(textUpdate(Buttons.NEW_STUDENT));

        verifyNoInteractions(synchronizer);
    }

    @Test
    void nonTextUpdateShouldNotSyncMenu() throws Exception {
        bot.onUpdateReceived(nonTextUpdate());

        verifyNoInteractions(synchronizer);
        var captor = ArgumentCaptor.forClass(SendMessage.class);
        verify(responseSender, times(1)).send(captor.capture());
        assertThat(captor.getValue().getText()).isEqualTo(Messages.PLEASE_SEND_TEXT);
    }

    @Test
    void myChatMemberUpdateShouldNotSyncMenu() throws Exception {
        bot.onUpdateReceived(myChatMemberUpdate());

        verifyNoInteractions(synchronizer);
        verifyNoInteractions(chatService);
    }

    @Test
    void syncFailureShouldNotBreakDeliveredResponse() throws Exception {
        doThrow(new IllegalStateException("sync boom"))
                .when(synchronizer).syncChat(CHAT_ID);

        assertThatCode(() -> bot.onUpdateReceived(commandUpdate("/start"))).doesNotThrowAnyException();

        var captor = ArgumentCaptor.forClass(SendMessage.class);
        verify(responseSender, times(1)).send(captor.capture());
        assertThat(captor.getValue().getText()).isEqualTo("ok");
        assertThat(captor.getValue().getText()).isNotEqualTo(Messages.UNEXPECTED_ERROR);
        verify(stateMachine, never()).render(any());
        assertThat(appender.list).anyMatch(event -> event.getLevel() == Level.WARN);
        assertThat(appender.list).noneMatch(event -> event.getLevel() == Level.ERROR);
    }

    @Test
    void repeatedStartShouldSyncOncePerStart() throws Exception {
        bot.onUpdateReceived(commandUpdate("/start"));
        bot.onUpdateReceived(commandUpdate("/start"));

        verify(synchronizer, times(2)).syncChat(CHAT_ID);
    }

    @Test
    void startWithBotSuffixOrPayloadShouldNotSyncMenu() throws Exception {
        bot.onUpdateReceived(commandUpdate("/start@eta_tutor_bot"));
        bot.onUpdateReceived(commandUpdate("/start payload"));

        verifyNoInteractions(synchronizer);
        verify(responseSender, times(2)).send(any(SendMessage.class));
    }

    private static SendMessage sendMessage(String text) {
        return SendMessage.builder().chatId(CHAT_ID.toString()).text(text).build();
    }

    private static Update commandUpdate(String command) {
        return messageUpdate(command, List.of(commandEntity(command)));
    }

    private static Update textUpdate(String text) {
        return messageUpdate(text, List.of());
    }

    private static Update nonTextUpdate() {
        return messageUpdate(null, List.of());
    }

    private static Update callbackUpdate(String data) {
        var message = new Message();
        message.setMessageId(100);
        message.setChat(chat());

        var callbackQuery = new CallbackQuery();
        callbackQuery.setData(data);
        callbackQuery.setMessage(message);

        var update = new Update();
        update.setCallbackQuery(callbackQuery);
        return update;
    }

    private static Update myChatMemberUpdate() {
        var chat = chat();
        var chatMember = mock(ChatMember.class);
        when(chatMember.getStatus()).thenReturn("left");
        var chatMemberUpdated = new ChatMemberUpdated();
        chatMemberUpdated.setChat(chat);
        chatMemberUpdated.setNewChatMember(chatMember);

        var update = new Update();
        update.setMyChatMember(chatMemberUpdated);
        return update;
    }

    private static Update messageUpdate(String text, List<MessageEntity> entities) {
        var message = new Message();
        message.setChat(chat());
        message.setText(text);
        if (!entities.isEmpty()) {
            message.setEntities(entities);
        }
        var update = new Update();
        update.setMessage(message);
        return update;
    }

    private static MessageEntity commandEntity(String command) {
        var entity = new MessageEntity();
        entity.setType("bot_command");
        entity.setOffset(0);
        entity.setLength(command.length());
        return entity;
    }

    private static org.telegram.telegrambots.meta.api.objects.Chat chat() {
        var chat = new org.telegram.telegrambots.meta.api.objects.Chat();
        chat.setId(CHAT_ID);
        return chat;
    }

    private static Logger botLogger() {
        return (Logger) LoggerFactory.getLogger(EnglishTutorBot.class);
    }
}
