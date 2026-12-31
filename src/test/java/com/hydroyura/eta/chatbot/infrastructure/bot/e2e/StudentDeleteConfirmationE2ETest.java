package com.hydroyura.eta.chatbot.infrastructure.bot.e2e;

import com.hydroyura.eta.chatbot.domain.chat.ChatState;
import com.hydroyura.eta.chatbot.view.Buttons;
import com.hydroyura.eta.chatbot.view.Callbacks;
import com.hydroyura.eta.chatbot.view.Messages;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static com.hydroyura.eta.chatbot.domain.chat.ChatState.AWAITING_STUDENT_DELETE;
import static com.hydroyura.eta.chatbot.domain.chat.ChatState.STUDENT_DETAILS;
import static java.util.stream.Collectors.toMap;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertAll;
import static org.mockito.Mockito.verify;

@Slf4j
class StudentDeleteConfirmationE2ETest extends BotE2eTestBase {

    private Student a;

    private Student b;

    private Map<String, Map<String, Object>> originalRows;

    @BeforeEach
    void createTwoStudents() {
        botTester.command("/register");
        botTester.text("Учитель Тестовый");
        for (var name : List.of("Анна Тестовая", "Борис Тестовый")) {
            botTester.button(Buttons.NEW_STUDENT);
            botTester.text(name);
            botTester.callback("level:B1");
        }
        assertThat(botTester.count("teacher")).isEqualTo(1);
        assertThat(botTester.count("lesson")).isZero();
        originalRows = studentRows();
        assertThat(originalRows).hasSize(2);
        assertThat(originalRows.values()).allMatch(row -> Boolean.FALSE.equals(row.get("deleted")));
        a = studentNamed("Анна Тестовая");
        b = studentNamed("Борис Тестовый");
        assertThat(a.id()).isNotEqualTo(b.id());
        assertVisibleStudents(a, b);
    }

    @Test
    void currentConfirmationShouldSoftDeleteOnlySelectedStudent() {
        confirmAndVerify(openConfirmation(b, openCard(b)));
    }

    @Test
    void currentCancellationShouldKeepBothStudentsAndReturnSelectedCard() {
        cancelAndVerify(openConfirmation(b, openCard(b)));
    }

    @Test
    void staleConfirmationShouldLeaveCurrentCancellationWorking() {
        cancelAndVerify(rejectOldConfirmationWhileConfirmingB("S-03"));
    }

    @Test
    void staleConfirmationShouldLeaveCurrentConfirmationWorking() {
        confirmAndVerify(rejectOldConfirmationWhileConfirmingB("S-04"));
    }

    @Test
    void staleConfirmationShouldLeaveCurrentCardWorking() {
        var old = openConfirmation(a, openCard(a));
        var card = openCard(b);

        assertStaleConfirmationRejected("S-05", old, card, STUDENT_DETAILS);
        openConfirmation(b, card);
        assertThat(studentRows()).isEqualTo(originalRows);
    }

    private Confirmation rejectOldConfirmationWhileConfirmingB(String scenario) {
        var old = openConfirmation(a, openCard(a));
        var current = openConfirmation(b, openCard(b));
        assertStaleConfirmationRejected(scenario, old, current.message(), AWAITING_STUDENT_DELETE);
        return current;
    }

    private void assertStaleConfirmationRejected(String scenario, Confirmation old, BotCall.EditedMessage current,
            ChatState currentState) {
        assertThat(current.messageId()).as("отдельный экран ученика B").isNotEqualTo(old.message().messageId());
        assertCurrentScreen(b, current, currentState);
        assertThat(studentRows()).isEqualTo(originalRows);
        var callOffset = botTester.calls().size();
        var queryId = "issue-193-" + scenario + "-" + UUID.randomUUID();
        var update = TestUpdates.callback(CHAT_ID, old.message().messageId(), old.confirm().callbackData());
        update.getCallbackQuery().setId(queryId);

        // assertAll сохраняет ошибку BotTester и всё равно проверяет ответ, состояние и уже завершённые записи.
        assertAll(scenario + " " + queryId,
                () -> botTester.receive(update),
                () -> {
                    verify(responseSender).answerCallbackQuery(queryId);
                    log.info("{} callback acknowledged: {}", scenario, queryId);
                },
                () -> {
                    var calls = botTester.calls();
                    var replies = calls.subList(callOffset, calls.size());
                    log.info("{} old={} current={} callback={} replies={}", scenario, old, current, queryId, replies);
                    var texts = replies.stream().map(call -> switch (call) {
                        case BotCall.SentMessage sent -> sent.text();
                        case BotCall.EditedMessage edit -> edit.text();
                        default -> "";
                    }).toList();
                    assertThat(texts).doesNotContain(Messages.UNEXPECTED_ERROR)
                            .anyMatch(text -> !text.isBlank() && !"...".equals(text));
                },
                () -> {
                    var after = studentRows();
                    log.info("{} PostgreSQL before={} after={} state={} context={} liveMenus={}", scenario,
                            originalRows, after, botTester.chatState(), botTester.chatContextDecoded(),
                            outgoingCallsRecorder.liveInlineMenuButtons(CHAT_ID));
                    assertThat(after).as("обе строки сохранены до актуального действия").isEqualTo(originalRows);
                },
                () -> assertCurrentScreen(b, current, currentState));
    }

