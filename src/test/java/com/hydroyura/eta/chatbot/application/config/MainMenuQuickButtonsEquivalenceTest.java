package com.hydroyura.eta.chatbot.application.config;

import com.hydroyura.eta.chatbot.application.statemachine.StateMachine;
import com.hydroyura.eta.chatbot.domain.action.Action;
import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.chat.Chat;
import com.hydroyura.eta.chatbot.domain.chat.ChatId;
import com.hydroyura.eta.chatbot.domain.chat.ChatState;
import com.hydroyura.eta.chatbot.view.DefaultResponsesConfig;
import com.hydroyura.eta.chatbot.view.menu.MenuView;
import com.hydroyura.eta.student.api.student.StudentId;
import com.hydroyura.eta.student.api.student.StudentInfo;
import com.hydroyura.eta.support.api.support.SupportThreadHistory;
import com.hydroyura.eta.support.api.support.SupportThreadId;
import com.hydroyura.eta.support.api.support.SupportThreadInfo;
import com.hydroyura.eta.teacher.api.teacher.TeacherId;
import com.hydroyura.eta.teacher.api.teacher.TeacherInfo;
import java.time.Instant;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static com.hydroyura.eta.chatbot.domain.chat.ChatState.ACCOUNT;
import static com.hydroyura.eta.chatbot.domain.chat.ChatState.ACTIVE;
import static com.hydroyura.eta.chatbot.domain.chat.ChatState.ADMIN_MENU;
import static com.hydroyura.eta.chatbot.domain.chat.ChatState.AWAITING_EXERCISE_TOPIC;
import static com.hydroyura.eta.chatbot.domain.chat.ChatState.AWAITING_POS;
import static com.hydroyura.eta.chatbot.domain.chat.ChatState.AWAITING_REGISTRATION_NAME;
import static com.hydroyura.eta.chatbot.domain.chat.ChatState.AWAITING_STUDENT_NAME;
import static com.hydroyura.eta.chatbot.domain.chat.ChatState.INITIAL;
import static com.hydroyura.eta.chatbot.domain.chat.ChatState.IN_LESSON;
import static com.hydroyura.eta.chatbot.domain.chat.ChatState.STUDENTS_LIST;
import static com.hydroyura.eta.chatbot.domain.chat.ChatState.STUDENT_DETAILS;
import static com.hydroyura.eta.chatbot.domain.chat.ChatState.STUDENT_OPTIONS;
import static com.hydroyura.eta.chatbot.domain.chat.ChatState.STUDENT_SEARCH;
import static com.hydroyura.eta.chatbot.domain.chat.ChatState.SUPPORT;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.when;

/**
 * Эквивалентность быстрых кнопок главного меню одноимённым командам (issue #128, design D2):
 * пары «команда ↔ {@code mainmenu:<действие>}» дают одинаковый {@link ActionResult}, состояние
 * и контекст чата; в чужих состояниях кнопка даёт контекстный ответ без мутации.
 *
 * <p>Ожидаемые тексты и callback-значения заданы литералами (а не только константами), чтобы тест
 * проверял реальный рендер, а не тавтологию; исключение — заголовок главного меню: он берётся из
 * единой константы {@link MenuView#MENU_TITLE} (#108 F-7/V-20), а литерал «🏠 Главное меню:»
 * проверяется e2e-тестом.</p>
 */
class MainMenuQuickButtonsEquivalenceTest {

    private static final String TITLE = MenuView.MENU_TITLE;

    private static final String ENTER_NEW_STUDENT_NAME = "Введите имя нового ученика";

    private static final String SEARCH_PROMPT = "Введите фрагмент имени ученика";

    private static final String BUTTON_NOT_ACTIVE_TEXT =
            "ℹ️ Эта кнопка неактуальна на текущем экране\n\nОтправьте /start, чтобы вернуться в главное меню.";

    private static final String WELCOME_TEXT = "Добро пожаловать! Для начала зарегистрируйтесь: /register";

    private static final String ENTER_YOUR_NAME_TEXT = "Введите ваше имя";

