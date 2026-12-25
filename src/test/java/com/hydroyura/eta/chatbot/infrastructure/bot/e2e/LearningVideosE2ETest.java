package com.hydroyura.eta.chatbot.infrastructure.bot.e2e;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.hydroyura.eta.chatbot.application.config.properties.ChatbotVideoProperties;
import com.hydroyura.eta.chatbot.application.statemachine.transition.videos.VideosCbTransition;
import com.hydroyura.eta.chatbot.infrastructure.bot.EnglishTutorBot;
import com.hydroyura.eta.chatbot.view.Buttons;
import com.hydroyura.eta.chatbot.view.Messages;
import com.hydroyura.eta.chatbot.view.videos.VideoTopic;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.slf4j.LoggerFactory;
import org.telegram.telegrambots.meta.api.methods.send.SendVideo;
import org.telegram.telegrambots.meta.exceptions.TelegramApiException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;

/**
 * Bot-e2e сценарии обучающих роликов (issue #113, spec {@code e2e-bot-testing}, design D11/D12):
 * онбординг → меню → ролик, справка ЛК → меню → ролик, {@code /help} в {@code ACTIVE} → меню → ролик,
 * замена {@code file_id} конфигурацией, пустой {@code file_id} и отказ Telegram API (fail-soft).
 *
 * <p>Новых Spring-контекстов не создаёт: переиспользует канонический bot-e2e-контекст и
 * мутирует существующий бин {@link ChatbotVideoProperties}, очищая {@code fileIds} и в
 * {@code @BeforeEach}, и в {@code @AfterEach} (F1). Стабы мока {@code ResponseSender} после
 * {@code doThrow} восстанавливаются в {@code @AfterEach} (F12).</p>
 */
class LearningVideosE2ETest extends BotE2eTestBase {

    private static final String TEACHER = "Иван";

    private static final String STUDENT = "Анна";

    private static final String FILE_ID = "test-file-id-";

    @Autowired
    private ChatbotVideoProperties videoProperties;

    private ListAppender<ILoggingEvent> videoTransitionLogs;

    private ListAppender<ILoggingEvent> botLogs;

    @BeforeEach
    void prepareVideoTest() {
        videoProperties.getFileIds().clear();
        videoTransitionLogs = attach(VideosCbTransition.class);
        botLogs = attach(EnglishTutorBot.class);
    }

    @AfterEach
    void restoreVideoTestState() throws Exception {
        videoProperties.getFileIds().clear();
        detach(VideosCbTransition.class, videoTransitionLogs);
        detach(EnglishTutorBot.class, botLogs);
        // F12: восстановить стабы ResponseSender после возможного doThrow, иначе модель
        // активных inline-меню рекордера рассинхронизируется для следующих тестов контекста
        outgoingCallsRecorder.install(responseSender);
    }

    @Test
    void onboardingShouldOpenVideosMenuAndPlayTopic() {
        register();
        int onboardingId = botTester.lastMessageId();
        assertThat(botTester.chatState()).isEqualTo("ACTIVE");
        assertThat(flattenCallbacks(botTester.lastMessage().inlineButtons()))
                .contains("videos:menu");
        botTester.reset();

        botTester.callback("videos:menu");

        assertThat(botTester.chatState()).isEqualTo("ACTIVE");
        assertThat(botTester.messages()).isEmpty();
        assertThat(botTester.edits()).hasSize(1);
        var edit = botTester.edits().get(0);
        assertThat(edit.messageId()).isEqualTo(onboardingId);
        assertThat(edit.text()).isEqualTo(Messages.VIDEOS_MENU);
        assertThat(flattenCallbacks(edit.buttons())).containsExactly(
                "videos:registration", "videos:student", "videos:lesson", "videos:exercise",
                "videos:account", "videos:support", "videos:back");
        assertThat(botTester.liveInlineMenuIds()).containsExactly(onboardingId);

        videoProperties.getFileIds().put(VideoTopic.EXERCISE.id(), FILE_ID + "exercise");
        var contextBefore = botTester.chatContextDecoded();
        botTester.reset();

        botTester.callback("videos:exercise");

        assertThat(botTester.videos()).containsExactly(
                new BotCall.SentVideo(FILE_ID + "exercise", VideoTopic.EXERCISE.caption()));
        assertThat(botTester.messages()).isEmpty();
        assertThat(botTester.deletes()).isEmpty();
        assertThat(botTester.chatState()).isEqualTo("ACTIVE");
        assertThat(botTester.liveInlineMenuIds()).containsExactly(onboardingId);
        assertThat(botTester.chatContextDecoded()).isEqualTo(contextBefore);
    }

