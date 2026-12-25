package com.hydroyura.eta.chatbot.infrastructure.bot.e2e;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.hydroyura.eta.chatbot.infrastructure.bot.EnglishTutorBot;
import com.hydroyura.eta.chatbot.view.Buttons;
import com.hydroyura.eta.chatbot.view.Messages;
import com.hydroyura.eta.dictionary.api.word.PartOfSpeech;
import com.hydroyura.eta.dictionary.api.word.WordPosTranslations;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

/**
 * Bot-e2e жизненного цикла reply-клавиатуры урока и контекстного ответа на неактуальные кнопки
 * (issue #151, test-plan §3.8 TP-69…TP-80).
 *
 * <p>Ключевые («красные», red-before-fix) ассерты опираются только на существующий API и
 * литералы ({@code "..."} в сообщениях, {@link KeyboardKind}, {@code chatState()},
 * {@code deletes()}, {@code liveInlineMenuId()}, {@code chatContextDecoded()}); новые хелперы
 * {@code replyKeyboardVisible()} используются только в дополнительных ассертах (design D10,
 * G4 F6).</p>
 */
class ActiveButtonsE2ETest extends BotE2eTestBase {

    private static final String УЧИТЕЛЬ = "Иван";

    private static final String АННА = "Анна";

    private static final String REPLY_KEYBOARD_REMOVE_TEXT = "...";

    private static final String BUTTON_NOT_ACTIVE_TEXT =
            "ℹ️ Эта кнопка неактуальна на текущем экране\n\nОтправьте /start, чтобы вернуться в главное меню.";

    private static final String USE_BUTTONS_BELOW_TEXT = "Используйте кнопки ниже";

    private static final String UNEXPECTED_ERROR_TEXT = "⚠️ Произошла ошибка\n\nПопробуйте ещё раз.";

    private static final String WELCOME_TEXT = "Добро пожаловать! Для начала зарегистрируйтесь: /register";

    private static final String ENTER_YOUR_NAME_TEXT = "Введите ваше имя";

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

    // ------------------------------------------------------------------ R12

    @Test
    void finishFromTranslationChoiceShouldEndLessonAndRemoveReplyKeyboard() {
        registerAndAddStudent(АННА);
        startLessonFor(АННА);
        stubWord("apple", PartOfSpeech.NOUN, List.of("яблоко"));
        botTester.text("apple");
        assertThat(botTester.chatState()).isEqualTo("AWAITING_TRANSLATION_CHOICE");
        botTester.reset();

        botTester.button(Buttons.FINISH_LESSON);

        assertThat(botTester.chatState()).isEqualTo("STUDENT_OPTIONS");
        assertThat(botTester.rows("lesson").get(0).get("status")).isEqualTo("ENDED");

        var summary = botTester.messages().stream()
                .filter(message -> message.text() != null && message.text().contains("🏁 Урок завершён"))
                .findFirst().orElseThrow();
        assertThat(summary.keyboard()).isEqualTo(KeyboardKind.INLINE);
        var removal = botTester.messages().stream()
                .filter(message -> REPLY_KEYBOARD_REMOVE_TEXT.equals(message.text()))
                .findFirst().orElseThrow();
        assertThat(removal.keyboard()).isEqualTo(KeyboardKind.NONE);
        assertThat(botTester.deletes()).extracting(BotCall.DeletedMessage::messageId)
                .contains(removal.messageId());
        assertThat(callIndexOfSend(removal.messageId())).isLessThan(callIndexOfSend(summary.messageId()));
        assertThat(botTester.messages().stream()
                .filter(message -> REPLY_KEYBOARD_REMOVE_TEXT.equals(message.text()))).hasSize(1);
        assertThat(botTester.liveInlineMenuIds()).containsExactly(summary.messageId());
        assertThat(botTester.chatContextDecoded()).containsEntry("activeInlineMenuId", summary.messageId());
        assertThat(botTester.replyKeyboardVisible()).isFalse();
    }

