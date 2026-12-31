package com.hydroyura.eta.chatbot.infrastructure.bot.e2e;

import com.hydroyura.eta.chatbot.view.Buttons;
import com.hydroyura.eta.dictionary.api.word.PartOfSpeech;
import com.hydroyura.eta.dictionary.api.word.WordPosTranslations;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

import static com.hydroyura.eta.chatbot.view.Messages.CHOOSE_LESSON_TO_FINISH;
import static com.hydroyura.eta.chatbot.view.Messages.LESSON_NOT_AVAILABLE;
import static com.hydroyura.eta.chatbot.view.Messages.NO_ACTIVE_LESSON;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

/**
 * Сквозные сценарии восстановления активного урока (issue #133, spec active-lesson-recovery):
 * {@code /start} сохраняет урок, главное меню показывает блок активных уроков, возобновление и
 * завершение работают из любого состояния, {@code ▶ Start Lesson} возобновляет урок.
 */
class ActiveLessonRecoveryE2ETest extends BotE2eTestBase {

    private static final String АННА = "Анна";

    private static final String БОРИС = "Борис";

    private static final String УЧИТЕЛЬ = "Иван";

    private static final String RESUMED_LESSON_TEXT = "▶ Урок продолжен: Анна\n\n"
            + "Просто отправьте слово — добавим его в словарь.\n🏁 Завершить урок — завершить урок";

    @Test
    void startFromInLessonShouldKeepLessonAndShowActiveBlock() {
        assertStartFromLessonStateKeepsLesson(null);
    }

    @Test
    void startFromAwaitingTranslationChoiceShouldKeepLesson() {
        assertStartFromLessonStateKeepsLesson("translation-choice");
    }

    @Test
    void startFromAwaitingPosShouldKeepLesson() {
        assertStartFromLessonStateKeepsLesson("pos");
    }

    @Test
    void startFromAwaitingManualTranslationShouldKeepLesson() {
        assertStartFromLessonStateKeepsLesson("manual-translation");
    }

    @Test
    void startFromAwaitingDedupShouldKeepLesson() {
        assertStartFromLessonStateKeepsLesson("dedup");
    }

    @Test
    void doubleStartShouldKeepSingleActiveLesson() {
        register(УЧИТЕЛЬ);
        addStudent(АННА, "B1");
        startLessonFor(АННА);
        addWordViaTranslation("apple");

        botTester.command("/start");
        assertThat(botTester.chatState()).isEqualTo("ACTIVE");
        var lessonsAfterFirstStart = botTester.rows("lesson");

        botTester.command("/start");

        assertThat(botTester.chatState()).isEqualTo("ACTIVE");
        assertThat(botTester.count("lesson")).isEqualTo(1);
        assertThat(botTester.rows("lesson")).isEqualTo(lessonsAfterFirstStart);
        assertThat(botTester.rows("lesson").get(0).get("status")).isEqualTo("ACTIVE");
        assertThat(botTester.rows("lesson").get(0).get("ended_at")).isNull();
        assertThat(botTester.lastMessage().keyboard()).isEqualTo(KeyboardKind.INLINE);
    }

