package com.hydroyura.eta.chatbot.view.exercise;

import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.view.Messages;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ExerciseViewTest {

    private static final String EXPECTED_HINT =
            """
                    Выберите тип упражнения:

                    ✏️ Fill in the blank (Gap Fill) — предложение с пропуском и подсказкой, ученик вписывает пропущенное слово сам.
                    Пример: She ___ (go) to school every day.

                    🔤 Multiple choice — предложение с пропуском и 4 вариантами, из которых верный только один.
                    Пример: She ___ to school every day.
                    goes / go / going / gone

                    🔗 Matching — пары «слово — перевод» из словаря ученика, без грамматической темы.
                    Пример: apple — яблоко""";

    @Test
    void hintConstantShouldMatchApprovedTextExactly() {
        assertThat(Messages.CHOOSE_EXERCISE_TYPE_HINT).isEqualTo(EXPECTED_HINT);
    }

    @Test
    void hintShouldBeWithinTelegramMessageLimit() {
        assertThat(Messages.CHOOSE_EXERCISE_TYPE_HINT.length()).isLessThan(4096);
    }

    @Test
    void exerciseTypeEditShouldRenderHintWithThreeButtons() {
        var result = ExerciseView.exerciseTypeEdit(42);

        assertThat(result).isInstanceOf(ActionResult.EditMessageText.class);
        var edit = (ActionResult.EditMessageText) result;
        assertThat(edit.messageId()).isEqualTo(42);
        assertThat(edit.text()).isEqualTo(Messages.CHOOSE_EXERCISE_TYPE_HINT);
        assertThat(edit.keyboard()).hasSize(3);
        assertThat(edit.keyboard()).allSatisfy(row -> assertThat(row).hasSize(1));

        assertThat(button(edit, 0)).isEqualTo(new ActionResult.InlineButton("✏️ Fill in the blank",
                "exercise:fillintheblank"));
        assertThat(button(edit, 1)).isEqualTo(new ActionResult.InlineButton("🔤 Multiple choice",
                "exercise:multiplechoice"));
        assertThat(button(edit, 2)).isEqualTo(new ActionResult.InlineButton("🔗 Matching",
                "exercise:matching"));
    }

    @Test
    void allTypeCallbackDataShouldFitTelegramLimit() {
        var edit = (ActionResult.EditMessageText) ExerciseView.exerciseTypeEdit(42);

        assertThat(edit.keyboard().stream().flatMap(List::stream))
                .allSatisfy(button -> assertThat(button.callbackData().getBytes(
                        java.nio.charset.StandardCharsets.UTF_8).length).isLessThanOrEqualTo(64));
        assertThat(edit.keyboard().stream().flatMap(List::stream).map(ActionResult.InlineButton::callbackData))
                .doesNotHaveDuplicates().hasSize(3);
    }

    @Test
    void fillInTheBlankExampleShouldHaveSingleBlankAndNoOptions() {
        var block = block(Messages.CHOOSE_EXERCISE_TYPE_HINT, "✏️ Fill in the blank");

        assertThat(countOccurrences(block, "___")).isEqualTo(1);
        assertThat(block).doesNotContain("goes / go / going / gone");
        assertThat(block).doesNotContain("/");
    }

    @Test
    void multipleChoiceExampleShouldHaveSingleBlankAndFourOptions() {
        var block = block(Messages.CHOOSE_EXERCISE_TYPE_HINT, "🔤 Multiple choice");

        assertThat(countOccurrences(block, "___")).isEqualTo(1);

        var options = optionsLine(block).split(" / ");
        assertThat(options).containsExactly("goes", "go", "going", "gone");
    }

    @Test
    void removedTypesShouldNotHaveExamplesInTheMenu() {
        assertThat(Messages.CHOOSE_EXERCISE_TYPE_HINT)
                .doesNotContain("Open cloze", "Sentence transformation", "Rewrite", "every morning");
    }

    @Test
    void matchingExampleShouldCarryWordAndTranslation() {
        var block = block(Messages.CHOOSE_EXERCISE_TYPE_HINT, "🔗 Matching");

        assertThat(block).contains("apple").contains("яблоко").contains("—");
        assertThat(block).doesNotContain("___");
    }

    private static ActionResult.InlineButton button(ActionResult.EditMessageText edit, int index) {
        return edit.keyboard().get(index).get(0);
    }

    private static String block(String text, String header) {
        var start = text.indexOf(header);
        assertThat(start).as("block %s", header).isGreaterThanOrEqualTo(0);
        var next = text.indexOf("\n\n", start + header.length());
        return next < 0 ? text.substring(start) : text.substring(start, next);
    }

    private static String optionsLine(String multipleChoiceBlock) {
        return multipleChoiceBlock.lines()
                .filter(line -> line.contains(" / "))
                .findFirst()
                .orElseThrow(() -> new AssertionError("Options line not found in multiple-choice block"));
    }

    private static int countOccurrences(String text, String needle) {
        var count = 0;
        var index = 0;
        while ((index = text.indexOf(needle, index)) >= 0) {
            count++;
            index += needle.length();
        }
        return count;
    }
}
