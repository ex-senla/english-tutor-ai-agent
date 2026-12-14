package com.hydroyura.eta.chatbot.application.statemachine.transition.lesson;

import com.hydroyura.eta.chatbot.application.statemachine.transition.Transition;
import com.hydroyura.eta.chatbot.domain.action.Action;
import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.chat.Chat;
import com.hydroyura.eta.chatbot.domain.chat.ChatState;
import com.hydroyura.eta.chatbot.view.lesson.LessonView;
import com.hydroyura.eta.student.api.student.StudentId;
import java.util.EnumSet;
import java.util.UUID;
import lombok.RequiredArgsConstructor;

import static com.hydroyura.eta.chatbot.domain.chat.ChatState.AWAITING_DEDUP;
import static com.hydroyura.eta.chatbot.domain.chat.ChatState.AWAITING_MANUAL_TRANSLATION;
import static com.hydroyura.eta.chatbot.domain.chat.ChatState.AWAITING_POS;
import static com.hydroyura.eta.chatbot.domain.chat.ChatState.AWAITING_TRANSLATION_CHOICE;
import static com.hydroyura.eta.chatbot.domain.chat.ChatState.IN_LESSON;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.SELECTED_STUDENT_ID;
import static com.hydroyura.eta.chatbot.view.Messages.NO_ACTIVE_LESSON;

/**
 * Завершение урока по команде {@code /finishlesson} и кнопке {@code 🏁 Завершить урок}
 * во всех не-{@code INITIAL} состояниях (design D9).
 *
 * <p>Правила выбора цели: (1) в состояниях урока — активный урок выбранного ученика, если он
 * среди активных уроков действующего учителя; (2) иначе 0 уроков → {@code NO_ACTIVE_LESSON},
 * 1 → завершить его, ≥2 → экран выбора без изменения состояния и контекста.</p>
 */
@RequiredArgsConstructor
public class FinishLessonTransition implements Transition<Action> {

    private static final EnumSet<ChatState> LESSON_STATES = EnumSet.of(IN_LESSON, AWAITING_POS,
            AWAITING_TRANSLATION_CHOICE, AWAITING_MANUAL_TRANSLATION, AWAITING_DEDUP);

    private final ActiveLessonSupport activeLessonSupport;

    @Override
    public ActionResult transit(Chat chat, Action action) {
        var activeLessons = activeLessonSupport.activeLessons(chat);

        if (LESSON_STATES.contains(chat.getState())) {
            var selectedStudentId = selectedStudentId(chat);
            if (selectedStudentId != null) {
                var selectedLesson = activeLessons.stream()
                        .filter(lesson -> lesson.studentId().equals(selectedStudentId))
                        .findFirst();
                if (selectedLesson.isPresent()) {
                    return activeLessonSupport.finish(chat, selectedLesson.get(), null);
                }
            }
        }

        if (activeLessons.isEmpty()) {
            return new ActionResult.TextResponse(NO_ACTIVE_LESSON);
        }
        if (activeLessons.size() == 1) {
            return activeLessonSupport.finish(chat, activeLessons.get(0), null);
        }
        return LessonView.finishChoice(activeLessons.stream()
                .map(ActiveLessonSupport::toEntry)
                .toList());
    }

    private static StudentId selectedStudentId(Chat chat) {
        var raw = chat.get(SELECTED_STUDENT_ID, String.class);
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return new StudentId(UUID.fromString(raw));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
