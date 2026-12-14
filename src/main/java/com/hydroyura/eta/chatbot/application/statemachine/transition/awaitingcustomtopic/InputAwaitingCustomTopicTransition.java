package com.hydroyura.eta.chatbot.application.statemachine.transition.awaitingcustomtopic;

import com.hydroyura.eta.chatbot.application.ratelimit.LlmRateGroup;
import com.hydroyura.eta.chatbot.application.statemachine.transition.LlmRateLimitSupport;
import com.hydroyura.eta.chatbot.application.statemachine.transition.Transition;
import com.hydroyura.eta.chatbot.application.statemachine.transition.awaitingexercisetopic.TopicFlowSupport;
import com.hydroyura.eta.chatbot.domain.action.Action;
import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.chat.Chat;
import com.hydroyura.eta.chatbot.domain.chat.ChatState;
import com.hydroyura.eta.chatbot.view.exercise.TopicSelectionView;
import com.hydroyura.eta.exercise.api.exercise.CustomTopic;
import com.hydroyura.eta.exercise.api.exercise.TopicValidationResult;
import com.hydroyura.eta.exercise.api.exercise.ValidateCustomTopic;
import com.hydroyura.eta.exercise.api.exercise.ValidateCustomTopicCommand;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.TOPIC_CANONICAL_NAME;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.TOPIC_MATCHED_SLUG;
import static com.hydroyura.eta.chatbot.view.Messages.LLM_RATE_LIMIT_EXCEEDED;
import static com.hydroyura.eta.chatbot.view.Messages.TOPIC_EMPTY;
import static com.hydroyura.eta.chatbot.view.Messages.TOPIC_TOO_LONG;

/**
 * Ввод «Своей темы»: детерминированные пре-проверки → LLM-валидация → подтверждение / fail-open.
 */
@Slf4j
@RequiredArgsConstructor
public class InputAwaitingCustomTopicTransition implements Transition<Action.Input> {

    private final ValidateCustomTopic validateCustomTopic;

    private final TopicFlowSupport support;

    private final LlmRateLimitSupport rateLimitSupport;

    @Override
    public ActionResult transit(Chat chat, Action.Input input) {
        var raw = input.text() == null ? "" : input.text();
        var trimmed = raw.trim();

        if (trimmed.isEmpty()) {
            return TopicSelectionView.customPrompt(TOPIC_EMPTY);
        }
        if (trimmed.length() > TopicFlowSupport.MAX_TOPIC_LENGTH) {
            return TopicSelectionView.customPrompt(TOPIC_TOO_LONG);
        }
        if (!rateLimitSupport.allowed(chat, chat.getId().chatId(), LlmRateGroup.VALIDATE)) {
            return TopicSelectionView.customPrompt(LLM_RATE_LIMIT_EXCEEDED);
        }

        TopicValidationResult result;
        try {
            result = validateCustomTopic.validate(new ValidateCustomTopicCommand(trimmed));
        } catch (RuntimeException e) {
            log.warn("Custom topic validation threw, accepting input as-is (fail-open), chatId={}",
                    chat.getId().chatId(), e);
            return support.enterThematicTopicStep(chat, new CustomTopic(trimmed));
        }

        return onValidated(chat, result, trimmed);
    }

    private ActionResult onValidated(Chat chat, TopicValidationResult result, String trimmed) {
        if (!result.validated()) {
            return support.enterThematicTopicStep(chat, new CustomTopic(trimmed));
        }

        var canonicalName = result.canonicalName();
        if (!result.valid() || canonicalName == null || canonicalName.isBlank()) {
            chat.remove(TOPIC_CANONICAL_NAME);
            chat.remove(TOPIC_MATCHED_SLUG);
            return TopicSelectionView.invalid(result.reason() == null ? "" : result.reason());
        }

        var name = canonicalName.trim();
        var matchedSlug = result.matchedSlug() == null || result.matchedSlug().isBlank()
                ? null
                : result.matchedSlug();
        chat.put(TOPIC_CANONICAL_NAME, name);
        if (matchedSlug == null) {
            chat.remove(TOPIC_MATCHED_SLUG);
        } else {
            chat.put(TOPIC_MATCHED_SLUG, matchedSlug);
        }
        chat.updateState(ChatState.AWAITING_EXERCISE_TOPIC_CONFIRM);
        return TopicSelectionView.confirm(name, matchedSlug != null, matchedSlug);
    }
}
