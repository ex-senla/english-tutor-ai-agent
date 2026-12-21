package com.hydroyura.eta.chatbot.infrastructure.bot;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.hydroyura.eta.teacher.api.teacher.FindTeacher;
import com.hydroyura.eta.teacher.api.teacher.TeacherDirectory;
import com.hydroyura.eta.teacher.api.teacher.TeacherId;
import com.hydroyura.eta.teacher.api.teacher.TeacherInfo;
import com.hydroyura.eta.teacher.api.teacher.TeacherTelegramChat;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.slf4j.LoggerFactory;
import org.telegram.telegrambots.meta.api.methods.commands.SetMyCommands;
import org.telegram.telegrambots.meta.api.objects.commands.BotCommand;
import org.telegram.telegrambots.meta.api.objects.commands.scope.BotCommandScopeChat;
import org.telegram.telegrambots.meta.api.objects.commands.scope.BotCommandScopeDefault;
import org.telegram.telegrambots.meta.exceptions.TelegramApiException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Unit-тесты {@link CommandMenuSynchronizer} (#148, test-plan S1–S18): форма default-scope
 * вызова (F4), chat-scoped списки админа/не-админа (F2), сверка при старте и {@code /start},
 * fail-soft (WARN, без ERROR) и изоляция сбоя одного чата.
 */
class CommandMenuSynchronizerTest {

    private static final TeacherId TEACHER_ID = TeacherId.generate();

    private CommandMenuSender sender;

    private FindTeacher findTeacher;

    private TeacherDirectory teacherDirectory;

    private CommandMenuSynchronizer synchronizer;

    private ListAppender<ILoggingEvent> appender;

    @BeforeEach
    void setUp() {
        sender = mock(CommandMenuSender.class);
        findTeacher = mock(FindTeacher.class);
        teacherDirectory = mock(TeacherDirectory.class);
        synchronizer = new CommandMenuSynchronizer(sender, findTeacher, teacherDirectory);
        appender = new ListAppender<>();
        appender.start();
        logger().addAppender(appender);
    }

    @AfterEach
    void tearDown() {
        logger().detachAppender(appender);
    }

    @Test
    void syncDefaultShouldSendTenCommandsWithoutChatScopeOrLanguage() throws TelegramApiException {
        synchronizer.syncDefault();

        var captor = ArgumentCaptor.forClass(SetMyCommands.class);
        verify(sender, times(1)).setMyCommands(captor.capture());
        var command = captor.getValue();
        var scope = command.getScope();
        assertThat(scope == null || scope instanceof BotCommandScopeDefault).isTrue();
        assertThat(scope instanceof BotCommandScopeChat).isFalse();
        assertThat(command.getLanguageCode()).isNull();
        assertThat(commands(command)).hasSize(10).doesNotContain("/admin");
        assertThat(commands(command)).containsExactly("/start", "/cancel", "/register", "/help", "/new", "/list",
                "/find", "/account", "/finishlesson", "/support");
    }

    @Test
    void syncAllTeacherChatsShouldSendElevenCommandsToAdminChat() throws TelegramApiException {
        when(teacherDirectory.findAllTelegramChats())
                .thenReturn(List.of(new TeacherTelegramChat(TEACHER_ID, 111L, true)));

        synchronizer.syncAllTeacherChats();

        var captor = ArgumentCaptor.forClass(SetMyCommands.class);
        verify(sender, times(1)).setMyCommands(captor.capture());
        var command = captor.getValue();
        assertThat(chatScope(command)).isEqualTo("111");
        assertThat(commands(command)).hasSize(11);
        assertThat(commands(command).get(10)).isEqualTo("/admin");
        assertThat(command.getCommands().get(10).getDescription()).isEqualTo("Админ-панель");
    }

    @Test
    void syncAllTeacherChatsShouldSendTenCommandsToNonAdminChat() throws TelegramApiException {
        when(teacherDirectory.findAllTelegramChats())
                .thenReturn(List.of(new TeacherTelegramChat(TEACHER_ID, 222L, false)));

        synchronizer.syncAllTeacherChats();

        var captor = ArgumentCaptor.forClass(SetMyCommands.class);
        verify(sender, times(1)).setMyCommands(captor.capture());
        var command = captor.getValue();
        assertThat(chatScope(command)).isEqualTo("222");
        assertThat(commands(command)).hasSize(10).doesNotContain("/admin");
    }

    @Test
    void syncAllTeacherChatsShouldSyncMixedChatsInOrder() throws TelegramApiException {
        when(teacherDirectory.findAllTelegramChats()).thenReturn(List.of(
                new TeacherTelegramChat(TeacherId.generate(), 111L, true),
                new TeacherTelegramChat(TeacherId.generate(), 222L, false),
                new TeacherTelegramChat(TeacherId.generate(), 333L, true)));

        synchronizer.syncAllTeacherChats();

        var captor = ArgumentCaptor.forClass(SetMyCommands.class);
        verify(sender, times(3)).setMyCommands(captor.capture());
        var sent = captor.getAllValues();
        assertThat(sent).extracting(CommandMenuSynchronizerTest::chatScope)
                .containsExactly("111", "222", "333");
        assertThat(sent).extracting(command -> commands(command).size())
                .containsExactly(11, 10, 11);
        assertThat(sent.get(0).getCommands().get(1).getCommand()).isEqualTo("/cancel");
        assertThat(sent.get(1).getCommands().get(1).getCommand()).isEqualTo("/cancel");
        assertThat(sent.get(2).getCommands().get(1).getCommand()).isEqualTo("/cancel");
        assertThat(sent.get(0).getCommands().get(10).getCommand()).isEqualTo("/admin");
        assertThat(commands(sent.get(1))).doesNotContain("/admin");
        assertThat(sent.get(2).getCommands().get(10).getCommand()).isEqualTo("/admin");
    }

    @Test
    void syncAllTeacherChatsShouldSendNothingWhenNoChats() throws TelegramApiException {
        when(teacherDirectory.findAllTelegramChats()).thenReturn(List.of());

        synchronizer.syncAllTeacherChats();

        verifyNoInteractions(sender);
        assertNoErrorLogs();
    }

    @Test
    void syncAllTeacherChatsShouldContinueAfterApiFailureForOneChat() throws Exception {
        when(teacherDirectory.findAllTelegramChats()).thenReturn(List.of(
                new TeacherTelegramChat(TeacherId.generate(), 111L, true),
                new TeacherTelegramChat(TeacherId.generate(), 222L, false),
                new TeacherTelegramChat(TeacherId.generate(), 333L, true)));
        doThrow(new TelegramApiException("boom"))
                .doNothing()
                .when(sender).setMyCommands(any(SetMyCommands.class));

        assertThatCode(synchronizer::syncAllTeacherChats).doesNotThrowAnyException();

        var captor = ArgumentCaptor.forClass(SetMyCommands.class);
        verify(sender, times(3)).setMyCommands(captor.capture());
        assertThat(captor.getAllValues().subList(1, 3))
                .extracting(CommandMenuSynchronizerTest::chatScope)
                .containsExactly("222", "333");
        assertThat(appender.list).anyMatch(event -> event.getLevel() == Level.WARN);
        assertNoErrorLogs();
    }

    @Test
    void syncAllTeacherChatsShouldSwallowDatabaseFailure() throws TelegramApiException {
        when(teacherDirectory.findAllTelegramChats()).thenThrow(new RuntimeException("db down"));

        assertThatCode(synchronizer::syncAllTeacherChats).doesNotThrowAnyException();

        verifyNoInteractions(sender);
        assertThat(appender.list).anyMatch(event -> event.getLevel() == Level.WARN);
        assertNoErrorLogs();
    }

    @Test
    void syncOnStartupShouldSyncDefaultThenAllTeacherChats() throws TelegramApiException {
        when(teacherDirectory.findAllTelegramChats()).thenReturn(List.of(
                new TeacherTelegramChat(TeacherId.generate(), 111L, true),
                new TeacherTelegramChat(TeacherId.generate(), 222L, false)));

        synchronizer.syncOnStartup();

        var captor = ArgumentCaptor.forClass(SetMyCommands.class);
        verify(sender, times(3)).setMyCommands(captor.capture());
        var sent = captor.getAllValues();
        assertThat(sent.get(0).getScope() instanceof BotCommandScopeChat).isFalse();
        assertThat(commands(sent.get(0))).hasSize(10).doesNotContain("/admin");
        assertThat(sent.subList(1, 3)).extracting(CommandMenuSynchronizerTest::chatScope)
                .containsExactlyInAnyOrder("111", "222");
        assertThat(sent.subList(1, 3)).extracting(command -> commands(command).size())
                .containsExactlyInAnyOrder(11, 10);
    }

    @Test
    void syncOnStartupShouldOnlySyncDefaultWhenNoTeacherChats() throws TelegramApiException {
        when(teacherDirectory.findAllTelegramChats()).thenReturn(List.of());

        synchronizer.syncOnStartup();

        var captor = ArgumentCaptor.forClass(SetMyCommands.class);
        verify(sender, times(1)).setMyCommands(captor.capture());
        assertThat(captor.getValue().getScope() instanceof BotCommandScopeChat).isFalse();
        assertThat(commands(captor.getValue())).hasSize(10);
    }

    @Test
    void syncOnStartupShouldContinueChatSyncWhenDefaultFails() throws Exception {
        doThrow(new TelegramApiException("default boom"))
                .doNothing()
                .when(sender).setMyCommands(any(SetMyCommands.class));
        when(teacherDirectory.findAllTelegramChats())
                .thenReturn(List.of(new TeacherTelegramChat(TEACHER_ID, 111L, true)));

        assertThatCode(synchronizer::syncOnStartup).doesNotThrowAnyException();

        var captor = ArgumentCaptor.forClass(SetMyCommands.class);
        verify(sender, times(2)).setMyCommands(captor.capture());
        assertThat(captor.getAllValues().get(1).getScope() instanceof BotCommandScopeChat).isTrue();
        assertThat(chatScope(captor.getAllValues().get(1))).isEqualTo("111");
        assertThat(appender.list).anyMatch(event -> event.getLevel() == Level.WARN);
        assertNoErrorLogs();
    }

    @Test
    void syncChatShouldSendElevenCommandsForAdmin() throws TelegramApiException {
        when(findTeacher.findByTelegramChatId(777L)).thenReturn(Optional.of(TEACHER_ID));
        when(teacherDirectory.findById(TEACHER_ID))
                .thenReturn(Optional.of(new TeacherInfo(TEACHER_ID, "Admin", true)));

        synchronizer.syncChat(777L);

        var captor = ArgumentCaptor.forClass(SetMyCommands.class);
        verify(sender, times(1)).setMyCommands(captor.capture());
        assertThat(chatScope(captor.getValue())).isEqualTo("777");
        assertThat(commands(captor.getValue())).hasSize(11);
        assertThat(commands(captor.getValue()).get(10)).isEqualTo("/admin");
    }

    @Test
    void syncChatShouldSendTenCommandsForNonAdmin() throws TelegramApiException {
        when(findTeacher.findByTelegramChatId(777L)).thenReturn(Optional.of(TEACHER_ID));
        when(teacherDirectory.findById(TEACHER_ID))
                .thenReturn(Optional.of(new TeacherInfo(TEACHER_ID, "Teacher", false)));

        synchronizer.syncChat(777L);

        var captor = ArgumentCaptor.forClass(SetMyCommands.class);
        verify(sender, times(1)).setMyCommands(captor.capture());
        assertThat(chatScope(captor.getValue())).isEqualTo("777");
        assertThat(commands(captor.getValue())).hasSize(10).doesNotContain("/admin");
    }

    @Test
    void syncChatShouldSendNothingForChatWithoutTeacher() throws TelegramApiException {
        when(findTeacher.findByTelegramChatId(777L)).thenReturn(Optional.empty());

        synchronizer.syncChat(777L);

        verifyNoInteractions(sender);
        verify(teacherDirectory, never()).findById(any());
        assertNoErrorLogs();
    }

    @Test
    void syncChatShouldTreatStaleTeacherAsNonAdmin() throws TelegramApiException {
        when(findTeacher.findByTelegramChatId(777L)).thenReturn(Optional.of(TEACHER_ID));
        when(teacherDirectory.findById(TEACHER_ID)).thenReturn(Optional.empty());

        synchronizer.syncChat(777L);

        var captor = ArgumentCaptor.forClass(SetMyCommands.class);
        verify(sender, times(1)).setMyCommands(captor.capture());
        assertThat(chatScope(captor.getValue())).isEqualTo("777");
        assertThat(commands(captor.getValue())).hasSize(10).doesNotContain("/admin");
        assertNoErrorLogs();
    }

    @Test
    void syncChatShouldSwallowApiFailure() throws Exception {
        when(findTeacher.findByTelegramChatId(777L)).thenReturn(Optional.of(TEACHER_ID));
        when(teacherDirectory.findById(TEACHER_ID))
                .thenReturn(Optional.of(new TeacherInfo(TEACHER_ID, "Teacher", false)));
        doThrow(new TelegramApiException("boom"))
                .when(sender).setMyCommands(any(SetMyCommands.class));

        assertThatCode(() -> synchronizer.syncChat(777L)).doesNotThrowAnyException();

        verify(sender, times(1)).setMyCommands(any(SetMyCommands.class));
        assertThat(appender.list).anyMatch(event -> event.getLevel() == Level.WARN);
        assertNoErrorLogs();
    }

    @Test
    void syncChatShouldSwallowTeacherLookupFailure() throws TelegramApiException {
        when(findTeacher.findByTelegramChatId(777L)).thenThrow(new RuntimeException("db down"));

        assertThatCode(() -> synchronizer.syncChat(777L)).doesNotThrowAnyException();

        verifyNoInteractions(sender);
        assertThat(appender.list).anyMatch(event -> event.getLevel() == Level.WARN);
        assertNoErrorLogs();
    }

    @Test
    void syncChatShouldSwallowRoleLookupFailure() throws TelegramApiException {
        when(findTeacher.findByTelegramChatId(777L)).thenReturn(Optional.of(TEACHER_ID));
        when(teacherDirectory.findById(TEACHER_ID)).thenThrow(new RuntimeException("db down"));

        assertThatCode(() -> synchronizer.syncChat(777L)).doesNotThrowAnyException();

        verifyNoInteractions(sender);
        assertThat(appender.list).anyMatch(event -> event.getLevel() == Level.WARN);
        assertNoErrorLogs();
    }

    @Test
    void syncDefaultShouldSwallowApiFailure() throws Exception {
        doThrow(new TelegramApiException("boom"))
                .when(sender).setMyCommands(any(SetMyCommands.class));

        assertThatCode(synchronizer::syncDefault).doesNotThrowAnyException();

        verify(sender, times(1)).setMyCommands(any(SetMyCommands.class));
        assertThat(appender.list).anyMatch(event -> event.getLevel() == Level.WARN);
        assertNoErrorLogs();
    }

    private void assertNoErrorLogs() {
        assertThat(appender.list).noneMatch(event -> event.getLevel() == Level.ERROR);
    }

    private static List<String> commands(SetMyCommands command) {
        return command.getCommands().stream().map(BotCommand::getCommand).toList();
    }

    private static String chatScope(SetMyCommands command) {
        assertThat(command.getScope()).isInstanceOf(BotCommandScopeChat.class);
        return ((BotCommandScopeChat) command.getScope()).getChatId();
    }

    private static Logger logger() {
        return (Logger) LoggerFactory.getLogger(CommandMenuSynchronizer.class);
    }
}
