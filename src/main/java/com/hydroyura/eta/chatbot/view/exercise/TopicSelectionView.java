package com.hydroyura.eta.chatbot.view.exercise;

import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.view.Buttons;
import com.hydroyura.eta.chatbot.view.Callbacks;
import com.hydroyura.eta.chatbot.view.util.ViewUtils;
import com.hydroyura.eta.exercise.api.exercise.AccessTier;
import com.hydroyura.eta.exercise.api.exercise.TopicView;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;

import static com.hydroyura.eta.chatbot.view.Messages.TOPIC_CONFIRM;
import static com.hydroyura.eta.chatbot.view.Messages.TOPIC_INVALID;
import static com.hydroyura.eta.chatbot.view.Messages.TOPIC_SEARCH;
import static com.hydroyura.eta.chatbot.view.Messages.TOPIC_SEARCH_RESULTS;
import static com.hydroyura.eta.chatbot.view.Messages.TOPIC_SELF_INPUT;
import static com.hydroyura.eta.chatbot.view.util.ViewUtils.createCallbackData;

/**
 * Рендер экранов выбора грамматической темы (дерево/поиск/своя/подтверждение).
 */
public final class TopicSelectionView {

    private static final String DEFAULT_INVALID_REASON = "Тема не распознана как грамматическая";

    private TopicSelectionView() {
    }

    /**
     * Кнопка результата поиска.
     *
     * @param tier уровень доступа темы (для отметки 💎, если он недоступен преподавателю)
     */
    public record TopicButton(String slug, String label, AccessTier tier) {
    }

    /**
     * Доступ преподавателя для отметок 💎: платные листья и кнопка «Своя тема» помечаются, если их tier
     * не входит в доступные. Разделы не помечаются никогда.
     *
     * @param availableTiers  tier, доступные плану преподавателя
     * @param customTopicTier tier «Своей темы»
     */
    public record AccessMarks(Set<AccessTier> availableTiers, AccessTier customTopicTier) {

        /** Без отметок (всё доступно). */
        public static final AccessMarks NONE = new AccessMarks(Set.of(AccessTier.values()), AccessTier.FREE);

        public AccessMarks {
            availableTiers = Set.copyOf(availableTiers);
        }

        boolean locked(AccessTier tier) {
            return tier != null && !availableTiers.contains(tier);
        }
    }

    public static ActionResult tree(int messageId, String title, List<TopicView> nodes, int page, int totalPages,
            String currentSlug, String parentSlug, AccessMarks marks) {
        return new ActionResult.EditMessageText(messageId, title, treeKeyboard(nodes, page, totalPages, currentSlug,
                parentSlug, marks));
    }

    public static ActionResult searchResults(int messageId, List<TopicButton> results, int page, int totalPages,
            String backSlug, AccessMarks marks) {
        return new ActionResult.EditMessageText(messageId, TOPIC_SEARCH_RESULTS,
                searchKeyboard(results, page, totalPages, backSlug, marks));
    }

    public static ActionResult searchResultsFresh(List<TopicButton> results, int page, int totalPages,
            String backSlug, AccessMarks marks) {
        return new ActionResult.TextWithInlineKeyboard(TOPIC_SEARCH_RESULTS,
                searchKeyboard(results, page, totalPages, backSlug, marks));
    }

    public static ActionResult searchPrompt(int messageId, String backSlug) {
        return new ActionResult.EditMessageText(messageId, TOPIC_SEARCH, searchPromptKeyboard(backSlug));
    }

    public static ActionResult searchPromptFresh(String backSlug) {
        return new ActionResult.TextWithInlineKeyboard(TOPIC_SEARCH, searchPromptKeyboard(backSlug));
    }

    public static ActionResult searchNothingFound(int messageId, String backSlug) {
        return new ActionResult.EditMessageText(messageId, com.hydroyura.eta.chatbot.view.Messages.SEARCH_NOTHING_FOUND,
                List.of(List.of(searchBackButton(backSlug))));
    }

