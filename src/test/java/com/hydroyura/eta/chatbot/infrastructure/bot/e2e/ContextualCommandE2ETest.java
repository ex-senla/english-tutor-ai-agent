package com.hydroyura.eta.chatbot.infrastructure.bot.e2e;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.hydroyura.eta.chatbot.infrastructure.bot.EnglishTutorBot;
import com.hydroyura.eta.chatbot.view.Buttons;
import com.hydroyura.eta.dictionary.api.word.PartOfSpeech;
import com.hydroyura.eta.dictionary.api.word.WordPosTranslations;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

/**
 * Bot-e2e контекстного ответа на команду нативного меню вне её экрана (issue #129):
 * меню ученика (inline-меню сохраняется), урок (reply-клавиатура сохраняется), {@code /register}
 * на экранах учителя, восстановление через {@code /start}, состояние с inline-дефолтом
 * ({@code AWAITING_EXERCISE_THEMATIC_TOPIC}), неизвестные команды, регистрационные состояния и
 * сохранность трекинга активного меню (test-plan TP-37…TP-45).
 *
 * <p>Тексты заданы литералами (а не константами {@code Messages}/{@code MenuCommands}), чтобы
 * тест компилировался и на исходном main-коде (red-before-fix, test-plan §3.9).</p>
 */
class ContextualCommandE2ETest extends BotE2eTestBase {

    private static final String УЧИТЕЛЬ = "Иван";

    private static final String УЧЕНИК = "Анна";

    private static final String TEMPLATE =
            "Команда %s доступна из главного меню. Отправьте /start, чтобы вернуться в главное меню.";

    private static final String ALREADY_REGISTERED_TEXT =
            "Вы уже зарегистрированы. Личный кабинет — /account, список команд — /help";

    private static final String WELCOME_TEXT = "Добро пожаловать! Для начала зарегистрируйтесь: /register";

    private static final String ENTER_YOUR_NAME_TEXT = "Введите ваше имя";

    private static final String USE_BUTTONS_BELOW_TEXT = "Используйте кнопки ниже";

    private static final String UNKNOWN_COMMAND_TEXT = "Неизвестная команда. /help — список команд";

    private static final String UNEXPECTED_ERROR_TEXT = "⚠️ Произошла ошибка\n\nПопробуйте ещё раз.";

    private static final String REPLY_KEYBOARD_REMOVE_TEXT = "...";

    private static final String START_HINT = "Отправьте /start";

    private ListAppender<ILoggingEvent> appender;

    @BeforeEach
    void attachBotLog() {
        appender = new ListAppender<>();
        appender.start();
        botLogger().addAppender(appender);
    }

    @AfterEach
    void detachBotLogAndVerifyNoErrors() {
        botLogger().detachAppender(appender);

        assertThat(appender.list)
                .as("ERROR events in EnglishTutorBot log")
                .noneMatch(event -> event.getLevel() == Level.ERROR);
        assertThat(botTester.messages())
                .as("no UNEXPECTED_ERROR sent to chat")
                .noneMatch(message -> UNEXPECTED_ERROR_TEXT.equals(message.text()));
    }

    @Test
    void findFromStudentMenuShouldAnswerContextuallyAndKeepInlineMenu() {
        registerAndAddStudent();
        botTester.command("/list");
        botTester.callback("student:" + studentId());
        assertThat(botTester.chatState()).isEqualTo("STUDENT_OPTIONS");
        var menuId = botTester.liveInlineMenuId();
        assertThat(botTester.chatContextDecoded()).containsEntry("activeInlineMenuId", menuId);
        botTester.reset();
        var contextBefore = botTester.chatContextDecoded();

        botTester.command("/find");

        assertThat(botTester.chatState()).isEqualTo("STUDENT_OPTIONS");
        assertThat(botTester.lastMessage().text()).isEqualTo(TEMPLATE.formatted("/find"));
        assertThat(botTester.lastMessage().keyboard()).isEqualTo(KeyboardKind.NONE);
        assertThat(botTester.deletes()).isEmpty();
        assertThat(botTester.chatContextDecoded()).isEqualTo(contextBefore);
        assertThat(botTester.chatContextDecoded().get("activeInlineMenuId")).isEqualTo(menuId);

        botTester.callback("action:details");

        assertThat(botTester.chatState()).isEqualTo("STUDENT_DETAILS");
        assertThat(lastEdit().text()).contains("📊 Уровень:");
    }

