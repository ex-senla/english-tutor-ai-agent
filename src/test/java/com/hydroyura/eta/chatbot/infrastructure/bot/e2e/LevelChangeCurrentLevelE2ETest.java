package com.hydroyura.eta.chatbot.infrastructure.bot.e2e;

import com.hydroyura.eta.chatbot.view.Buttons;
import com.hydroyura.eta.chatbot.view.Messages;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Сквозные сценарии маркера текущего уровня на экране смены уровня (issue #130, spec
 * student-level / e2e-bot-testing): кнопка текущего уровня помечена «✓ », callback-данные и
 * состав клавиатуры прежние, маркер следует за сохранённым уровнем ученика.
 */
class LevelChangeCurrentLevelE2ETest extends BotE2eTestBase {

    private static final String АННА = "Анна";

    private static final String БОРИС = "Борис";

    private static final String УЧИТЕЛЬ = "Иван";

    private static final String BACK_BUTTON_LABEL = Buttons.BACK;

    @Test
    void levelChangeShouldMarkCurrentLevelAndFollowChangedLevel() {
        register(УЧИТЕЛЬ);
        addStudent(АННА, "B1");
        openLevelChangeScreen(АННА);

        assertThat(botTester.chatState()).isEqualTo("AWAITING_STUDENT_LEVEL_CHANGE");
        var first = lastScreen();
        assertThat(first.text()).isEqualTo(Messages.CHOOSE_NEW_LEVEL);
        assertThat(rowSizes(first)).containsExactly(3, 3, 1);
        assertThat(labels(first)).containsExactly("A1", "A2", "\u2713 B1", "B2", "C1", "C2", BACK_BUTTON_LABEL);
        assertThat(callbacks(first)).containsExactly("level:A1", "level:A2", "level:B1", "level:B2", "level:C1",
                "level:C2", "back:main");
        assertNoUnexpectedError();

        botTester.reset();
        botTester.callback("level:B1");

        assertThat(botTester.chatState()).isEqualTo("STUDENT_DETAILS");
        assertThat(lastScreen().text()).contains("📊 Уровень: B1");
        assertThat(cefrLevel(АННА)).isEqualTo("B1");
        assertNoButtonsBelowMessage();
        assertNoUnexpectedError();

        botTester.reset();
        botTester.callback("levelchange");
        assertThat(labels(lastScreen())).containsExactly("A1", "A2", "\u2713 B1", "B2", "C1", "C2",
                BACK_BUTTON_LABEL);

        botTester.reset();
        botTester.callback("level:B2");

        assertThat(botTester.chatState()).isEqualTo("STUDENT_DETAILS");
        assertThat(lastScreen().text()).contains("📊 Уровень: B2");
        assertThat(cefrLevel(АННА)).isEqualTo("B2");

        botTester.reset();
        botTester.callback("levelchange");

        var afterChange = lastScreen();
        assertThat(afterChange.text()).isEqualTo(Messages.CHOOSE_NEW_LEVEL);
        assertThat(labels(afterChange)).containsExactly("A1", "A2", "B1", "\u2713 B2", "C1", "C2",
                BACK_BUTTON_LABEL);
        assertThat(labels(afterChange).stream().filter(label -> label.contains("\u2713"))).hasSize(1);
        assertNoUnexpectedError();
    }

    @Test
    void invalidLevelPayloadShouldShowKeyboardWithCurrentLevelMarker() {
        register(УЧИТЕЛЬ);
        addStudent(АННА, "B1");
        openLevelChangeScreen(АННА);

        botTester.reset();
        botTester.callback("level:ZZ");

        assertThat(botTester.chatState()).isEqualTo("AWAITING_STUDENT_LEVEL_CHANGE");
        var screen = lastScreen();
        assertThat(screen.text()).isEqualTo(Messages.USE_BUTTONS_BELOW);
        assertThat(labels(screen)).containsExactly("A1", "A2", "\u2713 B1", "B2", "C1", "C2", BACK_BUTTON_LABEL);
        assertThat(callbacks(screen)).containsExactly("level:A1", "level:A2", "level:B1", "level:B2", "level:C1",
                "level:C2", "back:main");
        assertThat(cefrLevel(АННА)).isEqualTo("B1");
        assertNoUnexpectedError();
    }