    public static ActionResult searchNothingFoundFresh(String backSlug) {
        return new ActionResult.TextWithInlineKeyboard(com.hydroyura.eta.chatbot.view.Messages.SEARCH_NOTHING_FOUND,
                List.of(List.of(searchBackButton(backSlug))));
    }

    public static ActionResult selfInput(int messageId) {
        return new ActionResult.EditMessageText(messageId, TOPIC_SELF_INPUT, List.of(List.of(
                new ActionResult.InlineButton(Buttons.TOPIC_CANCEL,
                        createCallbackData(Callbacks.TOPIC_CONFIRM, Callbacks.TOPIC_CONFIRM_BACK)))));
    }

    public static ActionResult selfInputFresh() {
        return new ActionResult.TextWithInlineKeyboard(TOPIC_SELF_INPUT, List.of(List.of(
                new ActionResult.InlineButton(Buttons.TOPIC_CANCEL,
                        createCallbackData(Callbacks.TOPIC_CONFIRM, Callbacks.TOPIC_CONFIRM_BACK)))));
    }

    public static ActionResult customPrompt(String message) {
        return new ActionResult.TextWithInlineKeyboard(message, List.of(List.of(
                new ActionResult.InlineButton(Buttons.TOPIC_CANCEL,
                        createCallbackData(Callbacks.TOPIC_CONFIRM, Callbacks.TOPIC_CONFIRM_BACK)))));
    }

    public static ActionResult thematicPromptFresh() {
        return thematicPrompt(com.hydroyura.eta.chatbot.view.Messages.THEMATIC_TOPIC_PROMPT);
    }

    public static ActionResult thematicPrompt(String message) {
        return new ActionResult.TextWithInlineKeyboard(message, List.of(List.of(
                new ActionResult.InlineButton(Buttons.TOPIC_SKIP, createCallbackData(Callbacks.TOPIC_SKIP)))));
    }

    public static ActionResult confirm(String canonicalName, boolean hasMatched, String matchedSlug) {
        var keyboard = new ArrayList<List<ActionResult.InlineButton>>();
        keyboard.add(List.of(new ActionResult.InlineButton(Buttons.TOPIC_CONFIRM_USE,
                createCallbackData(Callbacks.TOPIC_CONFIRM, Callbacks.TOPIC_CONFIRM_USE))));
        if (hasMatched) {
            keyboard.add(List.of(new ActionResult.InlineButton(Buttons.TOPIC_CONFIRM_CATALOG,
                    createCallbackData(Callbacks.TOPIC_CATALOG, matchedSlug))));
        }
        keyboard.add(List.of(new ActionResult.InlineButton(Buttons.TOPIC_CONFIRM_REENTER,
                createCallbackData(Callbacks.TOPIC_CONFIRM, Callbacks.TOPIC_CONFIRM_REENTER))));
        keyboard.add(List.of(new ActionResult.InlineButton(Buttons.TOPIC_BACK,
                createCallbackData(Callbacks.TOPIC_CONFIRM, Callbacks.TOPIC_CONFIRM_BACK))));
        return new ActionResult.TextWithInlineKeyboard(TOPIC_CONFIRM.formatted(canonicalName), keyboard);
    }

    public static ActionResult invalid(String reason) {
        var keyboard = List.of(
                List.of(new ActionResult.InlineButton(Buttons.TOPIC_CONFIRM_REENTER,
                        createCallbackData(Callbacks.TOPIC_CONFIRM, Callbacks.TOPIC_CONFIRM_REENTER))),
                List.of(new ActionResult.InlineButton(Buttons.TOPIC_BACK,
                        createCallbackData(Callbacks.TOPIC_CONFIRM, Callbacks.TOPIC_CONFIRM_BACK)))
        );
        return new ActionResult.TextWithInlineKeyboard(TOPIC_INVALID.formatted(normalizeReason(reason)), keyboard);
    }

