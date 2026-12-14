package com.hydroyura.eta.chatbot.application.statemachine.transition.lesson;

import com.hydroyura.eta.chatbot.application.statemachine.transition.CallbackDispatcher;
import com.hydroyura.eta.chatbot.application.statemachine.transition.Transition;
import com.hydroyura.eta.chatbot.domain.action.Action;
import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.chat.Chat;
import com.hydroyura.eta.chatbot.view.Callbacks;
import java.util.Optional;

import static com.hydroyura.eta.chatbot.view.Messages.LESSON_NOT_AVAILABLE;

/**
 * Глобальный callback-префикс {@code lesson} (design D6): {@code lesson:resume:<lessonId>} и
 * {@code lesson:finish:<lessonId>} в любом не-{@code INITIAL} состоянии.
 *
 * <p>Цель ищется только среди активных уроков действующего учителя — это одной проверкой
 * отсекает завершённый, чужой, удалённый и имперсонированный урок. Несовпавший sub-action
 * обрабатывает дефолт диспетчера ({@code USE_BUTTONS_BELOW}).</p>
 */
public class LessonCbTransition implements Transition<Action.Callback> {

    private final ActiveLessonSupport activeLessonSupport;

    private final CallbackDispatcher dispatcher;

    public LessonCbTransition(ActiveLessonSupport activeLessonSupport) {
        this.activeLessonSupport = activeLessonSupport;
        this.dispatcher = CallbackDispatcher.builder()
                .subAction(Callbacks.RESUME, this::resume)
                .subAction(Callbacks.FINISH, this::finish)
                .build();
    }

    @Override
    public ActionResult transit(Chat chat, Action.Callback callback) {
        return dispatcher.dispatch(chat, callback);
    }

    private ActionResult resume(Chat chat, Action.Callback callback) {
        return findTarget(chat, callback)
                .map(lesson -> activeLessonSupport.resume(chat, lesson, callback.messageId()))
                .orElseGet(() -> new ActionResult.TextResponse(LESSON_NOT_AVAILABLE));
    }

    private ActionResult finish(Chat chat, Action.Callback callback) {
        return findTarget(chat, callback)
                .map(lesson -> activeLessonSupport.finish(chat, lesson, callback.messageId()))
                .orElseGet(() -> new ActionResult.TextResponse(LESSON_NOT_AVAILABLE));
    }

    private Optional<ActiveLesson> findTarget(Chat chat, Action.Callback callback) {
        var lessonId = callback.data().arg(1);
        return activeLessonSupport.activeLessons(chat).stream()
                .filter(lesson -> lesson.lessonId().value().toString().equals(lessonId))
                .findFirst();
    }
}
