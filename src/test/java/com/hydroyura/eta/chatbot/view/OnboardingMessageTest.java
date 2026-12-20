package com.hydroyura.eta.chatbot.view;

import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.regex.MatchResult;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Структурный гард контента онбординг-обзора (#127, design D7): текст отвечает «с чего начать»,
 * содержит пять этапов флоу в порядке, корректный результат упражнения и навигацию, а также не
 * ссылается на несуществующие команды/кнопки. Без Spring — контексты не добавляются.
 */
class OnboardingMessageTest {

    private static final String TEXT = Messages.ONBOARDING_REVIEW;

    private static final int MAX_LENGTH = 1200;

    private static final int TELEGRAM_MESSAGE_LIMIT = 4096;

    private static final String MENU_TITLE = "Главное меню";

    private static final Pattern COMMAND_PATTERN = Pattern.compile("(?<![\\p{L}\\d])/[a-z]+");

    private static final Pattern BUTTON_LABEL_PATTERN = Pattern.compile("«([^»]+)»");

    private static final Pattern STAGE_PATTERN = Pattern.compile("(?m)^[ \\t]*([1-5])\\. (\\p{L}+)");

    private static final Pattern NUMBERED_LINE_PATTERN = Pattern.compile("(?m)^[ \\t]*\\d+\\.");

    private static final List<String> EXPECTED_STAGES = List.of("Ученик", "Урок", "Слова", "Словарь", "Упражнение");

    @Test
    void shouldStartWithFirstStepMentioningButtonAndCommand() {
        var firstStepLine = lineContaining(TEXT, "С чего начать");

        assertThat(firstStepLine)
                .contains("«" + Buttons.NEW_STUDENT + "»")
                .contains(Commands.NEW);
    }

    @Test
    void shouldListExactlyFiveFlowStagesInOrder() {
        var matcher = STAGE_PATTERN.matcher(TEXT);
        var numbers = new ArrayList<String>();
        var stages = new ArrayList<String>();
        while (matcher.find()) {
            numbers.add(matcher.group(1));
            stages.add(matcher.group(2));
        }

        assertThat(stages).containsExactlyElementsOf(EXPECTED_STAGES);
        assertThat(numbers).containsExactly("1", "2", "3", "4", "5");
        assertThat(NUMBERED_LINE_PATTERN.matcher(TEXT).results().toList())
                .as("нумерованных строк в тексте")
                .hasSize(EXPECTED_STAGES.size());
    }

    @Test
    void shouldNameRealActionsInEveryStage() {
        var stageLines = stageLines();

        assertThat(stageLines).hasSize(EXPECTED_STAGES.size());
        assertThat(stageLines.get(0)).contains("«" + Buttons.NEW_STUDENT + "»", Commands.NEW,
                "«" + Buttons.LIST_STUDENT + "»", Commands.LIST);
        assertThat(stageLines.get(1)).contains("«" + Buttons.START_LESSON + "»");
        assertThat(stageLines.get(2)).containsIgnoringCase("отправляйте").containsIgnoringCase("слова");
        assertThat(stageLines.get(3)).contains("«" + Buttons.DICTIONARY + "»");
        assertThat(stageLines.get(4)).contains("«" + Buttons.EXERCISE + "»");
    }

    @Test
    void shouldDescribeExerciseResultWithInteractiveLinkAndPdf() {
        var exerciseLine = stageLines().get(EXPECTED_STAGES.size() - 1);

        assertThat(exerciseLine).containsIgnoringCase("интерактивн").contains("PDF");
    }

    @Test
    void shouldDescribeNavigationLine() {
        var navigationLine = lineContaining(TEXT, "☰");

        assertThat(navigationLine)
                .contains("«" + Buttons.ACCOUNT + "»")
                .contains("«" + Buttons.HELP + "»")
                .contains("«" + Buttons.SUPPORT + "»");
    }

    @Test
    void shouldKeepGreetingAndCapabilitiesOverview() {
        assertThat(TEXT)
                .contains("Добро пожаловать")
                .containsIgnoringCase("ученик")
                .containsIgnoringCase("урок")
                .containsIgnoringCase("словар")
                .containsIgnoringCase("упражнен");
    }

    @Test
    void shouldOnlyMentionCommandsFromMenuCommands() {
        var commands = commandsIn(TEXT);

        assertThat(guardViolations(TEXT)).isEmpty();
        assertThat(commands).contains(Commands.NEW, Commands.LIST, Commands.ACCOUNT);
        assertThat(commands.stream().distinct().toList())
                .containsExactlyInAnyOrder(Commands.NEW, Commands.LIST, Commands.ACCOUNT);
        assertThat(TEXT).doesNotContain(Commands.HELP);
    }

    @Test
    void shouldOnlyMentionKnownButtonLabels() {
        var labels = buttonLabelsIn(TEXT);

        assertThat(labels).contains(Buttons.NEW_STUDENT, Buttons.LIST_STUDENT, Buttons.START_LESSON,
                Buttons.DICTIONARY, Buttons.EXERCISE, Buttons.ACCOUNT, Buttons.HELP, Buttons.SUPPORT);
        assertThat(buttonLabels()).containsAll(labels);
    }

    @Test
    void shouldNotMentionInvalidUxElements() {
        assertThat(TEXT)
                .doesNotContain("/addword")
                .doesNotContainIgnoringCase("подписк")
                .doesNotContain("<b>", "<i>", "*", "`", "_");
    }

    @Test
    void helpAndSupportButtonsShouldNotBeReplyButtons() {
        assertThat(Buttons.REPLY_BUTTONS).doesNotContain(Buttons.HELP, Buttons.SUPPORT);
    }

    @Test
    void shouldFitLengthBudget() {
        assertThat(TEXT.length()).isLessThanOrEqualTo(MAX_LENGTH);
        assertThat((TEXT + "\n\n" + MENU_TITLE).length()).isLessThanOrEqualTo(TELEGRAM_MESSAGE_LIMIT);
    }

    @Test
    void guardShouldDetectUnknownCommandAndButton() {
        var broken = TEXT + "\n/addword и «🧪 Нет такой»";

        var violations = guardViolations(broken);

        assertThat(violations).hasSize(2);
        assertThat(violations).anySatisfy(violation -> assertThat(violation).contains("/addword"));
        assertThat(violations).anySatisfy(violation -> assertThat(violation).contains("🧪 Нет такой"));
    }

    private static List<String> guardViolations(String text) {
        var violations = new ArrayList<String>();
        var allowedCommands = menuCommandNames();
        for (var command : commandsIn(text)) {
            if (!allowedCommands.contains(command)) {
                violations.add("неизвестная команда: " + command);
            }
        }
        var allowedLabels = buttonLabels();
        for (var label : buttonLabelsIn(text)) {
            if (!allowedLabels.contains(label)) {
                violations.add("неизвестная подпись кнопки: «" + label + "»");
            }
        }
        return violations;
    }

    private static List<String> commandsIn(String text) {
        return COMMAND_PATTERN.matcher(text).results()
                .map(MatchResult::group)
                .toList();
    }

    private static List<String> buttonLabelsIn(String text) {
        return BUTTON_LABEL_PATTERN.matcher(text).results()
                .map(match -> match.group(1))
                .toList();
    }

    private static List<String> menuCommandNames() {
        return MenuCommands.ALL.stream()
                .map(MenuCommands.MenuCommand::command)
                .toList();
    }

    private static List<String> buttonLabels() {
        return Arrays.stream(Buttons.class.getDeclaredFields())
                .filter(field -> Modifier.isStatic(field.getModifiers()))
                .filter(field -> field.getType() == String.class)
                .map(field -> {
                    try {
                        return (String) field.get(null);
                    } catch (IllegalAccessException exception) {
                        throw new AssertionError("Не удалось прочитать константу Buttons." + field.getName(),
                                exception);
                    }
                })
                .toList();
    }

    private static List<String> stageLines() {
        return TEXT.lines()
                .filter(line -> STAGE_PATTERN.matcher(line).find())
                .toList();
    }

    private static String lineContaining(String text, String fragment) {
        return text.lines()
                .filter(line -> line.contains(fragment))
                .findFirst()
                .orElseThrow(() -> new AssertionError("Нет строки с «" + fragment + "» в тексте онбординга"));
    }
}