    @Test
    void resumeFromMenuShouldReturnToLessonAndAddWordToSameLesson() {
        register(УЧИТЕЛЬ);
        addStudent(АННА, "B1");
        startLessonFor(АННА);
        addWordViaTranslation("zebra");
        var lessonId = singleLessonId();
        assertThat(botTester.lastMessage().replyButtons()).contains(Buttons.FINISH_LESSON);
        assertThat(botTester.replyKeyboardVisible()).isTrue();

        botTester.command("/start");

        assertThat(botTester.replyKeyboardVisible()).isFalse();
        assertActiveLessonMainMenu(lessonId);
        assertThat(lessonStatus(lessonId)).isEqualTo("ACTIVE");
        var menuMessageId = botTester.lastMessageId();

        botTester.callback("lesson:resume:" + lessonId);

        assertThat(botTester.chatState()).isEqualTo("IN_LESSON");
        var resumed = botTester.lastMessage();
        assertThat(resumed.keyboard()).isEqualTo(KeyboardKind.REPLY);
        assertThat(resumed.replyButtons()).contains(Buttons.FINISH_LESSON);
        assertThat(resumed.text()).isEqualTo(RESUMED_LESSON_TEXT);
        assertThat(botTester.replyKeyboardVisible()).isTrue();
        assertThat(botTester.chatContextDecoded().get("activeLessonId")).isEqualTo(lessonId);
        assertThat(botTester.chatContextDecoded().get("selectedStudentId"))
                .isEqualTo(studentId(АННА));
        assertThat(botTester.deletes()).extracting(BotCall.DeletedMessage::messageId)
                .contains(menuMessageId);

        stubWord("apple", PartOfSpeech.NOUN, List.of("яблоко"));
        botTester.text("apple");
        botTester.callback("translation:0");

        var acknowledgement = botTester.lastMessage();
        assertThat(acknowledgement.text()).contains("✅ Слово 'apple'", "Существительное", "Переводы: яблоко\n",
                "Отправьте следующее слово.");
        assertThat(acknowledgement.replyButtons()).contains(Buttons.FINISH_LESSON);
        assertThat(botTester.chatState()).isEqualTo("IN_LESSON");
        assertThat(botTester.count("lesson")).isEqualTo(1);
        assertThat(botTester.count("word_info")).isEqualTo(2);
        assertThat(botTester.rows("lesson_word_info"))
                .filteredOn(row -> row.get("word_info_id") != null)
                .hasSize(2)
                .allSatisfy(row -> assertThat(row.get("lesson_id").toString()).isEqualTo(lessonId));
        assertThat(botTester.rows("lesson").get(0).get("status")).isEqualTo("ACTIVE");

        botTester.reset();
        botTester.button(Buttons.FINISH_LESSON);
        assertThat(lessonStatus(lessonId)).isEqualTo("ENDED");
        assertThat(botTester.messages()).filteredOn(message -> message.text().contains("🏁 Урок завершён"))
                .singleElement().satisfies(summary -> assertFinishSummary(summary, "zebra, apple"));
    }

    @Test
    void startAtTranslationChoiceShouldDropUnfinishedWord() {
        register(УЧИТЕЛЬ);
        addStudent(АННА, "B1");
        startLessonFor(АННА);
        stubWord("house", PartOfSpeech.NOUN, List.of("дом"));
        botTester.text("house");
        assertThat(botTester.chatState()).isEqualTo("AWAITING_TRANSLATION_CHOICE");

        botTester.command("/start");

        assertThat(botTester.chatState()).isEqualTo("ACTIVE");
        assertThat(botTester.count("word_info")).isZero();
        assertThat(botTester.count("lesson_word_info")).isZero();

        botTester.callback("lesson:resume:" + singleLessonId());

        assertThat(botTester.chatState()).isEqualTo("IN_LESSON");
        assertThat(botTester.count("word_info")).isZero();
        assertThat(botTester.count("lesson_word_info")).isZero();
        assertThat(botTester.rows("word_info"))
                .noneMatch(row -> "house".equals(row.get("word_value")));

        // устаревшая inline-кнопка перевода из сообщения до /start (TP-20, design D12)
        botTester.callback("translation:0");

        assertThat(botTester.chatState()).isEqualTo("IN_LESSON");
        assertThat(botTester.count("word_info")).isZero();
        assertThat(botTester.count("lesson_word_info")).isZero();
        assertThat(botTester.rows("word_info"))
                .noneMatch(row -> "house".equals(row.get("word_value")));
    }

    @Test
    void cancelFlowBackToMenuShouldShowActiveLessonBlock() {
        register(УЧИТЕЛЬ);
        addStudent(АННА, "B1");
        startLessonFor(АННА);
        var lessonId = singleLessonId();
        botTester.command("/start");

        botTester.command("/new");
        assertThat(botTester.chatState()).isEqualTo("AWAITING_STUDENT_NAME");

        botTester.command("/cancel");

        assertThat(botTester.chatState()).isEqualTo("ACTIVE");
        var menu = botTester.lastMessage();
        assertThat(menu.keyboard()).isEqualTo(KeyboardKind.INLINE);
        assertThat(menu.text()).contains("Главное меню", "▶ Идёт урок: Анна");
        assertThat(menu.inlineButtons().stream().flatMap(List::stream).map(BotButton::label))
                .contains("▶ Продолжить · Анна", "🏁 Завершить · Анна");
        assertThat(lessonStatus(lessonId)).isEqualTo("ACTIVE");
        assertThat(botTester.count("student")).isEqualTo(1);
    }