    @Test
    void twoStudentsShouldMarkLevelOfSelectedStudent() {
        register(УЧИТЕЛЬ);
        addStudent(АННА, "B1");
        addStudent(БОРИС, "A2");

        openLevelChangeScreen(АННА);

        assertThat(labels(lastScreen())).containsExactly("A1", "A2", "\u2713 B1", "B2", "C1", "C2",
                BACK_BUTTON_LABEL);

        botTester.reset();
        openLevelChangeScreen(БОРИС);

        assertThat(labels(lastScreen())).containsExactly("A1", "\u2713 A2", "B1", "B2", "C1", "C2",
                BACK_BUTTON_LABEL);
        assertNoUnexpectedError();
    }

    @Test
    void newStudentLevelScreenShouldStayWithoutMarker() {
        register(УЧИТЕЛЬ);
        botTester.reset();
        botTester.command("/new");
        botTester.text("Пётр");

        assertThat(botTester.chatState()).isEqualTo("AWAITING_STUDENT_LEVEL");
        var screen = botTester.lastMessage();
        assertThat(labels(screen.inlineButtons())).containsExactly("A1", "A2", "B1", "B2", "C1", "C2");
        assertThat(callbacks(screen.inlineButtons())).containsExactly("level:A1", "level:A2", "level:B1",
                "level:B2", "level:C1", "level:C2");
        assertThat(labels(screen.inlineButtons())).noneMatch(label -> label.contains("\u2713"));

        botTester.callback("level:B1");

        assertThat(botTester.chatState()).isEqualTo("ACTIVE");
        assertNoUnexpectedError();
    }

    private void openLevelChangeScreen(String name) {
        botTester.command("/start");
        botTester.command("/list");
        botTester.callback("student:" + studentId(name));
        botTester.callback("action:details");
        assertThat(botTester.chatState()).isEqualTo("STUDENT_DETAILS");
        botTester.reset();
        botTester.callback("levelchange");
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

    /**
     * Последний показанный экран с inline-кнопками: экран смены уровня редактирует сообщение
     * карточки ученика, поэтому последний исходящий вызов — {@code edit}, а не {@code send}.
     */
    private Screen lastScreen() {
        var calls = botTester.calls();
        for (var i = calls.size() - 1; i >= 0; i--) {
            var call = calls.get(i);
            if (call instanceof BotCall.SentMessage sent && !sent.inlineButtons().isEmpty()) {
                return new Screen(sent.messageId(), sent.text(), sent.inlineButtons());
            }
            if (call instanceof BotCall.EditedMessage edit && !edit.buttons().isEmpty()) {
                return new Screen(edit.messageId(), edit.text(), edit.buttons());
            }
        }
        throw new AssertionError("No inline screen in " + calls);
    }

    private static List<String> labels(Screen screen) {
        return labels(screen.buttons());
    }

    private static List<String> labels(List<List<BotButton>> buttons) {
        return buttons.stream().flatMap(List::stream).map(BotButton::label).toList();
    }

    private static List<String> callbacks(Screen screen) {
        return callbacks(screen.buttons());
    }

    private static List<String> callbacks(List<List<BotButton>> buttons) {
        return buttons.stream().flatMap(List::stream).map(BotButton::callbackData).toList();
    }

    private static List<Integer> rowSizes(Screen screen) {
        return screen.buttons().stream().map(List::size).toList();
    }

    private String studentId(String name) {
        return jdbcTemplate.queryForObject("SELECT id FROM student WHERE name = ?", UUID.class, name).toString();
    }

    private String cefrLevel(String name) {
        return jdbcTemplate.queryForObject("SELECT cefr_level FROM student WHERE name = ?", String.class, name);
    }

    private void assertNoButtonsBelowMessage() {
        assertThat(botTester.messages()).noneMatch(message -> Messages.USE_BUTTONS_BELOW.equals(message.text()));
        assertThat(botTester.edits()).noneMatch(edit -> Messages.USE_BUTTONS_BELOW.equals(edit.text()));
    }

    private void assertNoUnexpectedError() {
        assertThat(botTester.messages())
                .noneMatch(message -> Messages.UNEXPECTED_ERROR.equals(message.text()));
        assertThat(botTester.edits()).noneMatch(edit -> Messages.UNEXPECTED_ERROR.equals(edit.text()));
    }

    private record Screen(int messageId, String text, List<List<BotButton>> buttons) {
    }
}
