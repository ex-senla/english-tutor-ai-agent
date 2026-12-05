package com.hydroyura.eta.chatbot.view.exercise;

import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.view.Messages;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ExerciseViewTest {

    private static final String EXPECTED_HINT = """
            Выберите тип упражнения:

            ✏️ Fill in the blank — предложение с пропуском, ученик вписывает пропущенное слово сам.
            Пример: She ___ to school every day.

            🔤 Multiple choice — предложение с пропуском и 4 вариантами, из которых верный только один.
            Пример: She ___ to school every day.
            goes / go / going / gone""";

    @Test
    void hintConstantShouldMatchApprovedTextExactly() {
        assertThat(Messages.CHOOSE_EXERCISE_TYPE_HINT).isEqualTo(EXPECTED_HINT);
    }

    @Test
    void hintShouldBeWithinTelegramMessageLimit() {
        assertThat(Messages.CHOOSE_EXERCISE_TYPE_HINT.length()).isLessThan(4096);
    }

    @Test
    void exerciseTypeEditShouldRenderHintWithUnchangedKeyboard() {
        var result = ExerciseView.exerciseTypeEdit(42);

        assertThat(result).isInstanceOf(ActionResult.EditMessageText.class);
        var edit = (ActionResult.EditMessageText) result;
        assertThat(edit.messageId()).isEqualTo(42);
        assertThat(edit.text()).isEqualTo(Messages.CHOOSE_EXERCISE_TYPE_HINT);
        assertThat(edit.keyboard()).hasSize(2);

        assertThat(edit.keyboard().get(0)).hasSize(1);
        assertThat(edit.keyboard().get(0).get(0).text()).isEqualTo("✏️ Fill in the blank");
        assertThat(edit.keyboard().get(0).get(0).callbackData()).isEqualTo("exercise:fillintheblank");

        assertThat(edit.keyboard().get(1)).hasSize(1);
        assertThat(edit.keyboard().get(1).get(0).text()).isEqualTo("🔤 Multiple choice");
        assertThat(edit.keyboard().get(1).get(0).callbackData()).isEqualTo("exercise:multiplechoice");
    }

    @Test
    void fillInTheBlankExampleShouldHaveSingleBlankAndNoOptions() {
        var block = fillInTheBlankBlock(Messages.CHOOSE_EXERCISE_TYPE_HINT);

        assertThat(countOccurrences(block, "___")).isEqualTo(1);
        assertThat(block).doesNotContain("goes / go / going / gone");
        assertThat(block).doesNotContain("/");
    }

    @Test
    void multipleChoiceExampleShouldHaveSingleBlankAndFourOptions() {
        var block = multipleChoiceBlock(Messages.CHOOSE_EXERCISE_TYPE_HINT);

        assertThat(countOccurrences(block, "___")).isEqualTo(1);

        var options = optionsLine(block).split(" / ");
        assertThat(options).containsExactly("goes", "go", "going", "gone");
    }

    private static String fillInTheBlankBlock(String text) {
        var start = text.indexOf("✏️");
        var end = text.indexOf("🔤");
        assertThat(start).isGreaterThanOrEqualTo(0);
        assertThat(end).isGreaterThan(start);
        return text.substring(start, end);
    }

    private static String multipleChoiceBlock(String text) {
        var start = text.indexOf("🔤");
        assertThat(start).isGreaterThanOrEqualTo(0);
        return text.substring(start);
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