    @Test
    void finishLessonFromActiveShouldEndLessonAndShowSummary() {
        assertFinishLessonFromState(null);
        botTester.command("/start");
        assertThat(botTester.lastMessage().text()).doesNotContain("Идёт урок");
        assertThat(botTester.lastMessage().inlineButtons().stream().flatMap(List::stream))
                .noneMatch(button -> button.callbackData().startsWith("lesson:"));
    }

    @Test
    void finishEmptyLessonFromMainMenuShouldShowDash() {
        register(УЧИТЕЛЬ);
        addStudent(АННА, "B1");
        startLessonFor(АННА);
        var id = singleLessonId();
        botTester.command("/start");
        botTester.command("/finishlesson");

        assertThat(lessonStatus(id)).isEqualTo("ENDED");
        assertFinishSummary(botTester.lastMessage(), "—");
    }

    @Test
    void finishLessonFromStudentsListShouldEndLessonAndShowSummary() {
        assertFinishLessonFromState("students-list");
    }

    @Test
    void finishLessonFromStudentOptionsShouldEndLessonAndShowSummary() {
        assertFinishLessonFromState("student-options");
    }

    @Test
    void finishLessonFromStudentDetailsShouldEndLessonAndShowSummary() {
        assertFinishLessonFromState("student-details");
    }

    @Test
    void finishLessonButtonTextFromActiveShouldEndLesson() {
        register(УЧИТЕЛЬ);
        addStudent(АННА, "B1");
        startLessonFor(АННА);
        addWordViaTranslation("apple");
        var lessonId = singleLessonId();
        botTester.command("/start");

        botTester.button(Buttons.FINISH_LESSON);

        assertThat(botTester.chatState()).isEqualTo("STUDENT_OPTIONS");
        assertThat(lessonStatus(lessonId)).isEqualTo("ENDED");
        assertThat(botTester.lastMessage().text()).contains("🏁 Урок завершён", "📝 Слова: apple",
                "🧑‍🎓 Ученик: Анна");
    }

    @Test
    void backToMenuWithActiveLessonShouldDeleteOldMessageAndShowBlock() {
        register(УЧИТЕЛЬ);
        addStudent(АННА, "B1");
        startLessonFor(АННА);
        botTester.command("/start");
        botTester.command("/account");
        assertThat(botTester.chatState()).isEqualTo("ACCOUNT");
        var accountMessageId = botTester.lastMessageId();

        botTester.callback(accountMessageId, "account:back");

        assertThat(botTester.chatState()).isEqualTo("ACTIVE");
        assertThat(botTester.deletes()).extracting(BotCall.DeletedMessage::messageId)
                .contains(accountMessageId);
        var menu = botTester.lastMessage();
        assertThat(menu.keyboard()).isEqualTo(KeyboardKind.INLINE);
        assertThat(menu.text()).contains("Главное меню", "▶ Идёт урок: Анна");
        assertThat(menu.inlineButtons().stream().flatMap(List::stream).map(BotButton::label))
                .contains("▶ Продолжить · Анна", "🏁 Завершить · Анна");
    }

    @Test
    void startLessonButtonShouldResumeActiveLessonWithoutNewRow() {
        register(УЧИТЕЛЬ);
        addStudent(АННА, "B1");
        startLessonFor(АННА);
        addWordViaTranslation("apple");
        var lessonId = singleLessonId();
        assertThat(botTester.replyKeyboardVisible()).isTrue();
        botTester.command("/start");
        assertThat(botTester.replyKeyboardVisible()).isFalse();

        botTester.command("/list");
        botTester.callback("student:" + studentId(АННА));
        assertThat(botTester.chatState()).isEqualTo("STUDENT_OPTIONS");
        botTester.reset();

        botTester.callback("action:startlesson");

        assertThat(botTester.chatState()).isEqualTo("IN_LESSON");
        assertThat(botTester.count("lesson")).isEqualTo(1);
        assertThat(botTester.chatContextDecoded().get("activeLessonId")).isEqualTo(lessonId);
        var last = botTester.lastMessage();
        assertThat(last.keyboard()).isEqualTo(KeyboardKind.REPLY);
        assertThat(last.replyButtons()).contains(Buttons.FINISH_LESSON);
        assertThat(last.text()).isEqualTo(RESUMED_LESSON_TEXT);
        assertThat(botTester.replyKeyboardVisible()).isTrue();
        assertThat(botTester.messages()).noneMatch(message -> message.text().contains("Урок уже идёт"));
    }

