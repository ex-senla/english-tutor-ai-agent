package com.hydroyura.eta.chatbot.application.statemachine.transition.awaitingregistrationname;

import com.hydroyura.eta.chatbot.application.statemachine.transition.ActiveMenuSupport;
import com.hydroyura.eta.chatbot.application.statemachine.transition.Transition;
import com.hydroyura.eta.chatbot.domain.action.Action;
import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.chat.Chat;
import com.hydroyura.eta.chatbot.domain.chat.ChatState;
import com.hydroyura.eta.chatbot.view.Messages;
import com.hydroyura.eta.chatbot.view.videos.VideoView;
import com.hydroyura.eta.teacher.api.teacher.CompleteOnboarding;
import com.hydroyura.eta.teacher.api.teacher.RegisterTeacher;
import com.hydroyura.eta.teacher.api.teacher.RegisterTeacherCommand;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import java.util.List;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.TEACHER_NAME;

@Slf4j
@RequiredArgsConstructor
public class InputAwaitingRegistrationNameTransition implements Transition<Action.Input> {

    private final RegisterTeacher registerTeacher;

    private final CompleteOnboarding completeOnboarding;

    private final ActiveMenuSupport activeMenuSupport;

    @Override
    public ActionResult transit(Chat chat, Action.Input input) {
        String name = input.text();
        var teacherId = registerTeacher.execute(new RegisterTeacherCommand(chat.getId().chatId(), name));
        chat.put(TEACHER_NAME, name);
        chat.updateState(ChatState.ACTIVE);
        completeOnboarding.execute(teacherId);
        log.info("Teacher registered: chatId={}, name={}", chat.getId().chatId(), name);
        // Онбординг-сообщение получает ряд «🎬 Обучающие ролики» после быстрых кнопок (issue #113)
        return activeMenuSupport.renderWithMessage(chat, Messages.ONBOARDING_REVIEW,
                List.of(List.of(VideoView.entryButton())));
    }
}