    private void confirmAndVerify(Confirmation confirmation) {
        botTester.callback(confirmation.message().messageId(), confirmation.confirm().callbackData());

        var after = studentRows();
        assertThat(after).containsOnlyKeys(a.id(), b.id()).containsEntry(a.id(), originalRows.get(a.id()));
        assertThat(after.get(b.id())).containsEntry("deleted", true);
        assertVisibleStudents(a);
    }

    private void cancelAndVerify(Confirmation confirmation) {
        var card = clickAndReadEdit(confirmation.message().messageId(), confirmation.cancel());

        assertCard(b, card);
        assertThat(studentRows()).isEqualTo(originalRows);
        assertVisibleStudents(a, b);
    }

    private BotCall.EditedMessage openCard(Student student) {
        var list = openFreshList();
        var studentButton = button(flatten(list.inlineButtons()), student.name());
        assertThat(studentButton).isEqualTo(student.listButton());
        var options = clickAndReadEdit(list.messageId(), studentButton);
        var card = clickAndReadEdit(options.messageId(), button(flatten(options.buttons()), Buttons.DETAILS));
        assertCard(student, card);
        return card;
    }

    private Confirmation openConfirmation(Student student, BotCall.EditedMessage card) {
        var message = clickAndReadEdit(card.messageId(), button(flatten(card.buttons()), Buttons.DELETE_STUDENT));
        assertThat(message.text()).isEqualTo(Messages.STUDENT_DELETE_CONFIRM.formatted(student.name()));
        assertCurrentScreen(student, message, AWAITING_STUDENT_DELETE);
        var buttons = flatten(message.buttons());
        return new Confirmation(student, message, button(buttons, Buttons.DELETE_CONFIRM),
                button(buttons, Buttons.DELETE_CANCEL));
    }

    private void assertCard(Student student, BotCall.EditedMessage card) {
        assertThat(card.text()).startsWith(Messages.STUDENT_CARD_TITLE.formatted(student.name()) + "\n");
        assertThat(flatten(card.buttons())).extracting(BotButton::label).contains(Buttons.DELETE_STUDENT);
        assertCurrentScreen(student, card, STUDENT_DETAILS);
    }

    private void assertCurrentScreen(Student student, BotCall.EditedMessage screen, ChatState state) {
        assertThat(botTester.chatState()).isEqualTo(state.name());
        assertThat(botTester.chatContextDecoded()).containsEntry("selectedStudentId", student.id())
                .containsEntry("activeInlineMenuId", screen.messageId());
        assertThat(outgoingCallsRecorder.liveInlineMenuButtons(CHAT_ID))
                .containsOnly(Map.entry(screen.messageId(), flatten(screen.buttons())));
    }

    private BotCall.EditedMessage clickAndReadEdit(int messageId, BotButton button) {
        var previousEdits = botTester.edits().size();
        botTester.callback(messageId, button.callbackData());
        var edits = botTester.edits();
        assertThat(edits).hasSize(previousEdits + 1);
        return edits.getLast();
    }

    private BotCall.SentMessage openFreshList() {
        botTester.command("/start");
        botTester.command("/list");
        var list = botTester.lastMessage();
        assertThat(list.text()).isEqualTo(Messages.STUDENTS_LIST_TITLE);
        assertThat(botTester.liveInlineMenuId()).isEqualTo(list.messageId());
        return list;
    }

    private void assertVisibleStudents(Student... expected) {
        var studentButtons = flatten(openFreshList().inlineButtons()).stream()
                .filter(button -> button.callbackData().startsWith(Callbacks.STUDENT + ":"))
                .toList();
        assertThat(studentButtons).containsExactlyInAnyOrderElementsOf(
                List.of(expected).stream().map(Student::listButton).toList());
    }

    private Map<String, Map<String, Object>> studentRows() {
        return botTester.rows("student").stream().collect(toMap(row -> row.get("id").toString(), row -> row));
    }

    private Student studentNamed(String name) {
        var rows = originalRows.entrySet().stream().filter(entry -> name.equals(entry.getValue().get("name")))
                .toList();
        assertThat(rows).hasSize(1);
        return new Student(name, rows.getFirst().getKey());
    }

    private static List<BotButton> flatten(List<List<BotButton>> keyboard) {
        return keyboard.stream().flatMap(List::stream).toList();
    }

    private static BotButton button(List<BotButton> buttons, String label) {
        var matches = buttons.stream().filter(button -> label.equals(button.label())).toList();
        assertThat(matches).as("показанная кнопка %s", label).hasSize(1);
        return matches.getFirst();
    }

    private record Student(String name, String id) {

        BotButton listButton() {
            return new BotButton(name, Callbacks.STUDENT + ":" + id);
        }
    }

    private record Confirmation(Student student, BotCall.EditedMessage message, BotButton confirm, BotButton cancel) {
    }
}