    @Test
    void finishLessonWithoutActiveLessonShouldRespondInformatively() {
        register(УЧИТЕЛЬ);

        botTester.command("/finishlesson");

        assertThat(botTester.chatState()).isEqualTo("ACTIVE");
        assertThat(botTester.lastMessage().text()).isEqualTo(NO_ACTIVE_LESSON);
        assertThatNoGenericCommandErrorsWereSent();

        botTester.command("/account");
        int accountId = botTester.liveInlineMenuId();
        botTester.command("/finishlesson");
        assertThat(botTester.lastMessage().text()).isEqualTo(NO_ACTIVE_LESSON);
        assertThat(botTester.chatState()).isEqualTo("ACCOUNT");
        assertThat(botTester.liveInlineMenuId()).isEqualTo(accountId);
        assertThatNoGenericCommandErrorsWereSent();
        botTester.callback(accountId, "account:back");
        assertThat(botTester.chatState()).isEqualTo("ACTIVE");
        assertThat(botTester.lastMessage().text()).contains("Главное меню:");
    }

    private void assertThatNoGenericCommandErrorsWereSent() {
        assertThat(botTester.messages()).extracting(BotCall.SentMessage::text)
                .noneMatch(text -> text.contains("Неизвестная команда") || text.contains("Используйте кнопки ниже")
                        || text.contains("Произошла ошибка") || text.contains("Попробуйте ещё раз."));
    }

    @Test
    void deleteStudentShouldStayBlockedAfterStartAndWorkAfterLessonFinished() {
        register(УЧИТЕЛЬ);
        addStudent(АННА, "B1");
        startLessonFor(АННА);
        addWordViaTranslation("apple");
        botTester.command("/start");

        openStudentDetails(АННА);
        botTester.callback("studentdel");

        assertThat(botTester.chatState()).isEqualTo("STUDENT_DETAILS");
        assertThat(botTester.lastMessage().text())
                .contains("⚠️ Завершите урок перед удалением");
        assertThat(studentDeleted(АННА)).isFalse();

        botTester.command("/finishlesson");
        assertThat(botTester.chatState()).isEqualTo("STUDENT_OPTIONS");

        botTester.callback("action:details");
        assertThat(botTester.chatState()).isEqualTo("STUDENT_DETAILS");
        botTester.callback("studentdel");
        assertThat(botTester.chatState()).isEqualTo("AWAITING_STUDENT_DELETE");
        var confirmation = botTester.edits().getLast();
        assertThat(confirmation.text()).contains("Подтвердите удаление");
        var confirm = confirmation.buttons().stream().flatMap(List::stream)
                .filter(button -> Buttons.DELETE_CONFIRM.equals(button.label())).findFirst().orElseThrow();
        botTester.callback(confirmation.messageId(), confirm.callbackData());

        assertThat(botTester.chatState()).isEqualTo("STUDENTS_LIST");
        assertThat(studentDeleted(АННА)).isTrue();
        botTester.command("/list");
        assertThat(botTester.lastMessage().text()).doesNotContain(АННА);
    }

    @Test
    void startLessonButtonAfterFinishShouldCreateNewActiveLesson() {
        register(УЧИТЕЛЬ);
        addStudent(АННА, "B1");
        startLessonFor(АННА);
        addWordViaTranslation("apple");
        var firstLessonId = singleLessonId();
        botTester.command("/start");
        botTester.command("/finishlesson");
        assertThat(botTester.chatState()).isEqualTo("STUDENT_OPTIONS");

        botTester.callback("action:startlesson");

        assertThat(botTester.chatState()).isEqualTo("IN_LESSON");
        assertThat(botTester.count("lesson")).isEqualTo(2);
        var activeIds = botTester.rows("lesson").stream()
                .filter(row -> "ACTIVE".equals(row.get("status")))
                .map(row -> row.get("id").toString())
                .toList();
        assertThat(activeIds).hasSize(1).doesNotContain(firstLessonId);
    }

