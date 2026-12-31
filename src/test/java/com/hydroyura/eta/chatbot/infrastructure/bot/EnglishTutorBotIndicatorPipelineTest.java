package com.hydroyura.eta.chatbot.infrastructure.bot;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.hydroyura.eta.chatbot.application.ChatService;
import com.hydroyura.eta.chatbot.application.statemachine.StateMachine;
import com.hydroyura.eta.chatbot.domain.action.Action;
import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.action.ActionResult.InlineButton;
import com.hydroyura.eta.chatbot.domain.chat.Chat;
import com.hydroyura.eta.chatbot.domain.chat.ChatId;
import com.hydroyura.eta.chatbot.domain.chat.ChatState;
import com.hydroyura.eta.chatbot.domain.chat.ContextKey;
import com.hydroyura.eta.shared.api.DomainException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.slf4j.LoggerFactory;
import org.telegram.telegrambots.meta.api.methods.send.SendDocument;
import org.telegram.telegrambots.meta.api.methods.send.SendMessage;
import org.telegram.telegrambots.meta.api.methods.updatingmessages.DeleteMessage;
import org.telegram.telegrambots.meta.api.methods.updatingmessages.EditMessageText;
import org.telegram.telegrambots.meta.api.objects.Message;
import org.telegram.telegrambots.meta.api.objects.Update;
import org.telegram.telegrambots.meta.exceptions.TelegramApiException;

