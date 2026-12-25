package com.hydroyura.eta.chatbot.application.config;

import com.hydroyura.eta.chatbot.application.statemachine.StateMachine;
import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.chat.ChatState;
import com.hydroyura.eta.chatbot.view.Buttons;
import com.hydroyura.eta.chatbot.view.Callbacks;
import com.hydroyura.eta.chatbot.view.Commands;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static com.hydroyura.eta.chatbot.domain.chat.ChatState.ACCOUNT;
import static com.hydroyura.eta.chatbot.domain.chat.ChatState.ACTIVE;
import static com.hydroyura.eta.chatbot.domain.chat.ChatState.ADMIN_FEEDBACK;
import static com.hydroyura.eta.chatbot.domain.chat.ChatState.ADMIN_MENU;
import static com.hydroyura.eta.chatbot.domain.chat.ChatState.ADMIN_TEACHERS;
import static com.hydroyura.eta.chatbot.domain.chat.ChatState.ADMIN_TEACHER_STUDENTS;
import static com.hydroyura.eta.chatbot.domain.chat.ChatState.ADMIN_THREADS;
import static com.hydroyura.eta.chatbot.domain.chat.ChatState.ADMIN_THREAD_VIEW;
import static com.hydroyura.eta.chatbot.domain.chat.ChatState.AWAITING_CUSTOM_TOPIC;
import static com.hydroyura.eta.chatbot.domain.chat.ChatState.AWAITING_DEDUP;
import static com.hydroyura.eta.chatbot.domain.chat.ChatState.AWAITING_EXERCISE_REMARK;
import static com.hydroyura.eta.chatbot.domain.chat.ChatState.AWAITING_EXERCISE_THEMATIC_TOPIC;
import static com.hydroyura.eta.chatbot.domain.chat.ChatState.AWAITING_EXERCISE_TOPIC;
import static com.hydroyura.eta.chatbot.domain.chat.ChatState.AWAITING_EXERCISE_TOPIC_CONFIRM;
import static com.hydroyura.eta.chatbot.domain.chat.ChatState.AWAITING_EXERCISE_TYPE;
import static com.hydroyura.eta.chatbot.domain.chat.ChatState.AWAITING_EXERCISE_WORD_SELECTION;
import static com.hydroyura.eta.chatbot.domain.chat.ChatState.EXERCISE_REVIEW;
import static com.hydroyura.eta.chatbot.domain.chat.ChatState.AWAITING_MANUAL_TRANSLATION;
import static com.hydroyura.eta.chatbot.domain.chat.ChatState.AWAITING_POS;
import static com.hydroyura.eta.chatbot.domain.chat.ChatState.AWAITING_REGISTRATION_NAME;
import static com.hydroyura.eta.chatbot.domain.chat.ChatState.AWAITING_STUDENT_DELETE;
import static com.hydroyura.eta.chatbot.domain.chat.ChatState.AWAITING_STUDENT_LEVEL;
import static com.hydroyura.eta.chatbot.domain.chat.ChatState.AWAITING_STUDENT_LEVEL_CHANGE;
import static com.hydroyura.eta.chatbot.domain.chat.ChatState.AWAITING_STUDENT_NAME;
import static com.hydroyura.eta.chatbot.domain.chat.ChatState.AWAITING_TRANSLATION_CHOICE;
import static com.hydroyura.eta.chatbot.domain.chat.ChatState.INITIAL;
import static com.hydroyura.eta.chatbot.domain.chat.ChatState.IN_LESSON;
import static com.hydroyura.eta.chatbot.domain.chat.ChatState.STUDENT_DETAILS;
import static com.hydroyura.eta.chatbot.domain.chat.ChatState.STUDENT_DICTIONARY;
import static com.hydroyura.eta.chatbot.domain.chat.ChatState.STUDENT_OPTIONS;
import static com.hydroyura.eta.chatbot.domain.chat.ChatState.STUDENT_PROGRESS;
import static com.hydroyura.eta.chatbot.domain.chat.ChatState.STUDENT_PROGRESS_LESSON;
import static com.hydroyura.eta.chatbot.domain.chat.ChatState.STUDENT_REVIEW;
import static com.hydroyura.eta.chatbot.domain.chat.ChatState.STUDENT_SEARCH;
import static com.hydroyura.eta.chatbot.domain.chat.ChatState.STUDENTS_LIST;
import static com.hydroyura.eta.chatbot.domain.chat.ChatState.SUPPORT;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Полная golden-таблица переходов, снятая с pre-refactor {@code StateMachineConfig}.
 *
 * <p>Каждая пара (состояние, тип триггера, триггер) проверяется через read-only introspection
 * {@link StateMachine}; суммарное число переходов сверяется с эталонным 266, поэтому потеря,
 * перезапись или появление постороннего перехода делают тест красным.</p>
 */
