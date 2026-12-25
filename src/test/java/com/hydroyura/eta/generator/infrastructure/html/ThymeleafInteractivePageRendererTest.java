package com.hydroyura.eta.generator.infrastructure.html;

import static org.assertj.core.api.Assertions.assertThat;

import com.hydroyura.eta.exercise.api.exercise.ExerciseType;
import com.hydroyura.eta.exercise.api.interactive.ExerciseItemViewModel;
import com.hydroyura.eta.exercise.api.interactive.ExerciseResultPageModel;
import com.hydroyura.eta.exercise.api.interactive.ExerciseSolvePageModel;
import com.hydroyura.eta.shared.api.Glyphs;
import java.util.List;
import org.junit.jupiter.api.Test;

/** T-P3-01: страница решения строится по данным типа (формат ответа, метка, инструкция), не по строкам. */
class ThymeleafInteractivePageRendererTest {

    private final ThymeleafInteractivePageRenderer renderer = new ThymeleafInteractivePageRenderer();

    @Test
    void gapFillPageShouldUseTextInputsAndGapFillBadgeAndDirections() {
        var html = renderer.renderSolve(model(ExerciseType.FILL_IN_THE_BLANK,
                new ExerciseItemViewModel(0, "She ___ (go) to work.", List.of())));

        assertThat(html).contains("Fill in the blank")
                .contains("Complete each sentence with the missing word or phrase.")
                .contains("<input type=\"text\" name=\"answer0\">")
                .doesNotContain("type=\"radio\"");
    }

    @Test
    void multipleChoicePageShouldUseFourRadiosAndMultipleChoiceBadgeAndDirections() {
        var html = renderer.renderSolve(model(ExerciseType.MULTIPLE_CHOICE,
                new ExerciseItemViewModel(0, "She ___ to work.", List.of("go", "goes", "going", "gone"))));

        assertThat(html).contains("Multiple choice")
                .contains("Read each sentence and select the correct option.")
                .doesNotContain("<input type=\"text\"");
        assertThat(html.split("type=\"radio\"", -1)).hasSize(5);
    }

    @Test
    void shouldEscapeOptionsAndSentenceOnce() {
        var html = renderer.renderSolve(model(ExerciseType.MULTIPLE_CHOICE,
                new ExerciseItemViewModel(0, "Tom & <Jerry> ___", List.of("a & b", "<c>"))));

        assertThat(html).contains("Tom &amp; &lt;Jerry&gt; ___").contains("a &amp; b").contains("&lt;c&gt;")
                .doesNotContain("&amp;amp;");
    }

    @Test
    void sentenceTransformationPageShouldAppendTextInputWithoutBlank() {
        var html = renderer.renderSolve(model(ExerciseType.SENTENCE_TRANSFORMATION,
                new ExerciseItemViewModel(0, "Rewrite as a negative statement: She likes tea.", List.of()),
                new ExerciseItemViewModel(1, "Rewrite in the plural: The child is in the garden.", List.of())));

        assertThat(html).contains("Sentence transformation")
                .contains("Rewrite as a negative statement: She likes tea.")
                .contains("<input type=\"text\" name=\"answer0\">")
                .contains("<input type=\"text\" name=\"answer1\">")
                .doesNotContain("type=\"radio\"");
    }

    @Test
    void sentenceTransformationWithBlankShouldStillReplaceBlankWithInput() {
        var html = renderer.renderSolve(model(ExerciseType.SENTENCE_TRANSFORMATION,
                new ExerciseItemViewModel(0, "Rewrite ___ home.", List.of())));

        assertThat(html).contains("Rewrite <input type=\"text\" name=\"answer0\"> home.");
    }

    @Test
    void matchingPageShouldUseRadiosWithoutRevealingCorrectAnswer() {
        var items = List.of(
                new ExerciseItemViewModel(0, "apple", List.of("яблоко", "кот")),
                new ExerciseItemViewModel(1, "cat", List.of("яблоко", "кот")));

        var html = renderer.renderSolve(new ExerciseSolvePageModel("token", ExerciseType.MATCHING, "", null,
                items, 2, 30));

        assertThat(html).contains("Matching").contains("Match each word with its translation.")
                .contains("<input type=\"radio\" name=\"answer0\" value=\"яблоко\"/>")
                .contains("<input type=\"radio\" name=\"answer1\" value=\"кот\"/>")
                .doesNotContain("<input type=\"text\"")
                .doesNotContain("Topic:");
        assertThat(html.split("type=\"radio\"", -1)).hasSize(5);
    }

    @Test
    void openClozePageShouldReplaceBlankWithInput() {
        var html = renderer.renderSolve(model(ExerciseType.OPEN_CLOZE,
                new ExerciseItemViewModel(0, "She ___ to school every morning.", List.of())));

        assertThat(html).contains("Open cloze")
                .contains("Complete each sentence with the missing word or phrase. There is no hint.")
                .contains("She <input type=\"text\" name=\"answer0\"> to school every morning.");
    }

    @Test
    void emptyTopicShouldHideTopicBadge() {
        var html = renderer.renderSolve(new ExerciseSolvePageModel("token", ExerciseType.MATCHING, "", null,
                List.of(new ExerciseItemViewModel(0, "apple", List.of("яблоко", "кот"))), 2, 30));

        assertThat(html).doesNotContain("Topic:").doesNotContain("badge\">Topic");
    }

    @Test
    void resultPageShouldRenderCanonicalVerdictGlyphsFromModel() {
        var html = renderer.renderResult(new ExerciseResultPageModel("token", List.of(true, false), 50, false,
                true, 1, 2));

        assertThat(html).contains(Glyphs.VERDICT_CORRECT + " Верно")
                .contains(Glyphs.VERDICT_WRONG + " Неверно")
                .doesNotContain(">Верно</li>");
    }

    @Test
    void resultPageShouldNotHardcodeEmojiInTemplate() throws java.io.IOException {
        var template = java.nio.file.Files.readString(java.nio.file.Path.of("src", "main", "resources", "generator",
                "templates", "interactive-result.html"));

        assertThat(template).doesNotContain(Glyphs.VERDICT_CORRECT, Glyphs.VERDICT_WRONG)
                .contains("${verdictCorrect}")
                .contains("${verdictWrong}");
    }

    private static ExerciseSolvePageModel model(ExerciseType type, ExerciseItemViewModel item) {
        return model(type, item, null);
    }

    private static ExerciseSolvePageModel model(ExerciseType type, ExerciseItemViewModel item,
            ExerciseItemViewModel second) {
        var items = second == null ? List.of(item) : List.of(item, second);
        return new ExerciseSolvePageModel("token", type, "Topic", null, items, 2, 30);
    }
}