    @Test
    void finishFromPosSubstateWithButtonShouldEndLesson() {
        registerAndAddStudent(АННА);
        startLessonFor(АННА);
        when(wordTranslator.suggestPosAndTranslations("apple"))
                .thenReturn(new WordPosTranslations(null, List.of()));
        botTester.text("apple");
        assertThat(botTester.chatState()).isEqualTo("AWAITING_POS");
        botTester.reset();

        botTester.button(Buttons.FINISH_LESSON);

        assertThat(botTester.chatState()).isEqualTo("STUDENT_OPTIONS");
        assertThat(botTester.rows("lesson").get(0).get("status")).isEqualTo("ENDED");
        var removal = botTester.messages().stream()
                .filter(message -> REPLY_KEYBOARD_REMOVE_TEXT.equals(message.text()))
                .findFirst().orElseThrow();
        assertThat(botTester.deletes()).extracting(BotCall.DeletedMessage::messageId)
                .contains(removal.messageId());
        assertThat(botTester.replyKeyboardVisible()).isFalse();
    }

    @Test
    void finishFromDedupSubstateWithLessonCallbackShouldEndLesson() {
        registerAndAddStudent(АННА);
        startLessonFor(АННА);
        stubWord("apple", PartOfSpeech.NOUN, List.of("яблоко"));
        botTester.text("apple");
        botTester.callback("translation:0");
        assertThat(botTester.chatState()).isEqualTo("IN_LESSON");
        botTester.text("apple");
        assertThat(botTester.chatState()).isEqualTo("AWAITING_TRANSLATION_CHOICE");
        botTester.callback("translation:0");
        assertThat(botTester.chatState()).isEqualTo("AWAITING_DEDUP");
        String lessonId = jdbcTemplate.queryForObject("SELECT id FROM lesson LIMIT 1", UUID.class).toString();
        botTester.reset();

        botTester.callback("lesson:finish:" + lessonId);

        assertThat(botTester.chatState()).isEqualTo("STUDENT_OPTIONS");
        assertThat(botTester.rows("lesson").get(0).get("status")).isEqualTo("ENDED");
        assertThat(botTester.messages().stream()
                .filter(message -> REPLY_KEYBOARD_REMOVE_TEXT.equals(message.text()))).hasSize(1);
        assertThat(botTester.replyKeyboardVisible()).isFalse();
    }

    @Test
    void replyKeyboardShouldNotAppearOnFollowingScreens() {
        registerAndAddStudent(АННА);
        startLessonFor(АННА);
        stubWord("apple", PartOfSpeech.NOUN, List.of("яблоко"));
        botTester.text("apple");
        botTester.button(Buttons.FINISH_LESSON);
        assertThat(botTester.chatState()).isEqualTo("STUDENT_OPTIONS");
        botTester.reset();

        botTester.callback("action:details");
        assertThat(botTester.chatState()).isEqualTo("STUDENT_DETAILS");

        botTester.command("/start");
        assertThat(botTester.chatState()).isEqualTo("ACTIVE");
        botTester.command("/list");
        assertThat(botTester.chatState()).isEqualTo("STUDENTS_LIST");

        botTester.command("/start");
        botTester.command("/account");
        assertThat(botTester.chatState()).isEqualTo("ACCOUNT");

        assertThat(botTester.messagesExcludingReplyKeyboardRemoval())
                .as("ни одно исходящее сообщение не несёт reply-клавиатуру")
                .noneMatch(message -> message.keyboard() == KeyboardKind.REPLY);
        assertThat(botTester.replyKeyboardVisible()).isFalse();
    }

    @Test
    void addingWordInsideLessonShouldNotRemoveReplyKeyboard() {
        registerAndAddStudent(АННА);
        startLessonFor(АННА);
        stubWord("apple", PartOfSpeech.NOUN, List.of("яблоко"));
        botTester.reset();

        botTester.text("apple");
        assertThat(botTester.chatState()).isEqualTo("AWAITING_TRANSLATION_CHOICE");
        assertNoRemovalMessage();
        assertThat(botTester.replyKeyboardVisible()).isTrue();

        botTester.callback("translation:0");

        assertThat(botTester.chatState()).isEqualTo("IN_LESSON");
        assertNoRemovalMessage();
        var returned = botTester.lastMessage();
        assertThat(returned.keyboard()).isEqualTo(KeyboardKind.REPLY);
        assertThat(returned.replyButtons()).contains(Buttons.FINISH_LESSON);
        assertThat(botTester.replyKeyboardVisible()).isTrue();
    }

