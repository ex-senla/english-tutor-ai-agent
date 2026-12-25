package com.hydroyura.eta.chatbot.application.config.flow;

import com.hydroyura.eta.chatbot.application.config.properties.ChatbotVideoProperties;
import com.hydroyura.eta.chatbot.application.statemachine.StateMachine;
import com.hydroyura.eta.chatbot.application.statemachine.TransitionRegistrar;
import com.hydroyura.eta.chatbot.application.statemachine.transition.ActiveMenuSupport;
import com.hydroyura.eta.chatbot.application.statemachine.transition.ChatTeacherResolver;
import com.hydroyura.eta.chatbot.application.statemachine.transition.NewStudentTransition;
import com.hydroyura.eta.chatbot.application.statemachine.transition.StudentListTransition;
import com.hydroyura.eta.chatbot.application.statemachine.transition.studentsearch.StudentSearchTransition;
import com.hydroyura.eta.chatbot.application.statemachine.transition.account.AccountBtnActiveTransition;
import com.hydroyura.eta.chatbot.application.statemachine.transition.account.AccountCmdActiveTransition;
import com.hydroyura.eta.chatbot.application.statemachine.transition.active.HelpCmdActiveTransition;
import com.hydroyura.eta.chatbot.application.statemachine.transition.active.MainMenuCbActiveTransition;
import com.hydroyura.eta.chatbot.application.statemachine.transition.active.NewCmdActiveTransition;
import com.hydroyura.eta.chatbot.application.statemachine.transition.active.RegisterCmdActiveTransition;
import com.hydroyura.eta.chatbot.application.statemachine.transition.admin.AdminCmdActiveTransition;
import com.hydroyura.eta.chatbot.application.statemachine.transition.admin.AdminGuard;
import com.hydroyura.eta.chatbot.application.statemachine.transition.support.SupportCmdTransition;
import com.hydroyura.eta.chatbot.application.statemachine.transition.videos.VideosCbTransition;
import com.hydroyura.eta.chatbot.view.Buttons;
import com.hydroyura.eta.chatbot.view.Callbacks;
import com.hydroyura.eta.chatbot.view.Commands;
import com.hydroyura.eta.chatbot.view.help.HelpView;
import com.hydroyura.eta.student.api.student.StudentQuery;
import com.hydroyura.eta.support.api.support.FindSupportMessages;
import com.hydroyura.eta.support.api.support.OpenSupportThread;
import com.hydroyura.eta.teacher.api.teacher.TeacherDirectory;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import static com.hydroyura.eta.chatbot.domain.chat.ChatState.ACTIVE;

@Component
@RequiredArgsConstructor
public class MainMenuFlowRegistrar implements TransitionRegistrar {

    private final ChatTeacherResolver resolver;

    private final StudentQuery studentQuery;

    private final ActiveMenuSupport activeMenuSupport;

    private final OpenSupportThread openSupportThread;

    private final FindSupportMessages findSupportMessages;

    private final AdminGuard adminGuard;

    private final TeacherDirectory teacherDirectory;

    private final ChatbotVideoProperties chatbotVideoProperties;

    @Override
    public void register(StateMachine stateMachine) {
        var studentListTransition = new StudentListTransition(resolver, studentQuery);
        var newStudentTransition = new NewStudentTransition();
        var studentSearchTransition = new StudentSearchTransition();
        var adminCmdActiveTransition = new AdminCmdActiveTransition(adminGuard);
        var accountTransition = new AccountCmdActiveTransition(resolver, teacherDirectory, studentQuery);

        stateMachine.onCommand(ACTIVE, Commands.NEW, new NewCmdActiveTransition());
        stateMachine.onCommand(ACTIVE, Commands.REGISTER, new RegisterCmdActiveTransition());
        stateMachine.onCommand(ACTIVE, Commands.LIST, studentListTransition);
        stateMachine.onCommand(ACTIVE, Commands.HELP, new HelpCmdActiveTransition());
        stateMachine.onCommand(ACTIVE, Commands.FIND, studentSearchTransition);
        stateMachine.onCommand(ACTIVE, Commands.SUPPORT,
                new SupportCmdTransition(resolver, openSupportThread, findSupportMessages));
        stateMachine.onCommand(ACTIVE, Commands.ADMIN, adminCmdActiveTransition);
        stateMachine.onCommand(ACTIVE, Commands.ACCOUNT, accountTransition);
        stateMachine.onButton(ACTIVE, Buttons.NEW_STUDENT, newStudentTransition);
        stateMachine.onButton(ACTIVE, Buttons.LIST_STUDENT, studentListTransition);
        stateMachine.onButton(ACTIVE, Buttons.FIND_STUDENT, studentSearchTransition);
        stateMachine.onButton(ACTIVE, Buttons.ACCOUNT,
                new AccountBtnActiveTransition(resolver, teacherDirectory, studentQuery));
        stateMachine.onButton(ACTIVE, Buttons.ADMIN_PANEL, adminCmdActiveTransition);
        stateMachine.onCallback(ACTIVE, Callbacks.MAIN_MENU, new MainMenuCbActiveTransition(studentListTransition,
                newStudentTransition, studentSearchTransition, accountTransition, activeMenuSupport));
        stateMachine.onCallback(ACTIVE, Callbacks.VIDEOS,
                new VideosCbTransition(chatbotVideoProperties, HelpView::reference));
    }
}
