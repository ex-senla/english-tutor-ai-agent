package com.hydroyura.eta.chatbot.application.statemachine.transition.admin;

import com.hydroyura.eta.chatbot.application.statemachine.transition.Transition;
import com.hydroyura.eta.chatbot.domain.action.Action;
import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.chat.Chat;
import com.hydroyura.eta.chatbot.domain.chat.ChatState;
import com.hydroyura.eta.chatbot.view.admin.AdminView;
import com.hydroyura.eta.support.api.support.CloseSupportThread;
import com.hydroyura.eta.support.api.support.FindSupportThreads;
import com.hydroyura.eta.support.api.support.SupportThreadId;
import com.hydroyura.eta.support.api.support.SupportThreadNotFoundException;
import com.hydroyura.eta.teacher.api.teacher.TeacherDirectory;
import com.hydroyura.eta.teacher.api.teacher.TeacherId;
import com.hydroyura.eta.teacher.api.teacher.TeacherInfo;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;

import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.SUPPORT_THREAD_ID;
import static com.hydroyura.eta.chatbot.view.Messages.ADMIN_ACCESS_DENIED;
import static com.hydroyura.eta.chatbot.view.Messages.ADMIN_THREAD_NOT_FOUND;

@RequiredArgsConstructor
public class CloseCbAdminThreadViewTransition implements Transition<Action.Callback> {

    private final CloseSupportThread closeSupportThread;

    private final FindSupportThreads findSupportThreads;

    private final TeacherDirectory teacherDirectory;

    private final AdminGuard adminGuard;

    @Override
    public ActionResult transit(Chat chat, Action.Callback callback) {
        if (!adminGuard.isAdmin(chat)) {
            return new ActionResult.TextResponse(ADMIN_ACCESS_DENIED);
        }
        var threadId = new SupportThreadId(UUID.fromString(callback.data().arg(1)));
        var actor = adminGuard.actorTeacherId(chat)
                .orElseThrow(() -> new IllegalStateException(
                        "Admin teacher not found for chat " + chat.getId().chatId()));
        try {
            closeSupportThread.close(threadId, actor);
        } catch (SupportThreadNotFoundException e) {
            return new ActionResult.TextResponse(ADMIN_THREAD_NOT_FOUND);
        }

        chat.remove(SUPPORT_THREAD_ID);
        chat.updateState(ChatState.ADMIN_THREADS);
        return threadList();
    }

    private ActionResult threadList() {
        var threads = findSupportThreads.findAllOpen();
        var teacherIds = threads.stream()
                .map(thread -> thread.teacherId())
                .collect(Collectors.toSet());
        var teacherNames = teacherDirectory.findByIds(teacherIds);
        var rows = threads.stream()
                .map(thread -> new AdminView.ThreadRow(thread, teacherName(thread.teacherId(), teacherNames)))
                .toList();
        return AdminView.threads(rows);
    }

    private String teacherName(TeacherId teacherId, Map<TeacherId, TeacherInfo> teacherNames) {
        return Optional.ofNullable(teacherNames.get(teacherId))
                .map(TeacherInfo::name)
                .orElse("?");
    }
}