    @Test
    void startFromLessonSubstateShouldRemoveReplyKeyboardExactlyOnce() {
        registerAndAddStudent(АННА);
        startLessonFor(АННА);
        stubWord("apple", PartOfSpeech.NOUN, List.of("яблоко"));
        botTester.text("apple");
        assertThat(botTester.chatState()).isEqualTo("AWAITING_TRANSLATION_CHOICE");
        botTester.reset();

        botTester.command("/start");

        assertThat(botTester.chatState()).isEqualTo("ACTIVE");
        var removals = botTester.messages().stream()
                .filter(message -> REPLY_KEYBOARD_REMOVE_TEXT.equals(message.text()))
                .toList();
        assertThat(removals).hasSize(1);
        assertThat(botTester.deletes()).extracting(BotCall.DeletedMessage::messageId)
                .contains(removals.get(0).messageId());
        assertThat(botTester.lastMessage().keyboard()).isEqualTo(KeyboardKind.INLINE);
        assertThat(botTester.lastMessage().text()).contains("Главное меню", "▶ Идёт урок: " + АННА);
    }

    // ------------------------------------------------------------------ R13

    @Test
    void staleInlineButtonInStudentOptionsShouldBeInformationalAndKeepMenu() {
        String studentId = registerAndAddStudent(АННА);
        botTester.reset();
        botTester.command("/list");
        botTester.callback("student:" + studentId);
        assertThat(botTester.chatState()).isEqualTo("STUDENT_OPTIONS");
        Integer optionsMenuId = botTester.liveInlineMenuId();
        var contextBefore = botTester.chatContextDecoded();
        botTester.reset();

        botTester.callback(424242, "exreview:approve");

        assertThat(botTester.chatState()).isEqualTo("STUDENT_OPTIONS");
        assertThat(botTester.lastMessage().text()).isEqualTo(BUTTON_NOT_ACTIVE_TEXT);
        assertThat(botTester.lastMessage().keyboard()).isEqualTo(KeyboardKind.NONE);
        assertThat(botTester.deletes()).isEmpty();
        assertThat(botTester.liveInlineMenuId()).isEqualTo(optionsMenuId);
        assertThat(botTester.chatContextDecoded()).isEqualTo(contextBefore);

        botTester.callback("action:details");

        assertThat(botTester.chatState()).isEqualTo("STUDENT_DETAILS");
    }

    @Test
    void staleInlineButtonInLessonShouldBeInformationalAndKeepReplyKeyboard() {
        registerAndAddStudent(АННА);
        startLessonFor(АННА);
        var contextBefore = botTester.chatContextDecoded();
        botTester.reset();

        botTester.callback(424242, "pos:noun");

        assertThat(botTester.chatState()).isEqualTo("IN_LESSON");
        assertThat(botTester.lastMessage().text()).isEqualTo(BUTTON_NOT_ACTIVE_TEXT);
        assertThat(botTester.lastMessage().keyboard()).isEqualTo(KeyboardKind.NONE);
        assertNoRemovalMessage();
        assertThat(botTester.deletes()).isEmpty();
        assertThat(botTester.chatContextDecoded()).isEqualTo(contextBefore);
        assertThat(botTester.replyKeyboardVisible()).isTrue();
        assertThat(botTester.replyKeyboardButtons()).contains(Buttons.FINISH_LESSON);
    }

    @Test
    void legacyReplyButtonInWrongStateShouldBeInformational() {
        String studentId = registerAndAddStudent(АННА);
        botTester.command("/list");
        botTester.callback("student:" + studentId);
        assertThat(botTester.chatState()).isEqualTo("STUDENT_OPTIONS");
        var studentsBefore = botTester.count("student");
        botTester.reset();

        botTester.button(Buttons.NEW_STUDENT);

        assertThat(botTester.lastMessage().text()).isEqualTo(BUTTON_NOT_ACTIVE_TEXT);
        assertThat(botTester.lastMessage().keyboard()).isEqualTo(KeyboardKind.NONE);
        assertThat(botTester.chatState()).isEqualTo("STUDENT_OPTIONS");
        assertThat(botTester.count("student")).isEqualTo(studentsBefore);
    }

