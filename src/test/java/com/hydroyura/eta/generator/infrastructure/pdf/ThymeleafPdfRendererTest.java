package com.hydroyura.eta.generator.infrastructure.pdf;

import com.hydroyura.eta.generator.application.view.AnswerItemView;
import com.hydroyura.eta.generator.application.view.DictionaryPosGroupView;
import com.hydroyura.eta.generator.application.view.DictionarySectionView;
import com.hydroyura.eta.generator.application.view.DictionarySummaryView;
import com.hydroyura.eta.generator.application.view.DictionaryWordView;
import com.hydroyura.eta.generator.application.view.ExerciseItemView;
import com.hydroyura.eta.generator.application.view.ProgressDynamicsView;
import com.hydroyura.eta.generator.application.view.ProgressWordView;
import com.hydroyura.eta.generator.application.view.UsedWordView;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ThymeleafPdfRendererTest {

    @Test
    void shouldRenderProgressTemplateWithCyrillicAndEscapedValues() {
        var renderer = new ThymeleafPdfRenderer();
        var model = progressModel(
                List.of(new ProgressWordView("a & b", "<перевод>", "существительное")));

        var html = renderer.renderHtml("progress", model);

        assertThat(html)
                .contains("Том &amp; &lt;Джерри&gt;")
                .contains("a &amp; b")
                .contains("&lt;перевод&gt;")
                .contains("Было → стало")
                .contains("За период уроков нет");

        var bytes = renderer.render("progress", model);
        assertThat(bytes).isNotEmpty();
        assertThat(new String(bytes, 0, 4, StandardCharsets.ISO_8859_1)).isEqualTo("%PDF");
    }

    @Test
    void shouldRenderProgressTemplateEmptyStates() {
        var renderer = new ThymeleafPdfRenderer();

        var html = renderer.renderHtml("progress", progressModel(List.of()));

        assertThat(html).contains("Выучено за период: 0").contains("За период уроков нет");
        assertThat(renderer.render("progress", progressModel(List.of()))).isNotEmpty();
    }

    private static Map<String, Object> progressModel(List<ProgressWordView> learnedWords) {
        var model = new HashMap<String, Object>();
        model.put("studentName", "Том & <Джерри>");
        model.put("cefrLevel", "B1");
        model.put("periodLabel", "7 дней");
        model.put("periodRange", "15.12.2026–21.12.2026");
        model.put("generatedAt", "21.12.2026");
        model.put("dynamics", new ProgressDynamicsView(10, 3, 2, 10, 3, 4, 3, 7, 4, 2, 1));
        model.put("learnedWords", learnedWords);
        model.put("lessons", List.of());
        return model;
    }

    @Test
    void shouldRenderExerciseTemplateWithCyrillic() {
        var renderer = new ThymeleafPdfRenderer();

        var model = Map.<String, Object>of(
                "typeLabel", "Fill in the blank",
                "studentDirections", "Complete each sentence with the missing word or phrase.",
                "writeIn", true,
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
                "typeLabel", "Multiple choice",
                "studentDirections", "Read each sentence and select the correct option.",
                "writeIn", false,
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
                "typeLabel", "Fill in the blank",
                "studentDirections", "Complete each sentence with the missing word or phrase.",
                "writeIn", true,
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
                "typeLabel", "Multiple choice",
                "studentDirections", "Read each sentence and select the correct option.",
                "writeIn", false,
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
                "typeLabel", "Multiple choice",
                "studentDirections", "Read each sentence and select the correct option.",
                "writeIn", false,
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
                "typeLabel", "Multiple choice",
                "studentDirections", "Read each sentence and select the correct option.",
                "writeIn", false,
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
                "typeLabel", "Fill in the blank",
                "studentDirections", "Complete each sentence with the missing word or phrase.",
                "writeIn", true,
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
                "typeLabel", "Multiple choice",
                "studentDirections", "Read each sentence and select the correct option.",
                "writeIn", false,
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
                "typeLabel", "Multiple choice",
                "studentDirections", "Read each sentence and select the correct option.",
                "writeIn", false,
                "topic", "Animals",
                "answers", List.of(new AnswerItemView(1, "A && B << C >> D")),
                "usedWords", List.of()
        );

        var html = renderer.renderHtml("answers", model);

        assertThat(html).contains("A &amp;&amp; B &lt;&lt; C &gt;&gt; D");
        assertThat(html).doesNotContain("&amp;amp;").doesNotContain("&amp;lt;").doesNotContain("&amp;gt;");
    }

    @Test
    void gapFillStudentSheetShouldShowBadgeDirectionsAndWritingLine() {
        var renderer = new ThymeleafPdfRenderer();
        var model = Map.<String, Object>of(
                "typeLabel", "Fill in the blank",
                "studentDirections", "Complete each sentence with the missing word or phrase.",
                "writeIn", true,
                "topic", "Animals",
                "items", List.of(new ExerciseItemView("She ___ (go) to work.", List.of())));

        var html = renderer.renderHtml("exercise", model);

        assertThat(html).contains("Fill in the blank")
                .contains("Complete each sentence with the missing word or phrase.")
                .contains("class=\"writing-line\"")
                .contains("She ___ (go) to work.")
                .doesNotContain("class=\"options\"");
    }

    @Test
    void multipleChoiceStudentSheetShouldShowOptionsAndNoWritingLine() {
        var renderer = new ThymeleafPdfRenderer();
        var model = Map.<String, Object>of(
                "typeLabel", "Multiple choice",
                "studentDirections", "Read each sentence and select the correct option.",
                "writeIn", false,
                "topic", "Animals",
                "items", List.of(new ExerciseItemView("She ___ to work.",
                        List.of("A) go", "B) goes", "C) going", "D) gone"))));

        var html = renderer.renderHtml("exercise", model);

        assertThat(html).contains("Multiple choice")
                .contains("Read each sentence and select the correct option.")
                .contains("A) go").contains("D) gone")
                .doesNotContain("class=\"writing-line\"></div>");
    }

    @Test
    void bothTypesShouldRenderToPdfInStudentAndTeacherDocuments() {
        var renderer = new ThymeleafPdfRenderer();
        for (var writeIn : List.of(true, false)) {
            var label = writeIn ? "Fill in the blank" : "Multiple choice";
            var directions = writeIn ? "Complete each sentence with the missing word or phrase."
                    : "Read each sentence and select the correct option.";
            var student = renderer.render("exercise", Map.<String, Object>of(
                    "typeLabel", label, "studentDirections", directions, "writeIn", writeIn,
                    "topic", "Animals",
                    "items", List.of(new ExerciseItemView("She ___ to work.",
                            writeIn ? List.of() : List.of("A) go", "B) went")))));
            var teacher = renderer.render("answers", Map.<String, Object>of(
                    "typeLabel", label, "studentDirections", directions, "writeIn", writeIn,
                    "topic", "Animals",
                    "answers", List.of(new AnswerItemView(1, "walks")), "usedWords", List.of()));

            assertThat(extractPdfText(student)).contains(label).contains("She ___ to work.")
                    .doesNotContain("walks");
            assertThat(extractPdfText(teacher)).contains(label).contains("walks");
        }
    }

    @Test
    void shouldRenderDictionaryTemplateWithCyrillicTranslations() {
        var renderer = new ThymeleafPdfRenderer();

        var model = Map.<String, Object>of(
                "studentName", "Иван",
                "cefrLevel", "B1",
                "summary", new DictionarySummaryView(1, 1, 0, 0),
                "sections", List.of(new DictionarySectionView("New", 1, List.of(
                        new DictionaryPosGroupView("Noun", List.of(
                                new DictionaryWordView("apple", "яблоко")))))));

        var bytes = renderer.render("dictionary", model);

        assertThat(bytes).isNotEmpty();
        assertThat(new String(bytes, 0, 4, StandardCharsets.ISO_8859_1)).isEqualTo("%PDF");

        var text = extractPdfText(bytes);
        assertThat(text).contains("яблоко").doesNotContain("\uFFFD");
    }

    @Test
    void shouldEscapeDictionaryWordValueAndTranslationsExactlyOnce() {
        var renderer = new ThymeleafPdfRenderer();

        var model = Map.<String, Object>of(
                "studentName", "A & <B>",
                "cefrLevel", "B1",
                "summary", new DictionarySummaryView(1, 1, 0, 0),
                "sections", List.of(new DictionarySectionView("New", 1, List.of(
                        new DictionaryPosGroupView("Noun", List.of(
                                new DictionaryWordView("Tom & <Jerry>", "перевод & <тест>")))))));

        var html = renderer.renderHtml("dictionary", model);

        assertThat(html).contains("Tom &amp; &lt;Jerry&gt; — перевод &amp; &lt;тест&gt;");
        assertThat(html).doesNotContain("Tom &amp;amp;").doesNotContain("перевод &amp;amp;");
    }

    @Test
    void openClozeStudentSheetShouldShowBadgeDirectionsAndWritingLine() {
        var renderer = new ThymeleafPdfRenderer();
        var model = Map.<String, Object>of(
                "typeLabel", "Open cloze",
                "studentDirections", "Complete each sentence with the missing word or phrase. There is no hint.",
                "writeIn", true,
                "topic", "Animals",
                "items", List.of(new ExerciseItemView("She ___ to school every morning.", List.of())));

        var html = renderer.renderHtml("exercise", model);

        assertThat(html).contains("Open cloze")
                .contains("Complete each sentence with the missing word or phrase. There is no hint.")
                .contains("Topic: Animals")
                .contains("class=\"writing-line\"")
                .contains("She ___ to school every morning.")
                .doesNotContain("class=\"options\"");
    }

    @Test
    void sentenceTransformationStudentSheetShouldShowBadgeDirectionsAndWritingLine() {
        var renderer = new ThymeleafPdfRenderer();
        var model = Map.<String, Object>of(
                "typeLabel", "Sentence transformation",
                "studentDirections",
                "Rewrite each sentence so that it means the same, using the task in the item.",
                "writeIn", true,
                "topic", "Animals",
                "items", List.of(new ExerciseItemView("Rewrite as a negative statement: She likes tea.",
                        List.of())));

        var html = renderer.renderHtml("exercise", model);

        assertThat(html).contains("Sentence transformation")
                .contains("Rewrite each sentence so that it means the same, using the task in the item.")
                .contains("class=\"writing-line\"")
                .contains("Rewrite as a negative statement: She likes tea.");
    }

    @Test
    void matchingStudentAndTeacherSheetsShouldHideTopicBadgeAndShowWordAndOptions() {
        var renderer = new ThymeleafPdfRenderer();
        var studentModel = Map.<String, Object>of(
                "typeLabel", "Matching",
                "studentDirections", "Match each word with its translation.",
                "writeIn", false,
                "topic", "",
                "items", List.of(new ExerciseItemView("apple", List.of("A) яблоко", "B) кот"))));
        var teacherModel = Map.<String, Object>of(
                "typeLabel", "Matching",
                "studentDirections", "Match each word with its translation.",
                "writeIn", false,
                "topic", "",
                "answers", List.of(new AnswerItemView(1, "яблоко")),
                "usedWords", List.of(new UsedWordView("apple", "яблоко")));

        var studentHtml = renderer.renderHtml("exercise", studentModel);
        var teacherHtml = renderer.renderHtml("answers", teacherModel);

        assertThat(studentHtml).contains("Matching")
                .contains("Match each word with its translation.")
                .contains("apple").contains("A) яблоко").contains("B) кот")
                .doesNotContain("Topic:")
                .doesNotContain("class=\"writing-line\">");
        assertThat(teacherHtml).contains("Matching")
                .contains("яблоко").contains("Used vocabulary")
                .doesNotContain("Topic:");
    }

    @Test
    void matchingPdfShouldNotContainEmptyTopicBadgeWithBlankTopic() {
        var renderer = new ThymeleafPdfRenderer();
        var student = renderer.render("exercise", Map.<String, Object>of(
                "typeLabel", "Matching",
                "studentDirections", "Match each word with its translation.",
                "writeIn", false,
                "topic", "",
                "items", List.of(new ExerciseItemView("apple", List.of("A) яблоко", "B) кот")))));
        var teacher = renderer.render("answers", Map.<String, Object>of(
                "typeLabel", "Matching",
                "studentDirections", "Match each word with its translation.",
                "writeIn", false,
                "topic", "",
                "answers", List.of(new AnswerItemView(1, "яблоко")),
                "usedWords", List.of(new UsedWordView("apple", "яблоко"))));

        assertThat(extractPdfText(student)).doesNotContain("Topic:");
        assertThat(extractPdfText(teacher)).doesNotContain("Topic:");
    }

    private static String extractPdfText(byte[] pdf) {
        try (var document = PDDocument.load(pdf)) {
            return new PDFTextStripper().getText(document);
        } catch (Exception e) {
            throw new IllegalStateException("Failed to extract PDF text", e);
        }
    }
}