    private static final String NOTHING_TO_CANCEL_TEXT = "Нет активного действия для отмены";

    private static final String ALREADY_REGISTERED_TEXT =
            "Вы уже зарегистрированы. Личный кабинет — /account, список команд — /help";

    private static final String NO_ACTIVE_LESSON_TEXT = "ℹ️ Нет активного урока";

    private static final String ADMIN_ACCESS_DENIED_TEXT = "❌ Недостаточно прав для доступа к админ-панели";

    private static final StudentId STUDENT_ID = StudentId.generate();

    private final StateMachineTestHarness harness = new StateMachineTestHarness();

    private final Map<ChatState, ActionResult> defaultResponses = new DefaultResponsesConfig().defaultResponses();

    private StateMachine stateMachine;

    @BeforeEach
    void setUp() {
        stateMachine = harness.build(defaultResponses);
        when(harness.teacherDirectory.findById(any())).thenReturn(Optional.of(
                new TeacherInfo(TeacherId.generate(), "Иван", false)));
        when(harness.findTeacher.getStudentIds(any())).thenReturn(Set.of(STUDENT_ID));
        when(harness.studentQuery.findStudentsByIds(any())).thenReturn(
                List.of(new StudentInfo(STUDENT_ID, "Анна")));
        when(harness.findActiveLesson.findActiveByStudentIds(any())).thenReturn(List.of());
        when(harness.openSupportThread.open(any())).thenReturn(
                new SupportThreadInfo(SupportThreadId.generate(), TeacherId.generate(), Instant.now(),
                        Instant.now()));
        when(harness.findSupportMessages.findByThreadId(any(), anyInt())).thenReturn(
                new SupportThreadHistory(List.of(), false));
    }

    @Test
    void studentListQuickButtonShouldMatchListCommand() {
        var commandChat = chat(ACTIVE);
        var callbackChat = chat(ACTIVE);

        var commandResult = stateMachine.applyAction(commandChat, new Action.Command("/list"));
        var callbackResult = stateMachine.applyAction(callbackChat, Action.callback("mainmenu:list", 1));

        assertThat(callbackResult).isEqualTo(commandResult);
        assertThat(commandChat.getState()).isEqualTo(STUDENTS_LIST);
        assertThat(callbackChat.getState()).isEqualTo(STUDENTS_LIST);
        assertThat(callbackChat.contextView()).isEqualTo(commandChat.contextView());
        assertThat(commandResult).isInstanceOfSatisfying(ActionResult.TextWithInlineKeyboard.class, menu -> {
            assertThat(menu.text()).isEqualTo("👥 Ваши ученики:");
            assertThat(menu.keyboard().stream().flatMap(List::stream).map(ActionResult.InlineButton::callbackData))
                    .containsExactly("student:" + STUDENT_ID.value(), "newstudent", "back:main");
        });
    }

    @Test
    void newStudentQuickButtonShouldMatchNewCommand() {
        var commandChat = chat(ACTIVE);
        var callbackChat = chat(ACTIVE);

        var commandResult = stateMachine.applyAction(commandChat, new Action.Command("/new"));
        var callbackResult = stateMachine.applyAction(callbackChat, Action.callback("mainmenu:new", 1));

        assertThat(callbackResult).isEqualTo(commandResult);
        assertThat(callbackResult).isEqualTo(new ActionResult.TextResponse(ENTER_NEW_STUDENT_NAME));
        assertThat(commandChat.getState()).isEqualTo(AWAITING_STUDENT_NAME);
        assertThat(callbackChat.getState()).isEqualTo(AWAITING_STUDENT_NAME);
        assertThat(callbackChat.contextView()).isEqualTo(commandChat.contextView());
    }

