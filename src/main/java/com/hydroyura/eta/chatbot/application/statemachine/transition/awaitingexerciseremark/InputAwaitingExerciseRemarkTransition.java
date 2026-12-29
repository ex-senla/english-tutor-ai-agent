package com.hydroyura.eta.chatbot.application.statemachine.transition.awaitingexerciseremark;

import com.hydroyura.eta.chatbot.application.config.properties.ChatbotExerciseGenerationProperties;
import com.hydroyura.eta.chatbot.application.ratelimit.LlmRateGroup;
import com.hydroyura.eta.chatbot.application.statemachine.transition.ChatTeacherResolver;
import com.hydroyura.eta.chatbot.application.statemachine.transition.ExerciseRemarkSupport;
import com.hydroyura.eta.chatbot.application.statemachine.transition.ExerciseTopicAvailability;
import com.hydroyura.eta.chatbot.application.statemachine.transition.LlmRateLimitSupport;
import com.hydroyura.eta.chatbot.application.statemachine.transition.ReviewExerciseItemCount;
import com.hydroyura.eta.chatbot.application.statemachine.transition.StudentOptionsSupport;
import com.hydroyura.eta.chatbot.application.statemachine.transition.Transition;
import com.hydroyura.eta.chatbot.application.statemachine.transition.awaitingexercisewordselection.ExerciseWordSelectionSupport;
import com.hydroyura.eta.chatbot.domain.action.Action;
import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.chat.Chat;
import com.hydroyura.eta.chatbot.domain.chat.ChatState;
import com.hydroyura.eta.chatbot.view.exercise.ExerciseReviewView;
import com.hydroyura.eta.exercise.api.exercise.ExerciseGenerationException;
import com.hydroyura.eta.exercise.api.exercise.ExerciseTopic;
import com.hydroyura.eta.exercise.api.exercise.ExerciseType;
import com.hydroyura.eta.exercise.api.exercise.GenerateExercise;
import com.hydroyura.eta.exercise.api.exercise.GenerateExerciseCommand;
import com.hydroyura.eta.exercise.api.exercise.TopicAccess;
import com.hydroyura.eta.exercise.api.exercise.TopicAccessDeniedException;
import com.hydroyura.eta.exercise.api.exercise.TopicUnavailableException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.EXERCISE_ID;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.EXERCISE_TOPIC;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.EXERCISE_THEMATIC_TOPIC;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.EXERCISE_TYPE;
import static com.hydroyura.eta.chatbot.view.Messages.LLM_RATE_LIMIT_EXCEEDED;

/**
 * Ввод замечания в ревью: запускает полную регенерацию с замечанием и показывает новую версию
 * на ревью. При ошибке регенерации сохраняет ревью предыдущей версии (id в контексте не
 * перезаписывается) и показывает сообщение об ошибке.
 */
@RequiredArgsConstructor
@Slf4j
public class InputAwaitingExerciseRemarkTransition implements Transition<Action.Input> {

    private final GenerateExercise generateExercise;

    private final ExerciseWordSelectionSupport support;

    private final ExerciseRemarkSupport remarkSupport;

    private final ChatbotExerciseGenerationProperties properties;

    private final LlmRateLimitSupport rateLimitSupport;

    private final StudentOptionsSupport studentOptionsSupport;

    private final TopicAccess topicAccess;

    private final ChatTeacherResolver teacherResolver;

    @Override
    public ActionResult transit(Chat chat, Action.Input input) {
        var unavailable = remarkSupport.rejectUnavailable(chat);
        if (unavailable.isPresent()) {
            return unavailable.get();
        }
        var topic = chat.get(EXERCISE_TOPIC, ExerciseTopic.class);
        var teacherId = teacherResolver.teacherId(chat.getId().chatId());
        // Доступность темы → тариф: до списания квоты GENERATE (design D21).
        var rejection = ExerciseTopicAvailability.reject(topicAccess, teacherId, topic, chat,
                studentOptionsSupport);
        if (rejection.isPresent()) {
            return rejection.get();
        }
        if (!rateLimitSupport.allowed(chat.getId().chatId(), LlmRateGroup.GENERATE)) {
            return remarkSupport.previousReviewWithMessage(chat, LLM_RATE_LIMIT_EXCEEDED);
        }

        var thematicTopic = chat.get(EXERCISE_THEMATIC_TOPIC, String.class);
        var exerciseType = chat.get(EXERCISE_TYPE, ExerciseType.class);
        var dictionaryId = support.dictionaryId(chat);
        var cefrLevel = support.cefrLevel(chat);
        var wordIds = support.selectedWordIds(chat);
        var remark = input.text() == null ? "" : input.text().trim();

        try {
            var exercise = generateExercise.execute(new GenerateExerciseCommand(teacherId, exerciseType, topic,
                    thematicTopic, dictionaryId, cefrLevel.code(), wordIds, remark,
                    ReviewExerciseItemCount.forCommand(topic, wordIds)));

            chat.put(EXERCISE_ID, exercise.id());
            chat.updateState(ChatState.EXERCISE_REVIEW);
            return ExerciseReviewView.review(exercise);
        } catch (TopicUnavailableException e) {
            log.warn("Exercise regeneration rejected, topic is unavailable: {}", e.getMessage());
            return ExerciseTopicAvailability.rejectUnavailable(chat, studentOptionsSupport);
        } catch (TopicAccessDeniedException e) {
            log.warn("Exercise regeneration rejected, topic requires {} access", e.requiredTier());
            return ExerciseTopicAvailability.rejectPremiumRequired(chat, studentOptionsSupport);
        } catch (ExerciseGenerationException e) {
            log.warn("Exercise regeneration failed: {}", e.getMessage());
            return remarkSupport.previousReviewWithMessage(chat, properties.getErrorMessage());
        }
    }
}
