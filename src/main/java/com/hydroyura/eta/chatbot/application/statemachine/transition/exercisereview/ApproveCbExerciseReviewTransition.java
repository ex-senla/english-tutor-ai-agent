package com.hydroyura.eta.chatbot.application.statemachine.transition.exercisereview;

import com.hydroyura.eta.chatbot.application.statemachine.transition.Transition;
import com.hydroyura.eta.chatbot.application.statemachine.transition.awaitingexercisewordselection.ExerciseWordSelectionSupport;
import com.hydroyura.eta.chatbot.domain.action.Action;
import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.chat.Chat;
import com.hydroyura.eta.chatbot.domain.chat.ChatState;
import com.hydroyura.eta.chatbot.view.students.StudentView;
import com.hydroyura.eta.exercise.api.exercise.ExerciseId;
import com.hydroyura.eta.exercise.api.interactive.PublishInteractiveExercise;
import com.hydroyura.eta.exercise.api.interactive.PublishInteractiveExerciseCommand;
import lombok.RequiredArgsConstructor;

import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.EXERCISE_FLOW_KEYS;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.EXERCISE_ID;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.SELECTED_STUDENT_NAME;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.WORD_SELECTION_KEYS;
import static com.hydroyura.eta.chatbot.view.Messages.EXERCISE_PUBLISHED_TEMPLATE;

/**
 * Кнопка «Одобрить» в ревью: публикует ссылку на одобренную версию, возвращает чат к опциям
 * ученика и очищает контекст флоу упражнения.
 */
@RequiredArgsConstructor
public class ApproveCbExerciseReviewTransition implements Transition<Action.Callback> {

    private final PublishInteractiveExercise publishInteractiveExercise;

    private final ExerciseWordSelectionSupport support;

    @Override
    public ActionResult transit(Chat chat, Action.Callback callback) {
        var exerciseId = chat.get(EXERCISE_ID, ExerciseId.class);
        var dictionaryId = support.dictionaryId(chat);
        var teacherChatId = chat.getId().chatId();
        var studentName = chat.getOrDefault(SELECTED_STUDENT_NAME, String.class, "?");

        var published = publishInteractiveExercise.execute(
                new PublishInteractiveExerciseCommand(exerciseId, dictionaryId, teacherChatId, studentName));

        reset(chat);
        return new ActionResult.TextWithInlineKeyboard(
                EXERCISE_PUBLISHED_TEMPLATE.formatted(published.url()), StudentView.optionsKeyboard());
    }

    private void reset(Chat chat) {
        chat.removeAll(EXERCISE_FLOW_KEYS);
        chat.removeAll(WORD_SELECTION_KEYS);
        chat.updateState(ChatState.STUDENT_OPTIONS);
    }
}
