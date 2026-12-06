package com.hydroyura.eta.chatbot.application.statemachine.transition.awaitingexercisetopicconfirm;

import com.hydroyura.eta.chatbot.application.statemachine.transition.CallbackDispatcher;
import com.hydroyura.eta.chatbot.application.statemachine.transition.Transition;
import com.hydroyura.eta.chatbot.application.statemachine.transition.awaitingexercisetopic.TopicFlowSupport;
import com.hydroyura.eta.chatbot.domain.action.Action;
import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.chat.Chat;
import com.hydroyura.eta.chatbot.domain.chat.ChatState;
import com.hydroyura.eta.chatbot.view.Callbacks;
import com.hydroyura.eta.chatbot.view.exercise.TopicSelectionView;
import com.hydroyura.eta.exercise.api.exercise.CustomTopic;

import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.TOPIC_CANONICAL_NAME;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.TOPIC_MATCHED_SLUG;

/**
 * Кнопки подтверждения темы: «✓ Использовать» / «✍️ Ввести заново» / «🔙 Назад».
 * Регистрируется также в {@code AWAITING_CUSTOM_TOPIC} для кнопок невалидного ввода.
 */
public class TopicConfirmCbAwaitingExerciseTopicConfirmTransition implements Transition<Action.Callback> {

    private final TopicFlowSupport support;

    private final CallbackDispatcher dispatcher;

    public TopicConfirmCbAwaitingExerciseTopicConfirmTransition(TopicFlowSupport support) {
        this.support = support;
        this.dispatcher = CallbackDispatcher.builder()
                .exact(Callbacks.TOPIC_CONFIRM_USE, (chat, callback) -> use(chat))
                .exact(Callbacks.TOPIC_CONFIRM_REENTER, (chat, callback) -> reenter(chat, callback))
                .exact(Callbacks.TOPIC_CONFIRM_BACK, (chat, callback) -> back(chat, callback))
                .otherwise((chat, callback) -> back(chat, callback))
                .build();
    }

    @Override
    public ActionResult transit(Chat chat, Action.Callback callback) {
        return dispatcher.dispatch(chat, callback);
    }

    private ActionResult use(Chat chat) {
        var canonical = chat.get(TOPIC_CANONICAL_NAME, String.class);
        if (canonical == null || canonical.isBlank()) {
            chat.updateState(ChatState.AWAITING_CUSTOM_TOPIC);
            return TopicSelectionView.selfInputFresh();
        }
        chat.remove(TOPIC_CANONICAL_NAME);
        chat.remove(TOPIC_MATCHED_SLUG);
        return support.enterThematicTopicStep(chat, new CustomTopic(canonical));
    }

    private ActionResult reenter(Chat chat, Action.Callback callback) {
        chat.remove(TOPIC_CANONICAL_NAME);
        chat.remove(TOPIC_MATCHED_SLUG);
        chat.updateState(ChatState.AWAITING_CUSTOM_TOPIC);
        return TopicSelectionView.selfInput(callback.messageId());
    }

    private ActionResult back(Chat chat, Action.Callback callback) {
        chat.remove(TOPIC_CANONICAL_NAME);
        chat.remove(TOPIC_MATCHED_SLUG);
        return support.backToTopicSelection(chat, callback.messageId());
    }
}
