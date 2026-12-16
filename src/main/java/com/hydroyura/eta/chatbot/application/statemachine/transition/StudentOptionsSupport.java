package com.hydroyura.eta.chatbot.application.statemachine.transition;

import com.hydroyura.eta.chatbot.application.statemachine.transition.lesson.ActiveLessonSupport;
import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.chat.Chat;
import com.hydroyura.eta.chatbot.view.students.StudentView;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * Единый шов рендера меню ученика ({@code STUDENT_OPTIONS}): передаёт в фабрики {@link StudentView}
 * подпись кнопки запуска урока по общему с обработчиком критерию
 * {@link ActiveLessonSupport#hasActiveLesson(Chat)} (design D4). Все точки рендера клавиатуры меню
 * ученика идут через этот шов, поэтому подпись и действие нажатия не могут разойтись.
 */
@Component
public final class StudentOptionsSupport {

    private final ActiveLessonSupport activeLessonSupport;

    public StudentOptionsSupport(ActiveLessonSupport activeLessonSupport) {
        this.activeLessonSupport = activeLessonSupport;
    }

    public ActionResult options(Chat chat, int messageId, String name) {
        return StudentView.options(messageId, name, activeLessonSupport.hasActiveLesson(chat));
    }

    public ActionResult optionsFresh(Chat chat, String name) {
        return StudentView.optionsFresh(name, activeLessonSupport.hasActiveLesson(chat));
    }

    public List<List<ActionResult.InlineButton>> keyboard(Chat chat) {
        return StudentView.optionsKeyboard(activeLessonSupport.hasActiveLesson(chat));
    }
}