class StateMachineTransitionSetTest {

    private StateMachine stateMachine;

    @BeforeEach
    void setUp() {
        stateMachine = new StateMachineTestHarness().build(Map.<ChatState, ActionResult>of());
    }

    @Test
    void transitionSetShouldMatchGoldenTable() {
        var commands = commandPairs();
        var buttons = buttonPairs();
        var callbacks = callbackPairs();
        var inputs = inputStates();

        for (var pair : commands) {
            assertThat(stateMachine.hasCommand(pair.state(), pair.trigger()))
                    .as("command %s from %s", pair.trigger(), pair.state())
                    .isTrue();
        }
        for (var pair : buttons) {
            assertThat(stateMachine.hasButton(pair.state(), pair.trigger()))
                    .as("button %s from %s", pair.trigger(), pair.state())
                    .isTrue();
        }
        for (var pair : callbacks) {
            assertThat(stateMachine.hasCallback(pair.state(), pair.trigger()))
                    .as("callback %s from %s", pair.trigger(), pair.state())
                    .isTrue();
        }
        for (var state : inputs) {
            assertThat(stateMachine.hasInput(state)).as("input from %s", state).isTrue();
        }

        var expected = commands.size() + buttons.size() + callbacks.size() + inputs.size();
        assertThat(expected).as("golden table self-check").isEqualTo(268);
        assertThat(stateMachine.transitionCount()).as("transition count").isEqualTo(expected);
    }

    @Test
    void startShouldBeRegisteredInAllStates() {
        for (var state : ChatState.values()) {
            assertThat(stateMachine.hasCommand(state, Commands.START))
                    .as("/start from %s", state)
                    .isTrue();
        }
        assertThat(stateMachine.hasCommand(INITIAL, Commands.START)).isTrue();
    }

    @Test
    void cancelShouldBeRegisteredInAllStates() {
        for (var state : ChatState.values()) {
            assertThat(stateMachine.hasCommand(state, Commands.CANCEL))
                    .as("/cancel from %s", state)
                    .isTrue();
        }
    }

    @Test
    void finishLessonAndLessonCallbackShouldBeRegisteredInAllNonInitialStates() {
        for (var state : ChatState.values()) {
            if (state == INITIAL) {
                assertThat(stateMachine.hasCommand(state, Commands.FINISH_LESSON))
                        .as("/finishlesson must not be registered in INITIAL")
                        .isFalse();
                assertThat(stateMachine.hasButton(state, Buttons.FINISH_LESSON))
                        .as("finish button must not be registered in INITIAL")
                        .isFalse();
                assertThat(stateMachine.hasCallback(state, Callbacks.LESSON))
                        .as("lesson callback must not be registered in INITIAL")
                        .isFalse();
                continue;
            }
            assertThat(stateMachine.hasCommand(state, Commands.FINISH_LESSON))
                    .as("/finishlesson from %s", state)
                    .isTrue();
            assertThat(stateMachine.hasButton(state, Buttons.FINISH_LESSON))
                    .as("finish button from %s", state)
                    .isTrue();
            assertThat(stateMachine.hasCallback(state, Callbacks.LESSON))
                    .as("lesson callback from %s", state)
                    .isTrue();
        }
        assertThat(EnumSet.allOf(ChatState.class)).hasSize(36);
    }

