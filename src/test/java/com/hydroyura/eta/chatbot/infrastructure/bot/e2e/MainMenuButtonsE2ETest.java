package com.hydroyura.eta.chatbot.infrastructure.bot.e2e;

import com.hydroyura.eta.chatbot.view.Messages;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Сквозные сценарии быстрых кнопок главного меню (issue #128, spec e2e-bot-testing): меню —
 * отслеживаемое активное inline-меню с двумя рядами быстрых кнопок, каждая кнопка ведёт на
 * экран одноимённой команды, возврат «Назад» удаляет предыдущий экран ровно один раз, устаревшая
 * кнопка в чужом состоянии даёт контекстный ответ.
 *
 * <p>Тексты, подписи и callback data проверяются литералами (независимо от констант view-слоя).</p>
 */
class MainMenuButtonsE2ETest extends BotE2eTestBase {

    private static final String УЧИТЕЛЬ = "Иван";

    private static final String АННА = "Анна";

    private static final String БОРИС = "Борис";

    private static final String BUTTON_NOT_ACTIVE_TEXT =
            "ℹ️ Эта кнопка неактуальна на текущем экране\n\nОтправьте /start, чтобы вернуться в главное меню.";

    private static final String REPLY_KEYBOARD_REMOVE_TEXT = "...";

    @Test
    void menuAfterRegistrationShouldBeTrackedInlineMenuWithQuickButtons() {
        register();

        assertThat(botTester.chatState()).isEqualTo("ACTIVE");
        var menu = botTester.lastMessage();
        assertThat(menu.text()).contains(Messages.ONBOARDING_REVIEW).contains("Главное меню");
        assertThat(menu.keyboard()).isEqualTo(KeyboardKind.INLINE);
        assertThat(menu.inlineButtons()).hasSize(3);
        assertQuickRows(menu.inlineButtons().subList(0, 2));
        assertThat(menu.inlineButtons().get(2))
                .containsExactly(new BotButton("🎬 Обучающие ролики", "videos:menu"));
        assertThat(menu.replyButtons()).isEmpty();
        assertThat(botTester.liveInlineMenuId()).isEqualTo(menu.messageId());
        assertThat(botTester.liveInlineMenuIds()).containsExactly(menu.messageId());
        assertThat(botTester.chatContextDecoded()).containsEntry("activeInlineMenuId", menu.messageId());
        var removals = replyKeyboardRemovals();
        assertThat(removals).hasSize(1);
        assertThat(botTester.deletes()).extracting(BotCall.DeletedMessage::messageId)
                .contains(removals.get(0).messageId());
    }

    @Test
    void startShouldReplaceMenuWithFreshQuickMenu() {
        register();
        int firstMenuId = botTester.lastMessageId();
        botTester.reset();

        botTester.command("/start");

        assertThat(botTester.chatState()).isEqualTo("ACTIVE");
        var menu = botTester.lastMessage();
        assertThat(menu.text()).isEqualTo("🏠 Главное меню:");
        assertThat(menu.keyboard()).isEqualTo(KeyboardKind.INLINE);
        assertQuickRows(menu.inlineButtons());
        assertThat(botTester.deletes()).extracting(BotCall.DeletedMessage::messageId)
                .containsExactly(firstMenuId);
        assertThat(replyKeyboardRemovals()).isEmpty();
        assertThat(botTester.liveInlineMenuIds()).containsExactly(menu.messageId());
        assertThat(botTester.chatContextDecoded()).containsEntry("activeInlineMenuId", menu.messageId());
        assertThat(menu.replyButtons()).isEmpty();
        assertThat(botTester.replyKeyboardVisible()).isFalse();
    }

    @Test
    void studentListQuickButtonShouldOpenListAndDeleteMenuOnce() {
        registerAndAddStudent(АННА);
        int menuId = botTester.liveInlineMenuId();
        assertThat(menuId).isNotNull();
        botTester.reset();

        botTester.callback("mainmenu:list");
        int listId = botTester.lastMessageId();

        assertThat(botTester.chatState()).isEqualTo("STUDENTS_LIST");
        assertThat(botTester.deletes()).extracting(BotCall.DeletedMessage::messageId)
                .filteredOn(id -> id == menuId).hasSize(1);
        assertThat(botTester.deletes()).extracting(BotCall.DeletedMessage::messageId).doesNotHaveDuplicates();
        assertThat(callIndexOfDelete(menuId)).isLessThan(callIndexOfSend(listId));
        var list = botTester.lastMessage();
        assertThat(list.text()).isEqualTo("👥 Ваши ученики:");
        assertThat(list.keyboard()).isEqualTo(KeyboardKind.INLINE);
        assertThat(flattenCallbacks(list.inlineButtons()))
                .contains("student:" + studentId(АННА), "newstudent", "back:main");
        assertThat(botTester.liveInlineMenuIds()).containsExactly(listId);
        assertThat(botTester.chatContextDecoded()).containsEntry("activeInlineMenuId", listId);

        var students = botTester.rows("student");
        botTester.callback("back:main");
        assertThat(botTester.deletes()).extracting(BotCall.DeletedMessage::messageId)
                .filteredOn(id -> id == listId).hasSize(1);
        assertReturnedMainMenu("🏠 Главное меню:");
        assertThat(botTester.rows("student")).isEqualTo(students);
    }

    @Test
    void newStudentQuickButtonShouldEnterNameFlow() {
        registerAndAddStudent(АННА);
        var students = botTester.rows("student");
        int menuId = botTester.liveInlineMenuId();
        botTester.reset();

        botTester.callback("mainmenu:new");

        assertThat(botTester.chatState()).isEqualTo("AWAITING_STUDENT_NAME");
        var last = botTester.lastMessage();
        assertThat(last.text()).isEqualTo("Введите имя нового ученика");
        assertThat(last.keyboard()).isEqualTo(KeyboardKind.NONE);
        assertThat(botTester.deletes()).extracting(BotCall.DeletedMessage::messageId)
                .filteredOn(id -> id == menuId).hasSize(1);
        assertThat(replyKeyboardRemovals()).hasSize(1);
        assertThat(botTester.liveInlineMenuId()).isNull();
        assertThat(botTester.liveInlineMenuIds()).isEmpty();

        botTester.command("/cancel");
        assertReturnedMainMenu(Messages.CANCELLED + "\n\n🏠 Главное меню:");
        assertThat(botTester.rows("student")).isEqualTo(students);
    }

    @Test
    void findQuickButtonShouldShowSearchPromptAndBackShouldRestoreMenu() {
        register();
        int menuId = botTester.liveInlineMenuId();
        botTester.reset();

        botTester.callback("mainmenu:find");

        assertThat(botTester.chatState()).isEqualTo("STUDENT_SEARCH");
        var prompt = botTester.lastMessage();
        assertThat(prompt.text()).isEqualTo("Введите фрагмент имени ученика");
        assertThat(prompt.keyboard()).isEqualTo(KeyboardKind.INLINE);
        assertThat(prompt.inlineButtons()).containsExactly(List.of(new BotButton("🔙 Назад", "back:main")));
        assertThat(botTester.deletes()).extracting(BotCall.DeletedMessage::messageId)
                .filteredOn(id -> id == menuId).hasSize(1);
        assertThat(callIndexOfDelete(menuId)).isLessThan(callIndexOfSend(prompt.messageId()));
        assertThat(replyKeyboardRemovals()).hasSize(1);
        int promptId = prompt.messageId();
        assertThat(botTester.liveInlineMenuId()).isEqualTo(promptId);
        assertThat(botTester.liveInlineMenuIds()).containsExactly(promptId);
        assertThat(botTester.chatContextDecoded()).containsEntry("activeInlineMenuId", promptId);

        botTester.reset();
        botTester.callback("back:main");

        assertThat(botTester.chatState()).isEqualTo("ACTIVE");
        assertThat(botTester.deletes()).extracting(BotCall.DeletedMessage::messageId)
                .filteredOn(id -> id == promptId).hasSize(1);
        var menu = botTester.lastMessage();
        assertThat(menu.keyboard()).isEqualTo(KeyboardKind.INLINE);
        assertThat(menu.text()).isEqualTo("🏠 Главное меню:");
        assertQuickRows(menu.inlineButtons());
        assertThat(botTester.liveInlineMenuIds()).containsExactly(menu.messageId());
        assertThat(botTester.chatContextDecoded()).containsEntry("activeInlineMenuId", menu.messageId());
    }

    @Test
    void cancelFromSearchAndNewCommandsShouldReturnOneMainMenuWithoutChangingStudents() {
        registerAndAddStudent(АННА);
        var students = botTester.rows("student");

        botTester.callback("mainmenu:find");
        assertThat(botTester.chatState()).isEqualTo("STUDENT_SEARCH");
        botTester.command("/cancel");
        assertReturnedMainMenu(Messages.CANCELLED + "\n\n🏠 Главное меню:");
        assertThat(botTester.rows("student")).isEqualTo(students);

        botTester.command("/find");
        assertThat(botTester.chatState()).isEqualTo("STUDENT_SEARCH");
        botTester.command("/cancel");
        assertReturnedMainMenu(Messages.CANCELLED + "\n\n🏠 Главное меню:");
        assertThat(botTester.rows("student")).isEqualTo(students);

        botTester.command("/new");
        assertThat(botTester.chatState()).isEqualTo("AWAITING_STUDENT_NAME");
        botTester.command("/cancel");
        assertReturnedMainMenu(Messages.CANCELLED + "\n\n🏠 Главное меню:");
        assertThat(botTester.rows("student")).isEqualTo(students);
    }

    @Test
    void accountQuickButtonShouldOpenProfileAndBackShouldRestoreMenu() {
        register();
        int menuId = botTester.liveInlineMenuId();
        botTester.reset();

        botTester.callback("mainmenu:account");
        int accountId = botTester.lastMessageId();

        assertThat(botTester.chatState()).isEqualTo("ACCOUNT");
        var account = botTester.lastMessage();
        assertThat(account.text()).contains(УЧИТЕЛЬ).contains("0");
        assertThat(botTester.deletes()).extracting(BotCall.DeletedMessage::messageId)
                .filteredOn(id -> id == menuId).hasSize(1);
        assertThat(callIndexOfDelete(menuId)).isLessThan(callIndexOfSendText(REPLY_KEYBOARD_REMOVE_TEXT));
        assertThat(callIndexOfSendText(REPLY_KEYBOARD_REMOVE_TEXT)).isLessThan(callIndexOfSend(accountId));
        assertThat(botTester.liveInlineMenuId()).isEqualTo(accountId);

        botTester.reset();
        botTester.callback(accountId, "account:back");

        assertThat(botTester.chatState()).isEqualTo("ACTIVE");
        assertThat(botTester.deletes()).extracting(BotCall.DeletedMessage::messageId)
                .filteredOn(id -> id == accountId).hasSize(1);
        var menu = botTester.lastMessage();
        assertThat(menu.keyboard()).isEqualTo(KeyboardKind.INLINE);
        assertThat(menu.text()).isEqualTo("🏠 Главное меню:");
        assertQuickRows(menu.inlineButtons());
        assertThat(botTester.liveInlineMenuIds()).containsExactly(menu.messageId());
        assertThat(botTester.chatContextDecoded()).containsEntry("activeInlineMenuId", menu.messageId());
    }

    @Test
    void startWithActiveLessonShouldShowLessonBlockAboveQuickButtons() {
        registerAndAddStudent(АННА);
        startLessonFor(АННА);
        String lessonId = lessonIdOf(АННА);
        botTester.reset();

        botTester.command("/start");

        assertThat(botTester.chatState()).isEqualTo("ACTIVE");
        var menu = botTester.lastMessage();
        assertThat(menu.keyboard()).isEqualTo(KeyboardKind.INLINE);
        assertThat(menu.text()).contains("Главное меню", "▶ Идёт урок: " + АННА);
        assertThat(menu.inlineButtons()).hasSize(3);
        assertThat(menu.inlineButtons().get(0)).containsExactly(
                new BotButton("▶ Продолжить · " + АННА, "lesson:resume:" + lessonId),
                new BotButton("🏁 Завершить · " + АННА, "lesson:finish:" + lessonId));
        assertQuickRows(menu.inlineButtons().subList(1, 3));
        assertThat(botTester.deletes()).extracting(BotCall.DeletedMessage::messageId).doesNotHaveDuplicates();
        var removals = replyKeyboardRemovals();
        assertThat(removals).hasSize(1);
        assertThat(botTester.deletes()).extracting(BotCall.DeletedMessage::messageId)
                .contains(removals.get(0).messageId());
        assertThat(botTester.liveInlineMenuId()).isEqualTo(menu.messageId());
        assertThat(lessonStatus(lessonId)).isEqualTo("ACTIVE");
    }

    @Test
    void twoActiveLessonsShouldShowBothBlocksAboveQuickButtons() {
        registerAndAddStudent(АННА);
        addStudent(БОРИС);
        startLessonFor(АННА);
        botTester.command("/start");
        startLessonFor(БОРИС);
        var annaLessonId = lessonIdOf(АННА);
        var borisLessonId = lessonIdOf(БОРИС);
        // детерминированный порядок блоков меню: урок Анны начат раньше (startedAt ASC)
        jdbcTemplate.update("UPDATE lesson SET started_at = started_at - interval '1 hour' WHERE id = ?",
                UUID.fromString(annaLessonId));
        botTester.reset();

        botTester.command("/start");

        assertThat(botTester.chatState()).isEqualTo("ACTIVE");
        var menu = botTester.lastMessage();
        assertThat(menu.keyboard()).isEqualTo(KeyboardKind.INLINE);
        assertThat(menu.text()).contains("Главное меню", "▶ Идёт урок: " + АННА, "▶ Идёт урок: " + БОРИС);
        assertThat(menu.inlineButtons()).hasSize(4);
        assertThat(menu.inlineButtons().stream().flatMap(List::stream).toList()).containsExactly(
                new BotButton("▶ Продолжить · " + АННА, "lesson:resume:" + annaLessonId),
                new BotButton("🏁 Завершить · " + АННА, "lesson:finish:" + annaLessonId),
                new BotButton("▶ Продолжить · " + БОРИС, "lesson:resume:" + borisLessonId),
                new BotButton("🏁 Завершить · " + БОРИС, "lesson:finish:" + borisLessonId),
                new BotButton("👥 Мои студенты", "mainmenu:list"),
                new BotButton("➕ Новый студент", "mainmenu:new"),
                new BotButton("🔍 Найти ученика", "mainmenu:find"),
                new BotButton("👤 Личный кабинет", "mainmenu:account"));
        assertThat(botTester.liveInlineMenuId()).isEqualTo(menu.messageId());

        botTester.callback("lesson:finish:" + annaLessonId);

        assertThat(lessonStatus(annaLessonId)).isEqualTo("ENDED");
        assertThat(lessonStatus(borisLessonId)).isEqualTo("ACTIVE");
    }

    @Test
    void helpStartAndCancelShouldKeepBehaviour() {
        register();
        int menu1 = botTester.lastMessageId();
        assertThat(botTester.liveInlineMenuId()).isEqualTo(menu1);
        botTester.reset();

        botTester.command("/help");
        int menu2 = botTester.lastMessageId();
        assertThat(botTester.chatState()).isEqualTo("ACTIVE");
        assertThat(botTester.lastMessage().keyboard()).isEqualTo(KeyboardKind.INLINE);
        assertThat(botTester.lastMessage().text()).isEqualTo(Messages.ONBOARDING_REVIEW);
        assertThat(botTester.lastMessage().inlineButtons()).containsExactly(
                List.of(new BotButton("🎬 Обучающие ролики", "videos:menu")),
                List.of(new BotButton("🔙 Назад", "mainmenu:main")));
        assertThat(botTester.deletes()).extracting(BotCall.DeletedMessage::messageId).containsExactly(menu1);
        assertThat(botTester.liveInlineMenuIds()).containsExactly(menu2);

        botTester.reset();
        botTester.command("/start");
        int menu3 = botTester.lastMessageId();
        assertThat(botTester.deletes()).extracting(BotCall.DeletedMessage::messageId).containsExactly(menu2);
        assertThat(replyKeyboardRemovals()).isEmpty();
        assertThat(botTester.liveInlineMenuIds()).containsExactly(menu3);

        botTester.reset();
        botTester.command("/cancel");

        assertThat(botTester.chatState()).isEqualTo("ACTIVE");
        assertThat(botTester.lastMessage().text()).isEqualTo("Нет активного действия для отмены");
        assertThat(botTester.deletes()).isEmpty();
        assertThat(botTester.liveInlineMenuId()).isEqualTo(menu3);
    }

    @Test
    void staleQuickButtonInStudentOptionsShouldRespondButtonNotActive() {
        registerAndAddStudent(АННА);
        int oldMenuId = botTester.liveInlineMenuId();
        assertThat(oldMenuId).isNotNull();
        botTester.command("/list");
        botTester.callback("student:" + studentId(АННА));
        assertThat(botTester.chatState()).isEqualTo("STUDENT_OPTIONS");
        int optionsMenuId = botTester.liveInlineMenuId();
        assertThat(optionsMenuId).isNotNull().isNotEqualTo(oldMenuId);
        var contextBefore = botTester.chatContextDecoded();
        botTester.reset();

        botTester.callback(oldMenuId, "mainmenu:list");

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
    void quickButtonWithoutTrackedMenuShouldStillOpenStudentList() {
        registerAndAddStudent(АННА);
        int untrackedMenuId = botTester.liveInlineMenuId();
        assertThat(untrackedMenuId).isNotNull();
        jdbcTemplate.update("UPDATE chat SET context = context - 'activeInlineMenuId' WHERE chat_id = ?", CHAT_ID);
        clearSession();
        botTester.allowStaleInlineMenus();
        botTester.reset();

        botTester.callback(untrackedMenuId, "mainmenu:list");
        int listId = botTester.lastMessageId();

        assertThat(botTester.chatState()).isEqualTo("STUDENTS_LIST");
        var list = botTester.lastMessage();
        assertThat(list.text()).isEqualTo("👥 Ваши ученики:");
        assertThat(list.keyboard()).isEqualTo(KeyboardKind.INLINE);
        assertThat(botTester.liveInlineMenuId()).isEqualTo(listId);
        assertThat(botTester.chatContextDecoded()).containsEntry("activeInlineMenuId", listId);
        assertThat(botTester.deletes()).extracting(BotCall.DeletedMessage::messageId).doesNotHaveDuplicates();
    }

    @Test
    void legacyReplyButtonFromActiveShouldDeleteTrackedMenuOnce() {
        register();
        int menuId = botTester.liveInlineMenuId();
        assertThat(menuId).isNotNull();
        botTester.reset();

        botTester.button("➕ Новый студент");

        assertThat(botTester.chatState()).isEqualTo("AWAITING_STUDENT_NAME");
        assertThat(botTester.lastMessage().text()).isEqualTo("Введите имя нового ученика");
        assertThat(botTester.deletes()).extracting(BotCall.DeletedMessage::messageId)
                .filteredOn(id -> id == menuId).hasSize(1);
        assertThat(replyKeyboardRemovals()).hasSize(1);
        assertThat(botTester.liveInlineMenuId()).isNull();
    }

    private void register() {
        botTester.command("/register");
        botTester.text(УЧИТЕЛЬ);
    }

    private void registerAndAddStudent(String name) {
        register();
        addStudent(name);
    }

    private void addStudent(String name) {
        botTester.command("/new");
        botTester.text(name);
        botTester.callback("level:B1");
        assertThat(botTester.chatState()).isEqualTo("ACTIVE");
    }

    private void startLessonFor(String name) {
        botTester.command("/list");
        botTester.callback("student:" + studentId(name));
        botTester.callback("action:startlesson");
        assertThat(botTester.chatState()).isEqualTo("IN_LESSON");
    }

    private void assertReturnedMainMenu(String text) {
        assertThat(botTester.chatState()).isEqualTo("ACTIVE");
        var menu = botTester.lastMessage();
        assertThat(menu.text()).isEqualTo(text);
        assertThat(menu.keyboard()).isEqualTo(KeyboardKind.INLINE);
        assertQuickRows(menu.inlineButtons());
        assertThat(botTester.liveInlineMenuIds()).containsExactly(menu.messageId());
    }

    private void assertQuickRows(List<List<BotButton>> rows) {
        assertThat(rows).hasSize(2);
        assertThat(rows.get(0)).containsExactly(
                new BotButton("👥 Мои студенты", "mainmenu:list"),
                new BotButton("➕ Новый студент", "mainmenu:new"));
        assertThat(rows.get(1)).containsExactly(
                new BotButton("🔍 Найти ученика", "mainmenu:find"),
                new BotButton("👤 Личный кабинет", "mainmenu:account"));
        assertThat(rows.stream().flatMap(List::stream).map(BotButton::label).toList())
                .noneMatch(label -> label.contains("Поддержка") || label.contains("Админка")
                        || label.contains("Упражнения") || label.contains("Справка"));
    }

    private List<BotCall.SentMessage> replyKeyboardRemovals() {
        return botTester.messages().stream()
                .filter(message -> REPLY_KEYBOARD_REMOVE_TEXT.equals(message.text()))
                .toList();
    }

    private String studentId(String name) {
        return jdbcTemplate.queryForObject("SELECT id FROM student WHERE name = ?", UUID.class, name).toString();
    }

    private String lessonIdOf(String studentName) {
        var sid = UUID.fromString(studentId(studentName));
        return jdbcTemplate.queryForObject("SELECT id FROM lesson WHERE student_id = ?", UUID.class, sid).toString();
    }

    private String lessonStatus(String lessonId) {
        return jdbcTemplate.queryForObject("SELECT status FROM lesson WHERE id = ?", String.class,
                UUID.fromString(lessonId));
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

    private static List<String> flattenCallbacks(List<List<BotButton>> buttons) {
        return buttons.stream().flatMap(List::stream).map(BotButton::callbackData).toList();
    }
}
