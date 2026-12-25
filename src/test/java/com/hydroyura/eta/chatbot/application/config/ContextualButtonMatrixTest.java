package com.hydroyura.eta.chatbot.application.config;

import com.hydroyura.eta.chatbot.application.statemachine.StateMachine;
import com.hydroyura.eta.chatbot.domain.action.Action;
import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.chat.Chat;
import com.hydroyura.eta.chatbot.domain.chat.ChatId;
import com.hydroyura.eta.chatbot.domain.chat.ChatState;
import com.hydroyura.eta.chatbot.domain.chat.ContextKey;
import com.hydroyura.eta.chatbot.view.Buttons;
import com.hydroyura.eta.chatbot.view.Callbacks;
import com.hydroyura.eta.chatbot.view.DefaultResponsesConfig;
import com.hydroyura.eta.chatbot.view.Messages;
import com.hydroyura.eta.dictionary.api.dictionary.DictionaryStats;
import com.hydroyura.eta.dictionary.api.word.PartOfSpeech;
import com.hydroyura.eta.student.api.student.CefrLevel;
import com.hydroyura.eta.student.api.student.StudentDetails;
import java.lang.reflect.Modifier;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static com.hydroyura.eta.chatbot.domain.chat.ChatState.AWAITING_CUSTOM_TOPIC;
import static com.hydroyura.eta.chatbot.domain.chat.ChatState.AWAITING_DEDUP;
import static com.hydroyura.eta.chatbot.domain.chat.ChatState.AWAITING_EXERCISE_THEMATIC_TOPIC;
import static com.hydroyura.eta.chatbot.domain.chat.ChatState.AWAITING_EXERCISE_TOPIC;
import static com.hydroyura.eta.chatbot.domain.chat.ChatState.AWAITING_EXERCISE_TOPIC_CONFIRM;
import static com.hydroyura.eta.chatbot.domain.chat.ChatState.AWAITING_EXERCISE_TYPE;
import static com.hydroyura.eta.chatbot.domain.chat.ChatState.AWAITING_MANUAL_TRANSLATION;
import static com.hydroyura.eta.chatbot.domain.chat.ChatState.AWAITING_POS;
import static com.hydroyura.eta.chatbot.domain.chat.ChatState.AWAITING_REGISTRATION_NAME;
import static com.hydroyura.eta.chatbot.domain.chat.ChatState.AWAITING_STUDENT_NAME;
import static com.hydroyura.eta.chatbot.domain.chat.ChatState.AWAITING_TRANSLATION_CHOICE;
import static com.hydroyura.eta.chatbot.domain.chat.ChatState.EXERCISE_REVIEW;
import static com.hydroyura.eta.chatbot.domain.chat.ChatState.INITIAL;
import static com.hydroyura.eta.chatbot.domain.chat.ChatState.IN_LESSON;
import static com.hydroyura.eta.chatbot.domain.chat.ChatState.STUDENT_DETAILS;
import static com.hydroyura.eta.chatbot.domain.chat.ChatState.STUDENT_OPTIONS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Исчерпывающая матрица «состояние × известная кнопка/callback» на production-сборке
 * стейт-машины ({@link StateMachineTestHarness} + {@link DefaultResponsesConfig}) с реальным
 * контекстным ответом на неактуальную кнопку (issue #151, design D4/D11, test-plan TP-38…TP-47).
 *
 * <p>Ожидаемые тексты заданы литералами (а не константами {@code Messages}), чтобы тест
 * компилировался и на исходном main-коде, где это возможно.</p>
 */
class ContextualButtonMatrixTest {

    private static final String BUTTON_NOT_ACTIVE_TEXT =
            "ℹ️ Эта кнопка неактуальна на текущем экране\n\nОтправьте /start, чтобы вернуться в главное меню.";

    private static final String USE_BUTTONS_BELOW_TEXT = "Используйте кнопки ниже";

    private static final String START_HINT = "Отправьте /start";

    private static final int GOLDEN_TRANSITION_COUNT = 268;

    private static final int GOLDEN_STATES_COUNT = 36;

    private static final int NON_REGISTRATION_STATES_COUNT = 34;

    private static final int KNOWN_CALLBACK_PREFIXES_COUNT = 47;

    private static final int REPLY_BUTTONS_COUNT = 6;

    private static final int EXPECTED_CALLBACK_PAIRS_WITH_TRANSITION = 94;

    private static final int EXPECTED_CALLBACK_CONTEXTUAL_PAIRS = 1504;

    private static final int EXPECTED_BUTTON_PAIRS_WITH_TRANSITION = 40;

    private static final int EXPECTED_BUTTON_CONTEXTUAL_PAIRS = 164;

    private static final Set<ChatState> REGISTRATION_STATES = EnumSet.of(INITIAL,
            AWAITING_REGISTRATION_NAME);

    private static final List<ChatState> WORD_FLOW_STATES = List.of(IN_LESSON, AWAITING_POS,
            AWAITING_TRANSLATION_CHOICE, AWAITING_MANUAL_TRANSLATION, AWAITING_DEDUP, EXERCISE_REVIEW);

    private static final List<ChatState> KEYBOARD_DEFAULT_STATES =
            List.of(IN_LESSON, AWAITING_EXERCISE_THEMATIC_TOPIC);

    private final StateMachineTestHarness harness = new StateMachineTestHarness();

    private final Map<ChatState, ActionResult> defaultResponses = new DefaultResponsesConfig().defaultResponses();

    private StateMachine stateMachine;

    private List<String> knownPrefixes;

    @BeforeEach
    void setUp() {
        stateMachine = harness.build(defaultResponses);
        knownPrefixes = knownPrefixes();
    }

    @Test
    void callbackMatrixShouldReturnContextualAnswerForKnownPrefixesWithoutTransition() {
        var skipped = 0;
        var contextual = 0;

        for (var state : nonRegistrationStates()) {
            for (var prefix : knownPrefixes) {
                if (stateMachine.hasCallback(state, prefix)) {
                    skipped++;
                    continue;
                }

                var chat = chat(state);
                var stateBefore = chat.getState();
                var contextBefore = chat.contextView();

                var result = stateMachine.applyAction(chat, Action.callback(prefix + ":probe", 1));

                assertThat(result).as("callback %s from %s", prefix, state)
                        .isEqualTo(new ActionResult.TextResponse(BUTTON_NOT_ACTIVE_TEXT));
                assertThat(((ActionResult.TextResponse) result).cleanupMessageId())
                        .as("callback %s from %s", prefix, state).isNull();
                assertThat(result).as("callback %s from %s differs from default", prefix, state)
                        .isNotEqualTo(defaultResponses.get(state));
                assertThat(chat.getState()).as("state after %s from %s", prefix, state).isEqualTo(stateBefore);
                assertThat(chat.contextView()).as("context after %s from %s", prefix, state)
                        .isEqualTo(contextBefore);
                contextual++;
            }
        }

        assertThat(knownPrefixes).hasSize(KNOWN_CALLBACK_PREFIXES_COUNT);
        assertThat(skipped).as("pairs with registered callback transition")
                .isEqualTo(EXPECTED_CALLBACK_PAIRS_WITH_TRANSITION);
        assertThat(contextual).as("contextual answer callback pairs")
                .isEqualTo(EXPECTED_CALLBACK_CONTEXTUAL_PAIRS);
        assertThat(skipped + contextual)
                .isEqualTo(NON_REGISTRATION_STATES_COUNT * KNOWN_CALLBACK_PREFIXES_COUNT);
    }

    @Test
    void replyButtonMatrixShouldReturnContextualAnswerForLegacyButtonsWithoutTransition() {
        var skipped = 0;
        var contextual = 0;

        for (var state : nonRegistrationStates()) {
            for (var buttonText : Buttons.REPLY_BUTTONS) {
                if (stateMachine.hasButton(state, buttonText)) {
                    skipped++;
                    continue;
                }

                var chat = chat(state);
                var stateBefore = chat.getState();
                var contextBefore = chat.contextView();

                var result = stateMachine.applyAction(chat, new Action.Button(buttonText));

                assertThat(result).as("button %s from %s", buttonText, state)
                        .isEqualTo(new ActionResult.TextResponse(BUTTON_NOT_ACTIVE_TEXT));
                assertThat(chat.getState()).as("state after %s from %s", buttonText, state)
                        .isEqualTo(stateBefore);
                assertThat(chat.contextView()).as("context after %s from %s", buttonText, state)
                        .isEqualTo(contextBefore);
                contextual++;
            }
        }

        assertThat(Buttons.REPLY_BUTTONS).hasSize(REPLY_BUTTONS_COUNT);
        assertThat(skipped).as("pairs with registered button transition")
                .isEqualTo(EXPECTED_BUTTON_PAIRS_WITH_TRANSITION);
        assertThat(contextual).as("contextual answer button pairs").isEqualTo(EXPECTED_BUTTON_CONTEXTUAL_PAIRS);
        assertThat(skipped + contextual)
                .isEqualTo(NON_REGISTRATION_STATES_COUNT * REPLY_BUTTONS_COUNT);
    }

    @Test
    void acceptanceExamplesShouldReturnContextualAnswer() {
        var uuid = "00000000-0000-0000-0000-000000000001";

        assertContextual(AWAITING_TRANSLATION_CHOICE, Action.callback("pos:noun", 1));
        assertContextual(AWAITING_EXERCISE_TYPE, Action.callback("action:details", 1));
        assertContextual(STUDENT_DETAILS, Action.callback("student:" + uuid, 1));
        assertContextual(AWAITING_CUSTOM_TOPIC, Action.callback("topiccatalog:present-simple", 1));
        assertContextual(IN_LESSON, Action.callback("exreview:approve", 1));
        assertContextual(STUDENT_OPTIONS, new Action.Button(Buttons.NEW_STUDENT));
        assertContextual(AWAITING_POS, new Action.Button(Buttons.ACCOUNT));
    }

    @Test
    void contextualAnswerInLessonShouldNotResendLessonKeyboard() {
        var chat = chat(IN_LESSON);

        var result = stateMachine.applyAction(chat, Action.callback("exreview:approve", 1));

        assertThat(result).isInstanceOf(ActionResult.TextResponse.class)
                .isNotEqualTo(defaultResponses.get(IN_LESSON));
        assertThat(chat.getState()).isEqualTo(IN_LESSON);
    }

    @Test
    void registrationStatesShouldKeepDefaultResponsesForKnownTriggers() {
        for (var state : REGISTRATION_STATES) {
            for (var prefix : knownPrefixes) {
                if (stateMachine.hasCallback(state, prefix)) {
                    continue;
                }
                var chat = chat(state);
                var stateBefore = chat.getState();
                var contextBefore = chat.contextView();

                var result = stateMachine.applyAction(chat, Action.callback(prefix + ":probe", 1));

                assertThat(result).as("callback %s from registration state %s", prefix, state)
                        .isEqualTo(defaultResponses.get(state));
                assertThat(textOf(result)).as("callback %s from %s", prefix, state).doesNotContain(START_HINT);
                assertThat(chat.getState()).isEqualTo(stateBefore);
                assertThat(chat.contextView()).isEqualTo(contextBefore);
            }
            for (var buttonText : Buttons.REPLY_BUTTONS) {
                if (stateMachine.hasButton(state, buttonText)) {
                    continue;
                }
                var chat = chat(state);

                var result = stateMachine.applyAction(chat, new Action.Button(buttonText));

                assertThat(result).as("button %s from registration state %s", buttonText, state)
                        .isEqualTo(defaultResponses.get(state));
                assertThat(textOf(result)).as("button %s from %s", buttonText, state).doesNotContain(START_HINT);
                assertThat(chat.getState()).isEqualTo(state);
            }
        }
    }

    @Test
    void bogusCallbackInEveryStateShouldReturnDefault() {
        for (var state : ChatState.values()) {
            var chat = chat(state);
            var stateBefore = chat.getState();
            var contextBefore = chat.contextView();

            var result = stateMachine.applyAction(chat, Action.callback("bogus", 1));

            assertThat(result).as("bogus callback from %s", state).isEqualTo(defaultResponses.get(state));
            assertThat(chat.getState()).as("state after bogus from %s", state).isEqualTo(stateBefore);
            assertThat(chat.contextView()).as("context after bogus from %s", state).isEqualTo(contextBefore);
        }

        for (var state : KEYBOARD_DEFAULT_STATES) {
            var result = stateMachine.applyAction(chat(state), Action.callback("bogus", 1));

            assertThat(result).as("keyboard default kept for %s", state).isEqualTo(defaultResponses.get(state));
        }
    }

    @Test
    void unknownButtonTextInEveryStateShouldReturnDefault() {
        for (var state : ChatState.values()) {
            var chat = chat(state);
            var stateBefore = chat.getState();
            var contextBefore = chat.contextView();

            var result = stateMachine.applyAction(chat, new Action.Button("кнопка"));

            assertThat(result).as("unknown button from %s", state).isEqualTo(defaultResponses.get(state));
            assertThat(chat.getState()).as("state after unknown button from %s", state).isEqualTo(stateBefore);
            assertThat(chat.contextView()).as("context after unknown button from %s", state)
                    .isEqualTo(contextBefore);
        }
    }

    @Test
    void compositeFallbacksShouldStayUnchanged() {
        var lessonChat = chat(STUDENT_OPTIONS);
        var lessonResult = stateMachine.applyAction(lessonChat, Action.callback("lesson:unknown", 1));
        assertThat(textOf(lessonResult)).isEqualTo(USE_BUTTONS_BELOW_TEXT);
        assertThat(lessonResult).isNotEqualTo(new ActionResult.TextResponse(BUTTON_NOT_ACTIVE_TEXT));
        assertThat(lessonChat.getState()).isEqualTo(STUDENT_OPTIONS);

        var confirmChat = chat(AWAITING_EXERCISE_TOPIC_CONFIRM);
        var confirmResult = stateMachine.applyAction(confirmChat, Action.callback("topicconfirm:whatever", 1));
        assertThat(textOf(confirmResult)).isEqualTo(Messages.TOPIC_TREE_ROOT);
        assertThat(confirmResult).isNotEqualTo(new ActionResult.TextResponse(BUTTON_NOT_ACTIVE_TEXT));
        assertThat(confirmChat.getState()).isEqualTo(AWAITING_EXERCISE_TOPIC);

        var reviewChat = chat(EXERCISE_REVIEW);
        var reviewResult = stateMachine.applyAction(reviewChat, Action.callback("exreview:bogus", 1));
        assertThat(textOf(reviewResult)).isEqualTo(USE_BUTTONS_BELOW_TEXT);
        assertThat(reviewChat.getState()).isEqualTo(EXERCISE_REVIEW);
    }

    @Test
    void pairsWithTransitionShouldNotReturnContextualAnswer() {
        var finishChat = chat(AWAITING_POS);
        var finishResult = stateMachine.applyAction(finishChat, Action.callback("lesson:finish:1", 1));
        assertThat(finishResult).isNotEqualTo(new ActionResult.TextResponse(BUTTON_NOT_ACTIVE_TEXT));

        when(harness.studentQuery.findStudentDetails(any())).thenReturn(Optional.of(
                new StudentDetails("Аня", new DictionaryStats(0, 0, 0, 0), false, CefrLevel.B1)));
        var optionsChat = chat(STUDENT_OPTIONS);
        optionsChat.put(ContextKey.SELECTED_STUDENT_ID, "00000000-0000-0000-0000-000000000001");
        optionsChat.put(ContextKey.SELECTED_STUDENT_NAME, "Аня");
        var detailsResult = stateMachine.applyAction(optionsChat, Action.callback("action:details", 1));
        assertThat(detailsResult).isNotEqualTo(new ActionResult.TextResponse(BUTTON_NOT_ACTIVE_TEXT));
        assertThat(optionsChat.getState()).isEqualTo(STUDENT_DETAILS);
    }

    @Test
    void contextualAnswerShouldKeepPrefilledChatByteForByteAndNotTouchPorts() {
        var chat = chat(STUDENT_OPTIONS);
        chat.put(ContextKey.SELECTED_STUDENT_ID, "00000000-0000-0000-0000-000000000001");
        chat.put(ContextKey.ACTIVE_INLINE_MENU_ID, 55);
        chat.put(ContextKey.WORD_VALUE, "apple");
        var stateBefore = chat.getState();
        var contextBefore = chat.contextView();

        var result = stateMachine.applyAction(chat, Action.callback("exreview:approve", 1));

        assertThat(result).isEqualTo(new ActionResult.TextResponse(BUTTON_NOT_ACTIVE_TEXT));
        assertThat(chat.getState()).isEqualTo(stateBefore);
        assertThat(chat.contextView()).isEqualTo(contextBefore);
        assertThat(chat.get(ContextKey.ACTIVE_INLINE_MENU_ID, Integer.class)).isEqualTo(55);
        verifyNoInteractions(harness.studentQuery, harness.wordTranslator, harness.deleteStudent,
                harness.findActiveLesson, harness.generateExercise, harness.addWordToDictionary);
    }

    @Test
    void introspectionShouldStayGolden() {
        assertThat(stateMachine.transitionCount()).isEqualTo(GOLDEN_TRANSITION_COUNT);
        assertThat(stateMachine.isReady()).isTrue();
        assertThat(EnumSet.allOf(ChatState.class)).hasSize(GOLDEN_STATES_COUNT);

        for (var state : nonRegistrationStates()) {
            for (var prefix : knownPrefixes) {
                if (!stateMachine.hasCallback(state, prefix)) {
                    assertThat(stateMachine.hasCallback(state, prefix))
                            .as("hasCallback(%s, %s)", state, prefix).isFalse();
                }
            }
        }
        assertThat(stateMachine.hasCallback(STUDENT_DETAILS, "pos")).isFalse();
        assertThat(stateMachine.hasButton(STUDENT_OPTIONS, Buttons.NEW_STUDENT)).isFalse();
    }

    private void assertContextual(ChatState state, Action action) {
        var chat = chat(state);
        var stateBefore = chat.getState();
        var contextBefore = chat.contextView();

        var result = stateMachine.applyAction(chat, action);

        assertThat(result).as("%s from %s", action, state)
                .isEqualTo(new ActionResult.TextResponse(BUTTON_NOT_ACTIVE_TEXT));
        assertThat(((ActionResult.TextResponse) result).cleanupMessageId())
                .as("%s from %s", action, state).isNull();
        assertThat(result).as("%s from %s differs from default", action, state)
                .isNotEqualTo(defaultResponses.get(state));
        assertThat(chat.getState()).as("state after %s from %s", action, state).isEqualTo(stateBefore);
        assertThat(chat.contextView()).as("context after %s from %s", action, state).isEqualTo(contextBefore);
    }

    private List<String> knownPrefixes() {
        var prefixes = new TreeSet<String>();
        for (var field : Callbacks.class.getDeclaredFields()) {
            if (!Modifier.isStatic(field.getModifiers()) || field.getType() != String.class) {
                continue;
            }
            try {
                var value = (String) field.get(null);
                if (stateMachine.isKnownCallback(value)) {
                    prefixes.add(value);
                }
            } catch (IllegalAccessException e) {
                throw new IllegalStateException(e);
            }
        }
        return List.copyOf(prefixes);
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