    private List<Pair> commandPairs() {
        var pairs = new ArrayList<Pair>();
        // флоу-команды, кроме /start (перечислен ниже для всех состояний)
        pairs.add(new Pair(INITIAL, Commands.REGISTER));
        pairs.add(new Pair(INITIAL, Commands.HELP));
        pairs.add(new Pair(ACTIVE, Commands.NEW));
        pairs.add(new Pair(ACTIVE, Commands.REGISTER));
        pairs.add(new Pair(ACTIVE, Commands.LIST));
        pairs.add(new Pair(ACTIVE, Commands.HELP));
        pairs.add(new Pair(ACTIVE, Commands.FIND));
        pairs.add(new Pair(ACTIVE, Commands.SUPPORT));
        pairs.add(new Pair(ACTIVE, Commands.ADMIN));
        pairs.add(new Pair(ACTIVE, Commands.ACCOUNT));
        pairs.add(new Pair(STUDENTS_LIST, Commands.NEW));
        pairs.add(new Pair(STUDENTS_LIST, Commands.LIST));
        pairs.add(new Pair(STUDENTS_LIST, Commands.HELP));
        pairs.add(new Pair(IN_LESSON, Commands.FINISH_LESSON));
        pairs.add(new Pair(IN_LESSON, Commands.HELP));
        // /finishlesson во всех не-INITIAL состояниях, кроме уже перечисленного IN_LESSON
        for (var state : ChatState.values()) {
            if (state != INITIAL && state != IN_LESSON) {
                pairs.add(new Pair(state, Commands.FINISH_LESSON));
            }
        }

        // /start для всех состояний (INITIAL — через OnboardingFlowRegistrar, остальные — StartFlowRegistrar)
        for (var state : ChatState.values()) {
            pairs.add(new Pair(state, Commands.START));
        }
        // /cancel для всех состояний
        for (var state : ChatState.values()) {
            pairs.add(new Pair(state, Commands.CANCEL));
        }
        return pairs;
    }

    private List<Pair> buttonPairs() {
        var pairs = new ArrayList<Pair>();
        pairs.add(new Pair(ACTIVE, Buttons.NEW_STUDENT));
        pairs.add(new Pair(ACTIVE, Buttons.LIST_STUDENT));
        pairs.add(new Pair(ACTIVE, Buttons.FIND_STUDENT));
        pairs.add(new Pair(ACTIVE, Buttons.ACCOUNT));
        pairs.add(new Pair(ACTIVE, Buttons.ADMIN_PANEL));
        pairs.add(new Pair(STUDENTS_LIST, Buttons.NEW_STUDENT));
        pairs.add(new Pair(IN_LESSON, Buttons.FINISH_LESSON));
        // кнопка завершения урока во всех не-INITIAL состояниях, кроме уже перечисленного IN_LESSON
        for (var state : ChatState.values()) {
            if (state != INITIAL && state != IN_LESSON) {
                pairs.add(new Pair(state, Buttons.FINISH_LESSON));
            }
        }
        return pairs;
    }

