package com.hydroyura.eta.chatbot.application.statemachine;

import com.hydroyura.eta.chatbot.application.statemachine.handler.Handler;
import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.chat.Chat;
import com.hydroyura.eta.chatbot.domain.chat.ChatId;
import com.hydroyura.eta.chatbot.domain.chat.ChatState;
import java.util.Map;
import org.junit.jupiter.api.Test;

import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.SELECTED_STUDENT_NAME;
import static org.assertj.core.api.Assertions.assertThat;

class StateMachineRenderTest {

    @Test
    void shouldRenderDefaultViewWithoutMutatingChat() {
        var stateMachine = new StateMachine(Map.of(ChatState.ACTIVE, handler(ChatState.ACTIVE, "default-view")));

        var chat = Chat.ofDefaults(new ChatId(1L));
        chat.updateState(ChatState.ACTIVE);
        chat.put(SELECTED_STUDENT_NAME, "v");

        var result = stateMachine.render(chat);

        assertThat(result).isEqualTo(new ActionResult.TextResponse("default-view"));
        assertThat(chat.getState()).isEqualTo(ChatState.ACTIVE);
        assertThat(chat.contextView()).containsEntry(SELECTED_STUDENT_NAME.getValue(), "v");
    }

    private Handler handler(ChatState state, String text) {
        return new Handler() {

            @Override
            public ActionResult handle(Chat chat) {
                return new ActionResult.TextResponse(text);
            }

            @Override
            public ChatState getChatState() {
                return state;
            }
        };
    }
}