    @Test
    void unknownCallbackAndUnknownTextShouldKeepDefaultResponse() {
        registerAndAddStudent(АННА);
        botTester.reset();
        botTester.command("/list");
        botTester.callback("student:" + jdbcStudentId(АННА));
        assertThat(botTester.chatState()).isEqualTo("STUDENT_OPTIONS");
        var contextBefore = botTester.chatContextDecoded();

        botTester.callback("bogus");
        assertThat(botTester.lastMessage().text()).isEqualTo(USE_BUTTONS_BELOW_TEXT);
        assertThat(botTester.chatState()).isEqualTo("STUDENT_OPTIONS");

        botTester.reset();
        botTester.text("совсем неизвестный текст");

        assertThat(botTester.lastMessage().text()).isEqualTo(USE_BUTTONS_BELOW_TEXT);
        assertThat(botTester.chatState()).isEqualTo("STUDENT_OPTIONS");
        assertThat(botTester.chatContextDecoded()).isEqualTo(contextBefore);
    }

    @Test
    void registrationStatesShouldKeepOldBehaviour() {
        botTester.button(Buttons.FINISH_LESSON);
        assertThat(botTester.chatState()).isEqualTo("INITIAL");
        assertThat(botTester.lastMessage().text()).isEqualTo(WELCOME_TEXT);
        assertThat(botTester.lastMessage().text()).doesNotContain(START_HINT);

        botTester.callback("lesson:finish:" + UUID.randomUUID());
        assertThat(botTester.chatState()).isEqualTo("INITIAL");
        assertThat(botTester.lastMessage().text()).isEqualTo(WELCOME_TEXT);

        botTester.command("/register");
        assertThat(botTester.chatState()).isEqualTo("AWAITING_REGISTRATION_NAME");
        botTester.reset();

        botTester.callback("student:" + UUID.randomUUID());

        assertThat(botTester.chatState()).isEqualTo("AWAITING_REGISTRATION_NAME");
        assertThat(botTester.lastMessage().text()).isEqualTo(ENTER_YOUR_NAME_TEXT);
        assertThat(botTester.lastMessage().text()).doesNotContain(START_HINT);
    }

    @Test
    void compositeFallbackInStudentOptionsShouldStayUnchanged() {
        String studentId = registerAndAddStudent(АННА);
        botTester.command("/list");
        botTester.callback("student:" + studentId);
        assertThat(botTester.chatState()).isEqualTo("STUDENT_OPTIONS");
        botTester.reset();

        botTester.callback("lesson:unknown");

        assertThat(botTester.chatState()).isEqualTo("STUDENT_OPTIONS");
        assertThat(botTester.lastMessage().text()).isEqualTo(USE_BUTTONS_BELOW_TEXT);
        assertThat(botTester.lastMessage().text()).isNotEqualTo(BUTTON_NOT_ACTIVE_TEXT);
    }

    // ------------------------------------------------------------------ #134

    @Test
    void wordInputInLessonShouldShowTranslationIndicatorAndKeepReplyKeyboard() {
        registerAndAddStudent(АННА);
        startLessonFor(АННА);
        stubWord("apple", PartOfSpeech.NOUN, List.of("яблоко"));
        botTester.reset();

        botTester.text("apple");

        assertThat(botTester.chatState()).isEqualTo("AWAITING_TRANSLATION_CHOICE");
        var indicator = singleTranslatingIndicator();
        assertThat(indicator.keyboard()).isEqualTo(KeyboardKind.NONE);
        assertNoRemovalMessage();
        assertThat(botTester.replyKeyboardVisible()).isTrue();
        assertThat(botTester.replyKeyboardButtons()).contains(Buttons.FINISH_LESSON);
        assertThat(botTester.liveInlineMenuIds()).doesNotContain(indicator.messageId());
        assertTranslatingIndicatorRemoved();
    }