    @Test
    void menuShouldShowAllSixTopicsEvenWithEmptyConfiguration() {
        register();
        botTester.reset();

        botTester.callback("videos:menu");

        assertThat(videoProperties.getFileIds().values()).allMatch(String::isEmpty);
        assertThat(botTester.edits()).hasSize(1);
        assertThat(flattenCallbacks(botTester.edits().get(0).buttons())).contains("videos:registration",
                "videos:student", "videos:lesson", "videos:exercise", "videos:account", "videos:support",
                "videos:back");
    }

    @Test
    void changingConfiguredFileIdShouldChangeDeliveredVideoWithoutCodeChanges() {
        register();
        videoProperties.getFileIds().put(VideoTopic.STUDENT.id(), "file-id-A");
        botTester.callback("videos:menu");
        botTester.reset();

        botTester.callback("videos:student");

        assertThat(botTester.videos()).extracting(BotCall.SentVideo::fileId).containsExactly("file-id-A");

        videoProperties.getFileIds().put(VideoTopic.STUDENT.id(), "file-id-B");
        botTester.reset();

        botTester.callback("videos:student");

        assertThat(botTester.videos()).extracting(BotCall.SentVideo::fileId).containsExactly("file-id-B");
        assertThat(botTester.chatState()).isEqualTo("ACTIVE");
    }

    @Test
    void twoTopicsInARowShouldDeliverTwoVideosAndKeepMenuActive() {
        register();
        videoProperties.getFileIds().put(VideoTopic.LESSON.id(), FILE_ID + "lesson");
        videoProperties.getFileIds().put(VideoTopic.SUPPORT.id(), FILE_ID + "support");
        botTester.callback("videos:menu");
        int menuId = botTester.liveInlineMenuId();
        var contextBefore = botTester.chatContextDecoded();
        botTester.reset();

        botTester.callback("videos:lesson");
        botTester.callback("videos:support");

        assertThat(botTester.videos()).containsExactly(
                new BotCall.SentVideo(FILE_ID + "lesson", VideoTopic.LESSON.caption()),
                new BotCall.SentVideo(FILE_ID + "support", VideoTopic.SUPPORT.caption()));
        assertThat(botTester.deletes()).isEmpty();
        assertThat(botTester.liveInlineMenuIds()).containsExactly(menuId);
        assertThat(botTester.chatState()).isEqualTo("ACTIVE");
        assertThat(botTester.chatContextDecoded()).isEqualTo(contextBefore);
    }

    @Test
    void backFromActiveVideosMenuShouldShowExactReferenceScreenAndReturnToMainMenu() {
        register();
        botTester.callback("videos:menu");
        int menuId = botTester.liveInlineMenuId();
        botTester.reset();

        botTester.callback("videos:back");

        assertThat(botTester.chatState()).isEqualTo("ACTIVE");
        assertThat(botTester.messages()).isEmpty();
        assertThat(botTester.edits()).hasSize(1);
        var edit = botTester.edits().get(0);
        assertThat(edit.messageId()).isEqualTo(menuId);
        assertThat(edit.text()).isEqualTo(Messages.ONBOARDING_REVIEW);
        assertThat(edit.text()).doesNotContain("Главное меню");
        assertThat(flattenCallbacks(edit.buttons())).containsExactly("videos:menu", "mainmenu:main");
        assertThat(botTester.liveInlineMenuIds()).containsExactly(menuId);
        assertThat(unexpectedErrors()).isEmpty();

        botTester.reset();
        botTester.callback("mainmenu:main");

        assertThat(botTester.chatState()).isEqualTo("ACTIVE");
        assertThat(botTester.deletes()).extracting(BotCall.DeletedMessage::messageId).containsExactly(menuId);
        var menu = botTester.lastMessage();
        assertThat(menu.text()).isEqualTo("🏠 Главное меню:");
        assertThat(flattenCallbacks(menu.inlineButtons())).containsExactly(
                "mainmenu:list", "mainmenu:new", "mainmenu:find", "mainmenu:account");
        assertThat(botTester.liveInlineMenuIds()).containsExactly(menu.messageId());
    }

