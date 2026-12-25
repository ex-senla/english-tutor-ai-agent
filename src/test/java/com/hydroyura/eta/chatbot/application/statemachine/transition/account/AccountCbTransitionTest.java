package com.hydroyura.eta.chatbot.application.statemachine.transition.account;

import com.hydroyura.eta.chatbot.application.statemachine.transition.ChatTeacherResolver;
import com.hydroyura.eta.chatbot.domain.action.Action;
import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.chat.Chat;
import com.hydroyura.eta.chatbot.domain.chat.ChatId;
import com.hydroyura.eta.chatbot.domain.chat.ChatState;
import com.hydroyura.eta.chatbot.view.Buttons;
import com.hydroyura.eta.chatbot.view.Callbacks;
import com.hydroyura.eta.chatbot.view.Messages;
import com.hydroyura.eta.student.api.student.StudentId;
import com.hydroyura.eta.student.api.student.StudentInfo;
import com.hydroyura.eta.student.api.student.StudentQuery;
import com.hydroyura.eta.teacher.api.teacher.TeacherDirectory;
import com.hydroyura.eta.teacher.api.teacher.TeacherId;
import com.hydroyura.eta.teacher.api.teacher.TeacherInfo;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AccountCbTransitionTest {

    private static final List<List<ActionResult.InlineButton>> BACK_TO_PROFILE =
            List.of(List.of(new ActionResult.InlineButton("🔙 Назад", "account:profile")));

    private static final List<List<ActionResult.InlineButton>> ONBOARDING_KEYBOARD = List.of(
            List.of(new ActionResult.InlineButton(Buttons.LEARNING_VIDEOS, "videos:menu")),
            List.of(new ActionResult.InlineButton("🔙 Назад", "account:profile")));

    private static final List<List<ActionResult.InlineButton>> PROFILE_KEYBOARD = List.of(
            List.of(new ActionResult.InlineButton(Buttons.SUPPORT, "account:support")),
            List.of(new ActionResult.InlineButton("💳 Подписки", "account:subs")),
            List.of(new ActionResult.InlineButton(Buttons.HELP, "account:onboarding")),
            List.of(new ActionResult.InlineButton("🔙 Назад", "account:back")));

    private final ChatTeacherResolver resolver = mock(ChatTeacherResolver.class);

    private final TeacherDirectory teacherDirectory = mock(TeacherDirectory.class);

    private final StudentQuery studentQuery = mock(StudentQuery.class);

    private final AccountCbTransition transition = new AccountCbTransition(
            mock(SupportCbAccountTransition.class),
            new SubscriptionsCbAccountTransition(),
            new OnboardingCbAccountTransition(),
            mock(BackCbAccountTransition.class),
            new ProfileCbAccountTransition(resolver, teacherDirectory, studentQuery));

    private final TeacherId teacherId = TeacherId.generate();

    private Chat chat;

    @BeforeEach
    void setUp() {
        chat = Chat.ofDefaults(new ChatId(777L));
        chat.updateState(ChatState.ACCOUNT);
        when(resolver.teacherId(anyLong())).thenReturn(teacherId);
    }

    private void givenTeacherWithStudents(int count) {
        var ids = new java.util.HashSet<StudentId>();
        var infos = new java.util.ArrayList<StudentInfo>();
        for (int i = 0; i < count; i++) {
            var id = StudentId.generate();
            ids.add(id);
            infos.add(new StudentInfo(id, "Student " + i));
        }
        when(resolver.studentIds(anyLong())).thenReturn(ids);
        when(teacherDirectory.findById(teacherId))
                .thenReturn(Optional.of(new TeacherInfo(teacherId, "Иван", false)));
        when(studentQuery.findStudentsByIds(ids)).thenReturn(infos);
    }

    private ActionResult accountCallback(String payload, int messageId) {
        return transition.transit(chat, Action.callback(Callbacks.ACCOUNT + ":" + payload, messageId));
    }

    @Test
    void subscriptionsShouldEditMessageWithBackButtonAndKeepAccountState() {
        var contextBefore = chat.contextView();

        var result = accountCallback(Callbacks.SUBSCRIPTIONS, 5);

        assertThat(result).isEqualTo(
                new ActionResult.EditMessageText(5, Messages.SUBSCRIPTIONS_STUB, BACK_TO_PROFILE));
        assertThat(chat.getState()).isEqualTo(ChatState.ACCOUNT);
        assertThat(chat.contextView()).isEqualTo(contextBefore);
    }

    @Test
    void onboardingShouldEditMessageWithReviewAndVideosAndBackButtonsAndKeepAccountState() {
        var contextBefore = chat.contextView();

        var result = accountCallback(Callbacks.ONBOARDING, 5);

        assertThat(result).isEqualTo(
                new ActionResult.EditMessageText(5, Messages.ONBOARDING_REVIEW, ONBOARDING_KEYBOARD));
        assertThat(chat.getState()).isEqualTo(ChatState.ACCOUNT);
        assertThat(chat.contextView()).isEqualTo(contextBefore);
    }

    @Test
    void profileShouldEditMessageWithActualProfileAndKeepAccountState() {
        givenTeacherWithStudents(2);
        var contextBefore = chat.contextView();

        var result = accountCallback(Callbacks.PROFILE, 5);

        assertThat(result).isEqualTo(new ActionResult.EditMessageText(
                5, Messages.ACCOUNT_PROFILE.formatted("Иван", 2), PROFILE_KEYBOARD));
        assertThat(chat.getState()).isEqualTo(ChatState.ACCOUNT);
        assertThat(chat.contextView()).isEqualTo(contextBefore);
    }

    @Test
    void profileShouldShowZeroStudents() {
        givenTeacherWithStudents(0);

        var result = accountCallback(Callbacks.PROFILE, 5);

        assertThat(result).isEqualTo(new ActionResult.EditMessageText(
                5, Messages.ACCOUNT_PROFILE.formatted("Иван", 0), PROFILE_KEYBOARD));
    }

    @Test
    void profileShouldReflectCurrentStudentCountOnEachCall() {
        var first = StudentId.generate();
        var second = StudentId.generate();
        when(teacherDirectory.findById(teacherId))
                .thenReturn(Optional.of(new TeacherInfo(teacherId, "Иван", false)));
        when(resolver.studentIds(anyLong())).thenReturn(Set.of(first), Set.of(first, second));
        when(studentQuery.findStudentsByIds(Set.of(first)))
                .thenReturn(List.of(new StudentInfo(first, "A")));
        when(studentQuery.findStudentsByIds(Set.of(first, second)))
                .thenReturn(List.of(new StudentInfo(first, "A"), new StudentInfo(second, "B")));

        var firstResult = (ActionResult.EditMessageText) accountCallback(Callbacks.PROFILE, 5);
        var secondResult = (ActionResult.EditMessageText) accountCallback(Callbacks.PROFILE, 5);

        assertThat(firstResult.text()).contains("1");
        assertThat(secondResult.text()).isEqualTo(Messages.ACCOUNT_PROFILE.formatted("Иван", 2));
    }

    @Test
    void profileShouldFailWhenTeacherNotFound() {
        when(teacherDirectory.findById(teacherId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> accountCallback(Callbacks.PROFILE, 5))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Teacher not found");
    }

    @Test
    void profileWithExtraPartShouldShowHintAndKeepAccountState() {
        var result = accountCallback("profile:x", 1);

        assertThat(result).isEqualTo(new ActionResult.TextResponse(Messages.USE_BUTTONS_BELOW));
        assertThat(chat.getState()).isEqualTo(ChatState.ACCOUNT);
    }

    @Test
    void unknownPayloadShouldShowHintAndKeepAccountState() {
        var result = accountCallback("unknown", 1);

        assertThat(result).isEqualTo(new ActionResult.TextResponse(Messages.USE_BUTTONS_BELOW));
        assertThat(chat.getState()).isEqualTo(ChatState.ACCOUNT);
    }

    @Test
    void profilePayloadIsCaseSensitive() {
        var result = accountCallback("PROFILE", 1);

        assertThat(result).isEqualTo(new ActionResult.TextResponse(Messages.USE_BUTTONS_BELOW));
        assertThat(chat.getState()).isEqualTo(ChatState.ACCOUNT);
    }

    @Test
    void backWithExtraPartShouldShowHintAndKeepAccountState() {
        var result = accountCallback("back:x", 1);

        assertThat(result).isEqualTo(new ActionResult.TextResponse(Messages.USE_BUTTONS_BELOW));
        assertThat(chat.getState()).isEqualTo(ChatState.ACCOUNT);
    }
}
