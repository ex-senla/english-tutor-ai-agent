package com.hydroyura.eta.chatbot.infrastructure.bot;

import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.action.ActionResult.InlineButton;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;

/**
 * Чистая политика активного inline-меню чата (design D2/D3, issues #131/#135/#139).
 *
 * <p>Отвечает на вопрос «что удалить до доставки ответа и как изменить отслеживаемый id
 * активного inline-меню» по тройке {@code (trackedId, stateChanged, result)}. Не выполняет I/O и
 * не зависит от Spring: исполнение плана (удаление, запись в контекст {@code Chat}, сохранение)
 * остаётся в {@link EnglishTutorBot}.</p>
 *
 * <p>Обозначения таблицы D3: {@code T} — отслеживаемый id активного меню до перехода,
 * {@code C} — {@code cleanupMessageId} результата (сигнал «Назад»). «Новое сообщение» —
 * {@code TextResponse}, {@code TextWithInlineKeyboard}, {@code TextWithReplyKeyboard},
 * {@code SendDocument}, {@code SendDocuments}, {@code SendVideo}, {@code TextMessages}.
 * «Замена экрана» —
 * новое сообщение, у которого изменилось состояние чата или есть непустая inline- или
 * reply-клавиатура.</p>
 */
final class InlineMenuPolicy {

    private InlineMenuPolicy() {
    }

    /**
     * Строит план по таблице решений D3. Список удалений упорядочен ({@code C}, затем {@code T}),
     * без {@code null} и без дублей (R13).
     */
    static InlineMenuPlan plan(Integer trackedId, boolean stateChanged, ActionResult result) {
        var cleanupId = cleanupMessageId(result);
        return switch (result) {
            case ActionResult.EditMessageText(var messageId, var text, var keyboard) ->
                    planEdit(trackedId, messageId, keyboard);
            case ActionResult.DeleteMessage(var messageId) ->
                    new InlineMenuPlan(List.of(),
                            isTracked(trackedId, messageId) ? new MenuTracking.Clear() : new MenuTracking.Keep());
            // все остальные типы ActionResult доставляются новым сообщением
            case ActionResult.TextResponse ignored -> planNewMessage(trackedId, cleanupId, stateChanged
                    || carriesKeyboard(result));
            case ActionResult.TextWithInlineKeyboard ignored -> planNewMessage(trackedId, cleanupId, stateChanged
                    || carriesKeyboard(result));
            case ActionResult.TextWithReplyKeyboard ignored -> planNewMessage(trackedId, cleanupId, stateChanged
                    || carriesKeyboard(result));
            case ActionResult.SendDocument ignored -> planNewMessage(trackedId, cleanupId, stateChanged
                    || carriesKeyboard(result));
            case ActionResult.SendDocuments ignored -> planNewMessage(trackedId, cleanupId, stateChanged
                    || carriesKeyboard(result));
            case ActionResult.SendVideo ignored -> planNewMessage(trackedId, cleanupId, stateChanged
                    || carriesKeyboard(result));
            case ActionResult.TextMessages ignored -> planNewMessage(trackedId, cleanupId, stateChanged
                    || carriesKeyboard(result));
        };
    }

    /**
     * {@code true}, если хотя бы в одном ряду клавиатуры есть хотя бы одна кнопка.
     */
    static boolean hasInlineButtons(List<List<InlineButton>> keyboard) {
        if (keyboard == null) {
            return false;
        }
        return keyboard.stream().anyMatch(row -> row != null && !row.isEmpty());
    }

    private static InlineMenuPlan planEdit(Integer trackedId, int messageId, List<List<InlineButton>> keyboard) {
        var hasButtons = hasInlineButtons(keyboard);
        if (isTracked(trackedId, messageId)) {
            // R6: редактирование активного меню на месте — не удаляем
            return new InlineMenuPlan(List.of(), hasButtons ? new MenuTracking.Keep() : new MenuTracking.Clear());
        }
        if (hasButtons) {
            // R7: редактирование другого сообщения с клавиатурой переносит отслеживание
            return new InlineMenuPlan(deletions(null, trackedId), new MenuTracking.Track(messageId));
        }
        return new InlineMenuPlan(List.of(), new MenuTracking.Keep());
    }

    private static InlineMenuPlan planNewMessage(Integer trackedId, Integer cleanupId, boolean replaces) {
        if (replaces) {
            // R4/R5: замена экрана — удалить C и T, после доставки отслеживать отправленное меню
            return new InlineMenuPlan(deletions(cleanupId, trackedId), new MenuTracking.TrackSent());
        }
        // R8: информационный ответ — меню сохраняется, если только cleanup не указывает на него же
        var tracking = trackedId != null && trackedId.equals(cleanupId) ? new MenuTracking.Clear()
                : new MenuTracking.Keep();
        return new InlineMenuPlan(deletions(cleanupId, null), tracking);
    }

    private static boolean isTracked(Integer trackedId, int messageId) {
        return trackedId != null && trackedId == messageId;
    }

    private static List<Integer> deletions(Integer cleanupId, Integer trackedId) {
        var ids = new LinkedHashSet<Integer>();
        if (cleanupId != null) {
            ids.add(cleanupId);
        }
        if (trackedId != null) {
            ids.add(trackedId);
        }
        return List.copyOf(ids);
    }

    private static Integer cleanupMessageId(ActionResult result) {
        if (result instanceof ActionResult.WithCleanup withCleanup) {
            return withCleanup.cleanupMessageId();
        }
        return null;
    }

    private static boolean carriesKeyboard(ActionResult result) {
        return switch (result) {
            case ActionResult.TextWithInlineKeyboard(var text, var keyboard, var cleanup) ->
                    hasInlineButtons(keyboard);
            case ActionResult.TextWithReplyKeyboard(var text, var keyboard, var cleanup) ->
                    hasReplyButtons(keyboard);
            case ActionResult.SendDocuments(var documents, var text, var keyboard) ->
                    hasInlineButtons(keyboard);
            case ActionResult.TextMessages(var messages) ->
                    messages != null && messages.stream()
                            .map(ActionResult.TextMessage::keyboard)
                            .anyMatch(InlineMenuPolicy::hasInlineButtons);
            default -> false;
        };
    }

    private static boolean hasReplyButtons(List<List<String>> keyboard) {
        if (keyboard == null) {
            return false;
        }
        return keyboard.stream().anyMatch(row -> row != null && !row.isEmpty());
    }

    /**
     * План применения к конвейеру: что удалить до доставки и как изменить отслеживание.
     */
    record InlineMenuPlan(List<Integer> deleteBeforeDelivery, MenuTracking tracking) {

        InlineMenuPlan {
            Objects.requireNonNull(deleteBeforeDelivery, "deleteBeforeDelivery must not be null");
            Objects.requireNonNull(tracking, "tracking must not be null");
        }
    }

    /**
     * Изменение отслеживаемого id активного inline-меню.
     */
    sealed interface MenuTracking
            permits MenuTracking.Keep, MenuTracking.Clear, MenuTracking.Track, MenuTracking.TrackSent {

        /** Оставить отслеживание без изменений. */
        record Keep() implements MenuTracking {
        }

        /** Активного inline-меню нет. */
        record Clear() implements MenuTracking {
        }

        /** Активным inline-меню становится указанное сообщение (например, результат edit). */
        record Track(int messageId) implements MenuTracking {
        }

        /** Активным inline-меню становится id отправленного сообщения с непустой inline-клавиатурой. */
        record TrackSent() implements MenuTracking {
        }
    }
}
