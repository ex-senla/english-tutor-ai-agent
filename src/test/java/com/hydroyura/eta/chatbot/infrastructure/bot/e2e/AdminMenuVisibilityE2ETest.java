package com.hydroyura.eta.chatbot.infrastructure.bot.e2e;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.hydroyura.eta.chatbot.infrastructure.bot.CommandMenuSynchronizer;
import com.hydroyura.eta.chatbot.infrastructure.bot.EnglishTutorBot;
import com.hydroyura.eta.chatbot.view.Buttons;
import com.hydroyura.eta.teacher.api.teacher.RegisterTeacher;
import com.hydroyura.eta.teacher.api.teacher.RegisterTeacherCommand;
import com.hydroyura.eta.teacher.api.teacher.TeacherId;
import com.hydroyura.eta.teacher.infrastructure.persistence.JpaTeacherRepository;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.telegram.telegrambots.meta.api.methods.commands.SetMyCommands;
import org.telegram.telegrambots.meta.api.objects.commands.BotCommand;
import org.telegram.telegrambots.meta.api.objects.commands.scope.BotCommandScopeChat;
import org.telegram.telegrambots.meta.api.objects.commands.scope.BotCommandScopeDefault;
import org.telegram.telegrambots.meta.exceptions.TelegramApiException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

/**
 * In-process E2E ролевой видимости {@code /admin} в нативном меню Telegram (issue #148):
 * промоушен/демоушен, хук {@code /start}, отсутствие вызовов на прочих апдейтах, fail-soft,
 * старт-сверка через {@code syncOnStartup()} на реальной БД (включая битый TELEGRAM-идентификатор).
 */
class AdminMenuVisibilityE2ETest extends BotE2eTestBase {

    private static final String WELCOME_TEXT = "Добро пожаловать! Для начала зарегистрируйтесь: /register";

    private static final String ENTER_YOUR_NAME_TEXT = "Введите ваше имя";

    private static final String TEMPLATE =
            "Команда %s доступна из главного меню. Отправьте /start, чтобы вернуться в главное меню.";

    private static final String UNEXPECTED_ERROR_TEXT = "⚠️ Произошла ошибка\n\nПопробуйте ещё раз.";

    @Autowired
    private CommandMenuSynchronizer synchronizer;

    @Autowired
    private RegisterTeacher registerTeacher;

    private ListAppender<ILoggingEvent> synchronizerLog;

    private ListAppender<ILoggingEvent> botLog;

    private ListAppender<ILoggingEvent> repositoryLog;

    @AfterEach
    void detachAppenders() {
        if (synchronizerLog != null) {
            synchronizerLogger().detachAppender(synchronizerLog);
        }
        if (botLog != null) {
            botLogger().detachAppender(botLog);
        }
        if (repositoryLog != null) {
            repositoryLogger().detachAppender(repositoryLog);
        }
    }

    @Test
    void commandMenuSenderMockShouldBeCleanBeforeAnyAction() throws TelegramApiException {
        verifyNoInteractions(commandMenuSender);
    }

    @Test
    void promotionShouldSendAdminChatScopeOnStart() throws TelegramApiException {
        register(CHAT_ID, "Иван");
        verifyNoInteractions(commandMenuSender);
        setAdmin(CHAT_ID, true);

        botTester.command("/start");

        var captor = ArgumentCaptor.forClass(SetMyCommands.class);
        verify(commandMenuSender, times(1)).setMyCommands(captor.capture());
        var command = captor.getValue();
        assertThat(isChatScope(command, CHAT_ID.toString())).isTrue();
        assertThat(commands(command)).hasSize(11);
        assertThat(commands(command).get(0)).isEqualTo("/start");
        assertThat(commands(command).get(1)).isEqualTo("/cancel");
        assertThat(commands(command).get(10)).isEqualTo("/admin");
        assertThat(command.getCommands().get(10).getDescription()).isEqualTo("Админ-панель");

        assertThat(botTester.chatState()).isEqualTo("ACTIVE");
        var last = botTester.lastMessage();
        assertThat(last.keyboard()).isEqualTo(KeyboardKind.INLINE);
        assertThat(last.text()).contains("Главное меню");
        assertThat(last.replyButtons()).isEmpty();
        assertThat(botTester.replyKeyboardVisible()).isFalse();
    }

