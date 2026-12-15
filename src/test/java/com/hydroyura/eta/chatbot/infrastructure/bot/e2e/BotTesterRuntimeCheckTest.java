package com.hydroyura.eta.chatbot.infrastructure.bot.e2e;

import com.hydroyura.eta.chatbot.application.config.StateMachineTestHarness;
import com.hydroyura.eta.chatbot.application.statemachine.StateMachine;
import com.hydroyura.eta.chatbot.infrastructure.bot.EnglishTutorBot;
import com.hydroyura.eta.chatbot.infrastructure.bot.ResponseSender;
import com.hydroyura.eta.chatbot.view.DefaultResponsesConfig;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.telegram.telegrambots.meta.api.methods.send.SendMessage;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.InlineKeyboardMarkup;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.ReplyKeyboardMarkup;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.buttons.InlineKeyboardButton;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.buttons.KeyboardButton;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.buttons.KeyboardRow;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Unit-тесты runtime-проверки показанных кнопок в {@link BotTester} и {@link BotDbInspector}
 * (issue #151, design D9/D11, test-plan TP-82, TP-94, TP-95, TP-97). Без Spring: моки
 * {@link EnglishTutorBot}/{@link BotDbInspector}, реальный {@link OutgoingCallsRecorder} и
 * production-сборка {@link StateMachine}.
 */
class BotTesterRuntimeCheckTest {

    private static final Long CHAT_ID = 777L;

    private final StateMachine stateMachine = new StateMachineTestHarness()
            .build(new DefaultResponsesConfig().defaultResponses());

    @Test
    void shownInlineButtonWithoutHandlerShouldFailWithStateAndPrefix() throws Exception {
        var sender = mock(ResponseSender.class);
        var recorder = new OutgoingCallsRecorder();
        recorder.install(sender);
        sender.send(inlineMessage("pos:noun"));

        var db = mock(BotDbInspector.class);
        when(db.chatStateOrNull(CHAT_ID)).thenReturn("STUDENT_OPTIONS");
        var tester = tester(sender, recorder, db, stateMachine);

        assertThatThrownBy(() -> tester.receive(TestUpdates.text(CHAT_ID, "hi")))
                .isInstanceOf(AssertionError.class)
                .hasMessageContaining("STUDENT_OPTIONS")
                .hasMessageContaining("pos");
    }

    @Test
    void visibleReplyKeyboardOutsideLessonShouldFail() throws Exception {
        var sender = mock(ResponseSender.class);
        var recorder = new OutgoingCallsRecorder();
        recorder.install(sender);
        sender.send(replyMessage("🏁 Завершить урок"));

        var db = mock(BotDbInspector.class);
        when(db.chatStateOrNull(CHAT_ID)).thenReturn("STUDENT_OPTIONS");
        var tester = tester(sender, recorder, db, stateMachine);

        assertThatThrownBy(() -> tester.receive(TestUpdates.text(CHAT_ID, "hi")))
                .isInstanceOf(AssertionError.class)
                .hasMessageContaining("STUDENT_OPTIONS");
    }

    @Test
    void allowStaleInlineMenusShouldDisableBothChecks() throws Exception {
        var sender = mock(ResponseSender.class);
        var recorder = new OutgoingCallsRecorder();
        recorder.install(sender);
        sender.send(inlineMessage("pos:noun"));
        sender.send(replyMessage("🏁 Завершить урок"));

        var db = mock(BotDbInspector.class);
        when(db.chatStateOrNull(CHAT_ID)).thenReturn("STUDENT_OPTIONS");
        var tester = tester(sender, recorder, db, stateMachine);
        tester.allowStaleInlineMenus();

        assertThatCode(() -> tester.receive(TestUpdates.text(CHAT_ID, "hi"))).doesNotThrowAnyException();
    }

    @Test
    void missingChatRowShouldSkipCheckWithoutConsultingStateMachine() throws Exception {
        var sender = mock(ResponseSender.class);
        var recorder = new OutgoingCallsRecorder();
        recorder.install(sender);
        var stateMachineMock = mock(StateMachine.class);
        var db = mock(BotDbInspector.class);
        when(db.chatStateOrNull(CHAT_ID)).thenReturn(null);
        var tester = tester(sender, recorder, db, stateMachineMock);

        assertThatCode(tester::sticker).doesNotThrowAnyException();

        verify(db).chatStateOrNull(CHAT_ID);
        verify(db, never()).chatState(CHAT_ID);
        verifyNoInteractions(stateMachineMock);
    }

    @Test
    void fiveArgConstructorShouldNotRunRuntimeCheck() throws Exception {
        var sender = mock(ResponseSender.class);
        var recorder = new OutgoingCallsRecorder();
        recorder.install(sender);
        sender.send(inlineMessage("pos:noun"));
        var tester = new BotTester(mock(EnglishTutorBot.class), sender, null, CHAT_ID, recorder);

        assertThatCode(() -> tester.receive(TestUpdates.text(CHAT_ID, "hi"))).doesNotThrowAnyException();
    }

    @Test
    void unknownPersistedStateShouldThrowAndNotBeSuppressed() throws Exception {
        var sender = mock(ResponseSender.class);
        var recorder = new OutgoingCallsRecorder();
        recorder.install(sender);
        sender.send(inlineMessage("pos:noun"));

        var db = mock(BotDbInspector.class);
        when(db.chatStateOrNull(CHAT_ID)).thenReturn("BOGUS_STATE");
        var tester = tester(sender, recorder, db, stateMachine);

        assertThatThrownBy(() -> tester.receive(TestUpdates.text(CHAT_ID, "hi")))
                .hasMessageContaining("BOGUS_STATE");
    }

    @Test
    void databaseFailureShouldPropagateAndNotBeSwallowed() throws Exception {
        var sender = mock(ResponseSender.class);
        var recorder = new OutgoingCallsRecorder();
        recorder.install(sender);

        var db = mock(BotDbInspector.class);
        when(db.chatStateOrNull(CHAT_ID)).thenThrow(new DataAccessResourceFailureException("db down"));
        var tester = tester(sender, recorder, db, stateMachine);

        assertThatThrownBy(() -> tester.receive(TestUpdates.text(CHAT_ID, "hi")))
                .isInstanceOf(DataAccessResourceFailureException.class)
                .hasMessageContaining("db down");
    }

    @Test
    void chatStateOrNullShouldReturnNullWhenRowMissingAndStateWhenPresent() {
        var jdbcTemplate = mock(JdbcTemplate.class);
        var inspector = new BotDbInspector(jdbcTemplate);

        when(jdbcTemplate.query(anyString(), org.mockito.ArgumentMatchers.<RowMapper<Object>>any(), eq(CHAT_ID)))
                .thenReturn(List.of());
        assertThat(inspector.chatStateOrNull(CHAT_ID)).isNull();

        when(jdbcTemplate.query(anyString(), org.mockito.ArgumentMatchers.<RowMapper<Object>>any(), eq(CHAT_ID)))
                .thenReturn(List.of("STUDENT_OPTIONS"));
        assertThat(inspector.chatStateOrNull(CHAT_ID)).isEqualTo("STUDENT_OPTIONS");
    }

    @Test
    void strictChatStateShouldStillFailWhenRowMissing() {
        var jdbcTemplate = mock(JdbcTemplate.class);
        var inspector = new BotDbInspector(jdbcTemplate);
        when(jdbcTemplate.queryForObject(anyString(), eq(String.class), eq(CHAT_ID)))
                .thenThrow(new EmptyResultDataAccessException(1));

        assertThatThrownBy(() -> inspector.chatState(CHAT_ID))
                .isInstanceOf(EmptyResultDataAccessException.class);
    }

    private static BotTester tester(ResponseSender sender, OutgoingCallsRecorder recorder, BotDbInspector db,
            StateMachine stateMachine) {
        return new BotTester(mock(EnglishTutorBot.class), sender, db, CHAT_ID, recorder, stateMachine);
    }

    private static SendMessage inlineMessage(String callbackData) {
        return SendMessage.builder()
                .chatId(CHAT_ID.toString())
                .text("Меню")
                .replyMarkup(new InlineKeyboardMarkup(List.of(List.of(
                        InlineKeyboardButton.builder().text("btn").callbackData(callbackData).build()))))
                .build();
    }

    private static SendMessage replyMessage(String buttonLabel) {
        var row = new KeyboardRow();
        row.add(KeyboardButton.builder().text(buttonLabel).build());
        return SendMessage.builder()
                .chatId(CHAT_ID.toString())
                .text("Урок")
                .replyMarkup(ReplyKeyboardMarkup.builder().keyboard(List.of(row)).build())
                .build();
    }
}