    @Test
    void posCallbackInLessonShouldShowTranslationIndicatorAndKeepReplyKeyboard() {
        registerAndAddStudent(АННА);
        startLessonFor(АННА);
        when(wordTranslator.suggestPosAndTranslations("apple"))
                .thenReturn(new WordPosTranslations(null, List.of()));
        botTester.text("apple");
        assertThat(botTester.chatState()).isEqualTo("AWAITING_POS");
        var posMenuId = botTester.liveInlineMenuId();
        assertThat(posMenuId).isNotNull();
        when(wordTranslator.translate(any())).thenReturn(List.of("яблоко"));
        botTester.reset();

        botTester.callback(posMenuId, "pos:noun");

        assertThat(botTester.chatState()).isEqualTo("AWAITING_TRANSLATION_CHOICE");
        var indicator = singleTranslatingIndicator();
        assertThat(indicator.keyboard()).isEqualTo(KeyboardKind.NONE);
        assertNoRemovalMessage();
        assertThat(botTester.replyKeyboardVisible()).isTrue();
        assertThat(botTester.replyKeyboardButtons()).contains(Buttons.FINISH_LESSON);
        assertThat(botTester.liveInlineMenuIds()).doesNotContain(indicator.messageId());
        assertTranslatingIndicatorRemoved();
    }

    @Test
    void finishLessonCommandShouldNotShowTranslationIndicator() {
        registerAndAddStudent(АННА);
        startLessonFor(АННА);
        botTester.reset();

        botTester.command("/finishlesson");

        assertThat(botTester.chatState()).isEqualTo("STUDENT_OPTIONS");
        assertThat(botTester.rows("lesson").get(0).get("status")).isEqualTo("ENDED");
        assertThat(translatingIndicators()).isEmpty();
    }

    @Test
    void finishLessonButtonShouldNotShowTranslationIndicator() {
        registerAndAddStudent(АННА);
        startLessonFor(АННА);
        botTester.reset();

        botTester.button(Buttons.FINISH_LESSON);

        assertThat(botTester.chatState()).isEqualTo("STUDENT_OPTIONS");
        assertThat(translatingIndicators()).isEmpty();
        assertThat(botTester.messages().stream()
                .filter(message -> REPLY_KEYBOARD_REMOVE_TEXT.equals(message.text()))).hasSize(1);
    }

    @Test
    void manualTranslationFlowShouldNotShowTranslationIndicator() {
        registerAndAddStudent(АННА);
        startLessonFor(АННА);
        stubWord("apple", PartOfSpeech.NOUN, List.of("яблоко"));
        botTester.text("apple");
        var choiceId = botTester.liveInlineMenuId();
        assertThat(choiceId).isNotNull();
        botTester.reset();

        botTester.callback(choiceId, "translation:own");

        assertThat(botTester.chatState()).isEqualTo("AWAITING_MANUAL_TRANSLATION");
        assertThat(translatingIndicators()).isEmpty();

        botTester.reset();
        botTester.text("яблоко");

        assertThat(botTester.chatState()).isEqualTo("IN_LESSON");
        assertThat(translatingIndicators()).isEmpty();
        assertThat(botTester.count("word_info")).isEqualTo(1);
    }

    @Test
    void translationChoiceCallbacksShouldNotShowTranslationIndicator() {
        registerAndAddStudent(АННА);
        startLessonFor(АННА);
        stubWord("apple", PartOfSpeech.NOUN, List.of("яблоко"));
        botTester.text("apple");
        var choiceId = botTester.liveInlineMenuId();
        assertThat(choiceId).isNotNull();
        botTester.reset();

        botTester.callback(choiceId, "poschange");

        assertThat(botTester.chatState()).isEqualTo("AWAITING_POS");
        assertThat(translatingIndicators()).isEmpty();

        var posMenuId = botTester.liveInlineMenuId();
        assertThat(posMenuId).isNotNull();
        when(wordTranslator.translate(any())).thenReturn(List.of("яблоко"));
        botTester.reset();
        botTester.callback(posMenuId, "pos:noun");
        assertThat(botTester.chatState()).isEqualTo("AWAITING_TRANSLATION_CHOICE");
        assertThat(translatingIndicators()).hasSize(1);

        botTester.reset();
        botTester.callback(posMenuId, "translation:0");

        assertThat(botTester.chatState()).isEqualTo("IN_LESSON");
        assertThat(translatingIndicators()).isEmpty();
    }