    @Test
    void demotionShouldSendTenCommandsAndDenyManualAdmin() throws TelegramApiException {
        register(CHAT_ID, "Иван");
        setAdmin(CHAT_ID, true);
        botTester.command("/start");
        clearInvocations(commandMenuSender);

        setAdmin(CHAT_ID, false);
        botTester.command("/start");

        var captor = ArgumentCaptor.forClass(SetMyCommands.class);
        verify(commandMenuSender, times(1)).setMyCommands(captor.capture());
        var command = captor.getValue();
        assertThat(isChatScope(command, CHAT_ID.toString())).isTrue();
        assertThat(commands(command)).hasSize(10).doesNotContain("/admin");

        botTester.command("/admin");

        verify(commandMenuSender, times(1)).setMyCommands(any());
        assertThat(botTester.chatState()).isEqualTo("ACTIVE");
        assertThat(botTester.lastMessage().text())
                .isEqualTo("❌ Недостаточно прав для доступа к админ-панели");
    }

    @Test
    void adminFromActiveShouldOpenAdminPanel() throws TelegramApiException {
        register(CHAT_ID, "Admin");
        setAdmin(CHAT_ID, true);
        botTester.command("/start");

        botTester.command("/admin");

        assertThat(botTester.chatState()).isEqualTo("ADMIN_MENU");
        var last = botTester.lastMessage();
        assertThat(last.text()).isEqualTo("🛡 Админ-панель:");
        assertThat(last.inlineButtons().stream().flatMap(List::stream).map(BotButton::label))
                .containsExactly("👥 Учителя", "📨 Обращения", "📊 Качество упражнений", "🔙 В меню");
    }

    @Test
    void startInChatWithoutTeacherShouldNotSyncMenu() throws TelegramApiException {
        var fresh = tester(888L);

        fresh.command("/start");

        assertThat(fresh.chatState()).isEqualTo("INITIAL");
        assertThat(fresh.lastMessage().text()).isEqualTo(WELCOME_TEXT);
        verifyNoInteractions(commandMenuSender);
    }

    @Test
    void nonStartUpdatesShouldNotSyncMenu() throws TelegramApiException {
        register(CHAT_ID, "Иван");

        botTester.command("/find");
        botTester.command("/cancel");
        botTester.command("/new");
        botTester.command("/cancel");
        botTester.command("/list");
        botTester.command("/account");
        botTester.command("/help");
        botTester.command("/cancel");
        botTester.callback("action:details");
        botTester.text("hello");
        botTester.button(Buttons.NEW_STUDENT);
        botTester.sticker();

        verifyNoInteractions(commandMenuSender);
        assertThat(botTester.messages()).noneMatch(message -> UNEXPECTED_ERROR_TEXT.equals(message.text()));
    }

    @Test
    void adminManualCommandShouldNotSyncMenu() throws TelegramApiException {
        register(CHAT_ID, "Admin");
        setAdmin(CHAT_ID, true);

        botTester.command("/admin");

        assertThat(botTester.chatState()).isEqualTo("ADMIN_MENU");
        verifyNoInteractions(commandMenuSender);
    }

    @Test
    void apiErrorOnStartShouldDeliverResponseAndLogWarn() throws Exception {
        synchronizerLog = attachSynchronizerLog();
        botLog = attachBotLog();
        register(CHAT_ID, "Иван");
        doThrow(new TelegramApiException("boom"))
                .when(commandMenuSender).setMyCommands(any(SetMyCommands.class));

        assertThatCode(() -> botTester.command("/start")).doesNotThrowAnyException();

        verify(commandMenuSender, times(1)).setMyCommands(any(SetMyCommands.class));
        assertThat(botTester.chatState()).isEqualTo("ACTIVE");
        assertThat(botTester.lastMessage().text()).contains("Главное меню");
        assertThat(botTester.messages()).noneMatch(message -> UNEXPECTED_ERROR_TEXT.equals(message.text()));
        assertThat(synchronizerLog.list).anyMatch(event -> event.getLevel() == Level.WARN);
        assertThat(synchronizerLog.list).noneMatch(event -> event.getLevel() == Level.ERROR);
        assertThat(botLog.list).noneMatch(event -> event.getLevel() == Level.ERROR);
    }

