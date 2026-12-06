package com.hydroyura.eta.chatbot.application.statemachine.transition.account;

import com.hydroyura.eta.chatbot.application.statemachine.transition.ActingTeacherResolver;
import com.hydroyura.eta.chatbot.domain.action.Action;
import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.chat.Chat;
import com.hydroyura.eta.chatbot.domain.chat.ChatId;
import com.hydroyura.eta.chatbot.domain.chat.ChatState;
import com.hydroyura.eta.student.api.student.StudentId;
import com.hydroyura.eta.student.api.student.StudentInfo;
import com.hydroyura.eta.student.api.student.StudentQuery;
import com.hydroyura.eta.teacher.api.teacher.TeacherDirectory;
import com.hydroyura.eta.teacher.api.teacher.TeacherId;
import com.hydroyura.eta.teacher.api.teacher.TeacherInfo;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AccountCmdActiveTransitionTest {

    @Test
    void accountCommandShouldShowProfileAndMoveToAccount() {
        var resolver = mock(ActingTeacherResolver.class);
        var teacherDirectory = mock(TeacherDirectory.class);
        var studentQuery = mock(StudentQuery.class);

        var teacherId = TeacherId.generate();
        var active = StudentId.generate();
        when(resolver.actingTeacherId(any(), any())).thenReturn(teacherId);
        when(resolver.actingStudentIds(any(), any())).thenReturn(Set.of(active));
        when(teacherDirectory.findById(teacherId)).thenReturn(Optional.of(new TeacherInfo(teacherId, "Anna", false)));
        when(studentQuery.findStudentsByIds(Set.of(active))).thenReturn(List.of(new StudentInfo(active, "Ivan")));

        var chat = Chat.ofDefaults(new ChatId(1L));
        chat.updateState(ChatState.ACTIVE);

        var result = new AccountCmdActiveTransition(resolver, teacherDirectory, studentQuery)
                .transit(chat, new Action.Command("/account"));

        assertThat(chat.getState()).isEqualTo(ChatState.ACCOUNT);
        assertThat(result).isInstanceOf(ActionResult.TextWithInlineKeyboard.class);
        var text = ((ActionResult.TextWithInlineKeyboard) result).text();
        assertThat(text).contains("Anna").contains("1");
    }
}