    @Test
    void dedupCallbacksShouldNotShowTranslationIndicator() {
        registerAndAddStudent(АННА);
        startLessonFor(АННА);
        stubWord("apple", PartOfSpeech.NOUN, List.of("яблоко"));
        botTester.text("apple");
        botTester.callback("translation:0");
        botTester.text("apple");
        botTester.callback("translation:0");
        assertThat(botTester.chatState()).isEqualTo("AWAITING_DEDUP");
        botTester.reset();

        botTester.callback("dedup:skip");

        assertThat(botTester.chatState()).isEqualTo("IN_LESSON");
        assertThat(translatingIndicators()).isEmpty();

        botTester.text("apple");
        botTester.callback("translation:0");
        assertThat(botTester.chatState()).isEqualTo("AWAITING_DEDUP");
        botTester.reset();

        botTester.callback("dedup:update");

        assertThat(botTester.chatState()).isEqualTo("IN_LESSON");
        assertThat(translatingIndicators()).isEmpty();
    }

    @Test
    void thematicTopicInputShouldNotShowTranslationIndicator() {
        registerAndAddStudent(АННА);
        botTester.command("/list");
        botTester.callback("student:" + jdbcStudentId(АННА));
        botTester.callback("action:exercise");
        botTester.callback("exercise:fillintheblank");
        botTester.callback("topic:present-simple");
        assertThat(botTester.chatState()).isEqualTo("AWAITING_EXERCISE_THEMATIC_TOPIC");
        botTester.reset();

        botTester.text("Travel");

        assertThat(botTester.chatState()).isEqualTo("AWAITING_EXERCISE_WORD_SELECTION");
        assertThat(translatingIndicators()).isEmpty();
        assertThat(botTester.messages()).noneMatch(message -> Messages.TRANSLATING_WORD.equals(message.text()));
    }

    // ------------------------------------------------------------------ helpers

    private void register() {
        botTester.command("/register");
        botTester.text(УЧИТЕЛЬ);
    }

    private String registerAndAddStudent(String name) {
        register();
        botTester.button(Buttons.NEW_STUDENT);
        botTester.text(name);
        botTester.callback("level:B1");
        return jdbcStudentId(name);
    }

    private void startLessonFor(String name) {
        botTester.command("/list");
        botTester.callback("student:" + jdbcStudentId(name));
        botTester.callback("action:startlesson");
        assertThat(botTester.chatState()).isEqualTo("IN_LESSON");
    }

    private void stubWord(String word, PartOfSpeech pos, List<String> translations) {
        when(wordTranslator.suggestPosAndTranslations(word))
                .thenReturn(new WordPosTranslations(pos, translations));
    }

    private String jdbcStudentId(String name) {
        return jdbcTemplate.queryForObject("SELECT id FROM student WHERE name = ?", UUID.class, name).toString();
    }

    private void assertNoRemovalMessage() {
        assertThat(botTester.messages().stream()
                .filter(message -> REPLY_KEYBOARD_REMOVE_TEXT.equals(message.text())))
                .as("служебное сообщение снятия reply-клавиатуры не должно отправляться")
                .isEmpty();
    }

    private int callIndexOfSend(int messageId) {
        var calls = botTester.calls();
        for (var i = 0; i < calls.size(); i++) {
            if (calls.get(i) instanceof BotCall.SentMessage sent && sent.messageId() == messageId) {
                return i;
            }
        }
        throw new AssertionError("No send call for messageId " + messageId + " in " + calls);
    }

    private static Logger botLogger() {
        return (Logger) LoggerFactory.getLogger(EnglishTutorBot.class);
    }
}
