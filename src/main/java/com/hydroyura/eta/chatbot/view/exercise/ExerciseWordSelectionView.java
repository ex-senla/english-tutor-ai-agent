package com.hydroyura.eta.chatbot.view.exercise;

import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.view.Buttons;
import com.hydroyura.eta.chatbot.view.Callbacks;
import com.hydroyura.eta.chatbot.view.util.ViewUtils;
import com.hydroyura.eta.chatbot.view.word.WordView;
import com.hydroyura.eta.dictionary.api.word.WordProjection;
import com.hydroyura.eta.dictionary.api.word.WordStatus;
import com.hydroyura.eta.shared.api.Glyphs;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static com.hydroyura.eta.chatbot.view.Messages.WORD_SELECTION_EMPTY_WARNING;
import static com.hydroyura.eta.chatbot.view.Messages.WORD_SELECTION_PROMPT;
import static com.hydroyura.eta.chatbot.view.util.ViewUtils.createCallbackData;

public final class ExerciseWordSelectionView {

    public static final String FILTER_IN_PROGRESS = "IN_PROGRESS";

    public static final String FILTER_NEW = "NEW";

    public static final String FILTER_LEARNED = "LEARNED";

    public static final String FILTER_ALL = "ALL";

    private ExerciseWordSelectionView() {
    }

    public static ActionResult selection(int messageId, List<WordProjection> pageWords, int page, int totalPages,
            Set<String> selectedIds, String filter) {
        return new ActionResult.EditMessageText(messageId, selectionText(page, totalPages),
                selectionKeyboard(pageWords, page, totalPages, selectedIds, filter));
    }

    public static ActionResult selectionFresh(List<WordProjection> pageWords, int page, int totalPages,
            Set<String> selectedIds, String filter) {
        return new ActionResult.TextWithInlineKeyboard(selectionText(page, totalPages),
                selectionKeyboard(pageWords, page, totalPages, selectedIds, filter));
    }

    /** Экран выбора слов с предупреждением над подсказкой (например, нехватка пар Matching). */
    public static ActionResult selectionWithNotice(int messageId, String notice, List<WordProjection> pageWords,
            int page, int totalPages, Set<String> selectedIds, String filter) {
        return new ActionResult.EditMessageText(messageId, notice + "\n\n" + selectionText(page, totalPages),
                selectionKeyboard(pageWords, page, totalPages, selectedIds, filter));
    }

    public static ActionResult warning(int messageId) {
        return new ActionResult.EditMessageText(messageId, WORD_SELECTION_EMPTY_WARNING, List.of(
                List.of(new ActionResult.InlineButton(Buttons.CONTINUE,
                        createCallbackData(Callbacks.EXERCISE_WORD_CONTINUE))),
                List.of(new ActionResult.InlineButton(Buttons.BACK_TO_SELECTION,
                        createCallbackData(Callbacks.EXERCISE_WORD_ALERT_BACK)))));
    }

    public static String filterFromPayload(String payload) {
        return switch (payload) {
            case Callbacks.WORD_FILTER_IN_PROGRESS -> FILTER_IN_PROGRESS;
            case Callbacks.WORD_FILTER_NEW -> FILTER_NEW;
            case Callbacks.WORD_FILTER_LEARNED -> FILTER_LEARNED;
            case Callbacks.WORD_FILTER_ALL -> FILTER_ALL;
            default -> throw new IllegalArgumentException("Unknown word filter callback payload: " + payload);
        };
    }

    public static List<WordProjection> applyFilter(Set<WordProjection> words, String filter) {
        return switch (filter) {
            case FILTER_NEW -> words.stream()
                    .filter(word -> word.status() == WordStatus.NEW)
                    .toList();
            case FILTER_IN_PROGRESS -> words.stream()
                    .filter(word -> word.status() == WordStatus.IN_PROGRESS)
                    .toList();
            case FILTER_LEARNED -> words.stream()
                    .filter(word -> word.status() == WordStatus.LEARNED)
                    .toList();
            default -> List.copyOf(words);
        };
    }

