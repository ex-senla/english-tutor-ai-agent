package com.hydroyura.eta.chatbot.application.statemachine.transition.studentreview;

import com.hydroyura.eta.chatbot.application.config.properties.ChatbotExerciseGenerationProperties;
import com.hydroyura.eta.chatbot.application.config.properties.ChatbotReviewProperties;
import com.hydroyura.eta.chatbot.application.ratelimit.LlmRateGroup;
import com.hydroyura.eta.chatbot.application.statemachine.transition.ChatTeacherResolver;
import com.hydroyura.eta.chatbot.application.statemachine.transition.ExerciseTopicAvailability;
import com.hydroyura.eta.chatbot.application.statemachine.transition.LlmRateLimitSupport;
import com.hydroyura.eta.chatbot.application.statemachine.transition.ReviewExerciseItemCount;
import com.hydroyura.eta.chatbot.application.statemachine.transition.StudentOptionsSupport;
import com.hydroyura.eta.chatbot.application.statemachine.transition.Transition;
import com.hydroyura.eta.chatbot.domain.action.Action;
import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.chat.Chat;
import com.hydroyura.eta.chatbot.domain.chat.ChatState;
import com.hydroyura.eta.chatbot.view.exercise.ExerciseReviewView;
import com.hydroyura.eta.chatbot.view.students.StudentReviewView;
import com.hydroyura.eta.dictionary.api.word.ReviewWordProjection;
import com.hydroyura.eta.exercise.api.exercise.ExerciseGenerationException;
import com.hydroyura.eta.exercise.api.exercise.ExerciseType;
import com.hydroyura.eta.exercise.api.exercise.GenerateExercise;
import com.hydroyura.eta.exercise.api.exercise.GenerateExerciseCommand;
import com.hydroyura.eta.exercise.api.exercise.ReviewTopic;
import com.hydroyura.eta.exercise.api.exercise.TopicAccessDeniedException;
import com.hydroyura.eta.exercise.api.exercise.TopicUnavailableException;
import java.util.LinkedHashSet;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.EXERCISE_FLOW_KEYS;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.EXERCISE_ID;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.EXERCISE_THEMATIC_TOPIC;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.EXERCISE_TOPIC;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.EXERCISE_TYPE;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.WORD_SELECTION;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.WORD_SELECTION_KEYS;
import static com.hydroyura.eta.chatbot.view.Messages.EXERCISE_TYPE_UNAVAILABLE;
import static com.hydroyura.eta.chatbot.view.Messages.LLM_RATE_LIMIT_EXCEEDED;

/**
 * «🎯 Повторить сейчас» (issue #102, design D11): свежее чтение due-слов → квота {@code GENERATE}
 * → контекст флоу «Повторение» (без темы) → генерация с {@code itemCount = 2 × dueCount} → ревью.
 * Пусто due-слов → остаёмся в {@code STUDENT_REVIEW} с пустым экраном без квоты и генерации.
 */
@RequiredArgsConstructor
@Slf4j
public class StartCbStudentReviewTransition implements Transition<Action.Callback> {

    private final StudentReviewSupport support;

    private final ChatTeacherResolver teacherResolver;

    private final LlmRateLimitSupport rateLimitSupport;

    private final GenerateExercise generateExercise;

    private final ChatbotExerciseGenerationProperties properties;

    private final ChatbotReviewProperties reviewProperties;

    private final StudentOptionsSupport studentOptionsSupport;

    @Override
    public ActionResult transit(Chat chat, Action.Callback callback) {
        var due = support.dueWords(chat);
        if (due.words().isEmpty()) {
            return StudentReviewView.empty(callback.messageId());
        }

        var reviewType = ExerciseType.reviewMode();
        if (!reviewType.isGenerationAllowed()) {
            reset(chat);
            return new ActionResult.TextWithInlineKeyboard(EXERCISE_TYPE_UNAVAILABLE,
                    studentOptionsSupport.keyboard(chat));
        }
        if (!rateLimitSupport.allowed(chat.getId().chatId(), LlmRateGroup.GENERATE)) {
            reset(chat);
            return new ActionResult.TextWithInlineKeyboard(LLM_RATE_LIMIT_EXCEEDED,
                    studentOptionsSupport.keyboard(chat));
        }

        var selected = due.words().stream()
                .limit(reviewProperties.getMaxWords())
                .map(ReviewWordProjection::id)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        var teacherId = teacherResolver.teacherId(chat.getId().chatId());
        var dictionaryId = support.dictionaryId(chat);
        var cefrLevel = support.cefrLevel(chat);

        chat.removeAll(EXERCISE_FLOW_KEYS);
        chat.removeAll(WORD_SELECTION_KEYS);
        chat.put(EXERCISE_TYPE, reviewType);
        chat.put(EXERCISE_TOPIC, ReviewTopic.INSTANCE);
        chat.remove(EXERCISE_THEMATIC_TOPIC);
        chat.putStringSet(WORD_SELECTION, selected.stream()
                .map(id -> id.value().toString())
                .collect(Collectors.toCollection(LinkedHashSet::new)));

        try {
            var exercise = generateExercise.execute(new GenerateExerciseCommand(teacherId,
                    reviewType, ReviewTopic.INSTANCE, null, dictionaryId, cefrLevel.code(),
                    selected, null, ReviewExerciseItemCount.forCommand(ReviewTopic.INSTANCE, selected)));

            chat.put(EXERCISE_ID, exercise.id());
            chat.updateState(ChatState.EXERCISE_REVIEW);
            return ExerciseReviewView.review(exercise);
        } catch (TopicUnavailableException e) {
            log.warn("Review exercise generation rejected, topic is unavailable: {}", e.getMessage());
            return ExerciseTopicAvailability.rejectUnavailable(chat, studentOptionsSupport);
        } catch (TopicAccessDeniedException e) {
            log.warn("Review exercise generation rejected, topic requires {} access", e.requiredTier());
            return ExerciseTopicAvailability.rejectPremiumRequired(chat, studentOptionsSupport);
        } catch (ExerciseGenerationException e) {
            log.warn("Review exercise generation failed: {}", e.getMessage());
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
