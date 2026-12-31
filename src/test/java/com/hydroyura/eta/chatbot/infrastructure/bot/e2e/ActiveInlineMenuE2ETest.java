package com.hydroyura.eta.chatbot.infrastructure.bot.e2e;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.hydroyura.eta.chatbot.application.notification.BotNotifier;
import com.hydroyura.eta.chatbot.infrastructure.bot.EnglishTutorBot;
import com.hydroyura.eta.chatbot.view.Buttons;
import com.hydroyura.eta.chatbot.view.Messages;
import com.hydroyura.eta.dictionary.api.dictionary.AddWordCommand;
import com.hydroyura.eta.dictionary.api.dictionary.AddWordToDictionary;
import com.hydroyura.eta.dictionary.api.word.PartOfSpeech;
import com.hydroyura.eta.dictionary.api.word.WordPosTranslations;
import com.hydroyura.eta.exercise.ExerciseLlmFixtures;
import com.hydroyura.eta.exercise.api.exercise.ExerciseGenerationException;
import com.hydroyura.eta.exercise.application.port.LlmCompletion;
import com.hydroyura.eta.exercise.application.port.LlmRequest;
import com.hydroyura.eta.student.api.student.CefrLevel;
import com.hydroyura.eta.student.api.student.StudentId;
import com.hydroyura.eta.student.api.student.StudentQuery;
import com.hydroyura.eta.teacher.api.teacher.CreateStudentWithDictionary;
import com.hydroyura.eta.teacher.api.teacher.CreateStudentWithDictionaryCommand;
import com.hydroyura.eta.teacher.api.teacher.FindTeacher;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.telegram.telegrambots.meta.api.methods.send.SendDocument;
import org.telegram.telegrambots.meta.api.methods.updatingmessages.DeleteMessage;
import org.telegram.telegrambots.meta.exceptions.TelegramApiException;

