package com.hydroyura.eta.chatbot.infrastructure.bot.e2e;

import com.hydroyura.eta.chatbot.view.Buttons;
import com.hydroyura.eta.chatbot.view.Messages;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.telegram.telegrambots.meta.api.methods.send.SendDocument;
import org.telegram.telegrambots.meta.exceptions.TelegramApiException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;

class DictionaryPdfExportE2ETest extends BotE2eTestBase {

    @Test
    void shouldExportDictionaryPdfAndKeepNavigationWorking() throws IOException,
            TelegramApiException {
        register();
        addStudentViaMainMenu("Пётр", "B1");
        var dictionaryId = dictionaryId();
        seedFirstEight(dictionaryId);

        openDictionary();
        var singlePage = lastEdit(botTester);
        assertThat(singlePage.text()).startsWith("📚 Словарь:\n").doesNotContain("Страница");
        assertThat(flattenCallbacks(singlePage.buttons())).doesNotContain("wdpg:next", "wdpg:prev");
        assertFirstEight(singlePage.text());

        seedWord(dictionaryId, "w9", "NOUN", 3, 0, "перевод 9");
        botTester.callback("wdback");
        botTester.callback("action:dictionary");
        var firstPage = lastEdit(botTester);
        assertThat(flattenLabels(firstPage.buttons())).contains("📄 Экспорт в PDF");
        assertThat(flattenCallbacks(firstPage.buttons())).contains("wdpdf", "wdpg:next").doesNotContain("wdpg:prev");
        assertThat(firstPage.text()).startsWith("📚 Словарь:\nСтраница 1/2\n");
        assertFirstEight(firstPage.text());

        botTester.callback("wdpg:next");
        assertThat(botTester.chatState()).isEqualTo("STUDENT_DICTIONARY");
        var secondPage = lastEdit(botTester);
        assertThat(flattenCallbacks(secondPage.buttons())).contains("wdpg:prev", "wdpdf").doesNotContain("wdpg:next");
        assertThat(secondPage.text()).startsWith("📚 Словарь:\nСтраница 2/2\n").contains("w9");
        assertThat(secondPage.text().lines().skip(2)).containsExactly("w9: перевод 9 (📛 Существительное, 🆕 Новое)");
        int before = botTester.documents().size();

        botTester.callback("wdpdf");

        var documents = botTester.documents();
        assertThat(documents).hasSize(before + 1);
        var document = documents.get(before);
        var request = ArgumentCaptor.forClass(SendDocument.class);
        verify(responseSender).send(request.capture());
        assertThat(request.getValue().getChatId()).isEqualTo(CHAT_ID.toString());
        assertThat(document.fileName()).startsWith("dictionary_").contains("пётр").endsWith(".pdf");
        assertThat(document.caption()).isEqualTo("📚 Словарь: Пётр");
        assertThat(document.content()).isNotEmpty();
        assertThat(new String(document.content(), 0, 4, StandardCharsets.ISO_8859_1)).isEqualTo("%PDF");
        try (var pdf = PDDocument.load(document.content())) {
            var text = new PDFTextStripper().getText(pdf).replaceAll("(?U)\\s+", " ").trim();
            assertThat(text).contains("Пётр", "CEFR level: B1", "Total: 9", "New: 7", "In progress: 1", "Learned: 1");
            assertThat(text).containsSubsequence("New (7)", "Noun", "apple — яблоко, плод", "w5 — перевод 5",
                    "w6 — перевод 6", "w7 — перевод 7", "w8 — перевод 8", "w9 — перевод 9", "Expression",
                    "good morning — доброе утро", "In progress (1)", "Verb", "run — бегать",
                    "Learned (1)", "Adjective", "big — большой");
        }
        assertThat(botTester.chatState()).isEqualTo("STUDENT_DICTIONARY");

        botTester.callback("wdpg:prev");
        assertThat(lastEdit(botTester).text()).isEqualTo(firstPage.text());
        assertThat(lastEdit(botTester).messageId()).isEqualTo(secondPage.messageId());

        botTester.callback("wdback");
        assertThat(botTester.chatState()).isEqualTo("STUDENT_OPTIONS");
    }

    private static void assertFirstEight(String page) {
        assertThat(page.lines().filter(line -> !line.startsWith("📚 Словарь:") && !line.startsWith("Страница")))
                .containsExactlyInAnyOrder("apple: яблоко, плод (📛 Существительное, 🆕 Новое)",
                        "run: бегать (🏃 Глагол, 🔄 В процессе)", "big: большой (🎨 Прилагательное, ✅ Выучено)",
                        "good morning: доброе утро (🗣️ Выражение, 🆕 Новое)",
                        "w5: перевод 5 (📛 Существительное, 🆕 Новое)", "w6: перевод 6 (📛 Существительное, 🆕 Новое)",
                        "w7: перевод 7 (📛 Существительное, 🆕 Новое)", "w8: перевод 8 (📛 Существительное, 🆕 Новое)");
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
        assertThat(flattenCallbacks(menu.buttons())).contains("review:open");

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
        assertThat(flattenCallbacks(screen.inlineButtons())).contains("review:open");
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

        var before = lastEdit(botTester);
        assertThat(flattenCallbacks(before.buttons())).contains("wdreset:" + wordId);
        assertThat(before.text()).contains("big: большой (🎨 Прилагательное, ✅ Выучено)");
        var otherWords = botTester.rows("word_info").stream().filter(row -> !wordId.equals(row.get("id"))).toList();

        botTester.callback("wdreset:" + wordId);

        assertThat(botTester.chatState()).isEqualTo("STUDENT_DICTIONARY");
        var after = lastEdit(botTester);
        assertThat(after.text()).isEqualTo(before.text().replace("big: большой (🎨 Прилагательное, ✅ Выучено)",
                "big: большой (🎨 Прилагательное, 🆕 Новое)"));
        assertThat(flattenCallbacks(after.buttons())).doesNotContain("wdreset:" + wordId);
        assertThat(botTester.rows("word_info")).filteredOn(row -> wordId.equals(row.get("id"))).singleElement()
                .satisfies(row -> assertThat(row.get("current_repetitions")).isEqualTo(0));
        assertThat(botTester.rows("word_info")).filteredOn(row -> !wordId.equals(row.get("id")))
                .containsExactlyInAnyOrderElementsOf(otherWords);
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
        seedFirstEight(dictionaryId);
        seedWord(dictionaryId, "w9", "NOUN", 3, 0, "перевод 9");
    }

    private void seedFirstEight(UUID dictionaryId) {
        seedWord(dictionaryId, "apple", "NOUN", 3, 0, "яблоко", "плод");
        seedWord(dictionaryId, "run", "VERB", 3, 1, "бегать");
        seedWord(dictionaryId, "big", "ADJECTIVE", 3, 3, "большой");
        seedWord(dictionaryId, "good morning", "EXPRESSION", 3, 0, "доброе утро");
        seedWord(dictionaryId, "w5", "NOUN", 3, 0, "перевод 5");
        seedWord(dictionaryId, "w6", "NOUN", 3, 0, "перевод 6");
        seedWord(dictionaryId, "w7", "NOUN", 3, 0, "перевод 7");
        seedWord(dictionaryId, "w8", "NOUN", 3, 0, "перевод 8");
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