    @Test
    void accountFromLessonShouldAnswerContextuallyAndKeepReplyKeyboard() {
        registerAndAddStudent();
        startLesson();
        var contextBefore = botTester.chatContextDecoded();
        botTester.reset();

        botTester.command("/account");

        assertThat(botTester.chatState()).isEqualTo("IN_LESSON");
        assertThat(botTester.lastMessage().text()).isEqualTo(TEMPLATE.formatted("/account"));
        assertThat(botTester.lastMessage().keyboard()).isEqualTo(KeyboardKind.NONE);
        assertThat(botTester.messages())
                .noneMatch(message -> REPLY_KEYBOARD_REMOVE_TEXT.equals(message.text()));
        assertThat(botTester.deletes()).isEmpty();
        assertThat(botTester.chatContextDecoded()).isEqualTo(contextBefore);

        when(wordTranslator.suggestPosAndTranslations("apple"))
                .thenReturn(new WordPosTranslations(PartOfSpeech.NOUN, List.of("яблоко")));
        botTester.text("apple");

        assertThat(botTester.chatState()).isEqualTo("AWAITING_TRANSLATION_CHOICE");
        assertThat(botTester.lastMessage().text()).contains("apple");
    }

    @Test
    void registerFromStudentMenuShouldAnswerAlreadyRegistered() {
        registerAndAddStudent();
        botTester.command("/list");
        botTester.callback("student:" + studentId());
        assertThat(botTester.chatState()).isEqualTo("STUDENT_OPTIONS");
        var menuId = botTester.liveInlineMenuId();
        var teacherCount = botTester.count("teacher");
        botTester.reset();

        botTester.command("/register");

        assertThat(botTester.lastMessage().text()).isEqualTo(ALREADY_REGISTERED_TEXT);
        assertThat(botTester.lastMessage().keyboard()).isEqualTo(KeyboardKind.NONE);
        assertThat(botTester.chatState()).isEqualTo("STUDENT_OPTIONS");
        assertThat(botTester.deletes()).isEmpty();
        assertThat(botTester.chatContextDecoded().get("activeInlineMenuId")).isEqualTo(menuId);
        assertThat(botTester.count("teacher")).isEqualTo(teacherCount);
    }

    @Test
    void startShouldRestoreCommandAccessFromStudentMenu() {
        registerAndAddStudent();
        botTester.command("/list");
        botTester.callback("student:" + studentId());
        botTester.reset();

        botTester.command("/find");
        assertThat(botTester.lastMessage().text()).isEqualTo(TEMPLATE.formatted("/find"));

        botTester.command("/start");
        assertThat(botTester.chatState()).isEqualTo("ACTIVE");
        assertThat(botTester.lastMessage().text()).contains("Главное меню");

        botTester.command("/find");
        assertThat(botTester.chatState()).isEqualTo("STUDENT_SEARCH");
        assertThat(botTester.lastMessage().text()).contains("Введите фрагмент имени ученика");
    }

    @Test
    void startAfterContextualAnswerShouldDeleteTrackedInlineMenu() {
        registerAndAddStudent();
        botTester.command("/list");
        botTester.callback("student:" + studentId());
        var menuId = botTester.liveInlineMenuId();
        botTester.reset();

        botTester.command("/find");
        assertThat(botTester.deletes()).isEmpty();
        assertThat(botTester.lastMessage().text()).isEqualTo(TEMPLATE.formatted("/find"));

        botTester.reset();
        botTester.command("/start");

        assertThat(botTester.chatState()).isEqualTo("ACTIVE");
        assertThat(botTester.lastMessage().text()).contains("Главное меню");
        var serviceMessageId = botTester.messages().stream()
                .filter(message -> REPLY_KEYBOARD_REMOVE_TEXT.equals(message.text()))
                .findFirst().orElseThrow().messageId();
        assertThat(botTester.deletes()).extracting(BotCall.DeletedMessage::messageId)
                .containsExactlyInAnyOrder(menuId, serviceMessageId);
        assertThat(botTester.liveInlineMenuIds()).containsExactly(botTester.lastMessageId());
        assertThat(botTester.chatContextDecoded()).containsEntry("activeInlineMenuId", botTester.lastMessageId());
    }