    private List<Pair> callbackPairs() {
        var pairs = new ArrayList<>(List.of(
                new Pair(AWAITING_STUDENT_LEVEL, Callbacks.LEVEL),
                new Pair(ACTIVE, Callbacks.MAIN_MENU),
                new Pair(ACTIVE, Callbacks.VIDEOS),
                new Pair(ACCOUNT, Callbacks.VIDEOS),
                new Pair(STUDENTS_LIST, Callbacks.STUDENT),
                new Pair(STUDENTS_LIST, Callbacks.BACK),
                new Pair(STUDENTS_LIST, Callbacks.NEW_STUDENT),
                new Pair(STUDENT_OPTIONS, Callbacks.ACTION),
                new Pair(STUDENT_OPTIONS, Callbacks.REVIEW),
                new Pair(STUDENT_REVIEW, Callbacks.REVIEW),
                new Pair(STUDENT_DETAILS, Callbacks.DETAILS),
                new Pair(STUDENT_DETAILS, Callbacks.LEVEL_CHANGE),
                new Pair(STUDENT_DETAILS, Callbacks.STUDENT_DELETE),
                new Pair(STUDENT_DETAILS, Callbacks.PROGRESS),
                new Pair(STUDENT_PROGRESS, Callbacks.PROGRESS_PERIOD),
                new Pair(STUDENT_PROGRESS, Callbacks.PROGRESS_PAGE),
                new Pair(STUDENT_PROGRESS, Callbacks.PROGRESS_LESSON),
                new Pair(STUDENT_PROGRESS, Callbacks.PROGRESS_PDF),
                new Pair(STUDENT_PROGRESS, Callbacks.PROGRESS_BACK),
                new Pair(STUDENT_PROGRESS_LESSON, Callbacks.PROGRESS_BACK),
                new Pair(AWAITING_STUDENT_DELETE, Callbacks.STUDENT_DELETE_CONFIRM),
                new Pair(AWAITING_STUDENT_DELETE, Callbacks.BACK),
                new Pair(AWAITING_STUDENT_LEVEL_CHANGE, Callbacks.LEVEL),
                new Pair(AWAITING_STUDENT_LEVEL_CHANGE, Callbacks.BACK),
                new Pair(AWAITING_POS, Callbacks.POS),
                new Pair(AWAITING_TRANSLATION_CHOICE, Callbacks.TRANSLATION),
                new Pair(AWAITING_TRANSLATION_CHOICE, Callbacks.POS_CHANGE),
                new Pair(AWAITING_DEDUP, Callbacks.DEDUP),
                new Pair(STUDENT_SEARCH, Callbacks.STUDENT),
                new Pair(STUDENT_SEARCH, Callbacks.BACK),
                new Pair(AWAITING_EXERCISE_TYPE, Callbacks.EXERCISE),
                new Pair(AWAITING_EXERCISE_TOPIC, Callbacks.TOPIC_NAV),
                new Pair(AWAITING_EXERCISE_TOPIC, Callbacks.TOPIC),
                new Pair(AWAITING_EXERCISE_TOPIC, Callbacks.TOPIC_SEARCH),
                new Pair(AWAITING_EXERCISE_TOPIC, Callbacks.TOPIC_SELF),
                new Pair(AWAITING_EXERCISE_TOPIC, Callbacks.TOPIC_PAGE),
                new Pair(AWAITING_CUSTOM_TOPIC, Callbacks.TOPIC_CONFIRM),
                new Pair(AWAITING_EXERCISE_TOPIC_CONFIRM, Callbacks.TOPIC_CONFIRM),
                new Pair(AWAITING_EXERCISE_TOPIC_CONFIRM, Callbacks.TOPIC_CATALOG),
                new Pair(AWAITING_EXERCISE_THEMATIC_TOPIC, Callbacks.TOPIC_SKIP),
                new Pair(STUDENT_DICTIONARY, Callbacks.WORD_DICTIONARY_PAGE),
                new Pair(STUDENT_DICTIONARY, Callbacks.WORD_DICTIONARY_PDF),
                new Pair(STUDENT_DICTIONARY, Callbacks.WORD_RESET),
                new Pair(STUDENT_DICTIONARY, Callbacks.WORD_DICTIONARY_BACK),
                new Pair(AWAITING_EXERCISE_WORD_SELECTION, Callbacks.EXERCISE_WORD),
                new Pair(AWAITING_EXERCISE_WORD_SELECTION, Callbacks.EXERCISE_WORD_FILTER),
                new Pair(AWAITING_EXERCISE_WORD_SELECTION, Callbacks.EXERCISE_WORD_PAGE),
                new Pair(AWAITING_EXERCISE_WORD_SELECTION, Callbacks.EXERCISE_WORD_DONE),
                new Pair(AWAITING_EXERCISE_WORD_SELECTION, Callbacks.EXERCISE_WORD_CONTINUE),
                new Pair(AWAITING_EXERCISE_WORD_SELECTION, Callbacks.EXERCISE_WORD_ALERT_BACK),
                new Pair(AWAITING_EXERCISE_WORD_SELECTION, Callbacks.EXERCISE_WORD_SELECTION_BACK),
                new Pair(EXERCISE_REVIEW, Callbacks.EXERCISE_REVIEW),
                new Pair(ACCOUNT, Callbacks.ACCOUNT),
                new Pair(SUPPORT, Callbacks.SUPPORT),
                new Pair(ADMIN_MENU, Callbacks.ADMIN),
                new Pair(ADMIN_TEACHERS, Callbacks.ADMIN),
                new Pair(ADMIN_TEACHER_STUDENTS, Callbacks.ADMIN),
                new Pair(ADMIN_THREADS, Callbacks.ADMIN),
                new Pair(ADMIN_THREAD_VIEW, Callbacks.ADMIN),
                new Pair(ADMIN_FEEDBACK, Callbacks.ADMIN)));
        // глобальный callback-префикс lesson во всех не-INITIAL состояниях
        for (var state : ChatState.values()) {
            if (state != INITIAL) {
                pairs.add(new Pair(state, Callbacks.LESSON));
            }
        }
        return pairs;
    }

    private List<ChatState> inputStates() {
        return List.of(
                AWAITING_REGISTRATION_NAME,
                AWAITING_STUDENT_NAME,
                IN_LESSON,
                AWAITING_MANUAL_TRANSLATION,
                STUDENT_SEARCH,
                AWAITING_EXERCISE_TOPIC,
                AWAITING_CUSTOM_TOPIC,
                AWAITING_EXERCISE_THEMATIC_TOPIC,
                AWAITING_EXERCISE_REMARK,
                SUPPORT,
                ADMIN_THREAD_VIEW);
    }

    private record Pair(ChatState state, String trigger) {
    }
}
