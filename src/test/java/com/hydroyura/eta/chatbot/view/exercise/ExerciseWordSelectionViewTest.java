package com.hydroyura.eta.chatbot.view.exercise;

import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.view.Buttons;
import com.hydroyura.eta.chatbot.view.Callbacks;
import com.hydroyura.eta.chatbot.view.Messages;
import com.hydroyura.eta.chatbot.view.word.WordView;
import com.hydroyura.eta.dictionary.api.word.PartOfSpeech;
import com.hydroyura.eta.dictionary.api.word.WordInfoId;
import com.hydroyura.eta.dictionary.api.word.WordProjection;
import com.hydroyura.eta.dictionary.api.word.WordStatus;
import com.hydroyura.eta.shared.api.Glyphs;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Set;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ExerciseWordSelectionViewTest {

    @Test
    void shouldRenderSelectedWordWithCheckMarkAndUnselectedWithDot() {
        var selectedId = WordInfoId.generate();
        var unselectedId = WordInfoId.generate();

        var words = List.of(
                new WordProjection(selectedId, "apple", List.of("яблоко"), PartOfSpeech.NOUN, WordStatus.NEW),
                new WordProjection(unselectedId, "run", List.of("бежать"), PartOfSpeech.VERB, WordStatus.IN_PROGRESS));

        var result = ExerciseWordSelectionView.selection(1, words, 0, 1,
                Set.of(selectedId.value().toString()), ExerciseWordSelectionView.FILTER_ALL);

        var wordButtons = wordButtons(result);
        assertThat(wordButtons).anySatisfy(button -> {
            assertThat(button.text()).isEqualTo(Glyphs.SELECTED + " apple: яблоко (" + Glyphs.POS_NOUN + ", "
                    + WordView.statusLabel(WordStatus.NEW) + ")");
            assertThat(button.callbackData()).isEqualTo(Callbacks.EXERCISE_WORD + ":" + selectedId.value());
        });
        assertThat(wordButtons).anySatisfy(button -> {
            assertThat(button.text()).isEqualTo(Glyphs.UNSELECTED + " run: бежать (" + Glyphs.POS_VERB + ", "
                    + WordView.statusLabel(WordStatus.IN_PROGRESS) + ")");
            assertThat(button.callbackData()).isEqualTo(Callbacks.EXERCISE_WORD + ":" + unselectedId.value());
        });
    }

    @Test
    void shouldKeepSelectionMarkerWordAndStatusVisibleWithinTelegramLimit() {
        var words = List.of(
                word("apple", List.of("яблоко"), PartOfSpeech.NOUN, WordStatus.NEW),
                word("run", List.of("бежать", "управлять"), PartOfSpeech.VERB, WordStatus.IN_PROGRESS),
                word("house", List.of("дом", "здание", "жилище"), PartOfSpeech.NOUN, WordStatus.LEARNED),
                word("beautiful", List.of("красивый", "прекрасный", "восхитительный"), PartOfSpeech.ADJECTIVE,
                        WordStatus.LEARNED),
                word("break a leg", List.of("ни пуха, ни пера"), PartOfSpeech.EXPRESSION, WordStatus.IN_PROGRESS));

        for (var word : words) {
            var id = word.id().value().toString();
            for (var selected : List.of(false, true)) {
                var selectedIds = selected ? Set.of(id) : Set.<String>of();
                var result = ExerciseWordSelectionView.selection(1, List.of(word), 0, 1, selectedIds,
                        ExerciseWordSelectionView.FILTER_ALL);
                var label = wordButtons(result).get(0).text();

                assertThat(label).as("пустая подпись для '%s'", word.value()).isNotBlank();
                assertThat(label.getBytes(StandardCharsets.UTF_8).length)
                        .as("длина подписи '%s' в байтах UTF-8", label).isLessThanOrEqualTo(64);
                assertThat(label).as("слово в подписи '%s'", label).contains(word.value());
                assertThat(label).as("глиф POS в подписи '%s'", label)
                        .contains(WordView.posGlyph(word.partOfSpeech()));
                assertThat(label).as("глиф и подпись статуса в '%s'", label)
                        .contains(WordView.statusLabel(word.status()));
                assertThat(label).as("суффикс POS/статуса в '%s'", label).endsWith(")");
                assertThat(label).as("маркер выбора в '%s'", label)
                        .startsWith((selected ? Glyphs.SELECTED : Glyphs.UNSELECTED) + " ");
            }
        }
    }

    @Test
    void shouldShowStatusGlyphForTypicalWordWithLongTranslationsAndLongPos() {
        var adjective = word("beautiful", List.of("красивый", "прекрасный", "восхитительный", "великолепный"),
                PartOfSpeech.ADJECTIVE, WordStatus.IN_PROGRESS);

        var result = ExerciseWordSelectionView.selection(1, List.of(adjective), 0, 1, Set.of(),
                ExerciseWordSelectionView.FILTER_ALL);
        var label = wordButtons(result).get(0).text();

        assertThat(label).isEqualTo(Glyphs.UNSELECTED + " beautiful: красив… (" + Glyphs.POS_ADJECTIVE + ", "
                + WordView.statusLabel(WordStatus.IN_PROGRESS) + ")");
        assertThat(label).contains(Glyphs.WORD_IN_PROGRESS).contains(Glyphs.POS_ADJECTIVE).contains("beautiful");
        assertThat(label.getBytes(StandardCharsets.UTF_8).length).isLessThanOrEqualTo(64);
    }

    @Test
    void shouldMarkCurrentFilterAsSelected() {
        var result = ExerciseWordSelectionView.selection(1, List.of(), 0, 0, Set.of(),
                ExerciseWordSelectionView.FILTER_IN_PROGRESS);

        var edit = (ActionResult.EditMessageText) result;
        var filterButtons = edit.keyboard().stream()
                .flatMap(List::stream)
                .filter(button -> button.callbackData().startsWith(Callbacks.EXERCISE_WORD_FILTER))
                .toList();

        assertThat(filterButtons).anySatisfy(button -> {
            assertThat(button.callbackData()).isEqualTo(
                    Callbacks.EXERCISE_WORD_FILTER + ":" + Callbacks.WORD_FILTER_IN_PROGRESS);
            assertThat(button.text()).startsWith("✓ 🔄 В процессе");
        });
    }

    @Test
    void shouldKeepWordButtonLabelWithinTelegramLimit() {
        var longWord = new WordProjection(WordInfoId.generate(), "a".repeat(50), List.of("перевод"),
                PartOfSpeech.NOUN, WordStatus.LEARNED);

        var result = ExerciseWordSelectionView.selection(1, List.of(longWord), 0, 1, Set.of(),
                ExerciseWordSelectionView.FILTER_ALL);

        var wordButton = wordButtons(result).get(0);
        assertThat(wordButton.text().getBytes(StandardCharsets.UTF_8).length).isLessThanOrEqualTo(64);
        assertThat(wordButton.text()).startsWith(Glyphs.UNSELECTED + " " + "a".repeat(10));
        assertThat(wordButton.text()).contains("…")
                .endsWith(" (" + Glyphs.POS_NOUN + ", " + WordView.statusLabel(WordStatus.LEARNED) + ")");
    }

    @Test
    void shouldRenderNoWordButtonsForEmptyFilterButKeepActions() {
        var result = ExerciseWordSelectionView.selection(1, List.of(), 0, 0, Set.of(),
                ExerciseWordSelectionView.FILTER_ALL);

        assertThat(wordButtons(result)).isEmpty();
        assertThat(buttonTexts(result)).contains("✅ Готово", "🔙 Назад");
    }

    @Test
    void shouldMapFilterPayloads() {
        assertThat(ExerciseWordSelectionView.filterFromPayload(Callbacks.WORD_FILTER_IN_PROGRESS))
                .isEqualTo(ExerciseWordSelectionView.FILTER_IN_PROGRESS);
        assertThat(ExerciseWordSelectionView.filterFromPayload(Callbacks.WORD_FILTER_NEW))
                .isEqualTo(ExerciseWordSelectionView.FILTER_NEW);
        assertThat(ExerciseWordSelectionView.filterFromPayload(Callbacks.WORD_FILTER_LEARNED))
                .isEqualTo(ExerciseWordSelectionView.FILTER_LEARNED);
        assertThat(ExerciseWordSelectionView.filterFromPayload(Callbacks.WORD_FILTER_ALL))
                .isEqualTo(ExerciseWordSelectionView.FILTER_ALL);
    }

    @Test
    void shouldPlacePaginationRowBetweenWordsAndFilters() {
        var words = words(2);

        var result = ExerciseWordSelectionView.selection(1, words, 0, 2, Set.of(),
                ExerciseWordSelectionView.FILTER_ALL);

        var keyboard = ((ActionResult.EditMessageText) result).keyboard();
        assertThat(keyboard).hasSize(6);
        assertThat(keyboard.get(0)).hasSize(1);
        assertThat(keyboard.get(1)).hasSize(1);
        assertThat(keyboard.get(2)).containsExactly(new ActionResult.InlineButton(Buttons.NEXT, "expg:next"));
        assertThat(keyboard.get(3)).extracting(ActionResult.InlineButton::callbackData).containsExactly(
                "exfilter:" + Callbacks.WORD_FILTER_IN_PROGRESS, "exfilter:" + Callbacks.WORD_FILTER_NEW,
                "exfilter:" + Callbacks.WORD_FILTER_LEARNED, "exfilter:" + Callbacks.WORD_FILTER_ALL);
        assertThat(keyboard.get(4)).extracting(ActionResult.InlineButton::callbackData)
                .containsExactly(Callbacks.EXERCISE_WORD_DONE);
        assertThat(keyboard.get(5)).extracting(ActionResult.InlineButton::callbackData)
                .containsExactly(Callbacks.EXERCISE_WORD_SELECTION_BACK);
    }

    @Test
    void shouldRenderPaginationBoundaries() {
        var words = words(2);

        var first = ExerciseWordSelectionView.selection(1, words, 0, 3, Set.of(), ExerciseWordSelectionView.FILTER_ALL);
        var middle = ExerciseWordSelectionView.selection(1, words, 1, 3, Set.of(),
                ExerciseWordSelectionView.FILTER_ALL);
        var last = ExerciseWordSelectionView.selection(1, words, 2, 3, Set.of(), ExerciseWordSelectionView.FILTER_ALL);

        assertThat(paginationTexts(first)).containsExactly(Buttons.NEXT);
        assertThat(paginationTexts(middle)).containsExactly(Buttons.PREV, Buttons.NEXT);
        assertThat(paginationTexts(last)).containsExactly(Buttons.PREV);
    }

    @Test
    void shouldRenderNoPaginationRowAndIndicatorForSinglePage() {
        var words = words(2);

        var result = ExerciseWordSelectionView.selection(1, words, 0, 1, Set.of(),
                ExerciseWordSelectionView.FILTER_ALL);

        var edit = (ActionResult.EditMessageText) result;
        assertThat(edit.keyboard()).hasSize(5);
        assertThat(edit.keyboard().stream().flatMap(List::stream).map(ActionResult.InlineButton::callbackData))
                .noneMatch(data -> data.startsWith(Callbacks.EXERCISE_WORD_PAGE));
        assertThat(edit.text()).isEqualTo(Messages.WORD_SELECTION_PROMPT);
    }

    @Test
    void shouldShowPageIndicatorInSelectionText() {
        var words = words(2);

        var first = (ActionResult.EditMessageText) ExerciseWordSelectionView.selection(1, words, 0, 2, Set.of(),
                ExerciseWordSelectionView.FILTER_ALL);
        var second = (ActionResult.EditMessageText) ExerciseWordSelectionView.selection(1, words, 1, 2, Set.of(),
                ExerciseWordSelectionView.FILTER_ALL);

        assertThat(first.text()).isEqualTo(Messages.WORD_SELECTION_PROMPT + "\nСтраница 1/2");
        assertThat(second.text()).isEqualTo(Messages.WORD_SELECTION_PROMPT + "\nСтраница 2/2");
        assertThat(first.text().split("Страница", -1)).hasSize(2);
    }

    @Test
    void shouldShowSamePageIndicatorInFreshSelection() {
        var words = words(2);

        var fresh = ExerciseWordSelectionView.selectionFresh(words, 1, 2, Set.of(),
                ExerciseWordSelectionView.FILTER_ALL);
        var edit = (ActionResult.EditMessageText) ExerciseWordSelectionView.selection(1, words, 1, 2, Set.of(),
                ExerciseWordSelectionView.FILTER_ALL);

        assertThat(fresh).isInstanceOf(ActionResult.TextWithInlineKeyboard.class);
        var freshText = (ActionResult.TextWithInlineKeyboard) fresh;
        assertThat(freshText.text()).isEqualTo(Messages.WORD_SELECTION_PROMPT + "\nСтраница 2/2");
        assertThat(freshText.text()).isEqualTo(edit.text());
        assertThat(freshText.keyboard()).isEqualTo(edit.keyboard());

        var single = (ActionResult.TextWithInlineKeyboard) ExerciseWordSelectionView.selectionFresh(words, 0, 1,
                Set.of(), ExerciseWordSelectionView.FILTER_ALL);
        assertThat(single.text()).isEqualTo(Messages.WORD_SELECTION_PROMPT);
    }

    @Test
    void shouldRenderFullPageOfWordsWithinTelegramLimits() {
        var result = ExerciseWordSelectionView.selection(1, words(8), 0, 2, Set.of(),
                ExerciseWordSelectionView.FILTER_ALL);

        var keyboard = ((ActionResult.EditMessageText) result).keyboard();
        assertThat(keyboard).hasSize(12);
        assertThat(keyboard.stream().flatMap(List::stream))
                .allSatisfy(button -> {
                    assertThat(button.text().getBytes(StandardCharsets.UTF_8).length).isLessThanOrEqualTo(64);
                    assertThat(button.callbackData().getBytes(StandardCharsets.UTF_8).length).isLessThanOrEqualTo(64);
                });
    }

    @Test
    void shouldRenderSelectionWithNoticeAndSameKeyboard() {
        var words = words(2);
        var notice = "⚠️ Для Matching нужно минимум 4 пары.";

        var withNotice = ExerciseWordSelectionView.selectionWithNotice(1, notice, words, 0, 1, Set.of(),
                ExerciseWordSelectionView.FILTER_ALL);
        var plain = ExerciseWordSelectionView.selection(1, words, 0, 1, Set.of(),
                ExerciseWordSelectionView.FILTER_ALL);

        var noticeEdit = (ActionResult.EditMessageText) withNotice;
        var plainEdit = (ActionResult.EditMessageText) plain;
        assertThat(noticeEdit.text()).isEqualTo(notice + "\n\n" + Messages.WORD_SELECTION_PROMPT);
        assertThat(noticeEdit.keyboard()).isEqualTo(plainEdit.keyboard());
    }

    private static List<WordProjection> words(int count) {
        return IntStream.range(0, count)
                .mapToObj(i -> new WordProjection(WordInfoId.generate(), "word" + i, List.of("слово"),
                        PartOfSpeech.NOUN, WordStatus.NEW))
                .toList();
    }

    private static WordProjection word(String value, List<String> translations, PartOfSpeech pos, WordStatus status) {
        return new WordProjection(WordInfoId.generate(), value, translations, pos, status);
    }

    private static List<String> paginationTexts(ActionResult result) {
        return ((ActionResult.EditMessageText) result).keyboard().stream()
                .flatMap(List::stream)
                .filter(button -> button.callbackData().startsWith(Callbacks.EXERCISE_WORD_PAGE + ":"))
                .map(ActionResult.InlineButton::text)
                .toList();
    }

    private static List<ActionResult.InlineButton> wordButtons(ActionResult result) {
        var edit = (ActionResult.EditMessageText) result;
        return edit.keyboard().stream()
                .flatMap(List::stream)
                .filter(button -> button.callbackData().startsWith(Callbacks.EXERCISE_WORD + ":"))
                .toList();
    }

    private static List<String> buttonTexts(ActionResult result) {
        var edit = (ActionResult.EditMessageText) result;
        return edit.keyboard().stream()
                .flatMap(List::stream)
                .map(ActionResult.InlineButton::text)
                .toList();
    }
}
