package com.hydroyura.eta.generator.infrastructure.pdf;

import com.hydroyura.eta.generator.application.view.AnswerItemView;
import com.hydroyura.eta.generator.application.view.ExerciseItemView;
import com.hydroyura.eta.generator.application.view.UsedWordView;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ThymeleafPdfRendererTest {

    @Test
    void shouldRenderExerciseTemplateWithCyrillic() {
        var renderer = new ThymeleafPdfRenderer();

        var model = Map.<String, Object>of(
                "type", "FILL_IN_THE_BLANK",
                "topic", "Животные",
                "items", List.of(new ExerciseItemView("<b>travel</b> к горам ___", List.of("A) вариант", "B) вариант")))
        );

        var bytes = renderer.render("exercise", model);

        assertThat(bytes).isNotEmpty();
        assertThat(new String(bytes, 0, 4, StandardCharsets.ISO_8859_1)).isEqualTo("%PDF");
    }

    @Test
    void shouldRenderAnswersTemplate() {
        var renderer = new ThymeleafPdfRenderer();

        var model = Map.<String, Object>of(
                "type", "MULTIPLE_CHOICE",
                "topic", "Animals",
                "answers", List.of(new AnswerItemView(1, "travelled")),
                "usedWords", List.of(new UsedWordView("travel", "путешествовать"))
        );

        var bytes = renderer.render("answers", model);

        assertThat(bytes).isNotEmpty();
        assertThat(new String(bytes, 0, 4, StandardCharsets.ISO_8859_1)).isEqualTo("%PDF");
    }

    @Test
    void shouldEscapeThematicTopicExactlyOnceInTemplate() {
        var renderer = new ThymeleafPdfRenderer();

        var model = Map.<String, Object>of(
                "type", "FILL_IN_THE_BLANK",
                "topic", "Animals",
                "thematicTopic", "Food & <drinks>",
                "items", List.of()
        );

        var html = renderer.renderHtml("exercise", model);

        assertThat(html).contains("Food &amp; &lt;drinks&gt;");
        assertThat(html).doesNotContain("Food &amp;amp; &amp;lt;drinks&amp;gt;");
    }

    @Test
    void shouldEscapeAnswersExactlyOnceInTemplate() {
        var renderer = new ThymeleafPdfRenderer();

        var model = Map.<String, Object>of(
                "type", "MULTIPLE_CHOICE",
                "topic", "Animals",
                "answers", List.of(new AnswerItemView(1, "Tom & Jerry"), new AnswerItemView(2, "<tag>")),
                "usedWords", List.of()
        );

        var html = renderer.renderHtml("answers", model);

        assertThat(html).contains("Tom &amp; Jerry").contains("&lt;tag&gt;");
        assertThat(html).doesNotContain("Tom &amp;amp;").doesNotContain("&amp;lt;tag&amp;gt;");
    }

    @Test
    void shouldEscapeUsedWordValueAndTranslationsExactlyOnceInTemplate() {
        var renderer = new ThymeleafPdfRenderer();

        var model = Map.<String, Object>of(
                "type", "MULTIPLE_CHOICE",
                "topic", "Animals",
                "answers", List.of(),
                "usedWords", List.of(new UsedWordView("Tom & Jerry", "перевод & <тест>"))
        );

        var html = renderer.renderHtml("answers", model);

        assertThat(html).contains("Tom &amp; Jerry").contains("перевод &amp; &lt;тест&gt;");
        assertThat(html).doesNotContain("Tom &amp;amp;").doesNotContain("перевод &amp;amp;");
    }

    @Test
    void shouldEscapeOptionsExactlyOnceInTemplate() {
        var renderer = new ThymeleafPdfRenderer();

        var model = Map.<String, Object>of(
                "type", "MULTIPLE_CHOICE",
                "topic", "Animals",
                "items", List.of(new ExerciseItemView("Choose the answer", List.of("A) Tom & Jerry", "B) <tag>")))
        );

        var html = renderer.renderHtml("exercise", model);

        assertThat(html).contains("A) Tom &amp; Jerry").contains("B) &lt;tag&gt;");
        assertThat(html).doesNotContain("A) Tom &amp;amp;").doesNotContain("B) &amp;lt;tag&amp;gt;");
    }

    @Test
    void shouldKeepPreEscapedBoldedSentenceVerbatimInTemplate() {
        var renderer = new ThymeleafPdfRenderer();

        // The use case pre-escapes the sentence (escapeHtml) and wraps dictionary words in <b>
        // before handing it to the template; th:utext must output it verbatim without re-escaping.
        var sentence = "Tom &amp; &lt;<b>Jerry</b>&gt; ___";
        var model = Map.<String, Object>of(
                "type", "FILL_IN_THE_BLANK",
                "topic", "Animals",
                "items", List.of(new ExerciseItemView(sentence, List.of()))
        );

        var html = renderer.renderHtml("exercise", model);

        assertThat(html).contains("Tom &amp; &lt;<b>Jerry</b>&gt; ___");
        assertThat(html).doesNotContain("Tom &amp;amp;").doesNotContain("&amp;lt;");
    }

    @Test
    void shouldEscapeLiteralEntityExactlyOnceInTemplate() {
        var renderer = new ThymeleafPdfRenderer();

        var model = Map.<String, Object>of(
                "type", "MULTIPLE_CHOICE",
                "topic", "Animals",
                "answers", List.of(new AnswerItemView(1, "Tom &amp; Jerry")),
                "usedWords", List.of()
        );

        var html = renderer.renderHtml("answers", model);

        assertThat(html).contains("Tom &amp;amp; Jerry");
        assertThat(html).doesNotContain("&amp;amp;amp;");
    }

    @Test
    void shouldEscapeConsecutiveSpecialCharactersIndividuallyInTemplate() {
        var renderer = new ThymeleafPdfRenderer();

        var model = Map.<String, Object>of(
                "type", "MULTIPLE_CHOICE",
                "topic", "Animals",
                "answers", List.of(new AnswerItemView(1, "A && B << C >> D")),
                "usedWords", List.of()
        );

        var html = renderer.renderHtml("answers", model);

        assertThat(html).contains("A &amp;&amp; B &lt;&lt; C &gt;&gt; D");
        assertThat(html).doesNotContain("&amp;amp;").doesNotContain("&amp;lt;").doesNotContain("&amp;gt;");
    }
}
