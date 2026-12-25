package com.hydroyura.eta.chatbot.application.statemachine.transition.exercisereview;

import com.hydroyura.eta.chatbot.application.statemachine.transition.ChatTeacherResolver;
import com.hydroyura.eta.chatbot.application.statemachine.transition.Transition;
import com.hydroyura.eta.chatbot.domain.action.Action;
import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.chat.Chat;
import com.hydroyura.eta.exercise.api.exercise.ExerciseId;
import com.hydroyura.eta.exercise.api.exercise.ExerciseNotFoundException;
import com.hydroyura.eta.exercise.api.exercise.FeedbackRating;
import com.hydroyura.eta.exercise.api.exercise.RateExercise;
import com.hydroyura.eta.exercise.api.exercise.RateExerciseCommand;
import java.util.Objects;

import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.EXERCISE_ID;
import static com.hydroyura.eta.chatbot.view.Messages.USE_BUTTONS_BELOW;

/**
 * Кнопка оценки на экране ревью («👍 Хорошо» / «👎 Плохо»): сохраняет оценку текущего упражнения
 * и возвращает подтверждение. Состояние и контекст чата не меняются.
 */
public class RateCbExerciseReviewTransition implements Transition<Action.Callback> {

    private final FeedbackRating rating;

    private final RateExercise rateExercise;

    private final ChatTeacherResolver teacherResolver;

    private final String confirmation;

    public RateCbExerciseReviewTransition(FeedbackRating rating, RateExercise rateExercise,
            ChatTeacherResolver teacherResolver, String confirmation) {
        this.rating = Objects.requireNonNull(rating, "rating must not be null");
        this.rateExercise = Objects.requireNonNull(rateExercise, "rateExercise must not be null");
        this.teacherResolver = Objects.requireNonNull(teacherResolver, "teacherResolver must not be null");
        this.confirmation = Objects.requireNonNull(confirmation, "confirmation must not be null");
    }

    @Override
    public ActionResult transit(Chat chat, Action.Callback callback) {
        var exerciseId = chat.get(EXERCISE_ID, ExerciseId.class);
        if (exerciseId == null) {
            return new ActionResult.TextResponse(USE_BUTTONS_BELOW);
        }
        var teacherId = teacherResolver.teacherId(chat.getId().chatId());
        try {
            rateExercise.execute(new RateExerciseCommand(exerciseId, teacherId, rating));
        } catch (ExerciseNotFoundException e) {
            return new ActionResult.TextResponse(USE_BUTTONS_BELOW);
        }
        return new ActionResult.TextResponse(confirmation);
    }
}