    @Test
    void startupSyncShouldSyncDefaultAndTeacherChats() throws TelegramApiException {
        var adminId = registerTeacher.execute(new RegisterTeacherCommand(791L, "AdminA"));
        registerTeacher.execute(new RegisterTeacherCommand(792L, "TeacherB"));
        insertRawTeacherWithEmailIdentifier("TeacherC");
        setAdmin(adminId, true);
        clearSession();

        synchronizer.syncOnStartup();

        var captor = ArgumentCaptor.forClass(SetMyCommands.class);
        verify(commandMenuSender, times(3)).setMyCommands(captor.capture());
        var sent = captor.getAllValues();
        var defaultCall = sent.get(0);
        assertThat(defaultCall.getScope() == null || defaultCall.getScope() instanceof BotCommandScopeDefault)
                .isTrue();
        assertThat(defaultCall.getScope() instanceof BotCommandScopeChat).isFalse();
        assertThat(defaultCall.getLanguageCode()).isNull();
        assertThat(commands(defaultCall)).hasSize(10).doesNotContain("/admin");

        var chatCalls = sent.subList(1, sent.size());
        var adminCalls = chatCalls.stream().filter(command -> isChatScope(command, "791")).toList();
        assertThat(adminCalls).hasSize(1);
        assertThat(commands(adminCalls.get(0))).hasSize(11);
        assertThat(commands(adminCalls.get(0)).get(0)).isEqualTo("/start");
        assertThat(commands(adminCalls.get(0)).get(1)).isEqualTo("/cancel");
        assertThat(commands(adminCalls.get(0)).get(10)).isEqualTo("/admin");

        var regularCalls = chatCalls.stream().filter(command -> isChatScope(command, "792")).toList();
        assertThat(regularCalls).hasSize(1);
        assertThat(commands(regularCalls.get(0))).hasSize(10).doesNotContain("/admin");

        assertThat(chatCalls).noneMatch(command -> isChatScope(command, "793"));
        assertThat(chatCalls).hasSize(2);
    }

    @Test
    void startupSyncAfterDemotionShouldSendTenCommands() throws TelegramApiException {
        var teacherId = registerTeacher.execute(new RegisterTeacherCommand(794L, "Demoted"));
        setAdmin(teacherId, true);
        clearSession();
        synchronizer.syncOnStartup();
        clearInvocations(commandMenuSender);

        setAdmin(teacherId, false);
        clearSession();
        synchronizer.syncOnStartup();

        var captor = ArgumentCaptor.forClass(SetMyCommands.class);
        verify(commandMenuSender, times(2)).setMyCommands(captor.capture());
        var sent = captor.getAllValues();
        assertThat(sent.get(0).getScope() instanceof BotCommandScopeChat).isFalse();
        var chatCalls = sent.stream().filter(command -> isChatScope(command, "794")).toList();
        assertThat(chatCalls).hasSize(1);
        assertThat(commands(chatCalls.get(0))).hasSize(10).doesNotContain("/admin");
    }

    @Test
    void startupSyncShouldContinueWhenOneChatFails() throws TelegramApiException {
        synchronizerLog = attachSynchronizerLog();
        registerTeacher.execute(new RegisterTeacherCommand(795L, "FailChat"));
        registerTeacher.execute(new RegisterTeacherCommand(796L, "OkChat"));
        clearSession();
        doAnswer(invocation -> {
            SetMyCommands command = invocation.getArgument(0);
            if (isChatScope(command, "795")) {
                throw new TelegramApiException("boom");
            }
            return null;
        }).when(commandMenuSender).setMyCommands(any(SetMyCommands.class));

        assertThatCode(synchronizer::syncOnStartup).doesNotThrowAnyException();

        var captor = ArgumentCaptor.forClass(SetMyCommands.class);
        verify(commandMenuSender, times(3)).setMyCommands(captor.capture());
        var sent = captor.getAllValues();
        assertThat(sent).anyMatch(command -> isChatScope(command, "795"));
        assertThat(sent).anyMatch(command -> isChatScope(command, "796"));
        assertThat(synchronizerLog.list).anyMatch(event -> event.getLevel() == Level.WARN);
        assertThat(synchronizerLog.list).noneMatch(event -> event.getLevel() == Level.ERROR);
    }

