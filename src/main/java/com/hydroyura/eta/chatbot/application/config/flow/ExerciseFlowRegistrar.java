package com.hydroyura.eta.chatbot.application.config.flow;

import com.hydroyura.eta.chatbot.application.config.properties.ChatbotExerciseGenerationProperties;
import com.hydroyura.eta.chatbot.application.statemachine.StateMachine;
import com.hydroyura.eta.chatbot.application.statemachine.TransitionRegistrar;
import com.hydroyura.eta.chatbot.application.statemachine.transition.ChatTeacherResolver;
import com.hydroyura.eta.chatbot.application.statemachine.transition.ExerciseRemarkSupport;
import com.hydroyura.eta.chatbot.application.statemachine.transition.ExerciseSetupGuard;
import com.hydroyura.eta.chatbot.application.statemachine.transition.LlmRateLimitSupport;
import com.hydroyura.eta.chatbot.application.statemachine.transition.StudentOptionsSupport;
import com.hydroyura.eta.chatbot.application.statemachine.transition.awaitingcustomtopic.InputAwaitingCustomTopicTransition;
import com.hydroyura.eta.chatbot.application.statemachine.transition.awaitingexercisethematictopic.InputAwaitingExerciseThematicTopicTransition;
import com.hydroyura.eta.chatbot.application.statemachine.transition.awaitingexercisethematictopic.SkipCbAwaitingExerciseThematicTopicTransition;
import com.hydroyura.eta.chatbot.application.statemachine.transition.awaitingexercisetopic.InputAwaitingExerciseTopicTransition;
import com.hydroyura.eta.chatbot.application.statemachine.transition.awaitingexercisetopic.TopicCbAwaitingExerciseTopicTransition;
import com.hydroyura.eta.chatbot.application.statemachine.transition.awaitingexercisetopic.TopicFlowSupport;
import com.hydroyura.eta.chatbot.application.statemachine.transition.awaitingexercisetopic.TopicNavCbAwaitingExerciseTopicTransition;
import com.hydroyura.eta.chatbot.application.statemachine.transition.awaitingexercisetopic.TopicPageCbAwaitingExerciseTopicTransition;
import com.hydroyura.eta.chatbot.application.statemachine.transition.awaitingexercisetopic.TopicSearchCbAwaitingExerciseTopicTransition;
import com.hydroyura.eta.chatbot.application.statemachine.transition.awaitingexercisetopic.TopicSelfCbAwaitingExerciseTopicTransition;
import com.hydroyura.eta.chatbot.application.statemachine.transition.awaitingexercisetopicconfirm.TopicCatalogCbAwaitingExerciseTopicConfirmTransition;
import com.hydroyura.eta.chatbot.application.statemachine.transition.awaitingexercisetopicconfirm.TopicConfirmCbAwaitingExerciseTopicConfirmTransition;
import com.hydroyura.eta.chatbot.application.statemachine.transition.awaitingexercisetype.ExerciseCbAwaitingExerciseTypeTransition;
import com.hydroyura.eta.chatbot.application.statemachine.transition.awaitingexercisewordselection.AlertBackCbAwaitingExerciseWordSelectionTransition;
import com.hydroyura.eta.chatbot.application.statemachine.transition.awaitingexercisewordselection.ExerciseWordSelectionSupport;
import com.hydroyura.eta.chatbot.application.statemachine.transition.awaitingexercisewordselection.FilterCbAwaitingExerciseWordSelectionTransition;
import com.hydroyura.eta.chatbot.application.statemachine.transition.awaitingexercisewordselection.GenerateCbAwaitingExerciseWordSelectionTransition;
import com.hydroyura.eta.chatbot.application.statemachine.transition.awaitingexercisewordselection.PageCbAwaitingExerciseWordSelectionTransition;
import com.hydroyura.eta.chatbot.application.statemachine.transition.awaitingexercisewordselection.SelectionBackCbAwaitingExerciseWordSelectionTransition;
import com.hydroyura.eta.chatbot.application.statemachine.transition.awaitingexercisewordselection.WordToggleCbAwaitingExerciseWordSelectionTransition;
import com.hydroyura.eta.chatbot.application.statemachine.transition.awaitingexerciseremark.InputAwaitingExerciseRemarkTransition;
import com.hydroyura.eta.chatbot.application.statemachine.transition.exercisereview.ApproveCbExerciseReviewTransition;
import com.hydroyura.eta.chatbot.application.statemachine.transition.exercisereview.ExerciseReviewCbExerciseReviewTransition;
import com.hydroyura.eta.chatbot.application.statemachine.transition.exercisereview.RateCbExerciseReviewTransition;
import com.hydroyura.eta.chatbot.application.statemachine.transition.exercisereview.RemarkCbExerciseReviewTransition;
import com.hydroyura.eta.chatbot.application.statemachine.transition.Transition;
import com.hydroyura.eta.chatbot.domain.action.Action;
import com.hydroyura.eta.chatbot.view.Callbacks;
import com.hydroyura.eta.exercise.api.exercise.FeedbackRating;
import com.hydroyura.eta.exercise.api.exercise.FindExercise;
import com.hydroyura.eta.exercise.api.exercise.RateExercise;
import com.hydroyura.eta.exercise.api.exercise.GenerateExercise;
import com.hydroyura.eta.exercise.api.exercise.TopicAccess;
import com.hydroyura.eta.exercise.api.exercise.ValidateCustomTopic;
import com.hydroyura.eta.exercise.api.interactive.PublishInteractiveExercise;
import com.hydroyura.eta.generator.api.document.GenerateExercisePdf;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import static com.hydroyura.eta.chatbot.domain.chat.ChatState.AWAITING_CUSTOM_TOPIC;
import static com.hydroyura.eta.chatbot.domain.chat.ChatState.AWAITING_EXERCISE_REMARK;
import static com.hydroyura.eta.chatbot.domain.chat.ChatState.AWAITING_EXERCISE_THEMATIC_TOPIC;
import static com.hydroyura.eta.chatbot.domain.chat.ChatState.AWAITING_EXERCISE_TOPIC;
import static com.hydroyura.eta.chatbot.domain.chat.ChatState.AWAITING_EXERCISE_TOPIC_CONFIRM;
import static com.hydroyura.eta.chatbot.domain.chat.ChatState.AWAITING_EXERCISE_TYPE;
import static com.hydroyura.eta.chatbot.domain.chat.ChatState.AWAITING_EXERCISE_WORD_SELECTION;
import static com.hydroyura.eta.chatbot.domain.chat.ChatState.EXERCISE_REVIEW;
import static com.hydroyura.eta.chatbot.view.Messages.EXERCISE_FEEDBACK_SAVED_BAD;
import static com.hydroyura.eta.chatbot.view.Messages.EXERCISE_FEEDBACK_SAVED_GOOD;

