package com.hydroyura.eta.chatbot.application.statemachine.transition.awaitingexercisewordselection;

import com.hydroyura.eta.chatbot.application.config.properties.ChatbotExerciseGenerationProperties;
import com.hydroyura.eta.chatbot.application.ratelimit.LlmRateGroup;
import com.hydroyura.eta.chatbot.application.statemachine.transition.ChatTeacherResolver;
import com.hydroyura.eta.chatbot.application.statemachine.transition.ExerciseSetupGuard;
import com.hydroyura.eta.chatbot.application.statemachine.transition.ExerciseTopicAvailability;
import com.hydroyura.eta.chatbot.application.statemachine.transition.LlmRateLimitSupport;
import com.hydroyura.eta.chatbot.application.statemachine.transition.StudentOptionsSupport;
import com.hydroyura.eta.chatbot.application.statemachine.transition.StudentSupport;
import com.hydroyura.eta.chatbot.application.statemachine.transition.Transition;
import com.hydroyura.eta.chatbot.domain.action.Action;
import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.chat.Chat;
import com.hydroyura.eta.chatbot.domain.chat.ChatState;
import com.hydroyura.eta.chatbot.view.exercise.ExerciseReviewView;
import com.hydroyura.eta.chatbot.view.exercise.ExerciseView;
import com.hydroyura.eta.chatbot.view.exercise.ExerciseWordSelectionView;
import com.hydroyura.eta.dictionary.api.word.WordInfoId;
import com.hydroyura.eta.exercise.api.exercise.ExerciseDto;
import com.hydroyura.eta.exercise.api.exercise.ExerciseGenerationException;
import com.hydroyura.eta.exercise.api.exercise.ExerciseTopic;
import com.hydroyura.eta.exercise.api.exercise.ExerciseType;
import com.hydroyura.eta.exercise.api.exercise.GenerateExercise;
import com.hydroyura.eta.exercise.api.exercise.GenerateExerciseCommand;
import com.hydroyura.eta.exercise.api.exercise.InsufficientMatchingPairsException;
import com.hydroyura.eta.exercise.api.exercise.TopicAccess;
import com.hydroyura.eta.exercise.api.exercise.TopicAccessDeniedException;
import com.hydroyura.eta.exercise.api.exercise.TopicUnavailableException;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.EXERCISE_FLOW_KEYS;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.EXERCISE_ID;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.EXERCISE_TOPIC;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.EXERCISE_THEMATIC_TOPIC;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.EXERCISE_TYPE;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.WORD_SELECTION_KEYS;
import static com.hydroyura.eta.chatbot.view.Messages.LLM_RATE_LIMIT_EXCEEDED;
import static com.hydroyura.eta.chatbot.view.Messages.MATCHING_NOT_ENOUGH_PAIRS;
import static com.hydroyura.eta.chatbot.view.Messages.MATCHING_WORDS_REQUIRED;

@RequiredArgsConstructor
@Slf4j
public class GenerateCbAwaitingExerciseWordSelectionTransition implements Transition<Action.Callback> {

    private final boolean withWords;

    private final ExerciseWordSelectionSupport support;

    private final GenerateExercise generateExercise;

    private final ChatbotExerciseGenerationProperties properties;

    private final LlmRateLimitSupport rateLimitSupport;

    private final StudentOptionsSupport studentOptionsSupport;

    private final TopicAccess topicAccess;

    private final ChatTeacherResolver teacherResolver;

    @Override
    public ActionResult transit(Chat chat, Action.Callback callback) {
        var rejection = ExerciseSetupGuard.reject(chat);
        if (rejection.isPresent()) {
            return rejection.get();
        }
        var exerciseType = chat.get(EXERCISE_TYPE, ExerciseType.class);
        if (exerciseType == null) {
            chat.updateState(ChatState.AWAITING_EXERCISE_TYPE);
            return ExerciseView.exerciseTypeEdit(callback.messageId());
        }
        var selected = support.selectedWordIds(chat);
        if (!exerciseType.usesLlm() && (!withWords || selected.isEmpty())) {
            return support.renderWithNotice(chat, callback.messageId(), MATCHING_WORDS_REQUIRED);
        }
        if (withWords && selected.isEmpty()) {
            return ExerciseWordSelectionView.warning(callback.messageId());
        }

        return generate(chat, exerciseType, withWords ? selected : Set.of(), callback.messageId());
    }

    private ActionResult generate(Chat chat, ExerciseType exerciseType, Set<WordInfoId> wordIds, int messageId) {
        var topic = chat.get(EXERCISE_TOPIC, ExerciseTopic.class);
        var teacherId = teacherResolver.teacherId(chat.getId().chatId());
        // Доступность темы → тариф: до списания квоты GENERATE (design D21).
        var rejection = ExerciseTopicAvailability.reject(topicAccess, teacherId, topic, chat,
                studentOptionsSupport);
        if (rejection.isPresent()) {
            return rejection.get();
        }
        // Детерминированный тип (matching) не расходует LLM-квоту GENERATE (issue #103, design D10).
        if (exerciseType.usesLlm()
                && !rateLimitSupport.allowed(chat.getId().chatId(), LlmRateGroup.GENERATE)) {
            reset(chat);
            return new ActionResult.TextWithInlineKeyboard(LLM_RATE_LIMIT_EXCEEDED,
                    studentOptionsSupport.keyboard(chat));
        }

        var thematicTopic = chat.get(EXERCISE_THEMATIC_TOPIC, String.class);

        var studentId = StudentSupport.selectedStudentId(chat);
        var dictionaryId = support.dictionaryId(chat);
        var cefrLevel = support.cefrLevel(chat);

        try {
            ExerciseDto exercise = generateExercise.execute(new GenerateExerciseCommand(teacherId, exerciseType, topic,
                    thematicTopic, dictionaryId, cefrLevel.code(), wordIds));

            chat.put(EXERCISE_ID, exercise.id());
            chat.updateState(ChatState.EXERCISE_REVIEW);
            return ExerciseReviewView.review(exercise);
        } catch (TopicUnavailableException e) {
            log.warn("Exercise generation rejected, topic is unavailable: {}", e.getMessage());
            return ExerciseTopicAvailability.rejectUnavailable(chat, studentOptionsSupport);
        } catch (TopicAccessDeniedException e) {
            log.warn("Exercise generation rejected, topic requires {} access", e.requiredTier());
            return ExerciseTopicAvailability.rejectPremiumRequired(chat, studentOptionsSupport);
        } catch (InsufficientMatchingPairsException e) {
            // Перехват строго до общего ExerciseGenerationException (F7): выбор слов и контекст
            // сохраняются, сброса в STUDENT_OPTIONS нет.
            log.info("Matching generation rejected, not enough pairs: {}/{}", e.availablePairs(),
                    e.requiredPairs());
            return support.renderWithNotice(chat, messageId,
                    MATCHING_NOT_ENOUGH_PAIRS.formatted(e.availablePairs(), e.requiredPairs()));
        } catch (ExerciseGenerationException e) {
            log.warn("Exercise generation failed: {}", e.getMessage());
            reset(chat);
            return new ActionResult.TextWithInlineKeyboard(properties.getErrorMessage(),
                    studentOptionsSupport.keyboard(chat));
        }
    }

    private void reset(Chat chat) {
        chat.removeAll(EXERCISE_FLOW_KEYS);
        chat.removeAll(WORD_SELECTION_KEYS);
        chat.updateState(ChatState.STUDENT_OPTIONS);
    }
}