    @Test
    void studentSearchQuickButtonShouldMatchFindCommand() {
        var commandChat = chat(ACTIVE);
        var callbackChat = chat(ACTIVE);

        var commandResult = stateMachine.applyAction(commandChat, new Action.Command("/find"));
        var callbackResult = stateMachine.applyAction(callbackChat, Action.callback("mainmenu:find", 1));

        assertThat(callbackResult).isEqualTo(commandResult);
        assertThat(callbackResult).isEqualTo(new ActionResult.TextWithInlineKeyboard(SEARCH_PROMPT,
                List.of(List.of(new ActionResult.InlineButton("🔙 Назад", "back:main")))));
        assertThat(commandChat.getState()).isEqualTo(STUDENT_SEARCH);
        assertThat(callbackChat.getState()).isEqualTo(STUDENT_SEARCH);
        assertThat(callbackChat.contextView()).isEqualTo(commandChat.contextView());
    }

    @Test
    void accountQuickButtonShouldMatchAccountCommand() {
        var commandChat = chat(ACTIVE);
        var callbackChat = chat(ACTIVE);

        var commandResult = stateMachine.applyAction(commandChat, new Action.Command("/account"));
        var callbackResult = stateMachine.applyAction(callbackChat, Action.callback("mainmenu:account", 1));

        assertThat(callbackResult).isEqualTo(commandResult);
        assertThat(commandChat.getState()).isEqualTo(ACCOUNT);
        assertThat(callbackChat.getState()).isEqualTo(ACCOUNT);
        assertThat(callbackChat.contextView()).isEqualTo(commandChat.contextView());
        assertThat(commandResult).isInstanceOfSatisfying(ActionResult.TextWithInlineKeyboard.class, screen -> {
            assertThat(screen.text()).contains("Иван").contains("1");
            assertThat(screen.keyboard().stream().flatMap(List::stream).map(ActionResult.InlineButton::callbackData))
                    .containsExactly("account:support", "account:subs", "account:onboarding", "account:back");
        });
    }

    @Test
    void activeCommandsShouldStayUnchanged() {
        var helpChat = chat(ACTIVE);
        var help = stateMachine.applyAction(helpChat, new Action.Command("/help"));
        assertThat(helpChat.getState()).isEqualTo(ACTIVE);
        assertThat(help).as("/help в ACTIVE показывает экран справки (#113)")
                .isEqualTo(com.hydroyura.eta.chatbot.view.help.HelpView.reference());
        assertThat(help).isInstanceOfSatisfying(ActionResult.TextWithInlineKeyboard.class, screen -> {
            assertThat(screen.text()).isEqualTo(com.hydroyura.eta.chatbot.view.Messages.ONBOARDING_REVIEW);
            assertThat(screen.keyboard().stream().flatMap(List::stream).map(ActionResult.InlineButton::callbackData))
                    .containsExactly("videos:menu", "mainmenu:main");
        });

        var cancelChat = chat(ACTIVE);
        var cancel = stateMachine.applyAction(cancelChat, new Action.Command("/cancel"));
        assertThat(cancelChat.getState()).isEqualTo(ACTIVE);
        assertThat(cancel).isEqualTo(new ActionResult.TextResponse(NOTHING_TO_CANCEL_TEXT));

        var startChat = chat(ACTIVE);
        var start = stateMachine.applyAction(startChat, new Action.Command("/start"));
        assertThat(startChat.getState()).isEqualTo(ACTIVE);
        assertThat(start).isInstanceOf(ActionResult.TextWithInlineKeyboard.class);

        var registerChat = chat(ACTIVE);
        var register = stateMachine.applyAction(registerChat, new Action.Command("/register"));
        assertThat(registerChat.getState()).isEqualTo(ACTIVE);
        assertThat(register).isEqualTo(new ActionResult.TextResponse(ALREADY_REGISTERED_TEXT));

        var finishLessonChat = chat(ACTIVE);
        var finishLesson = stateMachine.applyAction(finishLessonChat, new Action.Command("/finishlesson"));
        assertThat(finishLessonChat.getState()).isEqualTo(ACTIVE);
        assertThat(finishLesson).isEqualTo(new ActionResult.TextResponse(NO_ACTIVE_LESSON_TEXT));

        var supportChat = chat(ACTIVE);
        var support = stateMachine.applyAction(supportChat, new Action.Command("/support"));
        assertThat(supportChat.getState()).isEqualTo(SUPPORT);
        assertThat(support).isInstanceOf(ActionResult.TextWithInlineKeyboard.class);

        var adminChat = chat(ACTIVE);
        var admin = stateMachine.applyAction(adminChat, new Action.Command("/admin"));
        assertThat(adminChat.getState()).isEqualTo(ACTIVE);
        assertThat(admin).isEqualTo(new ActionResult.TextResponse(ADMIN_ACCESS_DENIED_TEXT));
    }

