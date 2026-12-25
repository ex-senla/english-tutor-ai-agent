package com.hydroyura.eta.chatbot.infrastructure.bot;

import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.action.ActionResult.InlineButton;
import com.hydroyura.eta.chatbot.domain.action.ActionResult.SendDocument;
import com.hydroyura.eta.chatbot.domain.action.ActionResult.SendDocuments;
import com.hydroyura.eta.chatbot.domain.action.ActionResult.TextMessage;
import com.hydroyura.eta.chatbot.domain.action.ActionResult.TextMessages;
import com.hydroyura.eta.chatbot.infrastructure.bot.InlineMenuPolicy.MenuTracking;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Таблица решений D3 политики активного inline-меню (test-plan TP-01…TP-19).
 */
class InlineMenuPolicyTest {

    private static final List<List<InlineButton>> KB = List.of(List.of(new InlineButton("Да", "yes")));

    private static final List<List<InlineButton>> EMPTY_KB = List.of();

    private static final List<List<String>> REPLY_KB = List.of(List.of("🏁 Завершить урок"));

    private static final byte[] PDF = new byte[]{1,
            2,
            3};

    private static Stream<Arguments> decisionTable() {
        return Stream.of(
                // TP-01: то же состояние, новое inline-меню
                Arguments.of("TP-01 same state new inline menu", 5, false,
                        new ActionResult.TextWithInlineKeyboard("Меню", KB),
                        List.of(5), new MenuTracking.TrackSent()),
                // TP-02: информационный ответ без клавиатуры
                Arguments.of("TP-02 informational response", 5, false,
                        new ActionResult.TextResponse("Используйте кнопки ниже"),
                        List.of(), new MenuTracking.Keep()),
                // TP-03: смена состояния, ответ без клавиатуры
                Arguments.of("TP-03 state changed without keyboard", 5, true,
                        new ActionResult.TextResponse("Введите замечание"),
                        List.of(5), new MenuTracking.TrackSent()),
                // TP-04: reply-клавиатура с cleanup == T, дедупликация
                Arguments.of("TP-04 reply keyboard with dedup cleanup", 5, true,
                        new ActionResult.TextWithReplyKeyboard("Урок начат", REPLY_KB, 5),
                        List.of(5), new MenuTracking.TrackSent()),
                // TP-05: порядок C затем T
                Arguments.of("TP-05 cleanup then tracked order", 5, true,
                        new ActionResult.TextWithInlineKeyboard("Меню", KB, 7),
                        List.of(7, 5), new MenuTracking.TrackSent()),
                // TP-06: информационный ответ с cleanup == T
                Arguments.of("TP-06 informational response cleanup equals tracked", 5, false,
                        new ActionResult.TextResponse("Готово", 5),
                        List.of(5), new MenuTracking.Clear()),
                // TP-07: информационный ответ с cleanup != T
                Arguments.of("TP-07 informational response cleanup differs tracked", 5, false,
                        new ActionResult.TextResponse("Готово", 7),
                        List.of(7), new MenuTracking.Keep()),
                // TP-08: редактирование активного меню с клавиатурой
                Arguments.of("TP-08 edit tracked with keyboard", 5, false,
                        new ActionResult.EditMessageText(5, "Меню ученика", KB),
                        List.of(), new MenuTracking.Keep()),
                // TP-09: редактирование активного меню без клавиатуры
                Arguments.of("TP-09 edit tracked without keyboard", 5, false,
                        new ActionResult.EditMessageText(5, "Введите перевод", EMPTY_KB),
                        List.of(), new MenuTracking.Clear()),
                // TP-10: редактирование другого сообщения с клавиатурой переносит трекинг
                Arguments.of("TP-10 edit other message with keyboard", 5, false,
                        new ActionResult.EditMessageText(9, "Другой экран", KB),
                        List.of(5), new MenuTracking.Track(9)),
                // TP-11: активного меню нет, редактирование с клавиатурой
                Arguments.of("TP-11 edit with no tracked menu", null, false,
                        new ActionResult.EditMessageText(9, "Первый экран", KB),
                        List.of(), new MenuTracking.Track(9)),
                // TP-12: редактирование другого сообщения без клавиатуры
                Arguments.of("TP-12 edit other message without keyboard", 5, false,
                        new ActionResult.EditMessageText(9, "Текст", EMPTY_KB),
                        List.of(), new MenuTracking.Keep()),
                // TP-13а: документ, состояние не изменилось
                Arguments.of("TP-13a document same state", 5, false,
                        new ActionResult.SendDocument("dict.pdf", PDF, null),
                        List.of(), new MenuTracking.Keep()),
                // TP-13б: документ, состояние изменилось
                Arguments.of("TP-13b document state changed", 5, true,
                        new ActionResult.SendDocument("dict.pdf", PDF, null),
                        List.of(5), new MenuTracking.TrackSent()),
                // TP-14а: документы + текст с клавиатурой
                Arguments.of("TP-14a documents with keyboard", 5, false,
                        new SendDocuments(List.of(new SendDocument("d.pdf", PDF, null)), "Ссылка", KB),
                        List.of(5), new MenuTracking.TrackSent()),
                // TP-14б: документы + текст без клавиатуры
                Arguments.of("TP-14b documents without keyboard", 5, false,
                        new SendDocuments(List.of(new SendDocument("d.pdf", PDF, null)), "Ссылка", EMPTY_KB),
                        List.of(), new MenuTracking.Keep()),
                // TP-15а: серия сообщений, клавиатура только на последней части
                Arguments.of("TP-15a text messages keyboard on last part", 5, false,
                        new TextMessages(List.of(new TextMessage("часть 1", EMPTY_KB), new TextMessage("часть 2", KB))),
                        List.of(5), new MenuTracking.TrackSent()),
                // TP-15б: серия сообщений без клавиатуры
                Arguments.of("TP-15b text messages without keyboard", 5, false,
                        new TextMessages(List.of(new TextMessage("часть 1", EMPTY_KB), new TextMessage("часть 2",
                                EMPTY_KB))),
                        List.of(), new MenuTracking.Keep()),
                // TP-16а: удаление отслеживаемого сообщения
                Arguments.of("TP-16a delete tracked message", 5, false,
                        new ActionResult.DeleteMessage(5),
                        List.of(), new MenuTracking.Clear()),
                // TP-16б: удаление другого сообщения
                Arguments.of("TP-16b delete other message", 5, false,
                        new ActionResult.DeleteMessage(9),
                        List.of(), new MenuTracking.Keep()),
                // TP-17а: активного меню нет, замена без cleanup
                Arguments.of("TP-17a no tracked menu replacement", null, true,
                        new ActionResult.TextResponse("Новый экран"),
                        List.of(), new MenuTracking.TrackSent()),
                // TP-17б: активного меню нет, cleanup «Назад» работает
                Arguments.of("TP-17b no tracked menu with cleanup", null, true,
                        new ActionResult.TextWithInlineKeyboard("Новый экран", KB, 7),
                        List.of(7), new MenuTracking.TrackSent()),
                // TP-18: пустая inline-разметка в том же состоянии — информационный ответ
                Arguments.of("TP-18 empty inline markup", 5, false,
                        new ActionResult.TextWithInlineKeyboard("Без кнопок", EMPTY_KB),
                        List.of(), new MenuTracking.Keep()),
                // TP-19: обучающий ролик (#113) — новое сообщение без клавиатуры, меню сохраняется
                Arguments.of("TP-19 learning video same state", 5, false,
                        new ActionResult.SendVideo("file-id", "🎬 Ролик"),
                        List.of(), new MenuTracking.Keep()),
                // TP-19б: обучающий ролик при смене состояния — замена экрана
                Arguments.of("TP-19b learning video state changed", 5, true,
                        new ActionResult.SendVideo("file-id", "🎬 Ролик"),
                        List.of(5), new MenuTracking.TrackSent()));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("decisionTable")
    void planShouldFollowDecisionTable(String name, Integer trackedId, boolean stateChanged, ActionResult result,
            List<Integer> expectedDeletes, MenuTracking expectedTracking) {
        var plan = InlineMenuPolicy.plan(trackedId, stateChanged, result);

        assertThat(plan.deleteBeforeDelivery()).containsExactlyElementsOf(expectedDeletes);
        assertThat(plan.tracking()).isEqualTo(expectedTracking);
    }

    @Test
    void hasInlineButtonsShouldDetectAtLeastOneButton() {
        assertThat(InlineMenuPolicy.hasInlineButtons(List.of())).isFalse();
        assertThat(InlineMenuPolicy.hasInlineButtons(List.of(List.of()))).isFalse();
        assertThat(InlineMenuPolicy.hasInlineButtons(KB)).isTrue();
    }

    @Test
    void planShouldNeverContainNullOrDuplicatesAndKeepCleanupFirst() {
        var results = List.<ActionResult>of(
                new ActionResult.TextResponse("t", 5),
                new ActionResult.TextResponse("t", 7),
                new ActionResult.TextWithInlineKeyboard("t", KB, 5),
                new ActionResult.TextWithInlineKeyboard("t", KB, 7),
                new ActionResult.TextWithReplyKeyboard("t", REPLY_KB, 5),
                new ActionResult.EditMessageText(5, "t", KB),
                new ActionResult.EditMessageText(9, "t", KB),
                new ActionResult.SendDocument("d.pdf", PDF, null),
                new SendDocuments(List.of(), "t", KB),
                new ActionResult.SendVideo("file-id", "🎬 Ролик"),
                new TextMessages(List.of(new TextMessage("p", KB))),
                new ActionResult.DeleteMessage(5));
        var trackedIds = java.util.Arrays.asList(null, 5, 9);

        for (var tracked : trackedIds) {
            for (var stateChanged : List.of(false, true)) {
                for (var result : results) {
                    var plan = InlineMenuPolicy.plan(tracked, stateChanged, result);
                    assertThat(plan.deleteBeforeDelivery()).doesNotContainNull();
                    assertThat(plan.deleteBeforeDelivery()).doesNotHaveDuplicates();
                    if (plan.deleteBeforeDelivery().size() == 2) {
                        assertThat(plan.deleteBeforeDelivery().get(0)).isNotEqualTo(plan.deleteBeforeDelivery().get(1));
                    }
                }
            }
        }
    }

    @Test
    void planShouldPutCleanupBeforeTracked() {
        var plan = InlineMenuPolicy.plan(5, true, new ActionResult.TextWithInlineKeyboard("t", KB, 7));

        assertThat(plan.deleteBeforeDelivery()).containsExactly(7, 5);
    }
}