    @Test
    void accountReferenceShouldOpenVideosMenuPlayVideoAndReturnToAccountReference() {
        register();
        botTester.button(Buttons.ACCOUNT);
        assertThat(botTester.chatState()).isEqualTo("ACCOUNT");
        int accountId = botTester.lastMessageId();
        botTester.callback("account:onboarding");
        botTester.reset();

        botTester.callback("videos:menu");

        assertThat(botTester.chatState()).isEqualTo("ACCOUNT");
        assertThat(botTester.edits()).hasSize(1);
        assertThat(botTester.edits().get(0).messageId()).isEqualTo(accountId);
        assertThat(botTester.edits().get(0).text()).isEqualTo(Messages.VIDEOS_MENU);
        assertThat(botTester.liveInlineMenuIds()).containsExactly(accountId);

        videoProperties.getFileIds().put(VideoTopic.ACCOUNT.id(), FILE_ID + "account");
        botTester.reset();

        botTester.callback("videos:account");

        assertThat(botTester.videos()).containsExactly(
                new BotCall.SentVideo(FILE_ID + "account", VideoTopic.ACCOUNT.caption()));
        assertThat(botTester.chatState()).isEqualTo("ACCOUNT");
        assertThat(botTester.liveInlineMenuIds()).containsExactly(accountId);

        botTester.reset();
        botTester.callback("videos:back");

        assertThat(botTester.chatState()).isEqualTo("ACCOUNT");
        assertThat(botTester.edits()).hasSize(1);
        var edit = botTester.edits().get(0);
        assertThat(edit.messageId()).isEqualTo(accountId);
        assertThat(edit.text()).isEqualTo(Messages.ONBOARDING_REVIEW);
        assertThat(edit.buttons()).hasSize(2);
        assertThat(flattenCallbacks(edit.buttons())).containsExactly("videos:menu", "account:profile");
        assertThat(botTester.liveInlineMenuIds()).containsExactly(accountId);
        assertThat(botTester.rows("teacher").get(0).get("onboarding_completed")).isEqualTo(true);
        assertThat(unexpectedErrors()).isEmpty();
    }

    @Test
    void helpInActiveShouldShowReferenceAndPlayVideo() {
        register();
        videoProperties.getFileIds().put(VideoTopic.REGISTRATION.id(), FILE_ID + "registration");
        botTester.reset();

        botTester.command("/help");

        assertThat(botTester.chatState()).isEqualTo("ACTIVE");
        var reference = botTester.lastMessage();
        assertThat(reference.text()).isEqualTo(Messages.ONBOARDING_REVIEW);
        assertThat(flattenCallbacks(reference.inlineButtons())).containsExactly("videos:menu", "mainmenu:main");
        int referenceId = reference.messageId();
        assertThat(botTester.liveInlineMenuIds()).containsExactly(referenceId);
        botTester.reset();

        botTester.callback("videos:menu");

        assertThat(botTester.chatState()).isEqualTo("ACTIVE");
        assertThat(botTester.edits()).hasSize(1);
        assertThat(botTester.edits().get(0).messageId()).isEqualTo(referenceId);
        assertThat(botTester.edits().get(0).text()).isEqualTo(Messages.VIDEOS_MENU);
        botTester.reset();

        botTester.callback("videos:registration");

        assertThat(botTester.videos()).containsExactly(
                new BotCall.SentVideo(FILE_ID + "registration", VideoTopic.REGISTRATION.caption()));
        assertThat(botTester.chatState()).isEqualTo("ACTIVE");
        assertThat(botTester.liveInlineMenuIds()).containsExactly(referenceId);
    }

