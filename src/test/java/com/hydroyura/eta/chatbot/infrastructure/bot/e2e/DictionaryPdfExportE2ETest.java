package com.hydroyura.eta.chatbot.infrastructure.bot.e2e;

import com.hydroyura.eta.chatbot.application.ChatService;
import com.hydroyura.eta.chatbot.application.statemachine.StateMachine;
import com.hydroyura.eta.chatbot.application.statemachine.transition.studentdictionary.ExportCbStudentDictionaryTransition;
import com.hydroyura.eta.chatbot.domain.action.Action;
import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.chat.Chat;
import com.hydroyura.eta.chatbot.infrastructure.bot.BotErrorMapper;
import com.hydroyura.eta.chatbot.infrastructure.bot.BotHealthMetrics;
import com.hydroyura.eta.chatbot.infrastructure.bot.CommandMenuSynchronizer;
import com.hydroyura.eta.chatbot.infrastructure.bot.EnglishTutorBot;
import com.hydroyura.eta.chatbot.infrastructure.bot.ResponseSender;
import com.hydroyura.eta.chatbot.infrastructure.bot.SendMessageConverter;
import com.hydroyura.eta.chatbot.infrastructure.bot.UpdateParser;
import com.hydroyura.eta.chatbot.view.Buttons;
import com.hydroyura.eta.chatbot.view.Callbacks;
import com.hydroyura.eta.chatbot.view.Messages;
import com.hydroyura.eta.dictionary.api.dictionary.FindWords;
import com.hydroyura.eta.generator.api.document.GenerateDictionaryPdf;
import com.hydroyura.eta.generator.api.document.PdfDocument;
import com.hydroyura.eta.generator.api.document.PdfRenderException;
import com.hydroyura.eta.student.api.student.StudentQuery;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.telegram.telegrambots.meta.api.methods.send.SendDocument;
import org.telegram.telegrambots.meta.api.methods.send.SendMessage;
import org.telegram.telegrambots.meta.api.methods.updatingmessages.DeleteMessage;
import org.telegram.telegrambots.meta.exceptions.TelegramApiException;