    @Test
    void startupSyncShouldSkipNonNumericTelegramIdentifier() throws TelegramApiException {
        repositoryLog = attachRepositoryLog();
        registerTeacher.execute(new RegisterTeacherCommand(797L, "ValidChat"));
        var brokenId = insertRawTeacherWithTelegramIdentifier("Broken", "abc");
        clearSession();

        assertThatCode(synchronizer::syncOnStartup).doesNotThrowAnyException();

        var captor = ArgumentCaptor.forClass(SetMyCommands.class);
        verify(commandMenuSender, times(2)).setMyCommands(captor.capture());
        var sent = captor.getAllValues();
        assertThat(sent.get(0).getScope() instanceof BotCommandScopeChat).isFalse();
        var validCalls = sent.stream().filter(command -> isChatScope(command, "797")).toList();
        assertThat(validCalls).hasSize(1);
        assertThat(commands(validCalls.get(0))).hasSize(10).doesNotContain("/admin");
        assertThat(repositoryLog.list)
                .filteredOn(event -> event.getLevel() == Level.WARN)
                .anySatisfy(event -> {
                    assertThat(event.getFormattedMessage()).contains(brokenId.toString());
                    assertThat(event.getFormattedMessage()).doesNotContain("abc");
                });
        assertThat(repositoryLog.list).noneMatch(event -> event.getLevel() == Level.ERROR);
    }

    @Test
    void contextualAdminFromOtherStateShouldPreserveChatAndMenu() throws TelegramApiException {
        register(CHAT_ID, "Иван");
        botTester.command("/account");
        assertThat(botTester.chatState()).isEqualTo("ACCOUNT");
        var menuId = botTester.liveInlineMenuId();
        var contextBefore = botTester.chatContextDecoded();
        botTester.reset();

        botTester.command("/admin");

        assertThat(botTester.chatState()).isEqualTo("ACCOUNT");
        assertThat(botTester.lastMessage().text()).isEqualTo(TEMPLATE.formatted("/admin"));
        assertThat(botTester.deletes()).isEmpty();
        assertThat(botTester.chatContextDecoded()).isEqualTo(contextBefore);
        assertThat(botTester.chatContextDecoded().get("activeInlineMenuId")).isEqualTo(menuId);
        assertThat(botTester.liveInlineMenuId()).isEqualTo(menuId);
    }

    @Test
    void adminInRegistrationStatesShouldKeepPreviousResponse() throws TelegramApiException {
        var fresh = tester(889L);

        fresh.command("/admin");
        assertThat(fresh.chatState()).isEqualTo("INITIAL");
        assertThat(fresh.lastMessage().text()).isEqualTo(WELCOME_TEXT).doesNotContain("Отправьте /start");

        fresh.command("/register");
        assertThat(fresh.chatState()).isEqualTo("AWAITING_REGISTRATION_NAME");
        fresh.command("/admin");
        assertThat(fresh.chatState()).isEqualTo("AWAITING_REGISTRATION_NAME");
        assertThat(fresh.lastMessage().text()).isEqualTo(ENTER_YOUR_NAME_TEXT);

        verifyNoInteractions(commandMenuSender);
    }

    @Test
    void startFromInLessonShouldSyncMenuOnce() throws TelegramApiException {
        register(CHAT_ID, "Иван");
        addStudentAndStartLesson();
        assertThat(botTester.chatState()).isEqualTo("IN_LESSON");
        clearInvocations(commandMenuSender);
        botTester.reset();

        botTester.command("/start");

        assertThat(botTester.chatState()).isEqualTo("ACTIVE");
        var captor = ArgumentCaptor.forClass(SetMyCommands.class);
        verify(commandMenuSender, times(1)).setMyCommands(captor.capture());
        assertThat(isChatScope(captor.getValue(), CHAT_ID.toString())).isTrue();
        assertThat(commands(captor.getValue())).hasSize(10).doesNotContain("/admin");
    }

    @Test
    void repeatedStartShouldSyncMenuOncePerStart() throws TelegramApiException {
        register(CHAT_ID, "Иван");
        clearInvocations(commandMenuSender);

        botTester.command("/start");
        botTester.command("/start");

        var captor = ArgumentCaptor.forClass(SetMyCommands.class);
        verify(commandMenuSender, times(2)).setMyCommands(captor.capture());
        assertThat(captor.getAllValues()).allMatch(command -> isChatScope(command, CHAT_ID.toString()));
    }