    @Test
    void emptyFileIdShouldFailSoftAndKeepMenuUsable() {
        register();
        videoProperties.getFileIds().put(VideoTopic.EXERCISE.id(), "   ");
        botTester.callback("videos:menu");
        int menuId = botTester.liveInlineMenuId();
        var stateBefore = botTester.chatState();
        var contextBefore = botTester.chatContextDecoded();
        botTester.reset();

        botTester.callback("videos:exercise");

        assertThat(botTester.videos()).isEmpty();
        assertThat(botTester.deletes()).isEmpty();
        assertThat(botTester.edits()).isEmpty();
        assertThat(botTester.lastMessage().text()).isEqualTo(Messages.VIDEO_UNAVAILABLE).contains(
                "Ролик временно недоступен");
        assertThat(unexpectedErrors()).isEmpty();
        assertThat(botTester.chatState()).isEqualTo(stateBefore);
        assertThat(botTester.chatContextDecoded()).isEqualTo(contextBefore);
        assertThat(botTester.liveInlineMenuIds()).containsExactly(menuId);
        assertThat(videoTransitionLogs.list).anySatisfy(event -> {
            assertThat(event.getLevel()).isEqualTo(Level.WARN);
            assertThat(event.getFormattedMessage()).contains("exercise");
        });
        assertThat(errorEvents()).isEmpty();

        videoProperties.getFileIds().put(VideoTopic.EXERCISE.id(), FILE_ID + "exercise");
        botTester.reset();

        botTester.callback("videos:exercise");

        assertThat(botTester.videos()).containsExactly(
                new BotCall.SentVideo(FILE_ID + "exercise", VideoTopic.EXERCISE.caption()));
        assertThat(botTester.liveInlineMenuIds()).containsExactly(menuId);
    }

    @Test
    void telegramApiFailureShouldFailSoftAndKeepMenuUsable() throws Exception {
        register();
        videoProperties.getFileIds().put(VideoTopic.LESSON.id(), FILE_ID + "lesson");
        videoProperties.getFileIds().put(VideoTopic.SUPPORT.id(), FILE_ID + "support");
        botTester.callback("videos:menu");
        int menuId = botTester.liveInlineMenuId();
        var stateBefore = botTester.chatState();
        var contextBefore = botTester.chatContextDecoded();
        botTester.reset();

        doThrow(new TelegramApiException("video boom")).when(responseSender).send(any(SendVideo.class));
        try {
            botTester.callback("videos:lesson");

            assertThat(botTester.videos()).isEmpty();
            assertThat(botTester.deletes()).isEmpty();
            assertThat(botTester.edits()).isEmpty();
            assertThat(botTester.messagesExcludingReplyKeyboardRemoval()).hasSize(1);
            assertThat(botTester.lastMessage().text()).isEqualTo(Messages.VIDEO_UNAVAILABLE).contains(
                    "Ролик временно недоступен");
            assertThat(unexpectedErrors()).isEmpty();
            assertThat(botTester.chatState()).isEqualTo(stateBefore);
            assertThat(botTester.chatContextDecoded()).isEqualTo(contextBefore);
            assertThat(botTester.liveInlineMenuIds()).containsExactly(menuId);
            assertThat(botLogs.list).anySatisfy(event -> {
                assertThat(event.getLevel()).isEqualTo(Level.WARN);
                assertThat(event.getFormattedMessage()).contains("failed to deliver learning video");
            });
            assertThat(errorEvents()).isEmpty();
        } finally {
            outgoingCallsRecorder.install(responseSender);
        }

        botTester.reset();
        botTester.callback("videos:support");

        assertThat(botTester.videos()).containsExactly(
                new BotCall.SentVideo(FILE_ID + "support", VideoTopic.SUPPORT.caption()));
        assertThat(botTester.liveInlineMenuIds()).containsExactly(menuId);
    }

