package com.hydroyura.eta.chatbot.infrastructure.bot.e2e;

import com.hydroyura.eta.chatbot.application.ratelimit.LlmRateGroup;
import com.hydroyura.eta.chatbot.application.ratelimit.LlmRateLimitProperties;
import com.hydroyura.eta.chatbot.application.ratelimit.LlmRateLimiter;
import com.hydroyura.eta.chatbot.view.Buttons;
import com.hydroyura.eta.chatbot.view.Messages;
import com.hydroyura.eta.dictionary.api.word.PartOfSpeech;
import com.hydroyura.eta.dictionary.api.word.WordPosTranslations;
import com.hydroyura.eta.dictionary.api.word.WordTranslationCommand;
import com.hydroyura.eta.teacher.api.teacher.FindTeacher;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * E2E-сценарии добавления слова в уроке (#134): индикатор «⏳ Перевожу…» на {@code IN_LESSON} +
 * {@code Action.Input} и на {@code AWAITING_POS} + callback {@code pos:*}, его порядок
 * относительно LLM-вызова и основного ответа, fallback-пути и штатные отказы.
 *
 * <p>Предупреждение (G4 F2): в ветке {@code AWAITING_POS} + {@code pos:*} основной ответ —
 * {@code EditMessageText}, поэтому {@code lastMessageId()}/{@code lastMessage()} указывают на
 * (удалённый) индикатор; сценарии этой ветки используют {@code edits()},
 * {@code liveInlineMenuId()} и {@code calls()}.</p>
 */
class LessonWordE2ETest extends BotE2eTestBase {

    @Autowired
    private FindTeacher findTeacher;

    @Autowired
    private LlmRateLimiter llmRateLimiter;

    @Autowired
    private LlmRateLimitProperties llmRateLimitProperties;

    @Test
    void shouldStartLesson() {
        register();
        addStudentViaMainMenu("Иван", "B1");
        botTester.reset();

        botTester.command("/list");
        botTester.callback("student:" + studentId());
        assertThat(botTester.chatState()).isEqualTo("STUDENT_OPTIONS");

        botTester.callback("action:startlesson");
        assertThat(botTester.chatState()).isEqualTo("IN_LESSON");
        var lessonMessage = botTester.lastMessage();
        assertThat(lessonMessage.keyboard()).isEqualTo(KeyboardKind.REPLY);
        assertThat(lessonMessage.replyButtons()).contains(Buttons.FINISH_LESSON);
        assertThat(botTester.count("lesson")).isEqualTo(1);
        assertThat(botTester.chatContext()).containsKey("activeLessonId");
    }

    @Test
    void shouldAddWordWithSuggestedTranslations() {
        reachInLesson();
        when(wordTranslator.suggestPosAndTranslations("apple"))
                .thenReturn(new WordPosTranslations(PartOfSpeech.NOUN, List.of("яблоко", "плод")));
        botTester.reset();

        botTester.text("apple");
        assertThat(botTester.chatState()).isEqualTo("AWAITING_TRANSLATION_CHOICE");
        var confirmation = botTester.lastMessage();
        assertThat(confirmation.keyboard()).isEqualTo(KeyboardKind.INLINE);
        assertThat(confirmation.text()).contains("📝 Слово: apple", "Выберите перевод:");
        assertThat(confirmation.inlineButtons().stream().flatMap(List::stream)).contains(
                new BotButton("яблоко", "translation:0"), new BotButton("плод", "translation:1"));
        verify(wordTranslator).suggestPosAndTranslations("apple");

        botTester.callback("translation:0");
        assertThat(botTester.chatState()).isEqualTo("IN_LESSON");
        assertThat(botTester.count("word_info")).isEqualTo(1);
        assertThat(botTester.count("word_info_translation")).isEqualTo(1);
        assertThat(botTester.count("lesson_word_info")).isEqualTo(1);
        assertThat(botTester.rows("word_info").get(0).get("word_value")).isEqualTo("apple");
        assertThat(botTester.rows("word_info_translation").get(0).get("translation")).isEqualTo("яблоко");
        assertThat(orderedPositions("apple")).containsExactly(0);
    }

    @Test
    void shouldPersistManualTranslationOrderLes03() {
        reachInLesson();
        when(wordTranslator.suggestPosAndTranslations("house")).thenReturn(new WordPosTranslations(null, List.of()));
        when(wordTranslator.translate(any())).thenReturn(List.of());
        botTester.text("house");
        assertThat(botTester.chatState()).isEqualTo("AWAITING_POS");
        botTester.callback("pos:noun");
        assertThat(botTester.chatState()).isEqualTo("AWAITING_MANUAL_TRANSLATION");

        botTester.text("книга, том");

        assertThat(botTester.chatState()).isEqualTo("IN_LESSON");
        var confirmation = botTester.lastMessage();
        assertThat(confirmation.text()).contains("Переводы: книга, том");
        assertThat(orderedTranslations("house")).containsExactly("книга", "том");
        assertThat(orderedPositions("house")).containsExactly(0, 1);
    }

    @Test
    void shouldListLessonWordsInAdditionOrderInFinishSummary() {
        reachInLesson();
        when(wordTranslator.suggestPosAndTranslations("house"))
                .thenReturn(new WordPosTranslations(PartOfSpeech.NOUN, List.of("дом")));
        botTester.text("house");
        botTester.callback("translation:0");
        assertThat(botTester.chatState()).isEqualTo("IN_LESSON");

        when(wordTranslator.suggestPosAndTranslations("book"))
                .thenReturn(new WordPosTranslations(PartOfSpeech.NOUN, List.of("книга")));
        botTester.text("book");
        botTester.callback("translation:0");
        assertThat(botTester.chatState()).isEqualTo("IN_LESSON");
        botTester.button(Buttons.FINISH_LESSON);

        assertThat(botTester.chatState()).isEqualTo("STUDENT_OPTIONS");
        assertThat(botTester.lastMessage().text()).contains("📝 Слова: house, book");
        var lessonWordRows = botTester.rows("lesson_word_info").stream()
                .sorted(Comparator.comparingInt(row -> ((Number) row.get("position")).intValue()))
                .toList();
        assertThat(lessonWordRows).extracting(row -> ((Number) row.get("position")).intValue())
                .containsExactly(0, 1);
        assertThat(lessonWordRows).extracting(row -> wordValueById(row.get("word_info_id")))
                .containsExactly("house", "book");
    }

    @Test
    void shouldUseStoredSuggestionIndexAfterChatReload() {
        reachInLesson();
        when(wordTranslator.suggestPosAndTranslations("apple"))
                .thenReturn(new WordPosTranslations(PartOfSpeech.NOUN, List.of("плод", "фрукт", "яблоко")));
        botTester.text("apple");
        assertThat(botTester.chatState()).isEqualTo("AWAITING_TRANSLATION_CHOICE");
        var context = botTester.chatContextDecoded();
        assertThat(context.get("wordTranslations")).isEqualTo(List.of("плод", "фрукт", "яблоко"));
        botTester.reset();

        botTester.callback("translation:1");

        assertThat(botTester.chatState()).isEqualTo("IN_LESSON");
        assertThat(botTester.count("word_info_translation")).isEqualTo(1);
        assertThat(botTester.rows("word_info_translation").get(0).get("translation")).isEqualTo("фрукт");
    }

    @Test
    void shouldKeepManualTranslationOrderOnDuplicateUpdate() {
        reachInLesson();
        when(wordTranslator.suggestPosAndTranslations("house")).thenReturn(new WordPosTranslations(null, List.of()));
        when(wordTranslator.translate(any())).thenReturn(List.of());
        botTester.text("house");
        botTester.callback("pos:noun");
        botTester.text("дом");
        assertThat(botTester.chatState()).isEqualTo("IN_LESSON");
        assertThat(orderedTranslations("house")).containsExactly("дом");

        var word = botTester.rows("word_info").getFirst();
        botTester.reset();
        botTester.text("house");
        assertThat(botTester.chatState()).isEqualTo("AWAITING_POS");
        botTester.callback("pos:noun");
        assertThat(botTester.chatState()).isEqualTo("AWAITING_MANUAL_TRANSLATION");
        botTester.text("здание, дом");
        assertThat(botTester.chatState()).isEqualTo("AWAITING_DEDUP");
        assertThat(botTester.lastMessage().text()).contains("Переводы: здание, дом");
        assertThat(botTester.rows("word_info")).containsExactly(word);
        assertThat(orderedTranslations("house")).containsExactly("дом");

        botTester.callback("dedup:update");

        assertThat(botTester.chatState()).isEqualTo("IN_LESSON");
        assertThat(botTester.lastMessage().text()).contains("здание, дом");
        assertThat(botTester.rows("word_info")).singleElement()
                .satisfies(row -> assertThat(row.get("id")).isEqualTo(word.get("id")));
        assertThat(orderedTranslations("house")).containsExactly("здание", "дом");
        assertThat(orderedPositions("house")).containsExactly(0, 1);
    }

    @Test
    void skippingDuplicateShouldKeepExistingTranslationAndWordId() {
        reachInLesson();
        when(wordTranslator.suggestPosAndTranslations("house")).thenReturn(
                new WordPosTranslations(PartOfSpeech.NOUN, List.of("дом")),
                new WordPosTranslations(PartOfSpeech.NOUN, List.of("здание", "жилище")));
        botTester.text("house");
        botTester.callback("translation:0");
        var saved = botTester.rows("word_info").getFirst();

        botTester.text("house");
        botTester.callback("translation:0");
        assertThat(botTester.chatState()).isEqualTo("AWAITING_DEDUP");
        assertThat(botTester.rows("word_info")).containsExactly(saved);
        assertThat(orderedTranslations("house")).containsExactly("дом");

        botTester.callback("dedup:skip");
        assertThat(botTester.chatState()).isEqualTo("IN_LESSON");
        assertThat(botTester.rows("word_info")).containsExactly(saved);
        assertThat(orderedTranslations("house")).containsExactly("дом");
        assertThat(orderedPositions("house")).containsExactly(0);
    }

    @Test
    void shouldShowTranslationIndicatorAndDeleteItBeforeConfirmation() {
        reachInLesson();
        when(wordTranslator.suggestPosAndTranslations("apple"))
                .thenReturn(new WordPosTranslations(PartOfSpeech.NOUN, List.of("яблоко", "плод")));
        botTester.reset();

        botTester.text("apple");

        assertThat(botTester.chatState()).isEqualTo("AWAITING_TRANSLATION_CHOICE");
        var indicator = singleTranslatingIndicator();
        assertThat(indicator.keyboard()).isEqualTo(KeyboardKind.NONE);
        assertThat(indicator.inlineButtons()).isEmpty();
        assertThat(indicator.replyButtons()).isEmpty();
        assertThat(indicator.text()).isEqualTo("⏳ Перевожу…");

        var confirmation = botTester.lastMessage();
        assertThat(confirmation.keyboard()).isEqualTo(KeyboardKind.INLINE);
        assertThat(confirmation.text()).contains("apple");
        assertThat(flattenCallbacks(confirmation.inlineButtons())).contains("translation:0", "translation:1");

        assertThat(deletedMessageIds()).containsExactly(indicator.messageId());
        assertThat(callIndex(call -> call instanceof BotCall.DeletedMessage deleted
                && deleted.messageId() == indicator.messageId()))
                .isLessThan(callIndex(call -> call instanceof BotCall.SentMessage sent
                        && sent.messageId() == confirmation.messageId()));
        assertThat(botTester.liveInlineMenuIds()).containsExactly(confirmation.messageId());
        assertTranslatingIndicatorRemoved();
    }

    @Test
    void shouldKeepIndicatorVisibleWhileLlmIsRunning() {
        reachInLesson();
        var callsDuringLlmCall = new AtomicReference<List<BotCall>>();
        when(wordTranslator.suggestPosAndTranslations("apple")).thenAnswer(invocation -> {
            callsDuringLlmCall.set(botTester.calls());
            return new WordPosTranslations(PartOfSpeech.NOUN, List.of("яблоко"));
        });
        botTester.reset();

        botTester.text("apple");

        var callsDuringLlm = callsDuringLlmCall.get();
        var indicator = callsDuringLlm.stream()
                .filter(BotCall.SentMessage.class::isInstance)
                .map(BotCall.SentMessage.class::cast)
                .filter(message -> Messages.TRANSLATING_WORD.equals(message.text()))
                .findFirst()
                .orElseThrow();
        assertThat(callsDuringLlm).as("индикатор ещё не удалён во время LLM-вызова")
                .noneMatch(call -> call instanceof BotCall.DeletedMessage deleted
                        && deleted.messageId() == indicator.messageId());
        assertThat(botTester.deletes()).extracting(BotCall.DeletedMessage::messageId)
                .contains(indicator.messageId());
        assertTranslatingIndicatorRemoved();
    }

    @Test
    void shouldShowTranslationIndicatorAndDeleteItBeforePosMenuEdit() {
        reachInLesson();
        when(wordTranslator.suggestPosAndTranslations("house"))
                .thenReturn(new WordPosTranslations(null, List.of()));
        botTester.text("house");
        assertThat(botTester.chatState()).isEqualTo("AWAITING_POS");
        var posMenuId = botTester.liveInlineMenuId();
        assertThat(posMenuId).isNotNull();

        var callsDuringTranslate = new AtomicReference<List<BotCall>>();
        when(wordTranslator.translate(any())).thenAnswer(invocation -> {
            callsDuringTranslate.set(botTester.calls());
            return List.of("дом", "здание");
        });
        botTester.reset();

        botTester.callback(posMenuId, "pos:noun");

        assertThat(botTester.chatState()).isEqualTo("AWAITING_TRANSLATION_CHOICE");
        var indicator = singleTranslatingIndicator();
        assertThat(callsDuringTranslate.get()).as("индикатор отправлен до вызова translate")
                .anyMatch(call -> call instanceof BotCall.SentMessage sent
                        && sent.messageId() == indicator.messageId());
        assertThat(callsDuringTranslate.get()).as("индикатор ещё не удалён во время translate")
                .noneMatch(call -> call instanceof BotCall.DeletedMessage deleted
                        && deleted.messageId() == indicator.messageId());
        assertThat(callIndex(call -> call instanceof BotCall.DeletedMessage deleted
                && deleted.messageId() == indicator.messageId()))
                .isLessThan(callIndex(call -> call instanceof BotCall.EditedMessage edited
                        && edited.messageId() == posMenuId));

        var lastEdit = lastEdit();
        assertThat(lastEdit.messageId()).isEqualTo(posMenuId);
        assertThat(lastEdit.text()).contains("house");
        assertThat(flattenCallbacks(lastEdit.buttons())).contains("translation:0", "translation:1");
        assertThat(botTester.liveInlineMenuId()).isEqualTo(posMenuId);
        assertThat(botTester.liveInlineMenuIds()).containsExactly(posMenuId);
        assertThat(botTester.chatContextDecoded()).containsEntry("activeInlineMenuId", posMenuId);
        assertTranslatingIndicatorRemoved();
    }

    @Test
    void shouldShowTranslationIndicatorOnPosChange() {
        reachInLesson();
        when(wordTranslator.suggestPosAndTranslations("light"))
                .thenReturn(new WordPosTranslations(PartOfSpeech.NOUN, List.of("свет")));
        botTester.text("light");
        assertThat(botTester.lastMessage().text()).contains("Существительное");
        assertThat(botTester.lastMessage().inlineButtons().getFirst()).containsExactly(new BotButton("свет",
                "translation:0"));
        botTester.callback("poschange");
        assertThat(botTester.chatState()).isEqualTo("AWAITING_POS");
        var posMenuId = botTester.liveInlineMenuId();
        assertThat(posMenuId).isNotNull();

        var posMenu = lastEdit();
        assertThat(posMenu.messageId()).isEqualTo(posMenuId);
        assertThat(posMenu.text()).contains("📝 Слово: light", "Выберите часть речи:");
        assertThat(posMenu.buttons().stream().flatMap(List::stream)).containsExactly(
                new BotButton(Buttons.NOUN, "pos:noun"), new BotButton(Buttons.VERB, "pos:verb"),
                new BotButton(Buttons.ADJECTIVE, "pos:adjective"), new BotButton(Buttons.EXPRESSION, "pos:expression"));

        when(wordTranslator.translate(new WordTranslationCommand("light", PartOfSpeech.NOUN)))
                .thenReturn(List.of("свет"));
        when(wordTranslator.translate(new WordTranslationCommand("light", PartOfSpeech.VERB)))
                .thenReturn(List.of("зажигать"));
        botTester.reset();

        botTester.callback(posMenuId, "pos:verb");

        assertThat(botTester.chatState()).isEqualTo("AWAITING_TRANSLATION_CHOICE");
        var indicator = singleTranslatingIndicator();
        assertThat(callIndex(call -> call instanceof BotCall.DeletedMessage deleted
                && deleted.messageId() == indicator.messageId()))
                .isLessThan(callIndex(call -> call instanceof BotCall.EditedMessage edited
                        && edited.messageId() == posMenuId));
        var lastEdit = lastEdit();
        assertThat(lastEdit.messageId()).isEqualTo(posMenuId);
        assertThat(lastEdit.text()).contains("light", "Глагол").doesNotContain("Существительное", "Перевожу");
        assertThat(lastEdit.buttons().getFirst()).containsExactly(new BotButton("зажигать", "translation:0"));
        assertThat(lastEdit.buttons().stream().flatMap(List::stream).map(BotButton::label)).doesNotContain("свет");
        assertThat(botTester.liveInlineMenuId()).isEqualTo(posMenuId);
        assertTranslatingIndicatorRemoved();
    }

    @Test
    void shouldDeleteIndicatorOnPosMenuFallback() {
        reachInLesson();
        when(wordTranslator.suggestPosAndTranslations("zebra"))
                .thenReturn(new WordPosTranslations(null, List.of()));
        botTester.reset();

        botTester.text("zebra");

        assertThat(botTester.chatState()).isEqualTo("AWAITING_POS");
        var posMenu = botTester.lastMessage();
        assertThat(posMenu.keyboard()).isEqualTo(KeyboardKind.INLINE);
        assertThat(posMenu.text()).contains("zebra");
        assertThat(botTester.liveInlineMenuId()).isEqualTo(posMenu.messageId());
        assertThat(singleTranslatingIndicator().messageId()).isNotEqualTo(posMenu.messageId());
        assertTranslatingIndicatorRemoved();
    }

    @Test
    void shouldDeleteIndicatorOnManualTranslationFallback() {
        reachInLesson();
        when(wordTranslator.suggestPosAndTranslations("zebra"))
                .thenReturn(new WordPosTranslations(null, List.of()));
        botTester.text("zebra");
        assertThat(flattenCallbacks(botTester.lastMessage().inlineButtons()))
                .containsExactly("pos:noun", "pos:verb", "pos:adjective", "pos:expression");
        var posMenuId = botTester.liveInlineMenuId();
        assertThat(posMenuId).isNotNull();

        when(wordTranslator.translate(any())).thenReturn(List.of());
        botTester.reset();

        botTester.callback(posMenuId, "pos:noun");

        assertThat(botTester.chatState()).isEqualTo("AWAITING_MANUAL_TRANSLATION");
        var prompt = lastEdit();
        assertThat(prompt.messageId()).isEqualTo(posMenuId);
        assertThat(prompt.text()).contains(Messages.TRANSLATION_PROMPT);
        assertThat(prompt.buttons().stream().flatMap(List::stream)).isEmpty();
        assertThat(botTester.liveInlineMenuId()).isNull();
        assertTranslatingIndicatorRemoved();
        assertThat(botTester.rows("word_info")).isEmpty();
        assertThat(botTester.rows("lesson_word_info")).isEmpty();

        botTester.text("зебра");
        assertThat(botTester.chatState()).isEqualTo("IN_LESSON");
        assertThat(orderedTranslations("zebra")).containsExactly("зебра");
        assertThat(botTester.rows("lesson_word_info")).hasSize(1);
    }

    @Test
    void shouldDeleteIndicatorOnInvalidWord() {
        reachInLesson();
        botTester.reset();

        botTester.text("123!!");

        assertThat(botTester.chatState()).isEqualTo("IN_LESSON");
        assertThat(botTester.lastMessage().text()).contains("❌ Некорректный ввод");
        verify(wordTranslator, never()).suggestPosAndTranslations(any());
        assertThat(translatingIndicators()).hasSize(1);
        assertTranslatingIndicatorRemoved();
    }

    @Test
    void shouldDeleteIndicatorWhenTranslateRateLimitExceeded() {
        reachInLesson();
        exhaustTranslateLimit();
        botTester.reset();

        botTester.text("apple");

        assertThat(botTester.chatState()).isEqualTo("IN_LESSON");
        var last = botTester.lastMessage();
        assertThat(last.text()).isEqualTo(Messages.LLM_RATE_LIMIT_EXCEEDED);
        assertThat(last.keyboard()).isEqualTo(KeyboardKind.REPLY);
        assertThat(last.replyButtons()).contains(Buttons.FINISH_LESSON);
        verify(wordTranslator, never()).suggestPosAndTranslations(any());
        assertTranslatingIndicatorRemoved();
    }

    @Test
    void shouldDeleteIndicatorWhenTranslateRateLimitExceededOnPosChoice() {
        reachInLesson();
        when(wordTranslator.suggestPosAndTranslations("zebra"))
                .thenReturn(new WordPosTranslations(null, List.of()));
        botTester.text("zebra");
        assertThat(botTester.chatState()).isEqualTo("AWAITING_POS");
        var posMenuId = botTester.liveInlineMenuId();
        assertThat(posMenuId).isNotNull();
        exhaustTranslateLimit();
        botTester.reset();

        botTester.callback(posMenuId, "pos:noun");

        assertThat(botTester.chatState()).isEqualTo("AWAITING_POS");
        var edit = lastEdit();
        assertThat(edit.messageId()).isEqualTo(posMenuId);
        assertThat(edit.text()).isEqualTo(Messages.LLM_RATE_LIMIT_EXCEEDED);
        assertThat(flattenCallbacks(edit.buttons()))
                .containsExactly("pos:noun", "pos:verb", "pos:adjective", "pos:expression");
        verify(wordTranslator, never()).translate(any());
        assertTranslatingIndicatorRemoved();
    }

    private List<String> orderedTranslations(String wordValue) {
        var wordId = wordInfoId(wordValue);
        return botTester.rows("word_info_translation").stream()
                .filter(row -> wordId.equals(row.get("word_info_id")))
                .sorted(Comparator.comparingInt((Map<String, Object> row) -> ((Number) row.get("position")).intValue()))
                .map(row -> row.get("translation").toString())
                .toList();
    }

    private List<Integer> orderedPositions(String wordValue) {
        var wordId = wordInfoId(wordValue);
        return botTester.rows("word_info_translation").stream()
                .filter(row -> wordId.equals(row.get("word_info_id")))
                .sorted(Comparator.comparingInt((Map<String, Object> row) -> ((Number) row.get("position")).intValue()))
                .map(row -> ((Number) row.get("position")).intValue())
                .toList();
    }

    private String wordValueById(Object wordId) {
        return botTester.rows("word_info").stream()
                .filter(row -> row.get("id").equals(wordId))
                .map(row -> row.get("word_value").toString())
                .findFirst()
                .orElseThrow();
    }

    private Object wordInfoId(String wordValue) {
        return botTester.rows("word_info").stream()
                .filter(row -> wordValue.equals(row.get("word_value")))
                .map(row -> row.get("id"))
                .findFirst()
                .orElseThrow();
    }

    private void register() {
        botTester.command("/register");
        botTester.text("Иван");
    }

    private void reachInLesson() {
        register();
        addStudentViaMainMenu("Иван", "B1");

        botTester.command("/list");
        botTester.callback("student:" + studentId());
        botTester.callback("action:startlesson");
    }

    private void addStudentViaMainMenu(String name, String levelCode) {
        botTester.button(Buttons.NEW_STUDENT);
        botTester.text(name);
        botTester.callback("level:" + levelCode);
    }

    private void exhaustTranslateLimit() {
        var teacherId = findTeacher.findByTelegramChatId(CHAT_ID).orElseThrow();
        for (var i = 0; i <= llmRateLimitProperties.getTranslate(); i++) {
            llmRateLimiter.tryAcquire(LlmRateGroup.TRANSLATE, teacherId);
        }
    }

    private BotCall.EditedMessage lastEdit() {
        var edits = botTester.edits();
        assertThat(edits).isNotEmpty();
        return edits.get(edits.size() - 1);
    }

    private String studentId() {
        return botTester.rows("student").get(0).get("id").toString();
    }

    private static List<String> flattenCallbacks(List<List<BotButton>> buttons) {
        return buttons.stream()
                .flatMap(List::stream)
                .map(BotButton::callbackData)
                .toList();
    }
}
