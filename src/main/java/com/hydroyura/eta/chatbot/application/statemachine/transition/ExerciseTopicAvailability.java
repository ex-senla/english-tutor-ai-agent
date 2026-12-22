package com.hydroyura.eta.chatbot.application.statemachine.transition;

import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.chat.Chat;
import com.hydroyura.eta.chatbot.domain.chat.ChatState;
import com.hydroyura.eta.exercise.api.exercise.ExerciseTopic;
import com.hydroyura.eta.exercise.api.exercise.TopicAccess;
import com.hydroyura.eta.exercise.api.exercise.TopicAccessDeniedException;
import com.hydroyura.eta.exercise.api.exercise.TopicUnavailableException;
import com.hydroyura.eta.teacher.api.teacher.TeacherId;
import java.util.Optional;

import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.EXERCISE_FLOW_KEYS;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.WORD_SELECTION_KEYS;
import static com.hydroyura.eta.chatbot.view.Messages.PREMIUM_REQUIRED;
import static com.hydroyura.eta.chatbot.view.Messages.TOPIC_UNAVAILABLE;

/**
 * Предпроверка темы, сохранённой в контексте чата, на шагах генерации и регенерации (design D21, D23):
 * доступность темы (она могла быть скрыта после выбора) → тарифный план. Выполняется <em>до</em>
 * списания квоты {@code GENERATE}. Решение принимает {@link TopicAccess}; здесь только отображение отказа.
 */
public final class ExerciseTopicAvailability {

    private ExerciseTopicAvailability() {
    }

    /**
     * Проверяет право преподавателя на тему.
     *
     * @return пусто, если генерация разрешена; иначе готовый отказ (сообщение + сброс в {@code STUDENT_OPTIONS})
     */
    public static Optional<ActionResult> reject(TopicAccess topicAccess, TeacherId teacherId, ExerciseTopic topic,
            Chat chat, StudentOptionsSupport studentOptionsSupport) {
        try {
            topicAccess.requireAccess(teacherId, topic);
            return Optional.empty();
        } catch (TopicUnavailableException e) {
            return Optional.of(rejectUnavailable(chat, studentOptionsSupport));
        } catch (TopicAccessDeniedException e) {
            return Optional.of(rejectPremiumRequired(chat, studentOptionsSupport));
        }
    }

    /**
     * Общий отказ «тема недоступна» на шаге генерации/ремарка: сбрасывает контекст упражнения и
     * выбора слов, возвращает в {@code STUDENT_OPTIONS} с клавиатурой ученика.
     */
    public static ActionResult rejectUnavailable(Chat chat, StudentOptionsSupport studentOptionsSupport) {
        return resetWithMessage(chat, studentOptionsSupport, TOPIC_UNAVAILABLE);
    }

    /** Отказ по тарифному плану: сообщение о платном доступе, тот же сброс в {@code STUDENT_OPTIONS}. */
    public static ActionResult rejectPremiumRequired(Chat chat, StudentOptionsSupport studentOptionsSupport) {
        return resetWithMessage(chat, studentOptionsSupport, PREMIUM_REQUIRED);
    }

    private static ActionResult resetWithMessage(Chat chat, StudentOptionsSupport studentOptionsSupport,
            String message) {
        chat.removeAll(EXERCISE_FLOW_KEYS);
        chat.removeAll(WORD_SELECTION_KEYS);
        chat.updateState(ChatState.STUDENT_OPTIONS);
        return new ActionResult.TextWithInlineKeyboard(message, studentOptionsSupport.keyboard(chat));
    }
}