    @Test
    void findFromThematicTopicShouldKeepInlineMenu() {
        registerAndAddStudent();
        botTester.command("/list");
        botTester.callback("student:" + studentId());
        botTester.callback("action:exercise");
        botTester.callback("exercise:fillintheblank");
        botTester.callback("topic:present-simple");
        assertThat(botTester.chatState()).isEqualTo("AWAITING_EXERCISE_THEMATIC_TOPIC");
        var menuId = botTester.liveInlineMenuId();
        assertThat(menuId).isNotNull();
        botTester.reset();

        botTester.command("/find");

        assertThat(botTester.chatState()).isEqualTo("AWAITING_EXERCISE_THEMATIC_TOPIC");
        assertThat(botTester.lastMessage().text()).isEqualTo(TEMPLATE.formatted("/find"));
        assertThat(botTester.lastMessage().keyboard()).isEqualTo(KeyboardKind.NONE);
        assertThat(botTester.deletes()).isEmpty();
        assertThat(botTester.messages())
                .noneMatch(message -> message.keyboard() == KeyboardKind.INLINE);
        assertThat(botTester.chatContextDecoded().get("activeInlineMenuId")).isEqualTo(menuId);

        botTester.callback("topicskip");

        assertThat(botTester.chatState()).isEqualTo("AWAITING_EXERCISE_WORD_SELECTION");
    }

    @Test
    void unknownCommandShouldKeepPreviousFallback() {
        registerAndAddStudent();
        botTester.command("/list");
        botTester.callback("student:" + studentId());
        var menuId = botTester.liveInlineMenuId();
        botTester.reset();

        botTester.command("/foo");

        assertThat(botTester.chatState()).isEqualTo("STUDENT_OPTIONS");
        assertThat(botTester.lastMessage().text()).isEqualTo(USE_BUTTONS_BELOW_TEXT);
        assertThat(botTester.deletes()).isEmpty();
        assertThat(botTester.chatContextDecoded().get("activeInlineMenuId")).isEqualTo(menuId);

        botTester.command("/start");
        assertThat(botTester.chatState()).isEqualTo("ACTIVE");
        botTester.reset();

        botTester.command("/foo");

        assertThat(botTester.chatState()).isEqualTo("ACTIVE");
        assertThat(botTester.lastMessage().text()).isEqualTo(UNKNOWN_COMMAND_TEXT);
    }

    @Test
    void registrationStatesShouldKeepPreviousBehaviour() {
        botTester.command("/find");
        assertThat(botTester.chatState()).isEqualTo("INITIAL");
        assertThat(botTester.lastMessage().text()).isEqualTo(WELCOME_TEXT).doesNotContain(START_HINT);

        botTester.command("/register");
        assertThat(botTester.chatState()).isEqualTo("AWAITING_REGISTRATION_NAME");
        assertThat(botTester.lastMessage().text()).isEqualTo(ENTER_YOUR_NAME_TEXT);
        botTester.reset();

        botTester.command("/find");
        assertThat(botTester.chatState()).isEqualTo("AWAITING_REGISTRATION_NAME");
        assertThat(botTester.lastMessage().text()).isEqualTo(ENTER_YOUR_NAME_TEXT).doesNotContain(START_HINT);
        botTester.reset();

        botTester.command("/register");
        assertThat(botTester.chatState()).isEqualTo("AWAITING_REGISTRATION_NAME");
        assertThat(botTester.lastMessage().text()).isEqualTo(ENTER_YOUR_NAME_TEXT);
        botTester.reset();

        botTester.command("/cancel");
        assertThat(botTester.chatState()).isEqualTo("INITIAL");
        assertThat(botTester.lastMessage().text()).contains(WELCOME_TEXT).doesNotContain(START_HINT);
    }

    private void registerAndAddStudent() {
        botTester.command("/register");
        botTester.text(УЧИТЕЛЬ);
        botTester.button(Buttons.NEW_STUDENT);
        botTester.text(УЧЕНИК);
        botTester.callback("level:B1");
        assertThat(botTester.chatState()).isEqualTo("ACTIVE");
    }

    private void startLesson() {
        botTester.command("/list");
        botTester.callback("student:" + studentId());
        botTester.callback("action:startlesson");
        assertThat(botTester.chatState()).isEqualTo("IN_LESSON");
    }

    private BotCall.EditedMessage lastEdit() {
        var edits = botTester.edits();
        assertThat(edits).isNotEmpty();
        return edits.get(edits.size() - 1);
    }

    private String studentId() {
        return botTester.rows("student").get(0).get("id").toString();
    }

    private static Logger botLogger() {
        return (Logger) LoggerFactory.getLogger(EnglishTutorBot.class);
    }
}