    @Test
    void twoActiveLessonsShouldShowBothAndFinishingOneKeepsOther() {
        register(УЧИТЕЛЬ);
        addStudent(АННА, "B1");
        addStudent(БОРИС, "A2");
        startLessonFor(АННА);
        botTester.command("/start");
        startLessonFor(БОРИС);
        assertThat(botTester.count("lesson")).isEqualTo(2);
        var annaLessonId = lessonIdOf(АННА);
        var borisLessonId = lessonIdOf(БОРИС);
        // детерминированный порядок блоков меню: урок Анны начат раньше (startedAt ASC)
        jdbcTemplate.update("UPDATE lesson SET started_at = started_at - interval '1 hour' WHERE id = ?",
                UUID.fromString(annaLessonId));

        botTester.command("/start");

        assertThat(botTester.chatState()).isEqualTo("ACTIVE");
        var menu = botTester.lastMessage();
        assertThat(menu.keyboard()).isEqualTo(KeyboardKind.INLINE);
        assertThat(menu.text()).contains("▶ Идёт урок: Анна", "▶ Идёт урок: Борис");
        var menuButtons = menu.inlineButtons().stream().flatMap(List::stream).toList();
        assertThat(menuButtons).extracting(BotButton::label)
                .containsExactly("▶ Продолжить · Анна", "🏁 Завершить · Анна",
                        "▶ Продолжить · Борис", "🏁 Завершить · Борис",
                        "👥 Мои студенты", "➕ Новый студент",
                        "🔍 Найти ученика", "👤 Личный кабинет");
        assertThat(menuButtons).extracting(BotButton::callbackData)
                .containsExactly("lesson:resume:" + annaLessonId, "lesson:finish:" + annaLessonId,
                        "lesson:resume:" + borisLessonId, "lesson:finish:" + borisLessonId,
                        "mainmenu:list", "mainmenu:new", "mainmenu:find", "mainmenu:account");

        botTester.command("/finishlesson");

        assertThat(botTester.chatState()).isEqualTo("ACTIVE");
        var choice = botTester.lastMessage();
        assertThat(choice.keyboard()).isEqualTo(KeyboardKind.INLINE);
        assertThat(choice.text()).isEqualTo(CHOOSE_LESSON_TO_FINISH);
        assertThat(choice.inlineButtons()).containsExactly(
                List.of(new BotButton("🏁 Завершить · Анна", "lesson:finish:" + annaLessonId)),
                List.of(new BotButton("🏁 Завершить · Борис", "lesson:finish:" + borisLessonId)));
        assertThat(activeLessonCount()).isEqualTo(2);

        botTester.callback("lesson:finish:" + annaLessonId);

        assertThat(botTester.chatState()).isEqualTo("STUDENT_OPTIONS");
        assertThat(lessonStatus(annaLessonId)).isEqualTo("ENDED");
        assertThat(lessonStatus(borisLessonId)).isEqualTo("ACTIVE");
        assertThat(botTester.lastMessage().text()).contains("🏁 Урок завершён", "🧑‍🎓 Ученик: Анна");
        assertThat(botTester.chatContextDecoded().get("selectedStudentId")).isEqualTo(studentId(АННА));
        botTester.command("/start");
        var remaining = botTester.lastMessage();
        assertThat(remaining.text()).contains("▶ Идёт урок: Борис").doesNotContain("▶ Идёт урок: Анна");
        assertThat(remaining.inlineButtons().getFirst()).extracting(BotButton::callbackData)
                .containsExactly("lesson:resume:" + borisLessonId, "lesson:finish:" + borisLessonId);
    }