import static com.hydroyura.eta.chatbot.view.Messages.TRANSLATING_WORD;
import static com.hydroyura.eta.chatbot.view.Messages.UNEXPECTED_ERROR;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.atLeast;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Конвейер индикаторов в {@code EnglishTutorBot}: прежние индикаторы убираются до ответа
 * (#134), индикатор PDF словаря — после попытки отправить результат (#200).
 *
 * <p>По умолчанию тест использует {@code IN_LESSON} + {@code Action.Input}, поэтому
 * проверяется ровно один индикатор за апдейт. Стаб {@code send(SendMessage)} на
 * {@code Message(id)} для индикатора обязателен (G4 F7): без него мок вернёт {@code null},
 * {@code showProcessingIndicator} поглотит NPE и удаления не будет (сценарий U-24).</p>
 */
class EnglishTutorBotIndicatorPipelineTest {

    private static final Long CHAT_ID = 777L;

    private static final int INDICATOR_ID = 55;

    private static final int MAIN_RESPONSE_ID = 66;

    private static final List<List<InlineButton>> KB = List.of(List.of(new InlineButton("Открыть", "open")));

    private ResponseSender responseSender;

    private ChatService chatService;

    private UpdateParser updateParser;

    private SendMessageConverter converter;

    private StateMachine stateMachine;

    private Chat chat;

    private EnglishTutorBot bot;

    private ListAppender<ILoggingEvent> appender;

    @BeforeEach
    void setUp() throws Exception {
        responseSender = mock(ResponseSender.class);
        chatService = mock(ChatService.class);
        updateParser = mock(UpdateParser.class);
        converter = new SendMessageConverter();
        stateMachine = mock(StateMachine.class);
        chat = Chat.ofDefaults(new ChatId(CHAT_ID));
        chat.updateState(ChatState.IN_LESSON);

        bot = new EnglishTutorBot("test-token", "test-bot", chatService, updateParser, converter, stateMachine,
                responseSender, new BotErrorMapper(), mock(BotHealthMetrics.class), mock(
                        CommandMenuSynchronizer.class));

        when(chatService.getOrCreate(anyLong())).thenReturn(chat);
        when(updateParser.parseUpdate(any())).thenReturn(Optional.of(new Action.Input("apple")));
        when(responseSender.send(any(SendMessage.class))).thenReturn(message(INDICATOR_ID), message(MAIN_RESPONSE_ID));
        when(stateMachine.applyAction(any(), any())).thenReturn(new ActionResult.TextResponse("ok"));

        appender = new ListAppender<>();
        appender.start();
        botLogger().addAppender(appender);
    }

    @AfterEach
    void tearDown() {
        botLogger().detachAppender(appender);
    }

    @Test
    void shouldDeleteIndicatorAfterActionAndBeforeMainResponse() throws Exception {
        bot.onUpdateReceived(textUpdate());

        InOrder order = inOrder(responseSender, stateMachine);
        order.verify(responseSender).send(argThat((SendMessage message) -> isIndicator(message)));
        order.verify(stateMachine).applyAction(any(), any());
        order.verify(responseSender).delete(argThat((DeleteMessage delete) -> delete.getMessageId() == INDICATOR_ID));
        order.verify(responseSender).send(argThat((SendMessage message) -> isMainResponse(message)));

        assertThat(capturedDeletes()).extracting(DeleteMessage::getMessageId).containsExactly(INDICATOR_ID);
        verify(stateMachine, never()).render(any());
    }

    @ParameterizedTest(name = "{0} {1}")
    @MethodSource("exerciseIndicatorActions")
    void shouldDeleteExerciseFlowIndicatorBeforeMainResponse(ChatState state, Action action, String expectedText)
            throws Exception {
        chat.updateState(state);
        when(updateParser.parseUpdate(any())).thenReturn(Optional.of(action));

        bot.onUpdateReceived(textUpdate());

        InOrder order = inOrder(responseSender, stateMachine);
        order.verify(responseSender).send(argThat((SendMessage message) -> expectedText.equals(message.getText())));
        order.verify(stateMachine).applyAction(chat, action);
        order.verify(responseSender).delete(argThat(delete -> delete.getMessageId() == INDICATOR_ID));
        order.verify(responseSender).send(argThat((SendMessage message) -> isMainResponse(message)));
        assertThat(capturedDeletes()).extracting(DeleteMessage::getMessageId).containsExactly(INDICATOR_ID);
    }

    private static Stream<Arguments> exerciseIndicatorActions() {
        return Stream.of(
                Arguments.of(ChatState.AWAITING_CUSTOM_TOPIC, new Action.Input("Travel"), "⏳ Проверяю тему…"),
                Arguments.of(ChatState.AWAITING_EXERCISE_WORD_SELECTION, Action.callback("exdone", 7),
                        "⏳ Генерирую упражнение…"),
                Arguments.of(ChatState.AWAITING_EXERCISE_WORD_SELECTION, Action.callback("excont", 7),
                        "⏳ Генерирую упражнение…"));
    }

    @Test
    void shouldDeleteIndicatorBeforeUnexpectedErrorOnDomainException() throws Exception {
        when(stateMachine.applyAction(any(), any())).thenThrow(new DomainException("translator unavailable") {
        });

        assertThatCode(() -> bot.onUpdateReceived(textUpdate())).doesNotThrowAnyException();

        InOrder order = inOrder(responseSender);
        order.verify(responseSender).send(argThat((SendMessage message) -> isIndicator(message)));
        order.verify(responseSender).delete(argThat((DeleteMessage delete) -> delete.getMessageId() == INDICATOR_ID));
        order.verify(responseSender).send(argThat((SendMessage message) -> isUnexpectedError(message)));

        assertThat(capturedDeletes()).hasSize(1);
        verify(stateMachine, never()).render(any());
        assertThat(capturedMessages()).filteredOn(EnglishTutorBotIndicatorPipelineTest::isUnexpectedError)
                .allSatisfy(message -> assertThat(message.getText()).doesNotContain("translator unavailable"));
        assertThat(appender.list).anyMatch(event -> event.getLevel() == Level.WARN
                && event.getFormattedMessage().contains("domain error"));
    }

    @Test
    void shouldDeleteIndicatorBeforeUnexpectedErrorOnUnexpectedException() throws Exception {
        when(stateMachine.applyAction(any(), any())).thenThrow(new IllegalStateException("translator crashed"));

        assertThatCode(() -> bot.onUpdateReceived(textUpdate())).doesNotThrowAnyException();

        InOrder order = inOrder(responseSender);
        order.verify(responseSender).send(argThat((SendMessage message) -> isIndicator(message)));
        order.verify(responseSender).delete(argThat((DeleteMessage delete) -> delete.getMessageId() == INDICATOR_ID));
        order.verify(responseSender).send(argThat((SendMessage message) -> isUnexpectedError(message)));

        assertThat(capturedDeletes()).hasSize(1);
        verify(stateMachine, never()).render(any());
        assertThat(appender.list).anyMatch(event -> event.getLevel() == Level.ERROR
                && event.getFormattedMessage().contains("chatId=777"));
    }

    @Test
    void shouldDeleteIndicatorBeforeReRenderWhenApplyActionThrowsTelegramApiException() throws Exception {
        when(stateMachine.applyAction(any(), any())).thenAnswer(invocation -> {
            throw new TelegramApiException("apply boom");
        });
        when(stateMachine.render(any())).thenReturn(new ActionResult.TextResponse("default-view"));

        assertThatCode(() -> bot.onUpdateReceived(textUpdate())).doesNotThrowAnyException();

        InOrder order = inOrder(responseSender);
        order.verify(responseSender).send(argThat((SendMessage message) -> isIndicator(message)));
        order.verify(responseSender).delete(argThat((DeleteMessage delete) -> delete.getMessageId() == INDICATOR_ID));
        order.verify(responseSender).send(argThat((SendMessage message) -> "default-view".equals(message.getText())));

        assertThat(capturedDeletes()).hasSize(1);
        assertThat(capturedMessages()).noneMatch(EnglishTutorBotIndicatorPipelineTest::isUnexpectedError);
    }

    @Test
    void shouldContinuePipelineWhenIndicatorSendFails() throws Exception {
        when(responseSender.send(argThat((SendMessage message) -> isIndicator(message))))
                .thenThrow(new TelegramApiException("indicator send boom"));
        when(responseSender.send(argThat((SendMessage message) -> !isIndicator(message))))
                .thenReturn(message(MAIN_RESPONSE_ID));

        assertThatCode(() -> bot.onUpdateReceived(textUpdate())).doesNotThrowAnyException();

        verify(stateMachine).applyAction(any(), any());
        verify(responseSender, never()).delete(any(DeleteMessage.class));
        verify(stateMachine, never()).render(any());
        assertThat(capturedMessages()).filteredOn(EnglishTutorBotIndicatorPipelineTest::isMainResponse).hasSize(1);
        assertThat(capturedMessages()).noneMatch(EnglishTutorBotIndicatorPipelineTest::isUnexpectedError);
        assertThat(appender.list).anyMatch(event -> event.getLevel() == Level.WARN
                && event.getFormattedMessage().contains("Failed to send processing indicator")
                && event.getFormattedMessage().contains("chatId=777"));
        assertThat(appender.list).noneMatch(event -> event.getLevel() == Level.ERROR);
    }

    @Test
    void shouldDeliverMainResponseWhenIndicatorDeleteFails() throws Exception {
        doThrow(new TelegramApiException("indicator delete boom")).when(responseSender)
                .delete(argThat((DeleteMessage delete) -> delete.getMessageId() == INDICATOR_ID));

        assertThatCode(() -> bot.onUpdateReceived(textUpdate())).doesNotThrowAnyException();

        assertThat(capturedMessages()).filteredOn(EnglishTutorBotIndicatorPipelineTest::isMainResponse).hasSize(1);
        verify(stateMachine, never()).render(any());
        assertThat(capturedMessages()).noneMatch(EnglishTutorBotIndicatorPipelineTest::isUnexpectedError);
        assertThat(appender.list).anyMatch(event -> event.getLevel() == Level.WARN
                && event.getFormattedMessage().contains("Failed to delete processing indicator")
                && event.getFormattedMessage().contains("chatId=777")
                && event.getFormattedMessage().contains("messageId=55"));
        assertThat(appender.list).noneMatch(event -> event.getLevel() == Level.ERROR);
    }

    @Test
    void shouldSendUnexpectedErrorWhenBothTransitionAndIndicatorDeleteFail() throws Exception {
        when(stateMachine.applyAction(any(), any())).thenThrow(new DomainException("translator unavailable") {
        });
        doThrow(new TelegramApiException("indicator delete boom")).when(responseSender)
                .delete(argThat((DeleteMessage delete) -> delete.getMessageId() == INDICATOR_ID));

        assertThatCode(() -> bot.onUpdateReceived(textUpdate())).doesNotThrowAnyException();

        InOrder order = inOrder(responseSender);
        order.verify(responseSender).send(argThat((SendMessage message) -> isIndicator(message)));
        order.verify(responseSender).delete(argThat((DeleteMessage delete) -> delete.getMessageId() == INDICATOR_ID));
        order.verify(responseSender).send(argThat((SendMessage message) -> isUnexpectedError(message)));

        assertThat(appender.list).anyMatch(event -> event.getLevel() == Level.WARN
                && event.getFormattedMessage().contains("Failed to delete processing indicator"));
        assertThat(appender.list).anyMatch(event -> event.getLevel() == Level.WARN
                && event.getFormattedMessage().contains("domain error"));
        assertThat(appender.list).noneMatch(event -> event.getLevel() == Level.ERROR);
    }

    @Test
    void shouldNotShowIndicatorForNonTriggerAction() throws Exception {
        when(updateParser.parseUpdate(any())).thenReturn(Optional.of(new Action.Command("/finishlesson")));
        when(responseSender.send(any(SendMessage.class))).thenReturn(message(MAIN_RESPONSE_ID));

        bot.onUpdateReceived(textUpdate());

        assertThat(capturedMessages()).noneMatch(EnglishTutorBotIndicatorPipelineTest::isIndicator);
        verify(responseSender, never()).delete(any(DeleteMessage.class));
        assertThat(capturedMessages()).filteredOn(EnglishTutorBotIndicatorPipelineTest::isMainResponse).hasSize(1);
    }

    @Test
    void shouldDeleteTrackedMenuIndicatorOnlyOnceAndNotStaleMenu() throws Exception {
        chat.updateState(ChatState.AWAITING_POS);
        chat.put(ContextKey.ACTIVE_INLINE_MENU_ID, 5);
        when(updateParser.parseUpdate(any())).thenReturn(Optional.of(Action.callback("pos:noun", 5)));
        when(responseSender.send(any(SendMessage.class))).thenReturn(message(INDICATOR_ID));
        when(stateMachine.applyAction(any(), any()))
                .thenReturn(new ActionResult.EditMessageText(5, "Слово: apple", KB));

        bot.onUpdateReceived(textUpdate());

        assertThat(capturedDeletes()).extracting(DeleteMessage::getMessageId).containsExactly(INDICATOR_ID);
        assertThat(capturedDeletes()).extracting(DeleteMessage::getMessageId).doesNotContain(5);
        var edits = ArgumentCaptor.forClass(EditMessageText.class);
        verify(responseSender).edit(edits.capture());
        assertThat(edits.getValue().getMessageId()).isEqualTo(5);
    }

    @Test
    void shouldTrackDeliveredMenuInsteadOfIndicator() throws Exception {
        when(responseSender.send(any(SendMessage.class))).thenReturn(message(INDICATOR_ID), message(MAIN_RESPONSE_ID));
        when(stateMachine.applyAction(any(), any())).thenAnswer(invocation -> {
            chat.updateState(ChatState.AWAITING_TRANSLATION_CHOICE);
            return new ActionResult.TextWithInlineKeyboard("Выберите перевод", KB);
        });

        bot.onUpdateReceived(textUpdate());

        assertThat(chat.get(ContextKey.ACTIVE_INLINE_MENU_ID, Integer.class)).isEqualTo(MAIN_RESPONSE_ID);
        assertThat(capturedDeletes()).extracting(DeleteMessage::getMessageId).containsExactly(INDICATOR_ID);
    }

    @Test
    void shouldSwallowNullIndicatorMessageFailSoft() throws Exception {
        when(responseSender.send(any(SendMessage.class))).thenReturn(null, message(MAIN_RESPONSE_ID));

        assertThatCode(() -> bot.onUpdateReceived(textUpdate())).doesNotThrowAnyException();

        verify(stateMachine).applyAction(any(), any());
        verify(responseSender, never()).delete(any(DeleteMessage.class));
        assertThat(capturedMessages()).filteredOn(EnglishTutorBotIndicatorPipelineTest::isMainResponse).hasSize(1);
        assertThat(capturedMessages()).noneMatch(EnglishTutorBotIndicatorPipelineTest::isUnexpectedError);
        assertThat(appender.list).anyMatch(event -> event.getLevel() == Level.WARN
                && event.getFormattedMessage().contains("Failed to send processing indicator"));
    }

    @Test
    void shouldNotTouchIndicatorWhenExceptionHappensBeforeIt() throws Exception {
        when(updateParser.parseUpdate(any())).thenThrow(new IllegalStateException("parse boom"));

        assertThatCode(() -> bot.onUpdateReceived(textUpdate())).doesNotThrowAnyException();

        verify(responseSender, never()).send(any(SendMessage.class));
        verify(responseSender, never()).delete(any(DeleteMessage.class));
        verify(stateMachine, never()).applyAction(any(), any());
        assertThat(appender.list).anyMatch(event -> event.getLevel() == Level.ERROR
                && event.getFormattedMessage().contains("chatId=null"));
    }

    @Test
    void shouldDeleteIndicatorBeforeEditMessageOnPosCallback() throws Exception {
        chat.updateState(ChatState.AWAITING_POS);
        when(updateParser.parseUpdate(any())).thenReturn(Optional.of(Action.callback("pos:noun", 7)));
        when(responseSender.send(any(SendMessage.class))).thenReturn(message(INDICATOR_ID));
        when(stateMachine.applyAction(any(), any()))
                .thenReturn(new ActionResult.EditMessageText(7, "Слово: apple", KB));

        bot.onUpdateReceived(textUpdate());

        InOrder order = inOrder(responseSender, stateMachine);
        order.verify(responseSender).send(argThat((SendMessage message) -> isIndicator(message)));
        order.verify(stateMachine).applyAction(chat, Action.callback("pos:noun", 7));
        order.verify(responseSender).delete(argThat((DeleteMessage delete) -> delete.getMessageId() == INDICATOR_ID));
        order.verify(responseSender).edit(argThat((EditMessageText edit) -> edit.getMessageId() == 7));

        assertThat(capturedMessages()).filteredOn(message -> !isIndicator(message)).isEmpty();
        assertThat(capturedDeletes()).extracting(DeleteMessage::getMessageId).containsExactly(INDICATOR_ID);
    }

    @Test
    void shouldDeleteDictionaryIndicatorBeforeRerenderWhenDocumentSendFails() throws Exception {
        chat.updateState(ChatState.STUDENT_DICTIONARY);
        var export = Action.callback("wdpdf", 7);
        when(updateParser.parseUpdate(any())).thenReturn(Optional.of(export));
        when(stateMachine.applyAction(chat, export))
                .thenReturn(new ActionResult.SendDocument("dictionary.pdf", new byte[]{1}, "Словарь"));
        doThrow(new TelegramApiException("document send failed")).when(responseSender).send(any(SendDocument.class));
        when(stateMachine.render(chat)).thenReturn(new ActionResult.TextResponse("default-view"));

        bot.onUpdateReceived(textUpdate());

        InOrder order = inOrder(responseSender, stateMachine);
        order.verify(responseSender).send(argThat((SendMessage message) -> "⏳ Формирую PDF словаря…".equals(message
                .getText())));
        order.verify(stateMachine).applyAction(chat, export);
        order.verify(responseSender).send(any(SendDocument.class));
        order.verify(responseSender).delete(argThat(delete -> delete.getMessageId() == INDICATOR_ID));
        order.verify(stateMachine).render(chat);
        order.verify(responseSender).send(argThat((SendMessage message) -> "default-view".equals(message.getText())));
        assertThat(capturedDeletes()).extracting(DeleteMessage::getMessageId).containsExactly(INDICATOR_ID);
    }

    private static boolean isIndicator(SendMessage message) {
        return message != null && TRANSLATING_WORD.equals(message.getText());
    }

    private static boolean isMainResponse(SendMessage message) {
        return message != null && ("ok".equals(message.getText()) || "default-view".equals(message.getText()));
    }

    private static boolean isUnexpectedError(SendMessage message) {
        return message != null && UNEXPECTED_ERROR.equals(message.getText());
    }

    private List<SendMessage> capturedMessages() throws Exception {
        var captor = ArgumentCaptor.forClass(SendMessage.class);
        verify(responseSender, atLeast(0)).send(captor.capture());
        return new ArrayList<>(captor.getAllValues());
    }

    private List<DeleteMessage> capturedDeletes() throws Exception {
        var captor = ArgumentCaptor.forClass(DeleteMessage.class);
        verify(responseSender, atLeast(0)).delete(captor.capture());
        return new ArrayList<>(captor.getAllValues());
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
        message.setText("apple");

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