import static com.hydroyura.eta.chatbot.view.Messages.STUDENT_DELETE_LESSON_ACTIVE;
import static com.hydroyura.eta.chatbot.view.Messages.SUPPORT_MESSAGE_VALIDATION_FAILED;
import static com.hydroyura.eta.chatbot.view.Messages.USE_BUTTONS_BELOW;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * E2E-сценарии active-inline-menu (issues #131/#135/#139): инвариант «не более одного активного
 * inline-меню», замена экрана, редактирование на месте, информационные ответы, fail-soft удаления,
 * персистентность и F1-ответы об ошибках (test-plan TP-39…TP-73, кроме TP-72 — он в
 * {@link OutgoingCallsRecorderTest}).
 */
class ActiveInlineMenuE2ETest extends BotE2eTestBase {

    private static final String АННА = "Анна";

    private static final String УЧИТЕЛЬ = "Иван";

    private static final String NEW_PROMPT =
            "🔍 Поиск по темам\n\nВведите фрагмент названия грамматической темы (например, present). "
                    + "Поиск выполняется по всем темам каталога.";

    private static final String NEW_BACK = "🔙 Назад к списку тем";

    @Autowired
    private FindTeacher findTeacher;

    @Autowired
    private CreateStudentWithDictionary createStudentWithDictionary;

    @Autowired
    private StudentQuery studentQuery;

    @Autowired
    private AddWordToDictionary addWordToDictionary;

    @Autowired
    private BotNotifier botNotifier;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private String seededStudentId;

    private String seededWordInfoId;

    private ListAppender<ILoggingEvent> appender;

    @BeforeEach
    void attachBotLog() {
        appender = new ListAppender<>();
        appender.start();
        botLogger().addAppender(appender);
    }

    @AfterEach
    void detachAndVerifyNoDuplicateDeletes() {
        botLogger().detachAppender(appender);
        if (botTester != null) {
            assertThat(botTester.deletes())
                    .extracting(BotCall.DeletedMessage::messageId)
                    .doesNotHaveDuplicates();
        }
    }

    // ------------------------------------------------------------------ #131

    @Test
    void repeatedListShouldKeepSingleInlineMenuAndDeletePrevious() {
        registerAndAddStudent(АННА);
        botTester.reset();

        botTester.command("/list");
        int firstListId = botTester.lastMessageId();
        assertThat(botTester.chatState()).isEqualTo("STUDENTS_LIST");
        assertThat(botTester.liveInlineMenuId()).isEqualTo(firstListId);

        botTester.reset();
        botTester.command("/list");
        int secondListId = botTester.lastMessageId();

        assertThat(botTester.deletes()).extracting(BotCall.DeletedMessage::messageId)
                .containsExactly(firstListId)
                .doesNotContain(secondListId);
        assertThat(callIndexOfDelete(firstListId)).isLessThan(callIndexOfSend(secondListId));
        assertThat(botTester.lastMessage().keyboard()).isEqualTo(KeyboardKind.INLINE);
        assertThat(botTester.liveInlineMenuIds()).containsExactly(secondListId);
        assertThat(botTester.chatContextDecoded()).containsEntry("activeInlineMenuId", secondListId);
    }

    @Test
    void studentSelectionShouldEditTrackedMenuInPlace() {
        String studentId = registerAndAddStudent(АННА);
        botTester.reset();
        botTester.command("/list");
        int listId = botTester.lastMessageId();
        assertThat(botTester.liveInlineMenuId()).isEqualTo(listId);

        botTester.reset();
        botTester.callback("student:" + studentId);

        assertThat(botTester.chatState()).isEqualTo("STUDENT_OPTIONS");
        assertThat(botTester.deletes()).isEmpty();
        var lastEdit = lastEdit();
        assertThat(lastEdit.messageId()).isEqualTo(listId);
        assertThat(flattenLabels(lastEdit.buttons())).contains(Buttons.START_LESSON);
        assertThat(botTester.liveInlineMenuId()).isEqualTo(listId);
        assertThat(botTester.liveInlineMenuIds()).containsExactly(listId);
    }

    @Test
    void startLessonShouldDeleteMenuBeforeReplyKeyboardAndFinishButtonShouldWork() {
        String studentId = registerAndAddStudent(АННА);
        botTester.reset();
        botTester.command("/list");
        botTester.callback("student:" + studentId);
        int optionsId = botTester.liveInlineMenuId();
        assertThat(flattenLabels(lastEdit().buttons())).contains(Buttons.START_LESSON);

        botTester.reset();
        botTester.callback("action:startlesson");

        assertThat(botTester.chatState()).isEqualTo("IN_LESSON");
        assertThat(botTester.deletes()).extracting(BotCall.DeletedMessage::messageId)
                .containsExactly(optionsId);
        var lessonMessage = botTester.lastMessage();
        assertThat(callIndexOfDelete(optionsId)).isLessThan(callIndexOfSend(lessonMessage.messageId()));
        assertThat(lessonMessage.keyboard()).isEqualTo(KeyboardKind.REPLY);
        assertThat(lessonMessage.replyButtons()).contains(Buttons.FINISH_LESSON);
        assertThat(lessonMessage.text()).isEqualTo("▶ Урок начат: Анна\n\n"
                + "Просто отправьте слово — добавим его в словарь.\n🏁 Завершить урок — завершить урок");
        assertThat(botTester.liveInlineMenuId()).isNull();

        botTester.reset();
        botTester.button(Buttons.FINISH_LESSON);

        assertThat(botTester.chatState()).isEqualTo("STUDENT_OPTIONS");
        var summary = botTester.lastMessage();
        assertThat(summary.keyboard()).isEqualTo(KeyboardKind.INLINE);
        assertThat(botTester.liveInlineMenuId()).isEqualTo(summary.messageId());
        assertThat(botTester.liveInlineMenuIds()).containsExactly(summary.messageId());
    }

    @Test
    void startWithoutActiveLessonShouldDeleteStudentsList() {
        registerAndAddStudent(АННА);
        botTester.reset();
        botTester.command("/list");
        int listId = botTester.lastMessageId();

        botTester.reset();
        botTester.command("/start");

        assertThat(botTester.chatState()).isEqualTo("ACTIVE");
        var serviceId = botTester.messages().stream()
                .filter(message -> "...".equals(message.text()))
                .findFirst().orElseThrow().messageId();
        assertThat(botTester.deletes()).extracting(BotCall.DeletedMessage::messageId)
                .containsExactly(listId, serviceId);
        assertThat(callIndexOfDelete(listId)).isLessThan(callIndexOfSendText("..."));
        assertThat(botTester.lastMessage().keyboard()).isEqualTo(KeyboardKind.INLINE);
        assertThat(botTester.lastMessage().text()).contains("Главное меню");
        assertThat(botTester.liveInlineMenuId()).isEqualTo(botTester.lastMessageId());
        assertThat(botTester.chatContextDecoded()).containsEntry("activeInlineMenuId", botTester.lastMessageId());
    }

    @Test
    void startAndHelpWithActiveLessonShouldKeepSingleMenu() {
        registerAndAddStudent(АННА);
        startLessonFor(АННА);
        botTester.reset();

        botTester.command("/start");
        int menu1 = botTester.lastMessageId();
        assertThat(botTester.chatState()).isEqualTo("ACTIVE");
        assertThat(botTester.lastMessage().keyboard()).isEqualTo(KeyboardKind.INLINE);
        assertThat(botTester.lastMessage().text()).contains("Главное меню", "▶ Идёт урок: " + АННА);
        assertThat(flattenLabels(botTester.lastMessage().inlineButtons()))
                .contains(Buttons.RESUME_LESSON_FOR.formatted(АННА), Buttons.FINISH_LESSON_FOR.formatted(АННА));
        assertThat(botTester.liveInlineMenuId()).isEqualTo(menu1);

        botTester.reset();
        botTester.command("/help");
        int menu2 = botTester.lastMessageId();
        assertThat(botTester.chatState()).isEqualTo("ACTIVE");
        assertThat(botTester.deletes()).extracting(BotCall.DeletedMessage::messageId).containsExactly(menu1);
        assertThat(botTester.liveInlineMenuId()).isEqualTo(menu2);

        botTester.reset();
        botTester.command("/start");
        int menu3 = botTester.lastMessageId();
        assertThat(botTester.deletes()).extracting(BotCall.DeletedMessage::messageId).containsExactly(menu2);
        assertThat(botTester.liveInlineMenuId()).isEqualTo(menu3);

        botTester.reset();
        botTester.command("/list");
        int listId = botTester.lastMessageId();
        assertThat(botTester.chatState()).isEqualTo("STUDENTS_LIST");
        assertThat(botTester.deletes()).extracting(BotCall.DeletedMessage::messageId).contains(menu3);
        assertThat(botTester.liveInlineMenuId()).isEqualTo(listId);

        botTester.reset();
        botTester.command("/start");
        int menu4 = botTester.lastMessageId();
        assertThat(botTester.chatState()).isEqualTo("ACTIVE");
        assertThat(botTester.deletes()).extracting(BotCall.DeletedMessage::messageId).contains(listId);
        assertThat(botTester.lastMessage().inlineButtons().stream().flatMap(List::stream).map(BotButton::label))
                .contains(Buttons.RESUME_LESSON_FOR.formatted(АННА), Buttons.FINISH_LESSON_FOR.formatted(АННА));
        assertThat(botTester.liveInlineMenuId()).isEqualTo(menu4);
    }

    @Test
    void accountFromMenuWithActiveLessonShouldDeleteMenuAndBackDeletesOnce() {
        registerAndAddStudent(АННА);
        startLessonFor(АННА);
        botTester.reset();
        botTester.command("/start");
        int mainMenuId = botTester.lastMessageId();
        assertThat(botTester.liveInlineMenuId()).isEqualTo(mainMenuId);

        botTester.reset();
        botTester.command("/account");
        int accountId = botTester.lastMessageId();

        assertThat(botTester.chatState()).isEqualTo("ACCOUNT");
        assertThat(botTester.lastMessage().keyboard()).isEqualTo(KeyboardKind.INLINE);
        assertThat(botTester.lastMessage().text()).contains("Личный кабинет");
        assertThat(botTester.liveInlineMenuId()).isEqualTo(accountId);
        assertThat(callIndexOfDelete(mainMenuId)).isLessThan(callIndexOfSendText("..."));
        assertThat(callIndexOfSendText("...")).isLessThan(callIndexOfSend(accountId));

        botTester.reset();
        botTester.callback(accountId, "account:back");

        assertThat(botTester.chatState()).isEqualTo("ACTIVE");
        assertThat(botTester.deletes()).extracting(BotCall.DeletedMessage::messageId)
                .filteredOn(id -> id == accountId)
                .hasSize(1);
        var menu = botTester.lastMessage();
        assertThat(menu.keyboard()).isEqualTo(KeyboardKind.INLINE);
        assertThat(menu.text()).contains("Главное меню", "▶ Идёт урок: " + АННА);
        assertThat(flattenLabels(menu.inlineButtons()))
                .contains(Buttons.RESUME_LESSON_FOR.formatted(АННА), Buttons.FINISH_LESSON_FOR.formatted(АННА));
        assertThat(botTester.liveInlineMenuId()).isEqualTo(menu.messageId());
    }

    @Test
    void accountFromMenuWithoutActiveLessonShouldDeleteMainMenuAndBackDeletesOnce() {
        register();
        int mainMenuId = botTester.lastMessageId();
        assertThat(botTester.lastMessage().keyboard()).isEqualTo(KeyboardKind.INLINE);
        assertThat(botTester.liveInlineMenuId()).isEqualTo(mainMenuId);
        botTester.reset();

        botTester.command("/account");
        int accountId = botTester.lastMessageId();

        assertThat(botTester.chatState()).isEqualTo("ACCOUNT");
        var serviceId = botTester.messages().stream()
                .filter(message -> "...".equals(message.text()))
                .findFirst().orElseThrow().messageId();
        assertThat(botTester.deletes()).extracting(BotCall.DeletedMessage::messageId)
                .containsExactly(mainMenuId, serviceId)
                .doesNotContain(accountId);
        assertThat(callIndexOfDelete(mainMenuId)).isLessThan(callIndexOfSendText("..."));
        assertThat(callIndexOfSendText("...")).isLessThan(callIndexOfSend(accountId));
        assertThat(accountId).isNotEqualTo(mainMenuId);
        assertThat(botTester.liveInlineMenuId()).isEqualTo(accountId);

        botTester.reset();
        botTester.callback(accountId, "account:back");

        assertThat(botTester.chatState()).isEqualTo("ACTIVE");
        assertThat(botTester.deletes()).extracting(BotCall.DeletedMessage::messageId)
                .filteredOn(id -> id == accountId)
                .hasSize(1);
        var menu = botTester.lastMessage();
        assertThat(menu.keyboard()).isEqualTo(KeyboardKind.INLINE);
        assertThat(menu.text()).isEqualTo("🏠 Главное меню:");
        assertThat(flattenCallbacks(menu.inlineButtons()))
                .containsExactly("mainmenu:list", "mainmenu:new", "mainmenu:find", "mainmenu:account");
        assertThat(botTester.liveInlineMenuIds()).containsExactly(menu.messageId());
        assertThat(botTester.chatContextDecoded()).containsEntry("activeInlineMenuId", menu.messageId());
    }

    // ------------------------------------------------------------------ #135

    @Test
    void suggestedTranslationShouldDeleteChoiceScreenAndDeliverReplyKeyboard() {
        registerAndAddStudent(АННА);
        startLessonFor(АННА);
        stubWord("apple", PartOfSpeech.NOUN, List.of("яблоко", "плод"));
        botTester.reset();

        botTester.text("apple");
        assertThat(botTester.chatState()).isEqualTo("AWAITING_TRANSLATION_CHOICE");
        int choiceId = botTester.lastMessageId();
        assertThat(botTester.liveInlineMenuId()).isEqualTo(choiceId);
        assertThat(flattenCallbacks(botTester.lastMessage().inlineButtons()))
                .contains("translation:0", "translation:own", "poschange");

        botTester.reset();
        botTester.callback("translation:0");

        assertThat(botTester.chatState()).isEqualTo("IN_LESSON");
        assertThat(botTester.deletes()).extracting(BotCall.DeletedMessage::messageId).containsExactly(choiceId);
        assertThat(botTester.liveInlineMenuId()).isNull();
        var added = botTester.lastMessage();
        assertThat(added.keyboard()).isEqualTo(KeyboardKind.REPLY);
        assertThat(added.replyButtons()).contains(Buttons.FINISH_LESSON);
        assertThat(added.text()).contains("✅ Слово 'apple'", "Существительное", "Переводы: яблоко\n",
                "Отправьте следующее слово.", "🏁 Завершить урок — завершить урок").doesNotContain("плод");
        assertThat(botTester.count("word_info")).isEqualTo(1);
    }

    @Test
    void ownTranslationShouldEditWithoutKeyboardAndLeaveNoInlineMenu() {
        registerAndAddStudent(АННА);
        startLessonFor(АННА);
        stubWord("building", PartOfSpeech.NOUN, List.of("строение"));
        botTester.reset();

        botTester.text("building");
        int choiceId = botTester.lastMessageId();
        botTester.reset();
        botTester.callback("translation:own");

        assertThat(botTester.chatState()).isEqualTo("AWAITING_MANUAL_TRANSLATION");
        assertThat(botTester.deletes()).isEmpty();
        var edit = lastEdit();
        assertThat(edit.messageId()).isEqualTo(choiceId);
        assertThat(edit.buttons().stream().flatMap(List::stream)).isEmpty();
        assertThat(botTester.liveInlineMenuId()).isNull();

        botTester.reset();
        botTester.text("здание, дом");

        assertThat(botTester.chatState()).isEqualTo("IN_LESSON");
        assertThat(botTester.liveInlineMenuId()).isNull();
        assertThat(botTester.liveInlineMenuIds()).isEmpty();
        var added = botTester.lastMessage();
        assertThat(added.keyboard()).isEqualTo(KeyboardKind.REPLY);
        assertThat(added.replyButtons()).contains(Buttons.FINISH_LESSON);
        assertThat(added.text()).contains("building", "Существительное", "Переводы: здание, дом\n",
                "Отправьте следующее слово").doesNotContain("строение");
        assertThat(botTester.count("word_info")).isEqualTo(1);
        var translations = jdbcTemplate.queryForList(
                "SELECT translation, position FROM word_info_translation ORDER BY position");
        assertThat(translations).extracting(row -> row.get("translation")).containsExactly("здание", "дом");
        assertThat(translations).extracting(row -> ((Number) row.get("position")).intValue()).containsExactly(0, 1);
    }

    @Test
    void duplicateWordShouldDeleteChoiceAndDedupScreens() {
        registerAndAddStudent(АННА);
        startLessonFor(АННА);
        stubWord("house", PartOfSpeech.NOUN, List.of("дом"));
        botTester.text("house");
        botTester.callback("translation:0");
        assertThat(botTester.chatState()).isEqualTo("IN_LESSON");

        stubWord("House", PartOfSpeech.NOUN, List.of("жилище"));
        botTester.reset();
        botTester.text("House");
        int choiceId = botTester.lastMessageId();
        assertThat(botTester.chatState()).isEqualTo("AWAITING_TRANSLATION_CHOICE");

        botTester.reset();
        botTester.callback("translation:0");
        int dedupId = botTester.lastMessageId();
        assertThat(botTester.chatState()).isEqualTo("AWAITING_DEDUP");
        assertThat(botTester.deletes()).extracting(BotCall.DeletedMessage::messageId).containsExactly(choiceId);
        var dedup = botTester.lastMessage();
        assertThat(dedup.text()).contains("уже есть в словаре", "Обновить переводы или пропустить?");
        assertThat(botTester.liveInlineMenuId()).isEqualTo(dedupId);
        assertThat(dedup.inlineButtons().stream().flatMap(List::stream)).containsExactly(
                new BotButton(Buttons.UPDATE_TRANSLATIONS, "dedup:update"),
                new BotButton(Buttons.SKIP_DEDUP, "dedup:skip"));
        assertThat(botTester.count("word_info")).isEqualTo(1);

        botTester.reset();
        botTester.callback("dedup:update");
        assertThat(botTester.chatState()).isEqualTo("IN_LESSON");
        assertThat(botTester.deletes()).extracting(BotCall.DeletedMessage::messageId).containsExactly(dedupId);
        assertThat(botTester.liveInlineMenuId()).isNull();
        assertThat(botTester.lastMessage().keyboard()).isEqualTo(KeyboardKind.REPLY);
        assertThat(botTester.lastMessage().replyButtons()).contains(Buttons.FINISH_LESSON);

        // подкейс dedup:skip
        botTester.reset();
        botTester.text("house");
        int secondChoiceId = botTester.lastMessageId();
        botTester.callback("translation:0");
        int secondDedupId = botTester.lastMessageId();
        assertThat(botTester.chatState()).isEqualTo("AWAITING_DEDUP");
        botTester.reset();
        botTester.callback("dedup:skip");
        assertThat(botTester.chatState()).isEqualTo("IN_LESSON");
        assertThat(botTester.deletes()).extracting(BotCall.DeletedMessage::messageId).containsExactly(secondDedupId);
        assertThat(botTester.liveInlineMenuId()).isNull();
        assertThat(botTester.lastMessage().keyboard()).isEqualTo(KeyboardKind.REPLY);
        assertThat(secondChoiceId).isNotZero();
        assertThat(botTester.liveInlineMenuIds()).isEmpty();
    }

    @Test
    void cancelFromTranslationChoiceShouldDeleteChoiceScreen() {
        registerAndAddStudent(АННА);
        startLessonFor(АННА);
        var activeLesson = botTester.rows("lesson");
        assertThat(activeLesson).hasSize(1);
        botTester.command("/cancel");
        assertThat(botTester.lastMessage().text()).isEqualTo(Messages.NOTHING_TO_CANCEL);
        assertThat(botTester.chatState()).isEqualTo("IN_LESSON");
        assertThat(botTester.rows("lesson")).isEqualTo(activeLesson);
        assertThat(botTester.replyKeyboardVisible()).isTrue();

        stubWord("house", PartOfSpeech.NOUN, List.of("дом"));
        botTester.reset();
        botTester.text("house");
        int choiceId = botTester.lastMessageId();

        botTester.reset();
        botTester.command("/cancel");

        assertThat(botTester.chatState()).isEqualTo("IN_LESSON");
        assertThat(botTester.deletes()).extracting(BotCall.DeletedMessage::messageId).containsExactly(choiceId);
        assertThat(botTester.liveInlineMenuId()).isNull();
        var reply = botTester.lastMessage();
        assertThat(reply.keyboard()).isEqualTo(KeyboardKind.REPLY);
        assertThat(reply.replyButtons()).contains(Buttons.FINISH_LESSON);
        assertThat(reply.text()).isEqualTo(Messages.CANCELLED + "\n\n" + Messages.LESSON_INSTRUCTION);
    }

    @Test
    void posChangeShouldEditMenuInPlace() {
        registerAndAddStudent(АННА);
        startLessonFor(АННА);
        stubWord("apple", PartOfSpeech.NOUN, List.of("яблоко"));
        botTester.reset();
        botTester.text("apple");
        int choiceId = botTester.lastMessageId();

        botTester.reset();
        botTester.callback("poschange");

        assertThat(botTester.chatState()).isEqualTo("AWAITING_POS");
        assertThat(botTester.deletes()).isEmpty();
        var edit = lastEdit();
        assertThat(edit.messageId()).isEqualTo(choiceId);
        assertThat(flattenLabels(edit.buttons()))
                .containsExactly(Buttons.NOUN, Buttons.VERB, Buttons.ADJECTIVE, Buttons.EXPRESSION);
        assertThat(botTester.liveInlineMenuId()).isEqualTo(choiceId);
        assertThat(botTester.liveInlineMenuIds()).containsExactly(choiceId);
    }

    @Test
    void wordTranslationShouldKeepSingleInlineMenuAndRemoveIndicator() {
        registerAndAddStudent(АННА);
        startLessonFor(АННА);
        stubWord("apple", PartOfSpeech.NOUN, List.of("яблоко", "плод"));
        botTester.reset();

        botTester.text("apple");

        assertThat(botTester.chatState()).isEqualTo("AWAITING_TRANSLATION_CHOICE");
        var indicator = singleTranslatingIndicator();
        var confirmation = botTester.lastMessage();
        assertThat(confirmation.keyboard()).isEqualTo(KeyboardKind.INLINE);
        assertThat(botTester.liveInlineMenuIds()).containsExactly(confirmation.messageId());
        assertThat(botTester.liveInlineMenuIds()).doesNotContain(indicator.messageId());
        assertThat(botTester.chatContextDecoded()).containsEntry("activeInlineMenuId", confirmation.messageId());
        assertTranslatingIndicatorRemoved();

        botTester.reset();
        botTester.callback(confirmation.messageId(), "translation:0");

        assertThat(botTester.chatState()).isEqualTo("IN_LESSON");
        assertThat(botTester.deletes()).extracting(BotCall.DeletedMessage::messageId)
                .containsExactly(confirmation.messageId());
        assertThat(botTester.liveInlineMenuId()).isNull();
        assertThat(botTester.chatContextDecoded()).doesNotContainKey("activeInlineMenuId");
        assertThat(translatingIndicators()).isEmpty();
    }

    @Test
    void posCallbackShouldEditTrackedMenuInPlaceAndRemoveIndicator() {
        registerAndAddStudent(АННА);
        startLessonFor(АННА);
        when(wordTranslator.suggestPosAndTranslations("apple"))
                .thenReturn(new WordPosTranslations(null, List.of()));
        botTester.text("apple");
        assertThat(botTester.chatState()).isEqualTo("AWAITING_POS");
        var posMenuId = botTester.liveInlineMenuId();
        assertThat(posMenuId).isNotNull();
        assertThat(botTester.chatContextDecoded()).containsEntry("activeInlineMenuId", posMenuId);

        when(wordTranslator.translate(any())).thenReturn(List.of("яблоко", "плод"));
        botTester.reset();

        botTester.callback(posMenuId, "pos:noun");

        assertThat(botTester.chatState()).isEqualTo("AWAITING_TRANSLATION_CHOICE");
        var indicator = singleTranslatingIndicator();
        assertThat(botTester.liveInlineMenuIds()).containsExactly(posMenuId);
        assertThat(botTester.liveInlineMenuId()).isEqualTo(posMenuId);
        assertThat(botTester.liveInlineMenuIds()).doesNotContain(indicator.messageId());
        assertThat(botTester.chatContextDecoded()).containsEntry("activeInlineMenuId", posMenuId);
        assertThat(lastEdit().messageId()).isEqualTo(posMenuId);
        assertThat(botTester.deletes()).extracting(BotCall.DeletedMessage::messageId)
                .containsExactly(indicator.messageId());
        assertTranslatingIndicatorRemoved();
    }

    // ------------------------------------------------------------------ #139

    @Test
    void approveReviewShouldDeleteReviewBeforeDocuments() {
        when(exerciseLlmClient.complete(any(LlmRequest.class)))
                .thenReturn(draft("I ___ (eat) an apple.", "eat"));
        reachReview();
        int reviewId = botTester.lastMessageId();
        assertThat(botTester.liveInlineMenuId()).isEqualTo(reviewId);
        assertThat(flattenCallbacks(botTester.lastMessage().inlineButtons()))
                .contains("exreview:approve", "exreview:remark");

        botTester.reset();
        botTester.callback("exreview:approve");

        assertThat(botTester.chatState()).isEqualTo("STUDENT_OPTIONS");
        assertThat(botTester.documents()).hasSize(2);
        assertThat(botTester.deletes()).extracting(BotCall.DeletedMessage::messageId).contains(reviewId);
        assertThat(callIndexOfDelete(reviewId)).isLessThan(callIndexOfFirstDocument());
        var published = botTester.lastMessage();
        assertThat(published.keyboard()).isEqualTo(KeyboardKind.INLINE);
        assertThat(published.text()).contains("Упражнение опубликовано");
        assertThat(flattenLabels(published.inlineButtons())).contains(Buttons.START_LESSON);
        assertThat(botTester.liveInlineMenuId()).isEqualTo(published.messageId());
        assertThat(botTester.chatContextDecoded()).containsEntry("activeInlineMenuId", published.messageId());
        assertThat(botTester.messages()).noneMatch(message -> Messages.UNEXPECTED_ERROR.equals(message.text()));
    }

    @Test
    void remarkShouldDeleteReviewAndNewReviewBeSingleMenu() {
        when(exerciseLlmClient.complete(any(LlmRequest.class)))
                .thenReturn(draft("I ___ (eat) an apple.", "eat"));
        reachReview();
        int reviewId = botTester.lastMessageId();

        botTester.reset();
        botTester.callback("exreview:remark");

        assertThat(botTester.chatState()).isEqualTo("AWAITING_EXERCISE_REMARK");
        assertThat(botTester.deletes()).extracting(BotCall.DeletedMessage::messageId).containsExactly(reviewId);
        assertThat(botTester.lastMessage().text()).isEqualTo(Messages.EXERCISE_REMARK_PROMPT);
        assertThat(botTester.lastMessage().keyboard()).isEqualTo(KeyboardKind.NONE);
        assertThat(botTester.liveInlineMenuId()).isNull();

        when(exerciseLlmClient.complete(any(LlmRequest.class)))
                .thenReturn(draft("I ___ (eat) a pear.", "eat"));
        botTester.reset();
        botTester.text("сделай проще");

        assertThat(botTester.chatState()).isEqualTo("EXERCISE_REVIEW");
        var newReview = botTester.lastMessage();
        assertThat(newReview.keyboard()).isEqualTo(KeyboardKind.INLINE);
        assertThat(newReview.text()).contains("I ___ (eat) a pear.");
        assertThat(botTester.liveInlineMenuId()).isEqualTo(newReview.messageId());
        assertThat(botTester.liveInlineMenuIds()).containsExactly(newReview.messageId());
        assertThat(botTester.deletes()).isEmpty();
    }

    @Test
    void cancelReviewShouldDeleteReviewAndShowStudentOptions() {
        when(exerciseLlmClient.complete(any(LlmRequest.class)))
                .thenReturn(draft("I ___ (eat) an apple.", "eat"));
        reachReview();
        int reviewId = botTester.lastMessageId();

        botTester.reset();
        botTester.command("/cancel");

        assertThat(botTester.chatState()).isEqualTo("STUDENT_OPTIONS");
        assertThat(botTester.deletes()).extracting(BotCall.DeletedMessage::messageId).containsExactly(reviewId);
        var options = botTester.lastMessage();
        assertThat(options.keyboard()).isEqualTo(KeyboardKind.INLINE);
        assertThat(flattenLabels(options.inlineButtons())).contains(Buttons.START_LESSON, Buttons.EXERCISE);
        assertThat(botTester.liveInlineMenuId()).isEqualTo(options.messageId());
        assertThat(botTester.liveInlineMenuIds()).containsExactly(options.messageId());
    }

    @Test
    void longReviewApproveShouldDeleteOnlyKeyboardMessage() {
        when(exerciseLlmClient.complete(any(LlmRequest.class)))
                .thenReturn(longDraft());
        reachReview();

        var reviewPartIds = new ArrayList<Integer>();
        for (var message : botTester.messages()) {
            if (message.text() != null && message.text().contains("✅ Ответ:")) {
                reviewPartIds.add(message.messageId());
            }
        }
        assertThat(reviewPartIds).hasSizeGreaterThanOrEqualTo(2);
        int keyboardMessageId = botTester.lastMessageId();
        assertThat(reviewPartIds.get(reviewPartIds.size() - 1)).isEqualTo(keyboardMessageId);
        assertThat(botTester.lastMessage().keyboard()).isEqualTo(KeyboardKind.INLINE);
        assertThat(botTester.liveInlineMenuId()).isEqualTo(keyboardMessageId);

        botTester.reset();
        botTester.callback("exreview:approve");

        assertThat(botTester.deletes()).extracting(BotCall.DeletedMessage::messageId)
                .containsExactly(keyboardMessageId);
        reviewPartIds.stream()
                .filter(id -> id != keyboardMessageId)
                .forEach(id -> assertThat(botTester.deletes())
                        .extracting(BotCall.DeletedMessage::messageId).doesNotContain(id));
        assertThat(callIndexOfDelete(keyboardMessageId)).isLessThan(callIndexOfFirstDocument());
        assertThat(botTester.deletes()).hasSize(1);
        assertThat(botTester.liveInlineMenuId()).isEqualTo(botTester.lastMessageId());
    }

    @Test
    void staleApproveAfterCancelShouldBeInformational() throws Exception {
        when(exerciseLlmClient.complete(any(LlmRequest.class)))
                .thenReturn(draft("I ___ (eat) an apple.", "eat"));
        reachReview();
        int reviewId = botTester.lastMessageId();

        doThrow(new TelegramApiException("message to delete not found")).when(responseSender)
                .delete(argThat((
                        org.telegram.telegrambots.meta.api.methods.updatingmessages.DeleteMessage delete) -> delete
                                .getMessageId() == reviewId));
        botTester.allowStaleInlineMenus();

        botTester.reset();
        botTester.command("/cancel");

        assertThat(botTester.chatState()).isEqualTo("STUDENT_OPTIONS");
        assertThat(botTester.lastMessage().keyboard()).isEqualTo(KeyboardKind.INLINE);
        assertThat(botTester.messages()).noneMatch(message -> Messages.UNEXPECTED_ERROR.equals(message.text()));

        Integer optionsMenuId = botTester.liveInlineMenuId();
        botTester.reset();
        botTester.callback(reviewId, "exreview:approve");

        assertThat(botTester.chatState()).isEqualTo("STUDENT_OPTIONS");
        assertThat(botTester.lastMessage().text()).isEqualTo(Messages.BUTTON_NOT_ACTIVE);
        assertThat(botTester.deletes()).isEmpty();
        assertThat(botTester.liveInlineMenuId()).isEqualTo(optionsMenuId);
        assertThat(botTester.messages()).noneMatch(message -> Messages.UNEXPECTED_ERROR.equals(message.text()));
    }

    // ------------------------------------------------------------------ R8

    @Test
    void informationalTextInStudentOptionsShouldKeepMenu() {
        String studentId = registerAndAddStudent(АННА);
        botTester.reset();
        botTester.command("/list");
        botTester.callback("student:" + studentId);
        Integer optionsMenuId = botTester.liveInlineMenuId();
        assertThat(optionsMenuId).isNotNull();

        botTester.reset();
        botTester.text("произвольный текст");

        assertThat(botTester.lastMessage().text()).isEqualTo(USE_BUTTONS_BELOW);
        assertThat(botTester.deletes()).isEmpty();
        assertThat(botTester.liveInlineMenuId()).isEqualTo(optionsMenuId);
        assertThat(botTester.chatContextDecoded()).containsEntry("activeInlineMenuId", optionsMenuId);
    }

    @Test
    void dictionaryPdfExportShouldKeepMenu() throws TelegramApiException {
        register();
        addStudentViaMainMenu("Пётр", "B1");
        seedDictionaryWords(dictionaryId());
        botTester.reset();

        botTester.command("/list");
        botTester.callback("student:" + jdbcStudentId("Пётр"));
        botTester.callback("action:dictionary");
        assertThat(botTester.chatState()).isEqualTo("STUDENT_DICTIONARY");
        int menuId = botTester.liveInlineMenuId();
        assertThat(menuId).isNotNull();
        assertThat(flattenLabels(lastEdit().buttons())).contains(Buttons.EXPORT_PDF);

        botTester.reset();
        botTester.callback("wdpdf");

        assertThat(botTester.chatState()).isEqualTo("STUDENT_DICTIONARY");
        assertThat(botTester.documents()).hasSize(1);
        assertThat(botTester.messages()).hasSize(1);
        var indicator = botTester.lastMessage();
        assertThat(indicator.text()).isEqualTo("⏳ Формирую PDF словаря…");
        assertThat(indicator.keyboard()).isEqualTo(KeyboardKind.NONE);
        assertThat(indicator.chatId()).isEqualTo(CHAT_ID);
        assertThat(indicator.messageId()).isNotEqualTo(menuId);
        verify(responseSender).send(argThat((SendDocument request) -> CHAT_ID.toString().equals(request.getChatId())));
        assertThat(deletedMessageIds()).containsExactly(indicator.messageId());
        verify(responseSender).delete(argThat((DeleteMessage delete) -> CHAT_ID.toString().equals(delete.getChatId())
                && delete.getMessageId().equals(indicator.messageId())));
        assertThat(botTester.calls()).containsExactly(indicator, botTester.documents().getFirst(),
                botTester.deletes().getFirst());
        assertThat(botTester.liveInlineMenuId()).isEqualTo(menuId);

        botTester.reset();
        botTester.callback("wdpg:next");

        assertThat(botTester.chatState()).isEqualTo("STUDENT_DICTIONARY");
        assertThat(botTester.deletes()).isEmpty();
        assertThat(lastEdit().messageId()).isEqualTo(menuId);
        assertThat(lastEdit().text()).contains("w9");
        assertThat(botTester.liveInlineMenuId()).isEqualTo(menuId);

        botTester.reset();
        botTester.callback("wdback");

        assertThat(botTester.chatState()).isEqualTo("STUDENT_OPTIONS");
        assertThat(botTester.deletes()).isEmpty();
        assertThat(lastEdit().messageId()).isEqualTo(menuId);
        assertThat(lastEdit().text()).isEqualTo("🧑‍🎓 Ученик: Пётр");
        assertThat(botTester.liveInlineMenuId()).isEqualTo(menuId);
    }

    @Test
    void unknownReviewPayloadShouldKeepReviewMenu() {
        when(exerciseLlmClient.complete(any(LlmRequest.class)))
                .thenReturn(draft("I ___ (eat) an apple.", "eat"));
        reachReview();
        int reviewId = botTester.lastMessageId();

        botTester.reset();
        botTester.callback("exreview:bogus");

        assertThat(botTester.chatState()).isEqualTo("EXERCISE_REVIEW");
        assertThat(botTester.lastMessage().text()).isEqualTo(USE_BUTTONS_BELOW);
        assertThat(botTester.deletes()).isEmpty();
        assertThat(botTester.liveInlineMenuId()).isEqualTo(reviewId);
    }

    @Test
    void ratingShouldKeepReviewMenuActiveAndInvariantAfterApproveAndRegeneration() {
        when(exerciseLlmClient.complete(any(LlmRequest.class)))
                .thenReturn(draft("I ___ (eat) an apple.", "eat"));
        reachReview();
        int reviewId = botTester.liveInlineMenuId();
        assertThat(botTester.liveInlineMenuIds()).containsExactly(reviewId);

        botTester.reset();
        botTester.callback("exreview:good");

        assertThat(botTester.chatState()).isEqualTo("EXERCISE_REVIEW");
        assertThat(botTester.deletes()).isEmpty();
        assertThat(botTester.liveInlineMenuId()).isEqualTo(reviewId);
        assertThat(botTester.liveInlineMenuIds()).containsExactly(reviewId);

        botTester.reset();
        botTester.callback("exreview:bad");

        assertThat(botTester.chatState()).isEqualTo("EXERCISE_REVIEW");
        assertThat(botTester.deletes()).isEmpty();
        assertThat(botTester.liveInlineMenuId()).isEqualTo(reviewId);
        assertThat(botTester.liveInlineMenuIds()).containsExactly(reviewId);

        botTester.reset();
        botTester.callback("exreview:remark");

        assertThat(botTester.chatState()).isEqualTo("AWAITING_EXERCISE_REMARK");
        assertThat(botTester.deletes()).extracting(BotCall.DeletedMessage::messageId).containsExactly(reviewId);
        assertThat(botTester.liveInlineMenuIds()).isEmpty();

        when(exerciseLlmClient.complete(any(LlmRequest.class)))
                .thenReturn(draft("I ___ (eat) a pear.", "eat"));
        botTester.reset();
        botTester.text("сделай проще");

        assertThat(botTester.chatState()).isEqualTo("EXERCISE_REVIEW");
        var newReview = botTester.lastMessage();
        assertThat(newReview.keyboard()).isEqualTo(KeyboardKind.INLINE);
        assertThat(botTester.liveInlineMenuIds()).containsExactly(newReview.messageId());

        botTester.reset();
        botTester.callback("exreview:good");
        assertThat(botTester.liveInlineMenuIds()).containsExactly(newReview.messageId());

        botTester.reset();
        botTester.callback("exreview:approve");

        assertThat(botTester.chatState()).isEqualTo("STUDENT_OPTIONS");
        assertThat(botTester.documents()).hasSize(2);
        assertThat(botTester.liveInlineMenuId()).isEqualTo(botTester.lastMessageId());
        assertThat(botTester.liveInlineMenuIds()).containsExactly(botTester.lastMessageId());
    }

    @Test
    void stickerInLessonShouldNotChangeTracking() {
        registerAndAddStudent(АННА);
        startLessonFor(АННА);
        var contextBefore = botTester.chatContext();
        botTester.reset();

        botTester.sticker();

        assertThat(botTester.messages()).hasSize(1);
        assertThat(botTester.lastMessage().text()).isEqualTo(Messages.PLEASE_SEND_TEXT);
        assertThat(botTester.chatState()).isEqualTo("IN_LESSON");
        assertThat(botTester.chatContext()).isEqualTo(contextBefore);
        assertThat(botTester.deletes()).isEmpty();
        assertThat(botTester.liveInlineMenuId()).isNull();
    }

    @Test
    void pushNotificationShouldNotTouchActiveMenu() {
        registerAndAddStudent(АННА);
        botTester.reset();
        botTester.command("/list");
        int menuId = botTester.lastMessageId();
        assertThat(botTester.liveInlineMenuId()).isEqualTo(menuId);

        botTester.reset();
        botNotifier.notify(CHAT_ID, "Ответ поддержки");

        assertThat(botTester.messages()).anyMatch(message -> "Ответ поддержки".equals(message.text())
                && message.keyboard() == KeyboardKind.NONE);
        assertThat(botTester.deletes()).isEmpty();
        assertThat(botTester.liveInlineMenuId()).isEqualTo(menuId);
        assertThat(botTester.chatContextDecoded()).containsEntry("activeInlineMenuId", menuId);
    }

    @Test
    void blockedStudentDeleteWithActiveLessonShouldKeepMenu() {
        registerAndAddStudent(АННА);
        startLessonFor(АННА);
        botTester.command("/start");
        botTester.command("/list");
        botTester.callback("student:" + jdbcStudentId(АННА));
        botTester.callback("action:details");
        assertThat(botTester.chatState()).isEqualTo("STUDENT_DETAILS");
        int detailsMenuId = botTester.liveInlineMenuId();
        assertThat(detailsMenuId).isNotNull();

        botTester.reset();
        botTester.callback("studentdel");

        assertThat(botTester.chatState()).isEqualTo("STUDENT_DETAILS");
        assertThat(botTester.lastMessage().text()).isEqualTo(STUDENT_DELETE_LESSON_ACTIVE);
        assertThat(botTester.deletes()).isEmpty();
        assertThat(botTester.liveInlineMenuId()).isEqualTo(detailsMenuId);
    }

    @Test
    void supportValidationFailureShouldKeepMenu() {
        register();
        botTester.reset();
        botTester.command("/support");
        assertThat(botTester.chatState()).isEqualTo("SUPPORT");
        int supportMenuId = botTester.liveInlineMenuId();
        assertThat(supportMenuId).isNotNull();

        botTester.reset();
        botTester.text("a".repeat(4097));

        assertThat(botTester.chatState()).isEqualTo("SUPPORT");
        assertThat(botTester.lastMessage().text()).isEqualTo(SUPPORT_MESSAGE_VALIDATION_FAILED);
        assertThat(botTester.deletes()).isEmpty();
        assertThat(botTester.liveInlineMenuId()).isEqualTo(supportMenuId);
    }

    // ------------------------------------------------------------------ resilience

    @Test
    void failedDeleteOfActiveMenuShouldStillDeliverNewScreenAndWarn() throws Exception {
        registerAndAddStudent(АННА);
        botTester.reset();
        botTester.command("/list");
        int firstListId = botTester.lastMessageId();

        doThrow(new TelegramApiException("message to delete not found")).when(responseSender)
                .delete(argThat((
                        org.telegram.telegrambots.meta.api.methods.updatingmessages.DeleteMessage delete) -> delete
                                .getMessageId() == firstListId));
        botTester.allowStaleInlineMenus();
        botTester.reset();

        botTester.command("/list");
        int secondListId = botTester.lastMessageId();

        assertThat(botTester.chatState()).isEqualTo("STUDENTS_LIST");
        assertThat(botTester.lastMessage().text()).contains("Ваши ученики");
        verify(responseSender, times(1)).delete(argThat(
                (org.telegram.telegrambots.meta.api.methods.updatingmessages.DeleteMessage delete) -> delete
                        .getMessageId() == firstListId));
        assertThat(botTester.deletes()).isEmpty();
        assertThat(botTester.messages()).noneMatch(message -> Messages.UNEXPECTED_ERROR.equals(message.text()));
        assertThat(botTester.messages()).noneMatch(message -> Messages.CHOOSE_STUDENT.equals(message.text()));
        assertThat(botTester.chatContextDecoded()).containsEntry("activeInlineMenuId", secondListId);
        assertThat(appender.list).anySatisfy(event -> {
            assertThat(event.getLevel()).isEqualTo(Level.WARN);
            assertThat(event.getFormattedMessage()).contains("chatId=777")
                    .contains("failed to delete stale inline message")
                    .contains(String.valueOf(firstListId));
        });
        assertThat(appender.list).noneMatch(event -> event.getLevel() == Level.ERROR);
    }

    @Test
    void failedDeleteOnBackShouldStillDeliverTargetScreen() throws Exception {
        registerAndAddStudent(АННА);
        startLessonFor(АННА);
        botTester.command("/start");
        botTester.command("/account");
        int accountId = botTester.lastMessageId();
        assertThat(botTester.chatState()).isEqualTo("ACCOUNT");

        doThrow(new TelegramApiException("message to delete not found")).when(responseSender)
                .delete(argThat((
                        org.telegram.telegrambots.meta.api.methods.updatingmessages.DeleteMessage delete) -> delete
                                .getMessageId() == accountId));
        botTester.allowStaleInlineMenus();
        botTester.reset();

        botTester.callback(accountId, "account:back");

        assertThat(botTester.chatState()).isEqualTo("ACTIVE");
        var menu = botTester.lastMessage();
        assertThat(menu.keyboard()).isEqualTo(KeyboardKind.INLINE);
        assertThat(menu.text()).contains("Главное меню", "▶ Идёт урок: " + АННА);
        verify(responseSender, times(1)).delete(argThat(
                (org.telegram.telegrambots.meta.api.methods.updatingmessages.DeleteMessage delete) -> delete
                        .getMessageId() == accountId));
        assertThat(botTester.deletes()).extracting(BotCall.DeletedMessage::messageId).doesNotContain(accountId);
        assertThat(botTester.messages()).noneMatch(message -> Messages.UNEXPECTED_ERROR.equals(message.text()));
        assertThat(botTester.messages()).noneMatch(message -> Messages.UNKNOWN_COMMAND.equals(message.text()));
        assertThat(appender.list).anySatisfy(event -> {
            assertThat(event.getLevel()).isEqualTo(Level.WARN);
            assertThat(event.getFormattedMessage()).contains("failed to delete stale inline message")
                    .contains(String.valueOf(accountId));
        });
        assertThat(appender.list).noneMatch(event -> event.getLevel() == Level.ERROR);
    }

    @Test
    void missingMenuIdInDbShouldBeHandledFailSoft() throws Exception {
        registerAndAddStudent(АННА);
        botTester.reset();
        botTester.command("/list");
        assertThat(botTester.liveInlineMenuId()).isNotNull();

        setStoredActiveInlineMenuId(999999);
        clearSession();

        doThrow(new TelegramApiException("message to delete not found")).when(responseSender)
                .delete(argThat((
                        org.telegram.telegrambots.meta.api.methods.updatingmessages.DeleteMessage delete) -> delete
                                .getMessageId() == 999999));
        botTester.allowStaleInlineMenus();
        botTester.reset();

        botTester.command("/list");
        int listId = botTester.lastMessageId();

        assertThat(botTester.chatState()).isEqualTo("STUDENTS_LIST");
        assertThat(botTester.lastMessage().text()).contains("Ваши ученики");
        verify(responseSender, times(1)).delete(argThat(
                (org.telegram.telegrambots.meta.api.methods.updatingmessages.DeleteMessage delete) -> delete
                        .getMessageId() == 999999));
        assertThat(botTester.deletes()).isEmpty();
        assertThat(botTester.messages()).noneMatch(message -> Messages.UNEXPECTED_ERROR.equals(message.text()));
        assertThat(botTester.chatContextDecoded()).containsEntry("activeInlineMenuId", listId);
        assertThat(appender.list).anySatisfy(event -> {
            assertThat(event.getLevel()).isEqualTo(Level.WARN);
            assertThat(event.getFormattedMessage()).contains("failed to delete stale inline message")
                    .contains("999999");
        });
        assertThat(appender.list).noneMatch(event -> event.getLevel() == Level.ERROR);
    }

    // ------------------------------------------------------------------ persistence

    @Test
    void menuTrackingShouldSurviveReloadFromDatabase() {
        registerAndAddStudent(АННА);
        botTester.reset();
        botTester.command("/list");
        int firstListId = botTester.lastMessageId();
        assertThat(botTester.chatContextDecoded()).containsEntry("activeInlineMenuId", firstListId);

        clearSession();
        botTester.reset();
        botTester.command("/list");
        int secondListId = botTester.lastMessageId();

        assertThat(botTester.deletes()).extracting(BotCall.DeletedMessage::messageId).containsExactly(firstListId);
        assertThat(botTester.liveInlineMenuIds()).containsExactly(secondListId);
        assertThat(botTester.chatContextDecoded()).containsEntry("activeInlineMenuId", secondListId);
    }

    @Test
    void cancelFromExerciseTypeShouldDeleteTypeMenu() {
        String studentId = registerAndAddStudent(АННА);
        botTester.reset();
        botTester.command("/list");
        botTester.callback("student:" + studentId);
        botTester.callback("action:exercise");
        assertThat(botTester.chatState()).isEqualTo("AWAITING_EXERCISE_TYPE");
        int typeMenuId = botTester.liveInlineMenuId();
        assertThat(typeMenuId).isNotNull();

        botTester.reset();
        botTester.command("/cancel");

        assertThat(botTester.chatState()).isEqualTo("STUDENT_OPTIONS");
        assertThat(botTester.deletes()).extracting(BotCall.DeletedMessage::messageId).containsExactly(typeMenuId);
        var options = botTester.lastMessage();
        assertThat(options.keyboard()).isEqualTo(KeyboardKind.INLINE);
        assertThat(flattenLabels(options.inlineButtons())).contains(Buttons.START_LESSON, Buttons.EXERCISE);
        assertThat(botTester.liveInlineMenuId()).isEqualTo(options.messageId());
    }

    @Test
    void resumeLessonFromMenuShouldDeleteMenuOnce() {
        registerAndAddStudent(АННА);
        startLessonFor(АННА);
        String lessonId = jdbcTemplate.queryForObject("SELECT id FROM lesson LIMIT 1", UUID.class).toString();
        botTester.command("/start");
        int menuId = botTester.lastMessageId();
        assertThat(botTester.liveInlineMenuId()).isEqualTo(menuId);

        botTester.reset();
        botTester.callback("lesson:resume:" + lessonId);

        assertThat(botTester.chatState()).isEqualTo("IN_LESSON");
        assertThat(botTester.deletes()).extracting(BotCall.DeletedMessage::messageId)
                .filteredOn(id -> id == menuId)
                .hasSize(1);
        assertThat(botTester.liveInlineMenuId()).isNull();
        var resumed = botTester.lastMessage();
        assertThat(resumed.keyboard()).isEqualTo(KeyboardKind.REPLY);
        assertThat(resumed.replyButtons()).contains(Buttons.FINISH_LESSON);
        assertThat(resumed.text()).contains("▶ Урок продолжен: " + АННА);
    }

    // ------------------------------------------------------------------ F1 / R7

    @Test
    void generationErrorWithStudentOptionsKeyboardShouldReplaceWordSelection() {
        when(exerciseLlmClient.complete(any(LlmRequest.class)))
                .thenThrow(new ExerciseGenerationException("AI down"));
        seedStudentAndWord();
        reachWordSelection();
        int selectionMenuId = botTester.liveInlineMenuId();
        assertThat(selectionMenuId).isNotNull();

        botTester.reset();
        botTester.callback("exword:" + seededWordInfoId);
        botTester.callback("exdone");

        assertThat(botTester.chatState()).isEqualTo("STUDENT_OPTIONS");
        assertThat(botTester.deletes()).extracting(BotCall.DeletedMessage::messageId).contains(selectionMenuId);
        var errorScreen = botTester.lastMessage();
        assertThat(errorScreen.keyboard()).isEqualTo(KeyboardKind.INLINE);
        assertThat(flattenLabels(errorScreen.inlineButtons()))
                .contains(Buttons.START_LESSON, Buttons.EXERCISE);
        assertThat(botTester.liveInlineMenuId()).isEqualTo(errorScreen.messageId());
        assertThat(botTester.liveInlineMenuIds()).containsExactly(errorScreen.messageId());
        assertThat(botTester.messages()).noneMatch(message -> Messages.UNEXPECTED_ERROR.equals(message.text()));
    }

    @Test
    void emptyCustomTopicInputShouldReplacePrompt() {
        String studentId = registerAndAddStudent(АННА);
        // «Своя тема» закрыта для FREE (по умолчанию): тест режима ввода идёт под PREMIUM-учителем
        grantPremium();
        botTester.reset();
        botTester.command("/list");
        botTester.callback("student:" + studentId);
        botTester.callback("action:exercise");
        botTester.callback("exercise:fillintheblank");
        botTester.callback("topicself");
        assertThat(botTester.chatState()).isEqualTo("AWAITING_CUSTOM_TOPIC");
        int prompt1 = botTester.liveInlineMenuId();
        assertThat(prompt1).isNotNull();

        botTester.reset();
        botTester.text("");

        assertThat(botTester.chatState()).isEqualTo("AWAITING_CUSTOM_TOPIC");
        var indicatorId = botTester.messages().stream()
                .filter(message -> Messages.CHECKING_TOPIC.equals(message.text()))
                .findFirst().orElseThrow().messageId();
        assertThat(botTester.deletes()).extracting(BotCall.DeletedMessage::messageId)
                .containsExactlyInAnyOrder(indicatorId, prompt1);
        var prompt2 = botTester.lastMessage();
        assertThat(prompt2.keyboard()).isEqualTo(KeyboardKind.INLINE);
        assertThat(flattenLabels(prompt2.inlineButtons())).contains(Buttons.TOPIC_CANCEL);
        assertThat(botTester.liveInlineMenuId()).isEqualTo(prompt2.messageId());
        assertThat(botTester.liveInlineMenuIds()).containsExactly(prompt2.messageId());
    }

    @Test
    void emptyThematicTopicInputShouldReplacePrompt() {
        String studentId = registerAndAddStudent(АННА);
        botTester.reset();
        botTester.command("/list");
        botTester.callback("student:" + studentId);
        botTester.callback("action:exercise");
        botTester.callback("exercise:fillintheblank");
        botTester.callback("topic:present-simple");
        assertThat(botTester.chatState()).isEqualTo("AWAITING_EXERCISE_THEMATIC_TOPIC");
        int prompt1 = botTester.liveInlineMenuId();
        assertThat(prompt1).isNotNull();

        botTester.reset();
        botTester.text("");

        assertThat(botTester.chatState()).isEqualTo("AWAITING_EXERCISE_THEMATIC_TOPIC");
        assertThat(botTester.deletes()).extracting(BotCall.DeletedMessage::messageId).containsExactly(prompt1);
        var prompt2 = botTester.lastMessage();
        assertThat(prompt2.keyboard()).isEqualTo(KeyboardKind.INLINE);
        assertThat(flattenLabels(prompt2.inlineButtons())).contains(Buttons.TOPIC_SKIP);
        assertThat(botTester.liveInlineMenuId()).isEqualTo(prompt2.messageId());
        assertThat(botTester.liveInlineMenuIds()).containsExactly(prompt2.messageId());
    }

    @Test
    void emptyTopicSearchInputShouldReplaceTreeWithSearchPrompt() {
        String studentId = registerAndAddStudent(АННА);
        botTester.reset();
        botTester.command("/list");
        botTester.callback("student:" + studentId);
        botTester.callback("action:exercise");
        botTester.callback("exercise:fillintheblank");
        assertThat(botTester.chatState()).isEqualTo("AWAITING_EXERCISE_TOPIC");
        int treeMenuId = botTester.liveInlineMenuId();
        assertThat(treeMenuId).isNotNull();

        botTester.reset();
        botTester.text("   ");

        assertThat(botTester.chatState()).isEqualTo("AWAITING_EXERCISE_TOPIC");
        assertThat(botTester.deletes()).extracting(BotCall.DeletedMessage::messageId)
                .containsExactly(treeMenuId);
        var prompt = botTester.lastMessage();
        assertThat(prompt.keyboard()).isEqualTo(KeyboardKind.INLINE);
        assertThat(prompt.text()).isEqualTo(NEW_PROMPT);
        assertThat(prompt.inlineButtons()).containsExactly(
                List.of(new BotButton(NEW_BACK, "topicnav:")));
        assertThat(botTester.liveInlineMenuId()).isEqualTo(prompt.messageId());
        assertThat(botTester.liveInlineMenuIds()).containsExactly(prompt.messageId());
        assertThat(botTester.chatContextDecoded()).containsEntry("activeInlineMenuId", prompt.messageId());

        botTester.reset();
        botTester.callback("topicnav:");

        assertThat(botTester.chatState()).isEqualTo("AWAITING_EXERCISE_TOPIC");
        assertThat(botTester.deletes()).isEmpty();
        var tree = lastEdit();
        assertThat(tree.messageId()).isEqualTo(prompt.messageId());
        assertThat(tree.text()).isEqualTo(Messages.TOPIC_TREE_ROOT);
        assertThat(botTester.liveInlineMenuId()).isEqualTo(prompt.messageId());
        assertThat(botTester.liveInlineMenuIds()).containsExactly(prompt.messageId());
    }

    @Test
    void emptyTopicSearchInputFromNodeShouldReplaceTreeAndKeepSearchFlow() {
        String studentId = registerAndAddStudent(АННА);
        botTester.reset();
        botTester.command("/list");
        botTester.callback("student:" + studentId);
        botTester.callback("action:exercise");
        botTester.callback("exercise:fillintheblank");
        botTester.callback("topicnav:present");
        assertThat(botTester.chatState()).isEqualTo("AWAITING_EXERCISE_TOPIC");
        int nodeMenuId = botTester.liveInlineMenuId();
        assertThat(nodeMenuId).isNotNull();
        assertThat(botTester.chatContextDecoded()).containsEntry("topicNode", "present");

        botTester.reset();
        botTester.text(" ");

        assertThat(botTester.chatState()).isEqualTo("AWAITING_EXERCISE_TOPIC");
        assertThat(botTester.deletes()).extracting(BotCall.DeletedMessage::messageId)
                .containsExactly(nodeMenuId);
        var prompt = botTester.lastMessage();
        assertThat(prompt.keyboard()).isEqualTo(KeyboardKind.INLINE);
        assertThat(prompt.text()).isEqualTo(NEW_PROMPT);
        assertThat(prompt.inlineButtons()).containsExactly(
                List.of(new BotButton(NEW_BACK, "topicnav:present")));
        int promptId = prompt.messageId();
        assertThat(botTester.liveInlineMenuId()).isEqualTo(promptId);
        assertThat(botTester.liveInlineMenuIds()).containsExactly(promptId);
        assertThat(botTester.chatContextDecoded())
                .containsEntry("topicNode", "present")
                .containsEntry("activeInlineMenuId", promptId);

        botTester.reset();
        botTester.text("present");

        assertThat(botTester.chatState()).isEqualTo("AWAITING_EXERCISE_TOPIC");
        var results = botTester.lastMessage();
        assertThat(results.keyboard()).isEqualTo(KeyboardKind.INLINE);
        assertThat(results.text()).isEqualTo("🔍 Найдено:");
        // каталог v2: поиск возвращает только листья (разделы вроде «Present» не ищутся)
        assertThat(flattenLabels(results.inlineButtons()))
                .contains("Tenses and Aspects › Present › Present Simple",
                        "💎 Tenses and Aspects › Present › Present Continuous",
                        "💎 Tenses and Aspects › Present › Present Perfect Simple")
                .doesNotContain("Tenses and Aspects › Present");
        assertThat(flattenCallbacks(results.inlineButtons()))
                .contains("topic:present-simple", "topic:present-continuous", "topic:present-perfect")
                .doesNotContain("topic:present", "topicnav:present-simple");
        assertThat(botTester.deletes()).extracting(BotCall.DeletedMessage::messageId)
                .containsExactly(promptId);
        int resultsId = results.messageId();
        assertThat(botTester.liveInlineMenuIds()).containsExactly(resultsId);
        assertThat(botTester.chatContextDecoded())
                .containsEntry("topicSearchQuery", "present")
                .containsEntry("topicPage", 0)
                .containsEntry("topicNode", "present")
                .containsEntry("activeInlineMenuId", resultsId);

        botTester.reset();
        botTester.callback("topicnav:present");

        assertThat(botTester.chatState()).isEqualTo("AWAITING_EXERCISE_TOPIC");
        assertThat(botTester.deletes()).isEmpty();
        var edit = lastEdit();
        assertThat(edit.messageId()).isEqualTo(resultsId);
        assertThat(edit.text()).isEqualTo("🗂️ Tenses and Aspects › Present:\n\nВыберите подтему:");
        assertThat(flattenLabels(edit.buttons())).contains("Present Simple", "💎 Present Continuous", "🔙 Назад");
        assertThat(flattenCallbacks(edit.buttons()))
                .contains("topic:present-simple", "topic:present-continuous",
                        "topicnav:tenses-and-aspects");
        assertThat(botTester.chatContextDecoded())
                .doesNotContainKey("topicSearchQuery")
                .containsEntry("topicPage", 0)
                .containsEntry("topicNode", "present");
        assertThat(botTester.liveInlineMenuIds()).containsExactly(resultsId);
    }

    @Test
    void topicTreeShouldShowOnlyVisibleRootsAndPublishedLeavesOfCatalogV2() {
        String studentId = registerAndAddStudent(АННА);
        botTester.reset();
        botTester.command("/list");
        botTester.callback("student:" + studentId);
        botTester.callback("action:exercise");
        botTester.callback("exercise:fillintheblank");
        assertThat(botTester.chatState()).isEqualTo("AWAITING_EXERCISE_TOPIC");

        // каталог v2: из 9 корней видны 6 (остальные содержат лишь заготовки)
        var root = lastEdit();
        // FREE-учитель (план по умолчанию): «Своя тема» помечена 💎, разделы без отметок
        assertThat(flattenLabels(root.buttons())).containsExactly(Buttons.SEARCH, "💎 " + Buttons.SELF_TOPIC,
                "Tenses and Aspects", "Parts of Speech", "Determiners and Articles",
                "Verb Forms and Structures", "Sentence Structure", "Conditionals and Unreal Situations");
        assertThat(flattenCallbacks(root.buttons())).containsExactly("topicsearch", "topicself",
                "topicnav:tenses-and-aspects", "topicnav:parts-of-speech", "topicnav:articles-and-determiners",
                "topicnav:verb-forms-and-structures", "topicnav:sentence-structure",
                "topicnav:conditional-sentences");

        botTester.reset();
        botTester.callback("topicnav:present");

        // только опубликованные листья (в разделе Present — 3), без кнопки «выбрать раздел»
        var node = lastEdit();
        assertThat(flattenCallbacks(node.buttons())).containsExactly("topicsearch", "topicself",
                "topic:present-simple", "topic:present-continuous", "topic:present-perfect",
                "topicnav:tenses-and-aspects");
        assertThat(flattenLabels(node.buttons())).noneMatch(label -> label.contains("Выбрать"));
        // отметки 💎: FREE-учитель видит бесплатный лист без значка и платные листья со значком
        assertThat(flattenLabels(node.buttons())).contains("Present Simple", "💎 Present Continuous",
                "💎 Present Perfect Simple");
    }

    @Test
    void staleSectionAndHiddenTopicButtonsShouldNavigateOrReportUnavailableWithoutChangingState() {
        String studentId = registerAndAddStudent(АННА);
        botTester.reset();
        botTester.command("/list");
        botTester.callback("student:" + studentId);
        botTester.callback("action:exercise");
        botTester.callback("exercise:fillintheblank");
        int menuId = botTester.liveInlineMenuId();

        // кнопка «✔️ Выбрать эту тему» из старого сообщения: topic:<раздел> → навигация внутрь раздела
        botTester.reset();
        botTester.callback("topic:present");

        assertThat(botTester.chatState()).isEqualTo("AWAITING_EXERCISE_TOPIC");
        assertThat(botTester.chatContextDecoded()).containsEntry("topicNode", "present")
                .doesNotContainKey("exerciseTopic");
        assertThat(lastEdit().text()).isEqualTo("🗂️ Tenses and Aspects › Present:\n\nВыберите подтему:");

        // тема, скрытая после обновления каталога (в v1 была активна): «тема недоступна», состояние/контекст прежние
        var contextBefore = botTester.chatContextDecoded();
        botTester.reset();
        botTester.callback("topic:much-many");

        assertThat(botTester.chatState()).isEqualTo("AWAITING_EXERCISE_TOPIC");
        assertThat(botTester.lastMessage().text()).isEqualTo(Messages.TOPIC_UNAVAILABLE);
        assertThat(botTester.chatContextDecoded()).isEqualTo(contextBefore);
        assertThat(botTester.liveInlineMenuIds()).containsExactly(menuId);
    }

    @Test
    void firstClickAfterTrackingLossShouldStartTrackingFromEditedMessage() {
        String studentId = registerAndAddStudent(АННА);
        botTester.reset();
        botTester.command("/list");
        int listId = botTester.lastMessageId();
        assertThat(botTester.liveInlineMenuId()).isEqualTo(listId);

        jdbcTemplate.update("UPDATE chat SET context = context - 'activeInlineMenuId' WHERE chat_id = ?", CHAT_ID);
        clearSession();

        botTester.reset();
        botTester.callback(listId, "student:" + studentId);

        assertThat(botTester.chatState()).isEqualTo("STUDENT_OPTIONS");
        assertThat(botTester.deletes()).isEmpty();
        assertThat(lastEdit().messageId()).isEqualTo(listId);
        assertThat(botTester.chatContextDecoded()).containsEntry("activeInlineMenuId", listId);
        assertThat(botTester.liveInlineMenuId()).isEqualTo(listId);
        assertThat(botTester.liveInlineMenuIds()).containsExactly(listId);
    }

    @Test
    void backFromUntrackedMessageShouldDeleteCleanupMessage() {
        registerAndAddStudent(АННА);
        startLessonFor(АННА);
        botTester.command("/start");
        botTester.command("/account");
        int accountId = botTester.lastMessageId();
        assertThat(botTester.chatState()).isEqualTo("ACCOUNT");

        jdbcTemplate.update("UPDATE chat SET context = context - 'activeInlineMenuId' WHERE chat_id = ?", CHAT_ID);
        clearSession();

        botTester.reset();
        botTester.callback(accountId, "account:back");

        assertThat(botTester.chatState()).isEqualTo("ACTIVE");
        assertThat(botTester.deletes()).extracting(BotCall.DeletedMessage::messageId)
                .filteredOn(id -> id == accountId)
                .hasSize(1);
        var menu = botTester.lastMessage();
        assertThat(menu.keyboard()).isEqualTo(KeyboardKind.INLINE);
        assertThat(menu.text()).contains("▶ Идёт урок: " + АННА);
        assertThat(botTester.liveInlineMenuId()).isEqualTo(menu.messageId());
    }

    @Test
    void backShouldDeleteBothCleanupAndTrackedMessages() {
        registerAndAddStudent(АННА);
        startLessonFor(АННА);
        botTester.command("/start");
        botTester.command("/account");
        int accountId = botTester.lastMessageId();
        assertThat(botTester.chatState()).isEqualTo("ACCOUNT");

        setStoredActiveInlineMenuId(888888);
        clearSession();

        botTester.reset();
        botTester.callback(accountId, "account:back");

        assertThat(botTester.chatState()).isEqualTo("ACTIVE");
        var deletedIds = botTester.deletes().stream().map(BotCall.DeletedMessage::messageId).toList();
        assertThat(deletedIds).contains(accountId, 888888);
        assertThat(deletedIds).doesNotHaveDuplicates();
        assertThat(callIndexOfDelete(accountId)).isLessThan(callIndexOfDelete(888888));
        assertThat(botTester.liveInlineMenuId()).isEqualTo(botTester.lastMessageId());
    }

    // ------------------------------------------------------------------ helpers

    private void grantPremium() {
        jdbcTemplate.update("UPDATE teacher SET subscription_plan = 'PREMIUM'");
    }

    private void register() {
        botTester.command("/register");
        botTester.text(УЧИТЕЛЬ);
    }

    private String registerAndAddStudent(String name) {
        register();
        addStudentViaMainMenu(name, "B1");
        return jdbcStudentId(name);
    }

    private void addStudentViaMainMenu(String name, String levelCode) {
        botTester.button(Buttons.NEW_STUDENT);
        botTester.text(name);
        botTester.callback("level:" + levelCode);
    }

    private void startLessonFor(String name) {
        botTester.command("/list");
        botTester.callback("student:" + jdbcStudentId(name));
        botTester.callback("action:startlesson");
        assertThat(botTester.chatState()).isEqualTo("IN_LESSON");
    }

    private void seedStudentAndWord() {
        register();
        var teacherId = findTeacher.findByTelegramChatId(CHAT_ID).orElseThrow();
        seededStudentId = createStudentWithDictionary.execute(
                new CreateStudentWithDictionaryCommand(teacherId, АННА, "Словарь " + АННА, CefrLevel.B1))
                .value().toString();
        var dictionaryId = studentQuery.getDictionaryId(new StudentId(UUID.fromString(seededStudentId))).orElseThrow();
        seededWordInfoId = addWordToDictionary.execute(
                new AddWordCommand(dictionaryId, "apple", List.of("яблоко"), PartOfSpeech.NOUN))
                .value().toString();
        botTester.reset();
    }

    private void reachWordSelection() {
        botTester.command("/list");
        botTester.callback("student:" + seededStudentId);
        botTester.callback("action:exercise");
        botTester.callback("exercise:fillintheblank");
        botTester.callback("topic:present-simple");
        botTester.callback("topicskip");
        assertThat(botTester.chatState()).isEqualTo("AWAITING_EXERCISE_WORD_SELECTION");
    }

    private void reachReview() {
        seedStudentAndWord();
        reachWordSelection();
        botTester.callback("exword:" + seededWordInfoId);
        botTester.callback("exdone");
        assertThat(botTester.chatState()).isEqualTo("EXERCISE_REVIEW");
    }

    private void stubWord(String word, PartOfSpeech pos, List<String> translations) {
        when(wordTranslator.suggestPosAndTranslations(word))
                .thenReturn(new WordPosTranslations(pos, translations));
    }

    /** Ответ «LLM»: валидный Gap Fill на пять пунктов, первый — заданный (общая фабрика, см. PR-4). */
    private LlmCompletion draft(String sentence, String answer) {
        return new LlmCompletion(
                ExerciseLlmFixtures.gapFillJson(sentence, answer, ExerciseLlmFixtures.DEFAULT_COUNT));
    }

    /**
     * Длинный набор: 5 валидных пунктов, чей суммарный текст ревью превышает лимит Telegram 4096 символов —
     * проверяет разбиение ревью на несколько сообщений. Длина достигается длинным бесспейсным токеном
     * (одним «словом»), поэтому валидатор длины по CEFR (лимит слов) не отклоняет пункты и отдельный
     * {@code max-sentence-words.b1}-override не нужен (#166 PR-5, F-7).
     */
    private LlmCompletion longDraft() {
        var answers = List.of("goes", "plays", "studies", "watches", "reads");
        var hints = List.of("go", "play", "study", "watch", "read");
        var items = new ArrayList<ExerciseLlmFixtures.GapFillItem>();
        for (var i = 1; i <= 5; i++) {
            var filler = "word".repeat(250);
            var sentence = "The learners ___ (" + hints.get(i - 1) + ") this " + filler + " form number " + i + ".";
            items.add(new ExerciseLlmFixtures.GapFillItem(sentence, answers.get(i - 1)));
        }
        return new LlmCompletion(ExerciseLlmFixtures.gapFillJson(items));
    }

    private void setStoredActiveInlineMenuId(int messageId) {
        jdbcTemplate.update(
                "UPDATE chat SET context = jsonb_set(context, '{activeInlineMenuId}', ?::jsonb) WHERE chat_id = ?",
                "{\"t\":\"int\",\"v\":" + messageId + "}", CHAT_ID);
    }

    private String jdbcStudentId(String name) {
        return jdbcTemplate.queryForObject("SELECT id FROM student WHERE name = ?", UUID.class, name).toString();
    }

    private UUID dictionaryId() {
        return UUID.fromString(botTester.rows("student").get(0).get("dictionary_id").toString());
    }

    private void seedDictionaryWords(UUID dictionaryId) {
        for (var i = 1; i <= 9; i++) {
            var wordInfoId = UUID.randomUUID();
            jdbcTemplate.update(
                    "INSERT INTO word_info (id, dictionary_id, word_value, part_of_speech, target_repetitions,"
                            + " current_repetitions, reset_count, created_at, next_review_at)"
                            + " VALUES (?, ?, ?, ?, ?, ?, ?, now(), (CURRENT_TIMESTAMP AT TIME ZONE 'UTC')::date)",
                    wordInfoId, dictionaryId, "w" + i, "NOUN", 3, 0, 0);
            jdbcTemplate.update(
                    "INSERT INTO word_info_translation (word_info_id, translation, position) VALUES (?, ?, ?)",
                    wordInfoId, "перевод " + i, 0);
        }
    }

    private BotCall.EditedMessage lastEdit() {
        var edits = botTester.edits();
        assertThat(edits).isNotEmpty();
        return edits.get(edits.size() - 1);
    }

    private int callIndexOfDelete(int messageId) {
        var calls = botTester.calls();
        for (var i = 0; i < calls.size(); i++) {
            if (calls.get(i) instanceof BotCall.DeletedMessage deleted && deleted.messageId() == messageId) {
                return i;
            }
        }
        throw new AssertionError("No delete call for messageId " + messageId + " in " + calls);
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

    private int callIndexOfSendText(String text) {
        var calls = botTester.calls();
        for (var i = 0; i < calls.size(); i++) {
            if (calls.get(i) instanceof BotCall.SentMessage sent && text.equals(sent.text())) {
                return i;
            }
        }
        throw new AssertionError("No send call with text '" + text + "' in " + calls);
    }

    private int callIndexOfFirstDocument() {
        var calls = botTester.calls();
        for (var i = 0; i < calls.size(); i++) {
            if (calls.get(i) instanceof BotCall.SentDocument) {
                return i;
            }
        }
        throw new AssertionError("No SendDocument call in " + calls);
    }

    private static List<String> flattenLabels(List<List<BotButton>> buttons) {
        return buttons.stream().flatMap(List::stream).map(BotButton::label).toList();
    }

    private static List<String> flattenCallbacks(List<List<BotButton>> buttons) {
        return buttons.stream().flatMap(List::stream).map(BotButton::callbackData).toList();
    }

    private static Logger botLogger() {
        return (Logger) LoggerFactory.getLogger(EnglishTutorBot.class);
    }
}