    private static String selectionText(int page, int totalPages) {
        var indicator = ViewUtils.pageIndicator(page, totalPages);
        return indicator.isEmpty() ? WORD_SELECTION_PROMPT : WORD_SELECTION_PROMPT + "\n" + indicator;
    }

    private static List<List<ActionResult.InlineButton>> selectionKeyboard(List<WordProjection> pageWords, int page,
            int totalPages, Set<String> selectedIds, String filter) {
        var keyboard = new ArrayList<List<ActionResult.InlineButton>>();

        for (var word : pageWords) {
            var selected = selectedIds.contains(word.id().value().toString());
            keyboard.add(List.of(new ActionResult.InlineButton(
                    wordButtonLabel(word, selected),
                    createCallbackData(Callbacks.EXERCISE_WORD, word.id().value().toString()))));
        }

        ViewUtils.appendPaginationRow(keyboard, page, totalPages, Callbacks.EXERCISE_WORD_PAGE);

        keyboard.add(List.of(
                filterButton(WordView.statusLabel(WordStatus.IN_PROGRESS), FILTER_IN_PROGRESS,
                        Callbacks.WORD_FILTER_IN_PROGRESS, filter),
                filterButton(WordView.statusLabel(WordStatus.NEW), FILTER_NEW, Callbacks.WORD_FILTER_NEW, filter),
                filterButton(WordView.statusLabel(WordStatus.LEARNED), FILTER_LEARNED,
                        Callbacks.WORD_FILTER_LEARNED, filter),
                filterButton("Все", FILTER_ALL, Callbacks.WORD_FILTER_ALL, filter)));

        keyboard.add(List.of(new ActionResult.InlineButton(Buttons.DONE,
                createCallbackData(Callbacks.EXERCISE_WORD_DONE))));
        keyboard.add(List.of(new ActionResult.InlineButton(Buttons.BACK_TO_STUDENT,
                createCallbackData(Callbacks.EXERCISE_WORD_SELECTION_BACK))));

        return keyboard;
    }

    private static ActionResult.InlineButton filterButton(String label, String filter, String payload, String current) {
        var prefix = (filter.equals(current) ? Glyphs.SELECTED : Glyphs.UNSELECTED) + " ";
        return new ActionResult.InlineButton(prefix + label,
                createCallbackData(Callbacks.EXERCISE_WORD_FILTER, payload));
    }

    /**
     * Подпись кнопки слова: {@code <✓|○> слово: переводы (<глиф POS>, <глиф и подпись статуса>)}
     * в пределах 64 байт UTF-8 (#108 F-1). Бюджет сначала резервируется под маркер выбора и суффикс
     * POS/статуса, поэтому статус и POS видны всегда; переводы (а у экстремально длинного слова — и
     * слово) усекаются с «…». Текстовая подпись POS в эту кнопку не помещается (кириллица — 2 байта
     * на символ), поэтому часть речи передаётся своим глифом каталога ({@link WordView#posGlyph}).
     */
    private static String wordButtonLabel(WordProjection word, boolean selected) {
        var prefix = (selected ? Glyphs.SELECTED : Glyphs.UNSELECTED) + " ";
        var suffix = " (" + WordView.posGlyph(word.partOfSpeech()) + ", " + WordView.statusLabel(word.status())
                + ")";
        var bodyBudget = ViewUtils.TELEGRAM_BUTTON_LABEL_MAX_BYTES - ViewUtils.utf8Length(prefix)
                - ViewUtils.utf8Length(suffix);
        var translations = String.join(", ", word.translations());
        var body = translations.isEmpty() ? word.value() : word.value() + ": " + translations;
        return prefix + ViewUtils.truncateToBytes(body, bodyBudget) + suffix;
    }
}
