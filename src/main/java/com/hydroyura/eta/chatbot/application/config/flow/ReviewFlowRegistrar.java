package com.hydroyura.eta.chatbot.application.config.flow;

import com.hydroyura.eta.chatbot.application.config.properties.ChatbotExerciseGenerationProperties;
import com.hydroyura.eta.chatbot.application.config.properties.ChatbotReviewProperties;
import com.hydroyura.eta.chatbot.application.statemachine.StateMachine;
import com.hydroyura.eta.chatbot.application.statemachine.TransitionRegistrar;
import com.hydroyura.eta.chatbot.application.statemachine.transition.ChatTeacherResolver;
import com.hydroyura.eta.chatbot.application.statemachine.transition.LlmRateLimitSupport;
import com.hydroyura.eta.chatbot.application.statemachine.transition.StudentOptionsSupport;
import com.hydroyura.eta.chatbot.application.statemachine.transition.studentreview.BackCbStudentReviewTransition;
import com.hydroyura.eta.chatbot.application.statemachine.transition.studentreview.OpenCbStudentOptionsTransition;
import com.hydroyura.eta.chatbot.application.statemachine.transition.studentreview.PageCbStudentReviewTransition;
import com.hydroyura.eta.chatbot.application.statemachine.transition.studentreview.ReviewCbStudentReviewTransition;
import com.hydroyura.eta.chatbot.application.statemachine.transition.studentreview.StartCbStudentReviewTransition;
import com.hydroyura.eta.chatbot.application.statemachine.transition.studentreview.StudentReviewSupport;
import com.hydroyura.eta.chatbot.view.Callbacks;
import com.hydroyura.eta.exercise.api.exercise.GenerateExercise;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import static com.hydroyura.eta.chatbot.domain.chat.ChatState.STUDENT_OPTIONS;
import static com.hydroyura.eta.chatbot.domain.chat.ChatState.STUDENT_REVIEW;

/**
 * Регистрация переходов экрана «к повторению сегодня» (issue #102, design D10):
 * {@code STUDENT_OPTIONS} + {@code review} → открытие экрана (payload {@code open});
 * {@code STUDENT_REVIEW} + {@code review} → диспетчер {@code page}/{@code now}/{@code back}.
 */
@Component
@RequiredArgsConstructor
public class ReviewFlowRegistrar implements TransitionRegistrar {

    private final StudentReviewSupport studentReviewSupport;

    private final ChatTeacherResolver teacherResolver;

    private final LlmRateLimitSupport rateLimitSupport;

    private final GenerateExercise generateExercise;

    private final ChatbotExerciseGenerationProperties chatbotExerciseGenerationProperties;

    private final ChatbotReviewProperties chatbotReviewProperties;

    private final StudentOptionsSupport studentOptionsSupport;

    @Override
    public void register(StateMachine stateMachine) {
        stateMachine.onCallback(STUDENT_OPTIONS, Callbacks.REVIEW,
                new OpenCbStudentOptionsTransition(studentReviewSupport));

        var page = new PageCbStudentReviewTransition(studentReviewSupport);
        var back = new BackCbStudentReviewTransition(studentOptionsSupport);
        var start = new StartCbStudentReviewTransition(studentReviewSupport, teacherResolver, rateLimitSupport,
                generateExercise, chatbotExerciseGenerationProperties, chatbotReviewProperties, studentOptionsSupport);
        stateMachine.onCallback(STUDENT_REVIEW, Callbacks.REVIEW,
                new ReviewCbStudentReviewTransition(page, start, back));
    }
}