    @Test
    void staleButtonOfFinishedLessonShouldRespondLessonNotAvailable() {
        register(УЧИТЕЛЬ);
        addStudent(АННА, "B1");
        startLessonFor(АННА);
        var lessonId = singleLessonId();
        botTester.command("/start");
        var staleResumeCallback = "lesson:resume:" + lessonId;
        assertThat(botTester.lastMessage().inlineButtons().stream().flatMap(List::stream)
                .map(BotButton::callbackData)).contains(staleResumeCallback);
        botTester.command("/finishlesson");
        assertThat(botTester.chatState()).isEqualTo("STUDENT_OPTIONS");

        botTester.callback(staleResumeCallback);

        assertThat(botTester.chatState()).isEqualTo("STUDENT_OPTIONS");
        assertThat(botTester.lastMessage().text()).isEqualTo(LESSON_NOT_AVAILABLE);
        assertThat(botTester.count("lesson")).isEqualTo(1);
        assertThat(lessonStatus(lessonId)).isEqualTo("ENDED");
    }

    private void assertStartFromLessonStateKeepsLesson(String targetState) {
        register(УЧИТЕЛЬ);
        addStudent(АННА, "B1");
        startLessonFor(АННА);
        addWordViaTranslation("apple");

        switch (targetState == null ? "" : targetState) {
            case "translation-choice" -> {
                stubWord("house", PartOfSpeech.NOUN, List.of("дом"));
                botTester.text("house");
                assertThat(botTester.chatState()).isEqualTo("AWAITING_TRANSLATION_CHOICE");
            }
            case "pos" -> {
                when(wordTranslator.suggestPosAndTranslations("zebra"))
                        .thenReturn(new WordPosTranslations(null, List.of()));
                botTester.text("zebra");
                assertThat(botTester.chatState()).isEqualTo("AWAITING_POS");
            }
            case "manual-translation" -> {
                stubWord("house", PartOfSpeech.NOUN, List.of("дом"));
                botTester.text("house");
                botTester.callback("translation:own");
                assertThat(botTester.chatState()).isEqualTo("AWAITING_MANUAL_TRANSLATION");
            }
            case "dedup" -> {
                stubWord("apple", PartOfSpeech.NOUN, List.of("яблоко"));
                botTester.text("apple");
                botTester.callback("translation:0");
                assertThat(botTester.chatState()).isEqualTo("AWAITING_DEDUP");
            }
            default -> assertThat(botTester.chatState()).isEqualTo("IN_LESSON");
        }

        var lessonsBefore = botTester.rows("lesson");
        var lessonWordsBefore = botTester.rows("lesson_word_info");
        assertThat(lessonsBefore).hasSize(1);

        botTester.command("/start");

        assertThat(botTester.chatState()).isEqualTo("ACTIVE");
        assertThat(botTester.rows("lesson")).isEqualTo(lessonsBefore);
        assertThat(botTester.rows("lesson_word_info")).isEqualTo(lessonWordsBefore);
        var lesson = botTester.rows("lesson").get(0);
        assertThat(lesson.get("status")).isEqualTo("ACTIVE");
        assertThat(lesson.get("ended_at")).isNull();
        var menu = botTester.lastMessage();
        assertThat(menu.keyboard()).isEqualTo(KeyboardKind.INLINE);
        assertThat(menu.text()).contains("Главное меню", "▶ Идёт урок: Анна");
        assertThat(menu.inlineButtons().stream().flatMap(List::stream).map(BotButton::label))
                .contains("▶ Продолжить · Анна", "🏁 Завершить · Анна");
    }

    private void assertFinishLessonFromState(String targetState) {
        register(УЧИТЕЛЬ);
        addStudent(АННА, "B1");
        startLessonFor(АННА);
        addWordViaTranslation("apple");
        var lessonId = singleLessonId();
        botTester.command("/start");
        assertActiveLessonMainMenu(lessonId);

        switch (targetState == null ? "" : targetState) {
            case "students-list" -> {
                botTester.command("/list");
                assertThat(botTester.chatState()).isEqualTo("STUDENTS_LIST");
            }
            case "student-options" -> {
                botTester.command("/list");
                botTester.callback("student:" + studentId(АННА));
                assertThat(botTester.chatState()).isEqualTo("STUDENT_OPTIONS");
            }
            case "student-details" -> {
                openStudentDetails(АННА);
                assertThat(botTester.chatState()).isEqualTo("STUDENT_DETAILS");
            }
            default -> assertThat(botTester.chatState()).isEqualTo("ACTIVE");
        }

        botTester.command("/finishlesson");

        assertThat(lessonStatus(lessonId)).isEqualTo("ENDED");
        assertThat(endedAt(lessonId)).isNotNull();
        assertFinishSummary(botTester.lastMessage(), "apple");
    }

