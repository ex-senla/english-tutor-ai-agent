package com.hydroyura.eta.chatbot.infrastructure.bot.e2e;

import com.hydroyura.eta.chatbot.view.Buttons;
import com.hydroyura.eta.chatbot.view.Messages;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class DictionaryPdfExportE2ETest extends BotE2eTestBase {

    @Test
    void shouldExportDictionaryPdfAndKeepNavigationWorking() {
        register();
        addStudentViaMainMenu("Пётр", "B1");
        seedWords(dictionaryId());

        openDictionary();

        var dictionaryEdit = lastEdit(botTester);
        assertThat(flattenLabels(dictionaryEdit.buttons())).contains("📄 Экспорт в PDF");
        assertThat(flattenCallbacks(dictionaryEdit.buttons())).contains("wdpdf");

        botTester.callback("wdpdf");

        var documents = botTester.documents();
        assertThat(documents).hasSize(1);
        var document = documents.get(0);
        assertThat(document.fileName()).startsWith("dictionary_").contains("пётр").endsWith(".pdf");
        assertThat(document.caption()).isEqualTo("📚 Словарь: Пётр");
        assertThat(document.content()).isNotEmpty();
        assertThat(new String(document.content(), 0, 4, StandardCharsets.ISO_8859_1)).isEqualTo("%PDF");
        assertThat(botTester.chatState()).isEqualTo("STUDENT_DICTIONARY");
        assertThat(dictionaryEdit.text()).startsWith("📚 Словарь:\nСтраница 1/2\n");

        botTester.callback("wdpg:next");
        assertThat(botTester.chatState()).isEqualTo("STUDENT_DICTIONARY");
        assertThat(lastEdit(botTester).text()).startsWith("📚 Словарь:\nСтраница 2/2\n").contains("w9");

        botTester.callback("wdpg:prev");
        assertThat(lastEdit(botTester).text()).startsWith("📚 Словарь:\nСтраница 1/2\n").contains("apple");

        botTester.callback("wdback");
        assertThat(botTester.chatState()).isEqualTo("STUDENT_OPTIONS");
    }

    @Test
    void backShouldReturnToStudentMenuInSameMessageAndAllowReopeningDictionary() {
        register();
        addStudentViaMainMenu("Пётр", "B1");
        seedWords(dictionaryId());
        var studentId = studentId();

        openDictionary();
        botTester.callback("wdpg:next");
        int menuId = botTester.liveInlineMenuId();
        botTester.reset();

        botTester.callback("wdback");

        assertThat(botTester.chatState()).isEqualTo("STUDENT_OPTIONS");
        var menu = lastEdit(botTester);
        assertThat(menu.messageId()).isEqualTo(menuId);
        assertThat(menu.text()).isEqualTo("🧑‍🎓 Ученик: Пётр");
        assertThat(flattenLabels(menu.buttons())).contains(Buttons.START_LESSON, Buttons.DETAILS, Buttons.DICTIONARY,
                Buttons.EXERCISE).doesNotContain("Изменить уровень", "Удалить ученика");
        assertThat(botTester.deletes()).isEmpty();
        assertThat(botTester.liveInlineMenuId()).isEqualTo(menuId);
        assertThat(botTester.chatContextDecoded().get("selectedStudentId")).isEqualTo(studentId);
        assertThat(botTester.chatContextDecoded().get("selectedStudentName")).isEqualTo("Пётр");

        botTester.callback("action:dictionary");

        assertThat(botTester.chatState()).isEqualTo("STUDENT_DICTIONARY");
        assertThat(botTester.chatContextDecoded().get("dictionaryPage")).hasToString("0");
        assertThat(lastEdit(botTester).text()).contains("apple").doesNotContain("w9");
    }

    @Test
    void backFromEmptyDictionaryShouldReturnToStudentMenu() {
        register();
        addStudentViaMainMenu("Пётр", "B1");
        openDictionary();

        botTester.callback("wdback");

        assertThat(botTester.chatState()).isEqualTo("STUDENT_OPTIONS");
        assertThat(lastEdit(botTester).text()).isEqualTo("🧑‍🎓 Ученик: Пётр");
    }

    @Test
    void cancelInDictionaryShouldReturnToStudentMenu() {
        register();
        addStudentViaMainMenu("Пётр", "B1");
        seedWords(dictionaryId());
        var studentId = studentId();
        openDictionary();
        botTester.callback("wdpg:next");

        botTester.command("/cancel");

        assertThat(botTester.chatState()).isEqualTo("STUDENT_OPTIONS");
        var screen = botTester.lastMessage();
        assertThat(screen.text()).contains(Messages.CANCELLED).contains("🧑‍🎓 Ученик: Пётр");
        assertThat(flattenLabels(screen.inlineButtons())).contains(Buttons.DETAILS, Buttons.DICTIONARY,
                Buttons.EXERCISE).doesNotContain("Изменить уровень");
        assertThat(botTester.chatContextDecoded()).doesNotContainKey("dictionaryPage");
        assertThat(botTester.chatContextDecoded().get("selectedStudentId")).isEqualTo(studentId);
    }

    @Test
    void resetShouldKeepDictionaryState() {
        register();
        addStudentViaMainMenu("Пётр", "B1");
        seedWords(dictionaryId());
        var wordId = jdbcTemplate.queryForObject("SELECT id FROM word_info WHERE word_value = 'big'", UUID.class);
        openDictionary();

        botTester.callback("wdreset:" + wordId);

        assertThat(botTester.chatState()).isEqualTo("STUDENT_DICTIONARY");
    }

    @Test
    void shouldNotShowExportButtonForEmptyDictionary() {
        register();
        addStudentViaMainMenu("Пётр", "B1");

        openDictionary();

        var dictionaryEdit = lastEdit(botTester);
        assertThat(dictionaryEdit.text()).isEqualTo("📚 Словарь пуст");
        assertThat(flattenLabels(dictionaryEdit.buttons())).doesNotContain("📄 Экспорт в PDF");
        assertThat(flattenLabels(dictionaryEdit.buttons())).containsExactly("🔙 Назад");
    }

    private void register() {
        botTester.command("/register");
        botTester.text("Иван");
    }

    private void addStudentViaMainMenu(String name, String levelCode) {
        botTester.button(Buttons.NEW_STUDENT);
        botTester.text(name);
        botTester.callback("level:" + levelCode);
    }

    private void openDictionary() {
        botTester.command("/list");
        botTester.callback("student:" + studentId());
        botTester.callback("action:dictionary");
        assertThat(botTester.chatState()).isEqualTo("STUDENT_DICTIONARY");
    }

    private String studentId() {
        return botTester.rows("student").get(0).get("id").toString();
    }

    private UUID dictionaryId() {
        return UUID.fromString(botTester.rows("student").get(0).get("dictionary_id").toString());
    }

    private void seedWords(UUID dictionaryId) {
        seedWord(dictionaryId, "apple", "NOUN", 3, 0, "яблоко");
        seedWord(dictionaryId, "run", "VERB", 3, 1, "бегать");
        seedWord(dictionaryId, "big", "ADJECTIVE", 3, 3, "большой");
        seedWord(dictionaryId, "good morning", "EXPRESSION", 3, 0, "доброе утро");
        seedWord(dictionaryId, "w5", "NOUN", 3, 0, "перевод 5");
        seedWord(dictionaryId, "w6", "NOUN", 3, 0, "перевод 6");
        seedWord(dictionaryId, "w7", "NOUN", 3, 0, "перевод 7");
        seedWord(dictionaryId, "w8", "NOUN", 3, 0, "перевод 8");
        seedWord(dictionaryId, "w9", "NOUN", 3, 0, "перевод 9");
    }

    private void seedWord(UUID dictionaryId, String value, String pos, int target, int current,
            String... translations) {
        var wordInfoId = UUID.randomUUID();
        jdbcTemplate.update(
                "INSERT INTO word_info (id, dictionary_id, word_value, part_of_speech, target_repetitions,"
                        + " current_repetitions, reset_count, created_at, next_review_at)"
                        + " VALUES (?, ?, ?, ?, ?, ?, ?, now(), (CURRENT_TIMESTAMP AT TIME ZONE 'UTC')::date)",
                wordInfoId, dictionaryId, value, pos, target, current, 0);
        for (int position = 0; position < translations.length; position++) {
            jdbcTemplate.update(
                    "INSERT INTO word_info_translation (word_info_id, translation, position) VALUES (?, ?, ?)",
                    wordInfoId, translations[position], position);
        }
    }

    private static BotCall.EditedMessage lastEdit(BotTester botTester) {
        var edits = botTester.edits();
        assertThat(edits).isNotEmpty();
        return edits.get(edits.size() - 1);
    }

    private static List<String> flattenLabels(List<List<BotButton>> buttons) {
        return buttons.stream().flatMap(List::stream).map(BotButton::label).toList();
    }

    private static List<String> flattenCallbacks(List<List<BotButton>> buttons) {
        return buttons.stream().flatMap(List::stream).map(BotButton::callbackData).toList();
    }
}
