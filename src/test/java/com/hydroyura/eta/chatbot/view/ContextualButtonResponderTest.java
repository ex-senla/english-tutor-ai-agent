package com.hydroyura.eta.chatbot.view;

import com.hydroyura.eta.chatbot.domain.action.Action;
import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.chat.ChatState;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit-тесты контекстного ответа на неактуальную кнопку (issue #151, design D5).
 */
class ContextualButtonResponderTest {

    private static final String EXPECTED_TEXT =
            "ℹ️ Эта кнопка неактуальна на текущем экране\n\nОтправьте /start, чтобы вернуться в главное меню.";

    private final ContextualButtonResponder responder = new ContextualButtonResponder();

    @Test
    void registrationStatesShouldReturnEmptyForCallbackAndButton() {
        var callback = Action.callback("pos:noun", 1);
        var button = new Action.Button(Buttons.FINISH_LESSON);

        for (var state : new ChatState[]{ChatState.INITIAL,
                ChatState.AWAITING_REGISTRATION_NAME}) {
            assertThat(responder.respond(state, callback)).as("callback in %s", state).isEmpty();
            assertThat(responder.respond(state, button)).as("button in %s", state).isEmpty();
        }
    }

    @Test
    void nullStateIrrelevantActionTypesAndNullActionShouldReturnEmpty() {
        var callback = Action.callback("pos:noun", 1);

        assertThat(responder.respond(null, callback)).isEmpty();
        assertThat(responder.respond(ChatState.STUDENT_OPTIONS, new Action.Command("/find"))).isEmpty();
        assertThat(responder.respond(ChatState.STUDENT_OPTIONS, new Action.Input("x"))).isEmpty();
        assertThat(responder.respond(ChatState.STUDENT_OPTIONS, null)).isEmpty();
    }

    @Test
    void callbackAndButtonShouldReturnInformationalTextResponseWithoutCleanup() {
        var callbackResult = responder.respond(ChatState.STUDENT_OPTIONS, Action.callback("pos:noun", 1));
        var buttonResult = responder.respond(ChatState.AWAITING_POS, new Action.Button(Buttons.ACCOUNT));

        assertThat(callbackResult).contains(new ActionResult.TextResponse(EXPECTED_TEXT));
        assertThat(buttonResult).contains(new ActionResult.TextResponse(EXPECTED_TEXT));
        assertThat(callbackResult.orElseThrow()).isInstanceOf(ActionResult.TextResponse.class);
        assertThat(((ActionResult.TextResponse) callbackResult.orElseThrow()).cleanupMessageId()).isNull();
    }

    @Test
    void textShouldContainStartHintAndDifferFromAllDefaults() {
        var response = (ActionResult.TextResponse) responder
                .respond(ChatState.STUDENT_OPTIONS, Action.callback("pos:noun", 1))
                .orElseThrow();
        var buttonResponse = (ActionResult.TextResponse) responder
                .respond(ChatState.STUDENT_OPTIONS, new Action.Button(Buttons.NEW_STUDENT))
                .orElseThrow();

        assertThat(response.text())
                .isEqualTo(EXPECTED_TEXT)
                .contains("Отправьте /start")
                .isEqualTo(buttonResponse.text());

        var defaults = new DefaultResponsesConfig().defaultResponses();
        assertThat(defaults.values())
                .as("контекстный ответ не должен совпадать ни с одним default-ответом")
                .doesNotContain(new ActionResult.TextResponse(EXPECTED_TEXT));
        assertThat(defaults.entrySet())
                .allSatisfy(entry -> assertThat(textOf(entry.getValue()))
                        .as("default text for %s", entry.getKey())
                        .isNotEqualTo(EXPECTED_TEXT));
    }

    private static String textOf(ActionResult result) {
        return switch (result) {
            case ActionResult.TextResponse(var text, var cleanup) -> text;
            case ActionResult.TextWithInlineKeyboard(var text, var keyboard, var cleanup) -> text;
            case ActionResult.TextWithReplyKeyboard(var text, var keyboard, var cleanup) -> text;
            default -> null;
        };
    }

    @Test
    void responderShouldBeDeterministic() {
        var action = Action.callback("exreview:approve", 1);

        assertThat(responder.respond(ChatState.IN_LESSON, action))
                .isEqualTo(responder.respond(ChatState.IN_LESSON, action));
    }
}