    @Test
    void startFromVideosMenuAndAfterVideoShouldOpenMainMenu() {
        register();
        videoProperties.getFileIds().put(VideoTopic.EXERCISE.id(), FILE_ID + "exercise");
        botTester.callback("videos:menu");
        botTester.reset();

        botTester.command("/start");

        assertThat(botTester.chatState()).isEqualTo("ACTIVE");
        var menu = botTester.lastMessage();
        assertThat(menu.text()).isEqualTo("🏠 Главное меню:");
        assertThat(flattenCallbacks(menu.inlineButtons())).containsExactly(
                "mainmenu:list", "mainmenu:new", "mainmenu:find", "mainmenu:account");
        assertThat(botTester.liveInlineMenuIds()).containsExactly(menu.messageId());

        botTester.callback("videos:menu");
        botTester.callback("videos:exercise");
        assertThat(botTester.videos()).hasSize(1);
        botTester.reset();

        botTester.command("/start");

        assertThat(botTester.chatState()).isEqualTo("ACTIVE");
        var afterVideo = botTester.lastMessage();
        assertThat(afterVideo.text()).isEqualTo("🏠 Главное меню:");
        assertThat(botTester.liveInlineMenuIds()).containsExactly(afterVideo.messageId());
        assertThat(unexpectedErrors()).isEmpty();
    }

    @Test
    void helpWithActiveLessonShouldRestoreLessonButtonsOnMainMenuReturn() {
        register();
        addStudent(STUDENT);
        startLessonFor(STUDENT);
        var lessonId = lessonIdOf(STUDENT);
        botTester.command("/start");
        assertThat(botTester.chatState()).isEqualTo("ACTIVE");
        botTester.reset();

        botTester.command("/help");

        assertThat(botTester.chatState()).isEqualTo("ACTIVE");
        assertThat(botTester.lastMessage().text()).isEqualTo(Messages.ONBOARDING_REVIEW);
        assertThat(flattenCallbacks(botTester.lastMessage().inlineButtons()))
                .containsExactly("videos:menu", "mainmenu:main");

        botTester.reset();
        botTester.callback("mainmenu:main");

        var menu = botTester.lastMessage();
        assertThat(menu.text()).contains("🏠 Главное меню:", "▶ Идёт урок: " + STUDENT);
        assertThat(flattenCallbacks(menu.inlineButtons())).contains(
                "lesson:resume:" + lessonId, "lesson:finish:" + lessonId,
                "mainmenu:list", "mainmenu:new", "mainmenu:find", "mainmenu:account");
        assertThat(botTester.chatState()).isEqualTo("ACTIVE");
        assertThat(botTester.liveInlineMenuIds()).containsExactly(menu.messageId());
    }

    private void register() {
        botTester.command("/register");
        botTester.text(TEACHER);
    }

    private void addStudent(String name) {
        botTester.command("/new");
        botTester.text(name);
        botTester.callback("level:B1");
    }

    private void startLessonFor(String name) {
        botTester.command("/list");
        botTester.callback("student:" + studentId(name));
        botTester.callback("action:startlesson");
    }

    private String studentId(String name) {
        return jdbcTemplate.queryForObject("SELECT id FROM student WHERE name = ?", UUID.class, name).toString();
    }

    private String lessonIdOf(String studentName) {
        var sid = UUID.fromString(studentId(studentName));
        return jdbcTemplate.queryForObject("SELECT id FROM lesson WHERE student_id = ?", UUID.class, sid).toString();
    }

    private List<String> unexpectedErrors() {
        return botTester.messages().stream()
                .map(BotCall.SentMessage::text)
                .filter(Messages.UNEXPECTED_ERROR::equals)
                .toList();
    }

    private List<String> errorEvents() {
        var errors = new ArrayList<String>();
        videoTransitionLogs.list.stream()
                .filter(event -> event.getLevel() == Level.ERROR)
                .forEach(event -> errors.add(event.getFormattedMessage()));
        botLogs.list.stream()
                .filter(event -> event.getLevel() == Level.ERROR)
                .forEach(event -> errors.add(event.getFormattedMessage()));
        return errors;
    }

    private static List<String> flattenCallbacks(List<List<BotButton>> buttons) {
        return buttons.stream().flatMap(List::stream).map(BotButton::callbackData).toList();
    }

    private static ListAppender<ILoggingEvent> attach(Class<?> loggerClass) {
        var appender = new ListAppender<ILoggingEvent>();
        appender.start();
        ((Logger) LoggerFactory.getLogger(loggerClass)).addAppender(appender);
        return appender;
    }

    private static void detach(Class<?> loggerClass, ListAppender<ILoggingEvent> appender) {
        ((Logger) LoggerFactory.getLogger(loggerClass)).detachAppender(appender);
    }
}