    /**
     * Нормализует причину отказа для длинной строки {@code TOPIC_INVALID} (класс B, #108 F-8): причина
     * приходит из LLM-валидации или отсутствует, поэтому пустая/пробельная заменяется на нейтральную
     * формулировку, первая буква приводится к заглавной, а завершающая пунктуация снимается (иначе
     * нарушался бы формат класса B: «без завершающей точки и без ! в первой строке»).
     */
    private static String normalizeReason(String reason) {
        var stripped = Objects.requireNonNullElse(reason, "")
                .strip()
                .replaceAll("[.!…]+$", "")
                .strip();
        if (stripped.isEmpty()) {
            return DEFAULT_INVALID_REASON;
        }
        var first = stripped.codePointAt(0);
        return new StringBuilder()
                .appendCodePoint(Character.toUpperCase(first))
                .append(stripped.substring(Character.charCount(first)))
                .toString();
    }

    private static List<List<ActionResult.InlineButton>> treeKeyboard(List<TopicView> nodes, int page, int totalPages,
            String currentSlug, String parentSlug, AccessMarks marks) {
        var keyboard = new ArrayList<List<ActionResult.InlineButton>>();

        var selfLabel = marks.locked(marks.customTopicTier()) ? Buttons.premiumMarked(Buttons.SELF_TOPIC)
                : Buttons.SELF_TOPIC;
        keyboard.add(List.of(
                new ActionResult.InlineButton(Buttons.SEARCH, createCallbackData(Callbacks.TOPIC_SEARCH)),
                new ActionResult.InlineButton(selfLabel, createCallbackData(Callbacks.TOPIC_SELF))));

        for (var node : nodes) {
            var prefix = node.leaf() ? Callbacks.TOPIC : Callbacks.TOPIC_NAV;
            var label = node.leaf() && marks.locked(node.accessTier()) ? Buttons.premiumMarked(node.name())
                    : node.name();
            keyboard.add(List.of(new ActionResult.InlineButton(
                    ViewUtils.truncateButtonLabel(label),
                    createCallbackData(prefix, node.slug()))));
        }

        if (currentSlug != null) {
            keyboard.add(List.of(backButton(parentSlug)));
        }

        ViewUtils.appendPaginationRow(keyboard, page, totalPages, Callbacks.TOPIC_PAGE);
        return keyboard;
    }

    private static List<List<ActionResult.InlineButton>> searchKeyboard(List<TopicButton> results, int page,
            int totalPages, String backSlug, AccessMarks marks) {
        var keyboard = new ArrayList<List<ActionResult.InlineButton>>();
        for (var result : results) {
            var label = marks.locked(result.tier()) ? Buttons.premiumMarked(result.label()) : result.label();
            keyboard.add(List.of(new ActionResult.InlineButton(
                    ViewUtils.truncateButtonLabel(label),
                    createCallbackData(Callbacks.TOPIC, result.slug()))));
        }
        keyboard.add(List.of(searchBackButton(backSlug)));
        ViewUtils.appendPaginationRow(keyboard, page, totalPages, Callbacks.TOPIC_PAGE);
        return keyboard;
    }

    private static List<List<ActionResult.InlineButton>> searchPromptKeyboard(String backSlug) {
        return List.of(List.of(searchBackButton(backSlug)));
    }

    private static ActionResult.InlineButton backButton(String backSlug) {
        return navButton(Buttons.TOPIC_BACK, backSlug);
    }

    private static ActionResult.InlineButton searchBackButton(String backSlug) {
        return navButton(Buttons.TOPIC_SEARCH_BACK, backSlug);
    }

    private static ActionResult.InlineButton navButton(String label, String slug) {
        return new ActionResult.InlineButton(label,
                createCallbackData(Callbacks.TOPIC_NAV, slug == null ? "" : slug));
    }
}
