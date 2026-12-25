package com.hydroyura.eta.chatbot.application.config.flow;

import com.hydroyura.eta.chatbot.application.notification.BotNotifier;
import com.hydroyura.eta.chatbot.application.statemachine.StateMachine;
import com.hydroyura.eta.chatbot.application.statemachine.TransitionRegistrar;
import com.hydroyura.eta.chatbot.application.statemachine.transition.ActiveMenuSupport;
import com.hydroyura.eta.chatbot.application.statemachine.transition.admin.AdminFeedbackCbTransition;
import com.hydroyura.eta.chatbot.application.statemachine.transition.admin.AdminGuard;
import com.hydroyura.eta.chatbot.application.statemachine.transition.admin.AdminMenuCbTransition;
import com.hydroyura.eta.chatbot.application.statemachine.transition.admin.AdminTeacherStudentsCbTransition;
import com.hydroyura.eta.chatbot.application.statemachine.transition.admin.AdminTeachersCbTransition;
import com.hydroyura.eta.chatbot.application.statemachine.transition.admin.AdminThreadViewCbTransition;
import com.hydroyura.eta.chatbot.application.statemachine.transition.admin.AdminThreadsCbTransition;
import com.hydroyura.eta.chatbot.application.statemachine.transition.admin.BackCbAdminTransition;
import com.hydroyura.eta.chatbot.application.statemachine.transition.admin.CloseCbAdminThreadViewTransition;
import com.hydroyura.eta.chatbot.application.statemachine.transition.admin.FeedbackCbAdminMenuTransition;
import com.hydroyura.eta.chatbot.application.statemachine.transition.admin.InputAdminThreadViewTransition;
import com.hydroyura.eta.chatbot.application.statemachine.transition.admin.TeacherCbAdminTeachersTransition;
import com.hydroyura.eta.chatbot.application.statemachine.transition.admin.TeachersCbAdminTransition;
import com.hydroyura.eta.chatbot.application.statemachine.transition.admin.ThreadCbAdminThreadsTransition;
import com.hydroyura.eta.chatbot.application.statemachine.transition.admin.ThreadsCbAdminTransition;
import com.hydroyura.eta.chatbot.view.Callbacks;
import com.hydroyura.eta.exercise.api.exercise.ExerciseFeedbackQuery;
import com.hydroyura.eta.student.api.student.StudentQuery;
import com.hydroyura.eta.support.api.support.AppendSupportMessage;
import com.hydroyura.eta.support.api.support.CloseSupportThread;
import com.hydroyura.eta.support.api.support.FindSupportMessages;
import com.hydroyura.eta.support.api.support.FindSupportThreads;
import com.hydroyura.eta.teacher.api.teacher.TeacherDirectory;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import static com.hydroyura.eta.chatbot.domain.chat.ChatState.ADMIN_FEEDBACK;
import static com.hydroyura.eta.chatbot.domain.chat.ChatState.ADMIN_MENU;
import static com.hydroyura.eta.chatbot.domain.chat.ChatState.ADMIN_TEACHERS;
import static com.hydroyura.eta.chatbot.domain.chat.ChatState.ADMIN_TEACHER_STUDENTS;
import static com.hydroyura.eta.chatbot.domain.chat.ChatState.ADMIN_THREADS;
import static com.hydroyura.eta.chatbot.domain.chat.ChatState.ADMIN_THREAD_VIEW;

@Component
@RequiredArgsConstructor
public class AdminFlowRegistrar implements TransitionRegistrar {

    private final TeacherDirectory teacherDirectory;

    private final AdminGuard adminGuard;

    private final FindSupportThreads findSupportThreads;

    private final StudentQuery studentQuery;

    private final FindSupportMessages findSupportMessages;

    private final ActiveMenuSupport activeMenuSupport;

    private final AppendSupportMessage appendSupportMessage;

    private final CloseSupportThread closeSupportThread;

    private final BotNotifier botNotifier;

    private final ExerciseFeedbackQuery exerciseFeedbackQuery;

    @Override
    public void register(StateMachine stateMachine) {
        var teachersCbAdmin = new TeachersCbAdminTransition(teacherDirectory, adminGuard);
        var threadsCbAdmin = new ThreadsCbAdminTransition(findSupportThreads, teacherDirectory, adminGuard);
        var teacherCbAdminTeachers = new TeacherCbAdminTeachersTransition(teacherDirectory, studentQuery, adminGuard);
        var threadCbAdminThreads = new ThreadCbAdminThreadsTransition(findSupportThreads, findSupportMessages,
                teacherDirectory, adminGuard);
        var inputAdminThreadView = new InputAdminThreadViewTransition(appendSupportMessage, findSupportThreads,
                findSupportMessages, teacherDirectory, botNotifier, adminGuard);
        var backCbAdmin = new BackCbAdminTransition(activeMenuSupport, teacherDirectory, findSupportThreads,
                adminGuard);
        var closeCbAdminThreadView = new CloseCbAdminThreadViewTransition(closeSupportThread, findSupportThreads,
                teacherDirectory, adminGuard);
        var adminThreadViewCb = new AdminThreadViewCbTransition(closeCbAdminThreadView, backCbAdmin);
        var feedbackCbAdminMenu = new FeedbackCbAdminMenuTransition(exerciseFeedbackQuery, adminGuard);
        var adminFeedbackCb = new AdminFeedbackCbTransition(adminGuard);

        stateMachine.onCallback(ADMIN_MENU, Callbacks.ADMIN,
                new AdminMenuCbTransition(teachersCbAdmin, threadsCbAdmin, feedbackCbAdminMenu, backCbAdmin));
        stateMachine.onCallback(ADMIN_TEACHERS, Callbacks.ADMIN,
                new AdminTeachersCbTransition(teacherCbAdminTeachers, backCbAdmin));
        stateMachine.onCallback(ADMIN_TEACHER_STUDENTS, Callbacks.ADMIN,
                new AdminTeacherStudentsCbTransition(backCbAdmin));
        stateMachine.onCallback(ADMIN_THREADS, Callbacks.ADMIN,
                new AdminThreadsCbTransition(threadCbAdminThreads, backCbAdmin));
        stateMachine.onCallback(ADMIN_THREAD_VIEW, Callbacks.ADMIN, adminThreadViewCb);
        stateMachine.onInput(ADMIN_THREAD_VIEW, inputAdminThreadView);
        stateMachine.onCallback(ADMIN_FEEDBACK, Callbacks.ADMIN, adminFeedbackCb);
    }
}