import static com.hydroyura.eta.chatbot.domain.chat.ChatState.STUDENT_DICTIONARY;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.AdditionalAnswers.delegatesTo;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class DictionaryPdfExportE2ETest extends BotE2eTestBase {

    private static final String PDF_INDICATOR = "⏳ Формирую PDF словаря…";

    private static final String PDF_ERROR = "⚠️ Не удалось сформировать PDF словаря\n\nПопробуйте ещё раз.";

    @Autowired
    private ChatService chatService;

    @Autowired
    private StudentQuery studentQuery;

    @Autowired
    private FindWords findWords;

    private enum ExportOutcome {
        PDF, RENDER_ERROR
    }

    private enum Exit {
        BACK, CANCEL
    }

    @ParameterizedTest(name = "{0} then {1}")
    @CsvSource({"PDF, BACK",
            "PDF, CANCEL",
            "RENDER_ERROR, BACK",
            "RENDER_ERROR, CANCEL"})
    void shouldFinishExportBeforeRemovingIndicatorAndKeepDictionary(ExportOutcome outcome, Exit exit)
            throws TelegramApiException {
        register();
        addStudentViaMainMenu("Пётр", "B1");
        var dictionaryId = dictionaryId();
        seedWords(dictionaryId);
        openDictionary();
        var firstPage = lastEdit(botTester);
        botTester.callback("wdpg:next");
        var secondPage = lastEdit(botTester);
        int menuId = secondPage.messageId();
        var context = botTester.chatContextDecoded();
        var words = dictionaryRows(dictionaryId);
        assertThat(secondPage.text()).contains("Страница 2/2");
        assertThat(context).containsEntry("selectedStudentId", studentId()).containsEntry("selectedStudentName", "Пётр")
                .containsEntry("dictionaryPage", 1).containsEntry("activeInlineMenuId", menuId);
        assertThat(botTester.liveInlineMenuIds()).containsExactly(menuId);
        var buttons = outgoingCallsRecorder.liveInlineMenuButtons(CHAT_ID);
        assertThat(buttons.get(menuId)).contains(new BotButton("📄 Экспорт в PDF", "wdpdf"));
        assertThat(words).hasSize(10);

        var events = new ArrayList<String>();
        byte[] content = "%PDF-test".getBytes(StandardCharsets.US_ASCII);
        var exportBot = exportBot(command -> {
            events.add("generator.execute");
            if (outcome == ExportOutcome.RENDER_ERROR) {
                throw new PdfRenderException("controlled rendering failure");
            }
            return new PdfDocument("controlled.pdf", content);
        }, events);
        botTester.reset();
        clearInvocations(responseSender);

        exportBot.onUpdateReceived(TestUpdates.callback(CHAT_ID, menuId, "wdpdf"));

        var indicator = assertIndicatorRemoved(menuId);
        String resultEvent;
        if (outcome == ExportOutcome.PDF) {
            assertThat(botTester.messages()).containsExactly(indicator);
            assertThat(botTester.documents()).singleElement().satisfies(document -> {
                assertThat(document.caption()).isEqualTo("📚 Словарь: Пётр");
                assertThat(document.fileName()).isEqualTo("controlled.pdf");
                assertThat(document.content()).containsExactly(content);
            });
            verify(responseSender).send(argThat((SendDocument request) -> CHAT_ID.toString().equals(request
                    .getChatId())));
            resultEvent = "sent document";
        } else {
            assertThat(botTester.documents()).isEmpty();
            assertThat(botTester.messages()).hasSize(2);
            var error = botTester.lastMessage();
            assertThat(error.text()).isEqualTo(PDF_ERROR);
            assertThat(error.chatId()).isEqualTo(CHAT_ID);
            assertThat(error.messageId()).isNotIn(menuId, indicator.messageId());
            resultEvent = "sent text " + error.messageId();
        }
        assertThat(events).containsExactly("sent text " + indicator.messageId(), "applyAction", "generator.execute",
                resultEvent, "deleted " + indicator.messageId());
        assertThat(botTester.edits()).isEmpty();
        assertThat(botTester.chatState()).isEqualTo(STUDENT_DICTIONARY.name());
        assertThat(botTester.chatContextDecoded()).isEqualTo(context);
        assertThat(botTester.liveInlineMenuIds()).containsExactly(menuId);
        assertThat(outgoingCallsRecorder.liveInlineMenuButtons(CHAT_ID)).isEqualTo(buttons);
        assertThat(dictionaryRows(dictionaryId)).isEqualTo(words);

        botTester.reset();
        if (exit == Exit.BACK) {
            botTester.callback("wdpg:prev");
            assertThat(lastEdit(botTester)).isEqualTo(firstPage);
            botTester.callback("wdback");
            assertThat(lastEdit(botTester).messageId()).isEqualTo(menuId);
            assertThat(lastEdit(botTester).text()).isEqualTo("🧑‍🎓 Ученик: Пётр");
            assertThat(botTester.deletes()).isEmpty();
        } else {
            botTester.command("/cancel");
            assertThat(botTester.lastMessage().text()).contains(Messages.CANCELLED, "🧑‍🎓 Ученик: Пётр");
            assertThat(botTester.chatContextDecoded()).doesNotContainKey("dictionaryPage");
        }
        assertThat(botTester.chatState()).isEqualTo("STUDENT_OPTIONS");
        assertThat(botTester.chatContextDecoded()).containsEntry("selectedStudentId", context.get("selectedStudentId"));
    }

    private EnglishTutorBot exportBot(GenerateDictionaryPdf generator, List<String> events)
            throws TelegramApiException {
        // Подмена действует только на этот Update: Spring-бины и таблицы переходов не меняются.
        var machine = new StateMachine(Map.of(), (state, command) -> Optional.empty(),
                (state, action) -> Optional.empty()) {

            @Override
            public ActionResult applyAction(Chat chat, Action action) {
                events.add("applyAction");
                return super.applyAction(chat, action);
            }
        };
        machine.onCallback(STUDENT_DICTIONARY, Callbacks.WORD_DICTIONARY_PDF,
                new ExportCbStudentDictionaryTransition(studentQuery, findWords, generator));

        var sender = mock(ResponseSender.class, delegatesTo(responseSender));
        doAnswer(invocation -> {
            var sent = responseSender.send(invocation.getArgument(0, SendMessage.class));
            events.add("sent text " + sent.getMessageId());
            return sent;
        }).when(sender).send(any(SendMessage.class));
        doAnswer(invocation -> {
            responseSender.send(invocation.getArgument(0, SendDocument.class));
            events.add("sent document");
            return null;
        }).when(sender).send(any(SendDocument.class));
        doAnswer(invocation -> {
            var delete = invocation.getArgument(0, DeleteMessage.class);
            responseSender.delete(delete);
            events.add("deleted " + delete.getMessageId());
            return null;
        }).when(sender).delete(any(DeleteMessage.class));
        return new EnglishTutorBot("test-token", "test-bot", chatService, new UpdateParser(),
                new SendMessageConverter(),
                machine, sender, new BotErrorMapper(), new BotHealthMetrics(), mock(CommandMenuSynchronizer.class));
    }

    private List<Map<String, Object>> dictionaryRows(UUID dictionaryId) {
        return jdbcTemplate.queryForList("""
                SELECT w.*, t.translation, t.position FROM word_info w
                LEFT JOIN word_info_translation t ON t.word_info_id = w.id
                WHERE w.dictionary_id = ? ORDER BY w.id, t.position
                """, dictionaryId);
    }

    private BotCall.SentMessage assertIndicatorRemoved(int menuId) throws TelegramApiException {
        var indicators = botTester.messages().stream().filter(message -> PDF_INDICATOR.equals(message.text())).toList();
        assertThat(indicators).as("dictionary PDF processing indicator").hasSize(1);
        var indicator = indicators.getFirst();
        assertThat(indicator.messageId()).isNotEqualTo(menuId);
        verify(responseSender).send(argThat((SendMessage message) -> PDF_INDICATOR.equals(message.getText())
                && message.getReplyMarkup() == null && CHAT_ID.toString().equals(message.getChatId())));
        assertThat(deletedMessageIds()).containsExactly(indicator.messageId());
        verify(responseSender).delete(argThat(delete -> CHAT_ID.toString().equals(delete.getChatId())
                && delete.getMessageId().equals(indicator.messageId())));
        return indicator;
    }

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
        assertThat(botTester.documents()).isEmpty();
        botTester.reset();
        clearInvocations(responseSender);

        botTester.callback("wdpdf");

        var documents = botTester.documents();
        assertThat(documents).hasSize(1);
        var document = documents.getFirst();
        var indicator = assertIndicatorRemoved(secondPage.messageId());
        assertThat(botTester.calls()).containsExactly(indicator, document, botTester.deletes().getFirst());
        assertThat(botTester.liveInlineMenuIds()).containsExactly(secondPage.messageId());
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
        assertThat(lastEdit(botTester).messageId()).isEqualTo(secondPage.messageId());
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
        botTester.reset();
        openDictionary();
        botTester.callback("wdpg:next");

        botTester.command("/cancel");

        assertNoExport();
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
        botTester.reset();
        openDictionary();
        botTester.callback("wdpg:next");
        assertThat(lastEdit(botTester).text()).contains("Страница 2/2");
        botTester.callback("wdpg:prev");

        var before = lastEdit(botTester);
        assertThat(before.text()).contains("Страница 1/2");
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

        botTester.text("📄 Экспорт в PDF");
        botTester.callback("wdback");
        assertThat(botTester.chatState()).isEqualTo("STUDENT_OPTIONS");
        botTester.callback("wdpdf");
        assertNoExport();
    }

    @Test
    void shouldNotShowExportButtonForEmptyDictionary() {
        register();
        addStudentViaMainMenu("Пётр", "B1");

        botTester.reset();
        openDictionary();

        assertNoExport();
        var dictionaryEdit = lastEdit(botTester);
        assertThat(dictionaryEdit.text()).isEqualTo("📚 Словарь пуст");
        assertThat(flattenLabels(dictionaryEdit.buttons())).doesNotContain("📄 Экспорт в PDF");
        assertThat(flattenLabels(dictionaryEdit.buttons())).containsExactly("🔙 Назад");
        assertThat(flattenCallbacks(dictionaryEdit.buttons())).containsExactly("wdback");
    }

    private void assertNoExport() {
        assertThat(botTester.messages()).noneMatch(message -> PDF_INDICATOR.equals(message.text()));
        assertThat(botTester.edits()).noneMatch(edit -> PDF_INDICATOR.equals(edit.text()));
        assertThat(botTester.documents()).isEmpty();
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