    @Test
    void staleQuickButtonInOtherStatesShouldGetContextualAnswerWithoutMutation() {
        var states = List.of(STUDENT_OPTIONS, STUDENTS_LIST, ACCOUNT, IN_LESSON, AWAITING_POS,
                STUDENT_DETAILS, SUPPORT, ADMIN_MENU, AWAITING_EXERCISE_TOPIC);

        for (var state : states) {
            for (var raw : List.of("mainmenu:list", "mainmenu:new", "mainmenu:find", "mainmenu:account")) {
                var chat = chat(state);
                var stateBefore = chat.getState();
                var contextBefore = chat.contextView();

                var result = stateMachine.applyAction(chat, Action.callback(raw, 1));

                assertThat(result).as("%s from %s", raw, state)
                        .isEqualTo(new ActionResult.TextResponse(BUTTON_NOT_ACTIVE_TEXT));
                assertThat(result).as("%s from %s differs from default", raw, state)
                        .isNotEqualTo(defaultResponses.get(state));
                assertThat(chat.getState()).as("state after %s from %s", raw, state).isEqualTo(stateBefore);
                assertThat(chat.contextView()).as("context after %s from %s", raw, state)
                        .isEqualTo(contextBefore);
            }
        }
    }

    @Test
    void registrationStatesShouldKeepDefaultResponsesForQuickButtons() {
        for (var state : List.of(INITIAL, AWAITING_REGISTRATION_NAME)) {
            var chat = chat(state);
            var stateBefore = chat.getState();
            var contextBefore = chat.contextView();

            var result = stateMachine.applyAction(chat, Action.callback("mainmenu:list", 1));

            assertThat(result).as("mainmenu:list from %s", state).isEqualTo(defaultResponses.get(state));
            assertThat(textOf(result)).as("mainmenu:list from %s", state)
                    .isIn(WELCOME_TEXT, ENTER_YOUR_NAME_TEXT)
                    .isNotEqualTo(BUTTON_NOT_ACTIVE_TEXT);
            assertThat(chat.getState()).isEqualTo(stateBefore);
            assertThat(chat.contextView()).isEqualTo(contextBefore);
        }
    }

    @Test
    void introspectionShouldCoverSingleMainMenuPrefix() {
        assertThat(stateMachine.isKnownCallback("mainmenu")).isTrue();

        for (var state : EnumSet.allOf(ChatState.class)) {
            assertThat(stateMachine.hasCallback(state, "mainmenu"))
                    .as("hasCallback(%s, mainmenu)", state)
                    .isEqualTo(state == ACTIVE);
        }
        for (var token : List.of("mainmenu:list", "mainmenu:new", "mainmenu:find", "mainmenu:account")) {
            for (var state : EnumSet.allOf(ChatState.class)) {
                assertThat(stateMachine.hasCallback(state, token))
                        .as("hasCallback(%s, %s)", state, token)
                        .isFalse();
            }
        }
    }

    private static Chat chat(ChatState state) {
        var chat = Chat.ofDefaults(new ChatId(1L));
        chat.updateState(state);
        return chat;
    }

    private static String textOf(ActionResult result) {
        return switch (result) {
            case ActionResult.TextResponse(var text, var cleanup) -> text;
            case ActionResult.TextWithInlineKeyboard(var text, var keyboard, var cleanup) -> text;
            case ActionResult.TextWithReplyKeyboard(var text, var keyboard, var cleanup) -> text;
            case ActionResult.EditMessageText(var messageId, var text, var keyboard) -> text;
            default -> "";
        };
    }
}