    private void assertActiveLessonMainMenu(String lessonId) {
        assertThat(botTester.chatState()).isEqualTo("ACTIVE");
        var menu = botTester.lastMessage();
        assertThat(menu.keyboard()).isEqualTo(KeyboardKind.INLINE);
        assertThat(menu.text()).contains("🏠 Главное меню:", "▶ Идёт урок: Анна");
        assertThat(menu.inlineButtons().stream().flatMap(List::stream)).contains(
                new BotButton("▶ Продолжить · Анна", "lesson:resume:" + lessonId),
                new BotButton("🏁 Завершить · Анна", "lesson:finish:" + lessonId));
    }

    private void assertFinishSummary(BotCall.SentMessage summary, String words) {
        assertThat(botTester.chatState()).isEqualTo("STUDENT_OPTIONS");
        assertThat(summary.keyboard()).isEqualTo(KeyboardKind.INLINE);
        assertThat(summary.text()).contains("🏁 Урок завершён", "📅 Дата:", "⏱ Длительность:",
                "📝 Слова: " + words, "🧑‍🎓 Ученик: Анна");
        assertThat(summary.inlineButtons().stream().flatMap(List::stream).map(BotButton::label))
                .containsExactly(Buttons.START_LESSON, Buttons.DETAILS, Buttons.EXERCISE, Buttons.BACK);
        assertThat(botTester.chatContextDecoded().get("selectedStudentId")).isEqualTo(studentId(АННА));
    }

    private void register(String name) {
        botTester.command("/register");
        botTester.text(name);
    }

    private void addStudent(String name, String levelCode) {
        botTester.button(Buttons.NEW_STUDENT);
        botTester.text(name);
        botTester.callback("level:" + levelCode);
    }

    private void startLessonFor(String name) {
        botTester.command("/list");
        botTester.callback("student:" + studentId(name));
        botTester.callback("action:startlesson");
        assertThat(botTester.chatState()).isEqualTo("IN_LESSON");
    }

    private void openStudentDetails(String name) {
        botTester.command("/list");
        botTester.callback("student:" + studentId(name));
        botTester.callback("action:details");
    }

    private void stubWord(String word, PartOfSpeech pos, List<String> translations) {
        when(wordTranslator.suggestPosAndTranslations(word))
                .thenReturn(new WordPosTranslations(pos, translations));
    }

    private void addWordViaTranslation(String word) {
        stubWord(word, PartOfSpeech.NOUN, List.of("яблоко"));
        botTester.text(word);
        botTester.callback("translation:0");
        assertThat(botTester.chatState()).isEqualTo("IN_LESSON");
    }

    private String studentId(String name) {
        return jdbcTemplate.queryForObject("SELECT id FROM student WHERE name = ?", UUID.class, name).toString();
    }

    private String singleLessonId() {
        var rows = botTester.rows("lesson");
        assertThat(rows).hasSize(1);
        return rows.get(0).get("id").toString();
    }

    private String lessonIdOf(String studentName) {
        var sid = UUID.fromString(studentId(studentName));
        return jdbcTemplate.queryForObject("SELECT id FROM lesson WHERE student_id = ?", UUID.class, sid).toString();
    }

    private String lessonStatus(String lessonId) {
        return jdbcTemplate.queryForObject("SELECT status FROM lesson WHERE id = ?", String.class,
                UUID.fromString(lessonId));
    }

    private Instant endedAt(String lessonId) {
        return jdbcTemplate.queryForObject("SELECT ended_at FROM lesson WHERE id = ?", Instant.class,
                UUID.fromString(lessonId));
    }

    private int activeLessonCount() {
        return jdbcTemplate.queryForObject("SELECT count(*) FROM lesson WHERE status = 'ACTIVE'", Integer.class);
    }

    private boolean studentDeleted(String name) {
        return Boolean.TRUE.equals(jdbcTemplate.queryForObject("SELECT deleted FROM student WHERE name = ?",
                Boolean.class, name));
    }
}
