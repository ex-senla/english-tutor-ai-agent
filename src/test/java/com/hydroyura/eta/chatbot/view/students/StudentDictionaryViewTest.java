package com.hydroyura.eta.chatbot.view.students;

import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.view.Callbacks;
import com.hydroyura.eta.dictionary.api.word.PartOfSpeech;
import com.hydroyura.eta.dictionary.api.word.WordInfoId;
import com.hydroyura.eta.dictionary.api.word.WordProjection;
import com.hydroyura.eta.dictionary.api.word.WordStatus;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class StudentDictionaryViewTest {

    @Test
    void shouldRenderResetButtonOnlyForLearnedWords() {
        var learnedId = WordInfoId.generate();
        var newId = WordInfoId.generate();
        var pageWords = List.of(
                new WordProjection(learnedId, "big", java.util.List.of("большой"), PartOfSpeech.ADJECTIVE,
                        WordStatus.LEARNED),
                new WordProjection(newId, "apple", java.util.List.of("яблоко"), PartOfSpeech.NOUN, WordStatus.NEW));

        var result = StudentDictionaryView.dictionary(1, pageWords, 0, 1);

        assertThat(result).isInstanceOf(ActionResult.EditMessageText.class);
        var keyboard = ((ActionResult.EditMessageText) result).keyboard();
        var resetButtons = keyboard.stream()
                .flatMap(List::stream)
                .filter(button -> button.text().startsWith("↺"))
                .toList();

        assertThat(resetButtons).hasSize(1);
        assertThat(resetButtons.get(0).callbackData()).isEqualTo(Callbacks.WORD_RESET + ":" + learnedId.value());
    }

    @Test
    void shouldRenderTranslationsInStoredOrder() {
        var word = new WordProjection(WordInfoId.generate(), "house", List.of("дом", "здание"),
                PartOfSpeech.NOUN, WordStatus.NEW);

        var result = StudentDictionaryView.dictionary(1, List.of(word), 0, 1);

        var text = ((ActionResult.EditMessageText) result).text();
        assertThat(text).contains("house: дом, здание (📛 Существительное, 🆕 Новое)");
    }

    @Test
    void shouldKeepResetButtonLabelWithinTelegramLimit() {
        var word = new WordProjection(WordInfoId.generate(), "a".repeat(50), java.util.List.of("перевод"),
                PartOfSpeech.NOUN, WordStatus.LEARNED);

        var result = StudentDictionaryView.dictionary(1, List.of(word), 0, 1);
        var keyboard = ((ActionResult.EditMessageText) result).keyboard();
        var resetButton = keyboard.stream().flatMap(List::stream)
                .filter(button -> button.text().startsWith("↺"))
                .findFirst()
                .orElseThrow();

        assertThat(resetButton.text().getBytes(StandardCharsets.UTF_8).length).isLessThanOrEqualTo(64);
    }

    @Test
    void shouldRenderNavigationWithBoundaries() {
        var word = new WordProjection(WordInfoId.generate(), "apple", java.util.List.of("яблоко"),
                PartOfSpeech.NOUN, WordStatus.NEW);

        var firstPage = StudentDictionaryView.dictionary(1, List.of(word), 0, 3);
        assertThat(buttonTexts(firstPage)).contains("➡️").doesNotContain("⬅️");

        var lastPage = StudentDictionaryView.dictionary(1, List.of(word), 2, 3);
        assertThat(buttonTexts(lastPage)).contains("⬅️").doesNotContain("➡️");
    }

    @Test
    void shouldRenderEmptyDictionaryWithoutPagination() {
        var result = StudentDictionaryView.empty(1);

        assertThat(result).isInstanceOf(ActionResult.EditMessageText.class);
        var edit = (ActionResult.EditMessageText) result;
        assertThat(buttonTexts(edit)).containsExactly("🔙 Назад");
    }

    @Test
    void shouldRenderExportButtonOnEveryPage() {
        var word = new WordProjection(WordInfoId.generate(), "apple", java.util.List.of("яблоко"),
                PartOfSpeech.NOUN, WordStatus.NEW);

        var firstPage = StudentDictionaryView.dictionary(1, List.of(word), 0, 3);
        var lastPage = StudentDictionaryView.dictionary(1, List.of(word), 2, 3);

        assertThat(exportCallback(firstPage)).isEqualTo(Callbacks.WORD_DICTIONARY_PDF);
        assertThat(exportCallback(lastPage)).isEqualTo(Callbacks.WORD_DICTIONARY_PDF);
        assertThat(buttonTexts(firstPage)).contains("📄 Экспорт в PDF");
        assertThat(buttonTexts(lastPage)).contains("📄 Экспорт в PDF");
    }

    @Test
    void shouldNotRenderExportButtonForEmptyDictionary() {
        var result = StudentDictionaryView.empty(1);

        assertThat(buttonTexts(result)).doesNotContain("📄 Экспорт в PDF");
    }

    @Test
    void shouldPlaceExportButtonAboveBackButton() {
        var word = new WordProjection(WordInfoId.generate(), "apple", java.util.List.of("яблоко"),
                PartOfSpeech.NOUN, WordStatus.NEW);

        var result = StudentDictionaryView.dictionary(1, List.of(word), 0, 1);
        var texts = buttonTexts(result);

        assertThat(texts.indexOf("📄 Экспорт в PDF")).isEqualTo(texts.indexOf("🔙 Назад") - 1);
    }

    @Test
    void shouldPutPageIndicatorOnFirstLineWhenSeveralPages() {
        var word = new WordProjection(WordInfoId.generate(), "apple", List.of("яблоко"), PartOfSpeech.NOUN,
                WordStatus.NEW);

        var first = (ActionResult.EditMessageText) StudentDictionaryView.dictionary(1, List.of(word), 0, 3);
        var last = (ActionResult.EditMessageText) StudentDictionaryView.dictionary(1, List.of(word), 2, 3);

        assertThat(first.text().lines().toList()).contains("Страница 1/3");
        assertThat(first.text()).isEqualTo("📚 Словарь:\nСтраница 1/3\napple: яблоко (📛 Существительное, 🆕 Новое)");
        assertThat(last.text()).contains("Страница 3/3");
    }

    @Test
    void shouldNotShowPageIndicatorForSinglePage() {
        var word = new WordProjection(WordInfoId.generate(), "apple", List.of("яблоко"), PartOfSpeech.NOUN,
                WordStatus.NEW);

        var text = ((ActionResult.EditMessageText) StudentDictionaryView.dictionary(1, List.of(word), 0, 1)).text();

        assertThat(text).doesNotContain("Страница").doesNotStartWith("\n").startsWith("📚 Словарь:\napple");
    }

    @Test
    void shouldPlacePaginationRowBetweenResetAndExportButtons() {
        var learned = new WordProjection(WordInfoId.generate(), "big", List.of("большой"), PartOfSpeech.ADJECTIVE,
                WordStatus.LEARNED);

        var result = StudentDictionaryView.dictionary(1, List.of(learned), 1, 3);

        var keyboard = ((ActionResult.EditMessageText) result).keyboard();
        assertThat(keyboard).hasSize(4);
        assertThat(keyboard.get(0).get(0).text()).startsWith("↺");
        assertThat(keyboard.get(1)).extracting(ActionResult.InlineButton::callbackData)
                .containsExactly("wdpg:prev", "wdpg:next");
        assertThat(keyboard.get(2).get(0).text()).isEqualTo("📄 Экспорт в PDF");
        assertThat(keyboard.get(3).get(0).text()).isEqualTo("🔙 Назад");
    }

    @Test
    void shouldKeepFullPageTextWithinTelegramLimit() {
        var words = java.util.stream.IntStream.range(0, 8)
                .mapToObj(i -> new WordProjection(WordInfoId.generate(), "w".repeat(50),
                        List.of("а".repeat(100), "б".repeat(100), "в".repeat(100)), PartOfSpeech.NOUN,
                        WordStatus.NEW))
                .toList();

        var text = ((ActionResult.EditMessageText) StudentDictionaryView.dictionary(1, words, 0, 2)).text();

        assertThat(text.length()).isLessThanOrEqualTo(4096);
    }

    private static String exportCallback(ActionResult result) {
        var edit = (ActionResult.EditMessageText) result;
        return edit.keyboard().stream()
                .flatMap(List::stream)
                .filter(button -> "📄 Экспорт в PDF".equals(button.text()))
                .map(ActionResult.InlineButton::callbackData)
                .findFirst()
                .orElseThrow();
    }

    private static List<String> buttonTexts(ActionResult result) {
        var edit = (ActionResult.EditMessageText) result;
        return edit.keyboard().stream()
                .flatMap(List::stream)
                .map(ActionResult.InlineButton::text)
                .toList();
    }
}
