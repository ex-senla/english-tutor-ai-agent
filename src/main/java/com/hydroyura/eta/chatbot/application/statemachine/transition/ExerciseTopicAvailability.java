package com.hydroyura.eta.chatbot.application.statemachine.transition;

import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.chat.Chat;
import com.hydroyura.eta.chatbot.domain.chat.ChatState;
import com.hydroyura.eta.exercise.api.exercise.CatalogTopic;
import com.hydroyura.eta.exercise.api.exercise.ExerciseTopic;
import com.hydroyura.eta.exercise.api.exercise.ExerciseTopics;
import com.hydroyura.eta.exercise.api.exercise.TopicView;

import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.EXERCISE_FLOW_KEYS;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.WORD_SELECTION_KEYS;
import static com.hydroyura.eta.chatbot.view.Messages.TOPIC_UNAVAILABLE;

/**
 * Предпроверка доступности темы, сохранённой в контексте чата до скрытия темы (design D23):
 * тема каталога должна быть видимым листом; «своя тема» доступна всегда.
 */
public final class ExerciseTopicAvailability {

    private ExerciseTopicAvailability() {
    }

    public static boolean isAvailable(ExerciseTopics exerciseTopics, ExerciseTopic topic) {
        if (topic instanceof CatalogTopic catalog) {
            return exerciseTopics.find(catalog.slug()).map(TopicView::leaf).orElse(false);
        }
        return true;
    }

    /**
     * Общий отказ «тема недоступна» на шаге генерации/ремарка: сбрасывает контекст упражнения и
     * выбора слов, возвращает в {@code STUDENT_OPTIONS} с клавиатурой ученика.
     */
    public static ActionResult rejectUnavailable(Chat chat, StudentOptionsSupport studentOptionsSupport) {
        chat.removeAll(EXERCISE_FLOW_KEYS);
        chat.removeAll(WORD_SELECTION_KEYS);
        chat.updateState(ChatState.STUDENT_OPTIONS);
        return new ActionResult.TextWithInlineKeyboard(TOPIC_UNAVAILABLE, studentOptionsSupport.keyboard(chat));
    }
}