@Component
@RequiredArgsConstructor
public class ExerciseFlowRegistrar implements TransitionRegistrar {

    private final TopicFlowSupport topicFlowSupport;

    private final ValidateCustomTopic validateCustomTopic;

    private final ExerciseWordSelectionSupport exerciseWordSelectionSupport;

    private final GenerateExercise generateExercise;

    private final FindExercise findExercise;

    private final PublishInteractiveExercise publishInteractiveExercise;

    private final GenerateExercisePdf generateExercisePdf;

    private final ChatbotExerciseGenerationProperties chatbotExerciseGenerationProperties;

    private final LlmRateLimitSupport rateLimitSupport;

    private final StudentOptionsSupport studentOptionsSupport;

    private final TopicAccess topicAccess;

    private final ChatTeacherResolver teacherResolver;

    private final RateExercise rateExercise;

    @Override
    public void register(StateMachine stateMachine) {
        stateMachine.onCallback(AWAITING_EXERCISE_TYPE, Callbacks.EXERCISE,
                new ExerciseCbAwaitingExerciseTypeTransition(topicFlowSupport));
        stateMachine.onInput(AWAITING_EXERCISE_TOPIC, guardSetup(new InputAwaitingExerciseTopicTransition(
                topicFlowSupport)));
        stateMachine.onCallback(AWAITING_EXERCISE_TOPIC, Callbacks.TOPIC_NAV,
                guardSetup(new TopicNavCbAwaitingExerciseTopicTransition(topicFlowSupport)));
        stateMachine.onCallback(AWAITING_EXERCISE_TOPIC, Callbacks.TOPIC,
                guardSetup(new TopicCbAwaitingExerciseTopicTransition(topicFlowSupport)));
        stateMachine.onCallback(AWAITING_EXERCISE_TOPIC, Callbacks.TOPIC_SEARCH,
                guardSetup(new TopicSearchCbAwaitingExerciseTopicTransition(topicFlowSupport)));
        stateMachine.onCallback(AWAITING_EXERCISE_TOPIC, Callbacks.TOPIC_SELF,
                guardSetup(new TopicSelfCbAwaitingExerciseTopicTransition(topicFlowSupport)));
        stateMachine.onCallback(AWAITING_EXERCISE_TOPIC, Callbacks.TOPIC_PAGE,
                guardSetup(new TopicPageCbAwaitingExerciseTopicTransition(topicFlowSupport)));

        var topicConfirmTransition = guardSetup(new TopicConfirmCbAwaitingExerciseTopicConfirmTransition(
                topicFlowSupport));
        stateMachine.onInput(AWAITING_CUSTOM_TOPIC,
                guardSetup(new InputAwaitingCustomTopicTransition(validateCustomTopic, topicFlowSupport,
                        rateLimitSupport)));
        stateMachine.onCallback(AWAITING_CUSTOM_TOPIC, Callbacks.TOPIC_CONFIRM, topicConfirmTransition);
        stateMachine.onCallback(AWAITING_EXERCISE_TOPIC_CONFIRM, Callbacks.TOPIC_CONFIRM, topicConfirmTransition);
        stateMachine.onCallback(AWAITING_EXERCISE_TOPIC_CONFIRM, Callbacks.TOPIC_CATALOG,
                guardSetup(new TopicCatalogCbAwaitingExerciseTopicConfirmTransition(topicFlowSupport)));

        stateMachine.onInput(AWAITING_EXERCISE_THEMATIC_TOPIC,
                guardSetup(new InputAwaitingExerciseThematicTopicTransition(topicFlowSupport)));
        stateMachine.onCallback(AWAITING_EXERCISE_THEMATIC_TOPIC, Callbacks.TOPIC_SKIP,
                guardSetup(new SkipCbAwaitingExerciseThematicTopicTransition(topicFlowSupport)));

        stateMachine.onCallback(AWAITING_EXERCISE_WORD_SELECTION, Callbacks.EXERCISE_WORD,
                guardSetup(new WordToggleCbAwaitingExerciseWordSelectionTransition(exerciseWordSelectionSupport)));
        stateMachine.onCallback(AWAITING_EXERCISE_WORD_SELECTION, Callbacks.EXERCISE_WORD_FILTER,
                guardSetup(new FilterCbAwaitingExerciseWordSelectionTransition(exerciseWordSelectionSupport)));
        stateMachine.onCallback(AWAITING_EXERCISE_WORD_SELECTION, Callbacks.EXERCISE_WORD_PAGE,
                guardSetup(new PageCbAwaitingExerciseWordSelectionTransition(exerciseWordSelectionSupport)));
        stateMachine.onCallback(AWAITING_EXERCISE_WORD_SELECTION, Callbacks.EXERCISE_WORD_DONE,
                new GenerateCbAwaitingExerciseWordSelectionTransition(true, exerciseWordSelectionSupport,
                        generateExercise, chatbotExerciseGenerationProperties, rateLimitSupport,
                        studentOptionsSupport, topicAccess, teacherResolver));
        stateMachine.onCallback(AWAITING_EXERCISE_WORD_SELECTION, Callbacks.EXERCISE_WORD_CONTINUE,
                new GenerateCbAwaitingExerciseWordSelectionTransition(false, exerciseWordSelectionSupport,
                        generateExercise, chatbotExerciseGenerationProperties, rateLimitSupport,
                        studentOptionsSupport, topicAccess, teacherResolver));
        stateMachine.onCallback(AWAITING_EXERCISE_WORD_SELECTION, Callbacks.EXERCISE_WORD_ALERT_BACK,
                guardSetup(new AlertBackCbAwaitingExerciseWordSelectionTransition(exerciseWordSelectionSupport)));
        stateMachine.onCallback(AWAITING_EXERCISE_WORD_SELECTION, Callbacks.EXERCISE_WORD_SELECTION_BACK,
                new SelectionBackCbAwaitingExerciseWordSelectionTransition(studentOptionsSupport));

        var remarkSupport = new ExerciseRemarkSupport(findExercise, studentOptionsSupport);
        var exerciseReview = new ExerciseReviewCbExerciseReviewTransition(
                new ApproveCbExerciseReviewTransition(publishInteractiveExercise, exerciseWordSelectionSupport,
                        findExercise, generateExercisePdf, studentOptionsSupport),
                new RemarkCbExerciseReviewTransition(remarkSupport),
                new RateCbExerciseReviewTransition(FeedbackRating.GOOD, rateExercise, teacherResolver,
                        EXERCISE_FEEDBACK_SAVED_GOOD),
                new RateCbExerciseReviewTransition(FeedbackRating.BAD, rateExercise, teacherResolver,
                        EXERCISE_FEEDBACK_SAVED_BAD));
        stateMachine.onCallback(EXERCISE_REVIEW, Callbacks.EXERCISE_REVIEW, exerciseReview);
        stateMachine.onInput(AWAITING_EXERCISE_REMARK,
                new InputAwaitingExerciseRemarkTransition(generateExercise, exerciseWordSelectionSupport,
                        remarkSupport, chatbotExerciseGenerationProperties, rateLimitSupport, studentOptionsSupport,
                        topicAccess, teacherResolver));
    }

    private static <T extends Action> Transition<T> guardSetup(Transition<T> transition) {
        return (chat, action) -> ExerciseSetupGuard.reject(chat).orElseGet(() -> transition.transit(chat, action));
    }
}
