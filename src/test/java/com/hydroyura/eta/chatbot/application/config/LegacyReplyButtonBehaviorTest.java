package com.hydroyura.eta.chatbot.application.config;

import com.hydroyura.eta.chatbot.application.statemachine.StateMachine;
import com.hydroyura.eta.chatbot.domain.action.Action;
import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.chat.Chat;
import com.hydroyura.eta.chatbot.domain.chat.ChatId;
import com.hydroyura.eta.chatbot.domain.chat.ChatState;
import com.hydroyura.eta.chatbot.view.Buttons;
import com.hydroyura.eta.chatbot.view.DefaultResponsesConfig;
import com.hydroyura.eta.chatbot.view.Messages;
import com.hydroyura.eta.exercise.api.exercise.TopicValidationResult;
import com.hydroyura.eta.teacher.api.teacher.TeacherId;
import com.hydroyura.eta.teacher.api.teacher.TeacherInfo;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

/**
 * R32/AC-27: поведение живой и устаревшей reply-подписи по четырём категориям (design D9, F15).
 *
 * <p>(a) живая reply-кнопка в состоянии с переходом → штатный переход; (b) живая reply-кнопка в
 * состоянии без перехода → {@code BUTTON_NOT_ACTIVE}; (c) подпись вне {@code REPLY_BUTTONS} в
 * состоянии без input-перехода → default-ответ без исключения; (d) она же в состоянии с
 * input-переходом → трактуется как пользовательский ввод. Примечание: {@code FINISH_LESSON}
 * зарегистрирована во всех не-INITIAL состояниях, поэтому в {@code ADMIN_MENU} даёт
 * {@code NO_ACTIVE_LESSON} (перехода нет только у кнопок вроде {@code NEW_STUDENT}).</p>
 */
class LegacyReplyButtonBehaviorTest {

    private static final String OLD_BACK = "◀ Back";

    private static final String OLD_START_LESSON = "▶ Start Lesson";

    private final StateMachineTestHarness harness = new StateMachineTestHarness();

    private Map<ChatState, ActionResult> defaults;

    private StateMachine stateMachine;

    @BeforeEach
    void setUp() {
        defaults = new DefaultResponsesConfig().defaultResponses();
        stateMachine = harness.build(defaults);
        when(harness.teacherDirectory.findById(any())).thenReturn(
                Optional.of(new TeacherInfo(TeacherId.generate(), "Admin", true)));
    }

    @Test
    void categoryA_liveReplyButtonInRegisteredStateShouldTransitionNormally() {
        var chat = chat(ChatState.ACTIVE);

        var result = stateMachine.applyAction(chat, new Action.Button(Buttons.ADMIN_PANEL));

        assertThat(chat.getState()).isEqualTo(ChatState.ADMIN_MENU);
        assertThat(result).isInstanceOf(ActionResult.TextWithInlineKeyboard.class);
        assertThat(((ActionResult.TextWithInlineKeyboard) result).text()).isEqualTo(Messages.ADMIN_MENU);
    }

    @Test
    void categoryB_liveReplyButtonWithoutTransitionShouldYieldButtonNotActive() {
        var chat = chat(ChatState.ADMIN_MENU);

        var result = stateMachine.applyAction(chat, new Action.Button(Buttons.NEW_STUDENT));

        assertThat(result).isEqualTo(new ActionResult.TextResponse(Messages.BUTTON_NOT_ACTIVE));
        assertThat(result).isNotEqualTo(defaults.get(ChatState.ADMIN_MENU));
        assertThat(chat.getState()).isEqualTo(ChatState.ADMIN_MENU);
    }

    @Test
    void categoryB_finishLessonInAdminMenuUsesRegisteredTransitionWithoutStateChange() {
        var chat = chat(ChatState.ADMIN_MENU);

        var result = stateMachine.applyAction(chat, new Action.Button(Buttons.FINISH_LESSON));

        assertThat(result).isEqualTo(new ActionResult.TextResponse(Messages.NO_ACTIVE_LESSON));
        assertThat(chat.getState()).isEqualTo(ChatState.ADMIN_MENU);
    }

    @Test
    void categoryC_previousStyleLabelWithoutInputTransitionShouldReturnStateDefault() {
        var expectedByState = Map.of(
                ChatState.ACTIVE, Messages.UNKNOWN_COMMAND,
                ChatState.STUDENTS_LIST, Messages.CHOOSE_STUDENT,
                ChatState.ADMIN_MENU, Messages.ADMIN_MENU_HINT);

        for (var entry : expectedByState.entrySet()) {
            for (var label : java.util.List.of(OLD_BACK, OLD_START_LESSON)) {
                var chat = chat(entry.getKey());

                assertThatCode(() -> {
                    var result = stateMachine.applyAction(chat, new Action.Input(label));
                    assertThat(result).as("input '%s' in %s", label, entry.getKey())
                            .isEqualTo(new ActionResult.TextResponse(entry.getValue()));
                }).doesNotThrowAnyException();
                assertThat(chat.getState()).as("state after '%s' in %s", label, entry.getKey())
                        .isEqualTo(entry.getKey());
            }
        }
    }

    @Test
    void categoryD_previousStyleLabelWithInputTransitionShouldBeTreatedAsUserInput() {
        when(harness.checkWord.isValid(any())).thenReturn(false);
        when(harness.validateCustomTopic.validate(any())).thenReturn(
                new TopicValidationResult(true, true, "Past Simple", null, null));

        var lessonChat = chat(ChatState.IN_LESSON);
        var lessonResult = stateMachine.applyAction(lessonChat, new Action.Input(OLD_BACK));
        assertThat(lessonResult).isNotEqualTo(defaults.get(ChatState.IN_LESSON));
        assertThat(lessonResult).isInstanceOf(ActionResult.TextResponse.class);

        var nameChat = chat(ChatState.AWAITING_STUDENT_NAME);
        var nameResult = stateMachine.applyAction(nameChat, new Action.Input(OLD_START_LESSON));
        assertThat(nameResult).isNotEqualTo(defaults.get(ChatState.AWAITING_STUDENT_NAME));
        assertThat(nameChat.getState()).isEqualTo(ChatState.AWAITING_STUDENT_LEVEL);

        var topicChat = chat(ChatState.AWAITING_CUSTOM_TOPIC);
        var topicResult = stateMachine.applyAction(topicChat, new Action.Input(OLD_BACK));
        assertThat(topicResult).isNotEqualTo(defaults.get(ChatState.AWAITING_CUSTOM_TOPIC));
        assertThat(topicChat.getState()).isEqualTo(ChatState.AWAITING_EXERCISE_TOPIC_CONFIRM);
    }

    private static Chat chat(ChatState state) {
        var chat = Chat.ofDefaults(new ChatId(1L));
        chat.updateState(state);
        return chat;
    }
}
