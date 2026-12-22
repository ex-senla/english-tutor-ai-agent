package com.hydroyura.eta.generator.infrastructure.html;

import static org.assertj.core.api.Assertions.assertThat;

import com.hydroyura.eta.exercise.api.exercise.ExerciseType;
import com.hydroyura.eta.exercise.api.interactive.ExerciseItemViewModel;
import com.hydroyura.eta.exercise.api.interactive.ExerciseSolvePageModel;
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

    private static ExerciseSolvePageModel model(ExerciseType type, ExerciseItemViewModel item) {
        return new ExerciseSolvePageModel("token", type, "Topic", null, List.of(item), 2, 30);
    }
}
