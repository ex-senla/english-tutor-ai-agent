package com.hydroyura.eta.chatbot.view;

import com.hydroyura.eta.chatbot.domain.action.Action;
import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.chat.ChatState;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit-тесты правила контекстного ответа на команду нативного меню вне её экрана (issue #129,
 * design D3).
 */
class ContextualCommandResponderTest {

    private static final String ALREADY_REGISTERED_TEXT =
            "Вы уже зарегистрированы. Личный кабинет — /account, список команд — /help";

    private static final String TEMPLATE =
            "Команда %s доступна из главного меню. Отправьте /start, чтобы вернуться в главное меню.";

    private static final List<String> MENU = List.of("/start", "/register", "/help", "/new", "/list", "/find",
            "/account", "/cancel", "/finishlesson", "/support", "/admin");

    private static final List<String> UNKNOWN_COMMANDS = Arrays.asList("/foo", "/find@bot", "/find x", null);

    private static final Set<ChatState> REGISTRATION_STATES =
            EnumSet.of(ChatState.INITIAL, ChatState.AWAITING_REGISTRATION_NAME);

    private final ContextualCommandResponder responder = new ContextualCommandResponder();

    @ParameterizedTest(name = "{0} + {1} -> empty")
    @MethodSource("registrationStateAndAnyCommand")
    void shouldNotRespondInRegistrationStates(ChatState state, String command) {
        assertThat(responder.respond(state, new Action.Command(command))).isEmpty();
    }

    @ParameterizedTest(name = "{0} + \"{1}\" -> empty")
    @MethodSource("nonRegistrationStateAndUnknownCommand")
    void shouldNotRespondToUnknownCommand(ChatState state, String command) {
        assertThat(responder.respond(state, new Action.Command(command))).isEmpty();
    }

    @ParameterizedTest(name = "{0} + /register -> ALREADY_REGISTERED")
    @MethodSource("nonRegistrationStates")
    void shouldAnswerAlreadyRegisteredForRegister(ChatState state) {
        var result = responder.respond(state, new Action.Command("/register"));

        assertThat(result).isPresent();
        var response = result.orElseThrow();
        assertThat(response).isInstanceOf(ActionResult.TextResponse.class);
        var textResponse = (ActionResult.TextResponse) response;
        assertThat(textResponse.text()).isEqualTo(ALREADY_REGISTERED_TEXT);
        assertThat(textResponse.cleanupMessageId()).isNull();
    }

    @ParameterizedTest(name = "{0} + {1} -> template")
    @MethodSource("nonRegistrationStateAndContextualCommand")
    void shouldAnswerWithContextualTemplate(ChatState state, String command) {
        var result = responder.respond(state, new Action.Command(command));

        assertThat(result).isPresent();
        var response = result.orElseThrow();
        assertThat(response).isInstanceOf(ActionResult.TextResponse.class);
        var textResponse = (ActionResult.TextResponse) response;
        assertThat(textResponse.text()).isEqualTo(TEMPLATE.formatted(command));
        assertThat(textResponse.text()).contains(command).contains("/start");
        assertThat(textResponse.cleanupMessageId()).isNull();
    }

    @Test
    void shouldKnowExactlyMenuCommands() {
        var menuCommands = MenuCommands.ALL.stream().map(MenuCommands.MenuCommand::command).toList();

        assertThat(menuCommands).containsExactlyElementsOf(MENU);
        for (var command : MENU) {
            assertThat(responder.respond(ChatState.STUDENT_OPTIONS, new Action.Command(command)))
                    .as("response for %s", command)
                    .isPresent();
        }
        for (var command : UNKNOWN_COMMANDS) {
            assertThat(responder.respond(ChatState.STUDENT_OPTIONS, new Action.Command(command)))
                    .as("response for unknown %s", command)
                    .isEmpty();
        }
    }

    @Test
    void menuCommandsShouldContainElevenUniqueCommands() {
        assertThat(MenuCommands.ALL).hasSize(11);
        assertThat(MenuCommands.ALL).extracting(MenuCommands.MenuCommand::command)
                .containsExactlyElementsOf(MENU)
                .doesNotHaveDuplicates();
    }

    @Test
    void menuCommandsContainsShouldBeNullSafe() {
        assertThat(MenuCommands.contains(null)).isFalse();
        assertThat(MenuCommands.contains("/foo")).isFalse();
        assertThat(MenuCommands.contains("/find@bot")).isFalse();
        for (var command : MENU) {
            assertThat(MenuCommands.contains(command)).as("contains %s", command).isTrue();
        }
        assertThat(responder.respond(ChatState.STUDENT_OPTIONS, new Action.Command(null))).isEmpty();
    }

    @Test
    void templateShouldHaveSinglePlaceholderAndMatchConstants() {
        assertThat(Messages.COMMAND_AVAILABLE_FROM_MAIN_MENU).isEqualTo(TEMPLATE);
        assertThat(Messages.COMMAND_AVAILABLE_FROM_MAIN_MENU.formatted("/find")).isEqualTo(TEMPLATE.formatted("/find"));
        assertThat(TEMPLATE.indexOf("%s")).isPositive().isEqualTo(TEMPLATE.lastIndexOf("%s"));
        assertThat(Messages.ALREADY_REGISTERED).isEqualTo(ALREADY_REGISTERED_TEXT);
        assertThat(ALREADY_REGISTERED_TEXT).doesNotContain("доступна из главного меню").doesNotContain("/start");
    }

    @Test
    void shouldBeStatelessAcrossRepeatedCalls() {
        var expected = Optional.of(new ActionResult.TextResponse(TEMPLATE.formatted("/find")));

        for (var round = 0; round < 3; round++) {
            for (var state : nonRegistrationStates()) {
                assertThat(responder.respond(state, new Action.Command("/find")))
                        .as("round %d, /find from %s", round, state)
                        .isEqualTo(expected);
            }
        }
        assertThat(new ContextualCommandResponder().respond(ChatState.ACTIVE, new Action.Command("/find")))
                .isEqualTo(responder.respond(ChatState.ACTIVE, new Action.Command("/find")));
    }

    private static List<ChatState> nonRegistrationStates() {
        return EnumSet.allOf(ChatState.class).stream()
                .filter(state -> !REGISTRATION_STATES.contains(state))
                .toList();
    }

    private static Stream<Arguments> registrationStateAndAnyCommand() {
        return REGISTRATION_STATES.stream()
                .flatMap(state -> Stream.concat(MENU.stream(), Stream.of("/foo"))
                        .map(command -> Arguments.of(state, command)));
    }

    private static Stream<Arguments> nonRegistrationStateAndUnknownCommand() {
        return nonRegistrationStates().stream()
                .flatMap(state -> UNKNOWN_COMMANDS.stream()
                        .map(command -> Arguments.of(state, command)));
    }

    private static Stream<Arguments> nonRegistrationStateAndContextualCommand() {
        return nonRegistrationStates().stream()
                .flatMap(state -> MENU.stream()
                        .filter(command -> !"/register".equals(command))
                        .map(command -> Arguments.of(state, command)));
    }
}
