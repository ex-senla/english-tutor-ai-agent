package com.hydroyura.eta.chatbot.application.config;

import com.hydroyura.eta.chatbot.application.statemachine.StateMachine;
import com.hydroyura.eta.chatbot.domain.action.Action;
import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.chat.Chat;
import com.hydroyura.eta.chatbot.domain.chat.ChatId;
import com.hydroyura.eta.chatbot.domain.chat.ChatState;
import com.hydroyura.eta.chatbot.domain.chat.ContextKey;
import com.hydroyura.eta.chatbot.infrastructure.bot.BotCommands;
import com.hydroyura.eta.chatbot.view.DefaultResponsesConfig;
import com.hydroyura.eta.chatbot.view.help.HelpView;
import com.hydroyura.eta.dictionary.api.word.PartOfSpeech;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.telegram.telegrambots.meta.api.objects.commands.BotCommand;

import static com.hydroyura.eta.chatbot.domain.chat.ChatState.ACCOUNT;
import static com.hydroyura.eta.chatbot.domain.chat.ChatState.ACTIVE;
import static com.hydroyura.eta.chatbot.domain.chat.ChatState.ADMIN_MENU;
import static com.hydroyura.eta.chatbot.domain.chat.ChatState.AWAITING_DEDUP;
import static com.hydroyura.eta.chatbot.domain.chat.ChatState.AWAITING_EXERCISE_THEMATIC_TOPIC;
import static com.hydroyura.eta.chatbot.domain.chat.ChatState.AWAITING_MANUAL_TRANSLATION;
import static com.hydroyura.eta.chatbot.domain.chat.ChatState.AWAITING_POS;
import static com.hydroyura.eta.chatbot.domain.chat.ChatState.AWAITING_REGISTRATION_NAME;
import static com.hydroyura.eta.chatbot.domain.chat.ChatState.AWAITING_STUDENT_NAME;
import static com.hydroyura.eta.chatbot.domain.chat.ChatState.AWAITING_TRANSLATION_CHOICE;
import static com.hydroyura.eta.chatbot.domain.chat.ChatState.EXERCISE_REVIEW;
import static com.hydroyura.eta.chatbot.domain.chat.ChatState.INITIAL;
import static com.hydroyura.eta.chatbot.domain.chat.ChatState.IN_LESSON;
import static com.hydroyura.eta.chatbot.domain.chat.ChatState.STUDENTS_LIST;
import static com.hydroyura.eta.chatbot.domain.chat.ChatState.STUDENT_DETAILS;
import static com.hydroyura.eta.chatbot.domain.chat.ChatState.STUDENT_DICTIONARY;
import static com.hydroyura.eta.chatbot.domain.chat.ChatState.STUDENT_OPTIONS;
import static com.hydroyura.eta.chatbot.domain.chat.ChatState.STUDENT_SEARCH;
import static com.hydroyura.eta.chatbot.domain.chat.ChatState.SUPPORT;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Исчерпывающая матрица «состояние × команда нативного меню» на production-сборке стейт-машины
 * ({@link StateMachineTestHarness} + {@link DefaultResponsesConfig}) с реальным контекстным
 * ответом (issue #129, design D7).
 *
 * <p>Ожидаемые тексты заданы литералами (а не константами {@code Messages}/{@code MenuCommands}),
 * чтобы тест компилировался и на исходном main-коде (red-before-fix, test-plan §3.9).</p>
 */
class ContextualCommandMatrixTest {

    private static final String TEMPLATE =
            "Команда %s доступна из главного меню. Отправьте /start, чтобы вернуться в главное меню.";

    private static final String ALREADY_REGISTERED_TEXT =
            "Вы уже зарегистрированы. Личный кабинет — /account, список команд — /help";

    private static final String WELCOME_TEXT = "Добро пожаловать! Для начала зарегистрируйтесь: /register";

    private static final String ENTER_YOUR_NAME_TEXT = "Введите ваше имя";

    private static final String USE_BUTTONS_BELOW_TEXT = "Используйте кнопки ниже";

    private static final String UNKNOWN_COMMAND_TEXT = "Неизвестная команда. /help — список команд";

    private static final String NOTHING_TO_CANCEL_TEXT = "Нет активного действия для отмены";

    private static final String NO_ACTIVE_LESSON_TEXT = "ℹ️ Нет активного урока";

    private static final String CANCELLED_TEXT = "✅ Действие отменено";

    private static final String REGISTER = "/register";

    private static final String FIND = "/find";

    private static final String HELP = "/help";

    private static final String START = "/start";

    private static final String CANCEL = "/cancel";

    private static final String FINISH_LESSON = "/finishlesson";

    private static final String START_HINT = "Отправьте /start";

    private static final int GOLDEN_TRANSITION_COUNT = 268;

    private static final int MENU_COMMANDS_COUNT = 11;

    private static final int GOLDEN_STATES_COUNT = 36;

    private static final int EXPECTED_PAIRS_WITH_TRANSITION = 114;

    private static final int EXPECTED_PAIRS_WITHOUT_TRANSITION = 260;

    private static final int EXPECTED_REGISTER_PAIRS = 33;

    private static final int EXPECTED_CONTEXTUAL_PAIRS = 227;

    private static final Set<ChatState> REGISTRATION_STATES =
            EnumSet.of(INITIAL, AWAITING_REGISTRATION_NAME);

    private static final List<ChatState> WORD_FLOW_STATES = List.of(IN_LESSON, AWAITING_POS,
            AWAITING_TRANSLATION_CHOICE, AWAITING_MANUAL_TRANSLATION, AWAITING_DEDUP, EXERCISE_REVIEW);

    private static final List<ChatState> FIND_SCREENS = List.of(STUDENT_OPTIONS, STUDENT_DETAILS, IN_LESSON,
            AWAITING_STUDENT_NAME, STUDENT_SEARCH, EXERCISE_REVIEW, STUDENT_DICTIONARY,
            com.hydroyura.eta.chatbot.domain.chat.ChatState.STUDENT_REVIEW, ACCOUNT, SUPPORT, ADMIN_MENU);

    private static final List<ChatState> REGISTER_SCREENS = List.of(STUDENT_OPTIONS, STUDENT_DETAILS, IN_LESSON,
            ACCOUNT, SUPPORT, ADMIN_MENU, EXERCISE_REVIEW,
            com.hydroyura.eta.chatbot.domain.chat.ChatState.STUDENT_REVIEW);

    private static final List<ChatState> KEYBOARD_DEFAULT_STATES =
            List.of(IN_LESSON, AWAITING_EXERCISE_THEMATIC_TOPIC);

    private final StateMachineTestHarness harness = new StateMachineTestHarness();

    private final Map<ChatState, ActionResult> defaultResponses = new DefaultResponsesConfig().defaultResponses();

    private StateMachine stateMachine;

    private List<String> menuCommands;

    @BeforeEach
    void setUp() {
        stateMachine = harness.build(defaultResponses);
        menuCommands = BotCommands.adminList().stream().map(BotCommand::getCommand).toList();
    }

    @Test
    void everyMenuCommandWithoutTransitionShouldReturnContextualAnswer() {
        var skipped = 0;
        var alreadyRegistered = 0;
        var contextual = 0;

        for (var state : nonRegistrationStates()) {
            for (var command : menuCommands) {
                if (stateMachine.hasCommand(state, command)) {
                    skipped++;
                    continue;
                }

                var chat = chat(state);
                var stateBefore = chat.getState();
                var contextBefore = chat.contextView();

                var result = stateMachine.applyAction(chat, new Action.Command(command));

                var expectedText = REGISTER.equals(command)
                        ? ALREADY_REGISTERED_TEXT
                        : TEMPLATE.formatted(command);
                assertThat(result).as("%s from %s", command, state).isInstanceOf(ActionResult.TextResponse.class);
                var textResponse = (ActionResult.TextResponse) result;
                assertThat(textResponse.text()).as("%s from %s", command, state).isEqualTo(expectedText);
                assertThat(textResponse.cleanupMessageId()).as("%s from %s", command, state).isNull();
                assertThat(result).as("%s from %s", command, state).isNotEqualTo(defaultResponses.get(state));
                assertThat(chat.getState()).as("state after %s from %s", command, state).isEqualTo(stateBefore);
                assertThat(chat.contextView()).as("context after %s from %s", command, state)
                        .isEqualTo(contextBefore);

                if (REGISTER.equals(command)) {
                    alreadyRegistered++;
                } else {
                    contextual++;
                }
            }
        }

        assertThat(menuCommands).hasSize(MENU_COMMANDS_COUNT);
        assertThat(skipped).as("pairs with registered transition").isEqualTo(EXPECTED_PAIRS_WITH_TRANSITION);
        assertThat(alreadyRegistered).as("/register pairs without transition").isEqualTo(EXPECTED_REGISTER_PAIRS);
        assertThat(contextual).as("contextual answer pairs").isEqualTo(EXPECTED_CONTEXTUAL_PAIRS);
        assertThat(alreadyRegistered + contextual).as("pairs without transition")
                .isEqualTo(EXPECTED_PAIRS_WITHOUT_TRANSITION);
    }

    @Test
    void findShouldGetContextualAnswerFromListedScreens() {
        for (var state : FIND_SCREENS) {
            var chat = chat(state);
            var stateBefore = chat.getState();
            var contextBefore = chat.contextView();

            var result = stateMachine.applyAction(chat, new Action.Command(FIND));

            assertThat(textOf(result)).as("/find from %s", state).isEqualTo(TEMPLATE.formatted(FIND));
            assertThat(textOf(result)).as("/find from %s", state).isNotEqualTo(USE_BUTTONS_BELOW_TEXT);
            assertThat(result).as("/find from %s", state).isNotEqualTo(defaultResponses.get(state));
            assertThat(chat.getState()).as("/find from %s", state).isEqualTo(stateBefore);
            assertThat(chat.contextView()).as("/find from %s", state).isEqualTo(contextBefore);
        }
    }

    @Test
    void registerShouldAnswerAlreadyRegisteredOnTeacherScreens() {
        for (var state : REGISTER_SCREENS) {
            var chat = chat(state);
            var stateBefore = chat.getState();
            var contextBefore = chat.contextView();

            var result = stateMachine.applyAction(chat, new Action.Command(REGISTER));

            assertThat(result).as("/register from %s", state)
                    .isEqualTo(new ActionResult.TextResponse(ALREADY_REGISTERED_TEXT));
            assertThat(chat.getState()).as("/register from %s", state).isEqualTo(stateBefore);
            assertThat(chat.contextView()).as("/register from %s", state).isEqualTo(contextBefore);
        }
    }

    @Test
    void registerInActiveAndInitialShouldKeepExistingTransitions() {
        var activeChat = chat(ACTIVE);
        assertThat(stateMachine.applyAction(activeChat, new Action.Command(REGISTER)))
                .as("/register in ACTIVE keeps existing transition")
                .isEqualTo(new ActionResult.TextResponse(ALREADY_REGISTERED_TEXT));
        assertThat(activeChat.getState()).isEqualTo(ACTIVE);

        var initialChat = chat(INITIAL);
        assertThat(stateMachine.applyAction(initialChat, new Action.Command(REGISTER)))
                .as("/register in INITIAL keeps existing transition")
                .isEqualTo(new ActionResult.TextResponse(ENTER_YOUR_NAME_TEXT));
        assertThat(initialChat.getState()).isEqualTo(AWAITING_REGISTRATION_NAME);
    }

    @Test
    void helpOutsideItsScreensShouldGetContextualAnswerAndKeepExistingTransitions() {
        for (var state : List.of(STUDENT_OPTIONS, ACCOUNT)) {
            var chat = chat(state);

            var result = stateMachine.applyAction(chat, new Action.Command(HELP));

            assertThat(result).as("/help from %s", state)
                    .isEqualTo(new ActionResult.TextResponse(TEMPLATE.formatted(HELP)));
            assertThat(chat.getState()).as("/help from %s", state).isEqualTo(state);
        }

        var initialChat = chat(INITIAL);
        assertThat(stateMachine.applyAction(initialChat, new Action.Command(HELP)))
                .as("/help in INITIAL keeps existing transition")
                .isEqualTo(new ActionResult.TextResponse(WELCOME_TEXT));
        assertThat(initialChat.getState()).isEqualTo(INITIAL);

        var lessonChat = chat(IN_LESSON);
        assertThat(stateMachine.applyAction(lessonChat, new Action.Command(HELP)))
                .as("/help in IN_LESSON keeps transition (equals default, F2)")
                .isEqualTo(defaultResponses.get(IN_LESSON));
        assertThat(lessonChat.getState()).isEqualTo(IN_LESSON);

        var activeChat = chat(ACTIVE);
        var helpResult = stateMachine.applyAction(activeChat, new Action.Command(HELP));
        assertThat(helpResult).as("/help in ACTIVE renders reference screen")
                .isEqualTo(HelpView.reference());
        assertThat(textOf(helpResult)).as("/help in ACTIVE text is onboarding review")
                .isEqualTo(com.hydroyura.eta.chatbot.view.Messages.ONBOARDING_REVIEW)
                .isNotEqualTo(TEMPLATE.formatted(HELP));
        assertThat(activeChat.getState()).isEqualTo(ACTIVE);

        var listChat = chat(STUDENTS_LIST);
        assertThat(textOf(stateMachine.applyAction(listChat, new Action.Command(HELP))))
                .as("/help in STUDENTS_LIST renders list")
                .isNotBlank()
                .isNotEqualTo(TEMPLATE.formatted(HELP));
        assertThat(listChat.getState()).isEqualTo(STUDENTS_LIST);
    }

    @Test
    void sameTemplateShouldApplyInsideOwnFlow() {
        var cases = Map.of(
                ADMIN_MENU, "/admin",
                ACCOUNT, "/account",
                SUPPORT, "/support",
                AWAITING_STUDENT_NAME, "/new",
                STUDENT_SEARCH, FIND);

        for (var entry : cases.entrySet()) {
            var chat = chat(entry.getKey());
            var stateBefore = chat.getState();
            var contextBefore = chat.contextView();

            var result = stateMachine.applyAction(chat, new Action.Command(entry.getValue()));

            assertThat(result).as("%s from %s", entry.getValue(), entry.getKey())
                    .isEqualTo(new ActionResult.TextResponse(TEMPLATE.formatted(entry.getValue())));
            assertThat(chat.getState()).as("%s from %s", entry.getValue(), entry.getKey()).isEqualTo(stateBefore);
            assertThat(chat.contextView()).as("%s from %s", entry.getValue(), entry.getKey())
                    .isEqualTo(contextBefore);
        }
    }

    @Test
    void initialStateBehaviourShouldStayUnchanged() {
        for (var command : List.of(FIND, "/new", "/list", "/account", FINISH_LESSON, "/support", "/admin")) {
            var chat = chat(INITIAL);

            var result = stateMachine.applyAction(chat, new Action.Command(command));

            assertThat(result).as("%s in INITIAL", command).isEqualTo(new ActionResult.TextResponse(WELCOME_TEXT));
            assertThat(textOf(result)).as("%s in INITIAL", command).doesNotContain(START_HINT);
            assertThat(chat.getState()).as("%s in INITIAL", command).isEqualTo(INITIAL);
        }

        for (var command : List.of(START, HELP)) {
            var chat = chat(INITIAL);

            var result = stateMachine.applyAction(chat, new Action.Command(command));

            assertThat(result).as("%s in INITIAL", command).isEqualTo(new ActionResult.TextResponse(WELCOME_TEXT));
            assertThat(chat.getState()).as("%s in INITIAL", command).isEqualTo(INITIAL);
        }

        var cancelChat = chat(INITIAL);
        assertThat(stateMachine.applyAction(cancelChat, new Action.Command(CANCEL)))
                .as("/cancel in INITIAL keeps no-op transition (R8, F1)")
                .isEqualTo(new ActionResult.TextResponse(NOTHING_TO_CANCEL_TEXT));
        assertThat(cancelChat.getState()).isEqualTo(INITIAL);
    }

    @Test
    void awaitingRegistrationNameBehaviourShouldStayUnchanged() {
        for (var command : List.of(REGISTER, HELP, "/new", "/list", FIND, "/account", "/support", "/admin")) {
            var chat = chat(AWAITING_REGISTRATION_NAME);

            var result = stateMachine.applyAction(chat, new Action.Command(command));

            assertThat(result).as("%s in AWAITING_REGISTRATION_NAME", command)
                    .isEqualTo(new ActionResult.TextResponse(ENTER_YOUR_NAME_TEXT));
            assertThat(textOf(result)).as("%s in AWAITING_REGISTRATION_NAME", command).doesNotContain(START_HINT);
            assertThat(chat.getState()).as("%s in AWAITING_REGISTRATION_NAME", command)
                    .isEqualTo(AWAITING_REGISTRATION_NAME);
        }

        var finishChat = chat(AWAITING_REGISTRATION_NAME);
        assertThat(stateMachine.applyAction(finishChat, new Action.Command(FINISH_LESSON)))
                .as("/finishlesson in AWAITING_REGISTRATION_NAME keeps existing transition")
                .isEqualTo(new ActionResult.TextResponse(NO_ACTIVE_LESSON_TEXT));
        assertThat(finishChat.getState()).isEqualTo(AWAITING_REGISTRATION_NAME);

        var cancelChat = chat(AWAITING_REGISTRATION_NAME);
        assertThat(textOf(stateMachine.applyAction(cancelChat, new Action.Command(CANCEL))))
                .as("/cancel in AWAITING_REGISTRATION_NAME")
                .startsWith(CANCELLED_TEXT)
                .contains(WELCOME_TEXT)
                .doesNotContain(START_HINT);
        assertThat(cancelChat.getState()).isEqualTo(INITIAL);

        var startChat = chat(AWAITING_REGISTRATION_NAME);
        assertThat(textOf(stateMachine.applyAction(startChat, new Action.Command(START))))
                .as("/start in AWAITING_REGISTRATION_NAME keeps existing transition")
                .isNotBlank()
                .isNotEqualTo(TEMPLATE.formatted(START))
                .doesNotContain(START_HINT);
        assertThat(startChat.getState()).isEqualTo(ACTIVE);
    }

    @Test
    void unknownCommandsShouldKeepPreviousFallback() {
        var activeChat = chat(ACTIVE);
        assertThat(stateMachine.applyAction(activeChat, new Action.Command("/foo")))
                .as("/foo from ACTIVE")
                .isEqualTo(new ActionResult.TextResponse(UNKNOWN_COMMAND_TEXT));
        assertThat(activeChat.getState()).isEqualTo(ACTIVE);

        var optionsChat = chat(STUDENT_OPTIONS);
        assertThat(stateMachine.applyAction(optionsChat, new Action.Command("/foo")))
                .as("/foo from STUDENT_OPTIONS")
                .isEqualTo(new ActionResult.TextResponse(USE_BUTTONS_BELOW_TEXT));
        assertThat(optionsChat.getState()).isEqualTo(STUDENT_OPTIONS);

        var inputChat = chat(STUDENT_OPTIONS);
        assertThat(stateMachine.applyAction(inputChat, new Action.Input("x")))
                .as("input from STUDENT_OPTIONS")
                .isEqualTo(new ActionResult.TextResponse(USE_BUTTONS_BELOW_TEXT));
        assertThat(inputChat.getState()).isEqualTo(STUDENT_OPTIONS);

        for (var state : nonRegistrationStates()) {
            for (var command : List.of("/find@bot", "/find x")) {
                var chat = chat(state);
                var stateBefore = chat.getState();
                var contextBefore = chat.contextView();

                assertThat(stateMachine.applyAction(chat, new Action.Command(command)))
                        .as("%s from %s", command, state)
                        .isEqualTo(defaultResponses.get(state));
                assertThat(chat.getState()).as("%s from %s", command, state).isEqualTo(stateBefore);
                assertThat(chat.contextView()).as("%s from %s", command, state).isEqualTo(contextBefore);
            }
        }
    }

    @Test
    void statesWithKeyboardDefaultsShouldGetTextResponseForCommandsOnly() {
        for (var state : KEYBOARD_DEFAULT_STATES) {
            var chat = chat(state);

            var result = stateMachine.applyAction(chat, new Action.Command(FIND));

            assertThat(result).as("/find from %s is informational TextResponse", state)
                    .isInstanceOf(ActionResult.TextResponse.class)
                    .isEqualTo(new ActionResult.TextResponse(TEMPLATE.formatted(FIND)));
            assertThat(result).as("/find from %s differs from keyboard default", state)
                    .isNotEqualTo(defaultResponses.get(state));

            var callbackChat = chat(state);
            assertThat(stateMachine.applyAction(callbackChat, Action.callback("bogus", 1)))
                    .as("unmatched callback from %s keeps keyboard default", state)
                    .isEqualTo(defaultResponses.get(state));
            assertThat(callbackChat.getState()).isEqualTo(state);
        }
    }

    @Test
    void introspectionShouldStayUnchanged() {
        assertThat(stateMachine.transitionCount()).isEqualTo(GOLDEN_TRANSITION_COUNT);
        assertThat(EnumSet.allOf(ChatState.class)).hasSize(GOLDEN_STATES_COUNT);

        var withTransition = 0;
        var withoutTransition = 0;
        for (var state : nonRegistrationStates()) {
            for (var command : menuCommands) {
                if (stateMachine.hasCommand(state, command)) {
                    withTransition++;
                } else {
                    withoutTransition++;
                }
            }
        }

        assertThat(withTransition).as("pairs with command transition").isEqualTo(EXPECTED_PAIRS_WITH_TRANSITION);
        assertThat(withoutTransition).as("pairs without command transition")
                .isEqualTo(EXPECTED_PAIRS_WITHOUT_TRANSITION);

        for (var state : nonRegistrationStates()) {
            if (state == ACTIVE) {
                assertThat(stateMachine.hasCommand(state, REGISTER)).isTrue();
            } else {
                assertThat(stateMachine.hasCommand(state, REGISTER)).as("/register from %s", state).isFalse();
            }
        }
    }

    private static List<ChatState> nonRegistrationStates() {
        return EnumSet.allOf(ChatState.class).stream()
                .filter(state -> !REGISTRATION_STATES.contains(state))
                .toList();
    }

    private static Chat chat(ChatState state) {
        var chat = Chat.ofDefaults(new ChatId(1L));
        chat.updateState(state);
        chat.put(ContextKey.ACTIVE_INLINE_MENU_ID, 100);
        if (state == AWAITING_STUDENT_NAME) {
            chat.put(ContextKey.PENDING_STUDENT_NAME, "Аня");
        }
        if (WORD_FLOW_STATES.contains(state)) {
            chat.put(ContextKey.SELECTED_STUDENT_ID, "00000000-0000-0000-0000-000000000001");
            chat.put(ContextKey.WORD_VALUE, "apple");
            chat.put(ContextKey.WORD_POS, PartOfSpeech.NOUN);
            chat.putStringList(ContextKey.WORD_TRANSLATIONS, List.of("яблоко"));
        }
        return chat;
    }

    private static String textOf(ActionResult result) {
        return switch (result) {
            case ActionResult.TextResponse(var text, var cleanup) -> text;
            case ActionResult.TextWithInlineKeyboard(var text, var keyboard, var cleanup) -> text;
            case ActionResult.TextWithReplyKeyboard(var text, var keyboard, var cleanup) -> text;
            case ActionResult.EditMessageText(var messageId, var text, var keyboard) -> text;
            default -> null;
        };
    }
}