    @Test
    void startInInitialWithExistingTeacherShouldSyncByRole() throws TelegramApiException {
        registerTeacher.execute(new RegisterTeacherCommand(890L, "TeacherWithoutChat"));
        var fresh = tester(890L);

        fresh.command("/start");

        assertThat(fresh.chatState()).isEqualTo("INITIAL");
        assertThat(fresh.lastMessage().text()).isEqualTo(WELCOME_TEXT);
        var captor = ArgumentCaptor.forClass(SetMyCommands.class);
        verify(commandMenuSender, times(1)).setMyCommands(captor.capture());
        assertThat(isChatScope(captor.getValue(), "890")).isTrue();
        assertThat(commands(captor.getValue())).hasSize(10).doesNotContain("/admin");
    }

    private void register(Long chatId, String name) {
        var tester = tester(chatId);
        tester.command("/register");
        tester.text(name);
    }

    private void addStudentAndStartLesson() {
        botTester.button(Buttons.NEW_STUDENT);
        botTester.text("Анна");
        botTester.callback("level:B1");
        botTester.command("/list");
        botTester.callback("student:" + botTester.rows("student").get(0).get("id"));
        botTester.callback("action:startlesson");
    }

    private void setAdmin(Long chatId, boolean admin) {
        jdbcTemplate.update("UPDATE teacher SET admin = ? WHERE id = ?", admin, teacherId(chatId));
    }

    private void setAdmin(TeacherId teacherId, boolean admin) {
        jdbcTemplate.update("UPDATE teacher SET admin = ? WHERE id = ?", admin, teacherId.value());
    }

    private UUID teacherId(Long chatId) {
        return jdbcTemplate.queryForObject("""
                SELECT t.id FROM teacher t
                JOIN teacher_identifier i ON i.teacher_id = t.id
                WHERE i.identifier_type = 'TELEGRAM' AND i.identifier_value = ?
                """, UUID.class, chatId.toString());
    }

    private UUID insertRawTeacherWithEmailIdentifier(String name) {
        var id = UUID.randomUUID();
        insertTeacherRow(id, name);
        jdbcTemplate.update("""
                INSERT INTO teacher_identifier (teacher_id, identifier_type, identifier_value)
                VALUES (?, 'EMAIL', ?)
                """, id, name.toLowerCase() + "@example.com");
        return id;
    }

    private UUID insertRawTeacherWithTelegramIdentifier(String name, String value) {
        var id = UUID.randomUUID();
        insertTeacherRow(id, name);
        jdbcTemplate.update("""
                INSERT INTO teacher_identifier (teacher_id, identifier_type, identifier_value)
                VALUES (?, 'TELEGRAM', ?)
                """, id, value);
        return id;
    }

    private void insertTeacherRow(UUID id, String name) {
        jdbcTemplate.update("""
                INSERT INTO teacher (id, name, admin, onboarding_completed, version)
                VALUES (?, ?, false, false, 0)
                """, id, name);
    }

    private static boolean isChatScope(SetMyCommands command, String chatId) {
        return command.getScope() instanceof BotCommandScopeChat scope && chatId.equals(scope.getChatId());
    }

    private static List<String> commands(SetMyCommands command) {
        return command.getCommands().stream().map(BotCommand::getCommand).toList();
    }

    private ListAppender<ILoggingEvent> attachSynchronizerLog() {
        var appender = new ListAppender<ILoggingEvent>();
        appender.start();
        synchronizerLogger().addAppender(appender);
        return appender;
    }

    private ListAppender<ILoggingEvent> attachBotLog() {
        var appender = new ListAppender<ILoggingEvent>();
        appender.start();
        botLogger().addAppender(appender);
        return appender;
    }

    private ListAppender<ILoggingEvent> attachRepositoryLog() {
        var appender = new ListAppender<ILoggingEvent>();
        appender.start();
        repositoryLogger().addAppender(appender);
        return appender;
    }

    private static Logger synchronizerLogger() {
        return (Logger) LoggerFactory.getLogger(CommandMenuSynchronizer.class);
    }

    private static Logger botLogger() {
        return (Logger) LoggerFactory.getLogger(EnglishTutorBot.class);
    }

    private static Logger repositoryLogger() {
        return (Logger) LoggerFactory.getLogger(JpaTeacherRepository.class);
    }
}
