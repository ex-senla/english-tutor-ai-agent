package com.hydroyura.eta.generator.application.usecase;

import com.hydroyura.eta.dictionary.api.word.PartOfSpeech;
import com.hydroyura.eta.generator.api.document.GenerateProgressPdfCommand;
import com.hydroyura.eta.generator.api.document.PdfRenderException;
import com.hydroyura.eta.generator.api.document.ProgressDynamicsData;
import com.hydroyura.eta.generator.api.document.ProgressLessonItem;
import com.hydroyura.eta.generator.api.document.ProgressWordItem;
import com.hydroyura.eta.generator.application.view.ProgressDynamicsView;
import com.hydroyura.eta.generator.application.view.ProgressLessonView;
import com.hydroyura.eta.generator.application.view.ProgressWordView;
import com.hydroyura.eta.generator.domain.document.ExercisePdfRenderer;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class GenerateProgressPdfUseCaseTest {

    private static final Clock FIXED_CLOCK = Clock.fixed(Instant.parse("2026-10-21T20:30:00.123Z"), ZoneOffset.UTC);

    private static final Instant GENERATED_AT = Instant.parse("2026-10-21T20:30:00Z");

    private RecordingRenderer renderer;

    private GenerateProgressPdfUseCase useCase;

    @BeforeEach
    void setUp() {
        renderer = new RecordingRenderer();
        useCase = new GenerateProgressPdfUseCase(renderer, FIXED_CLOCK, ZoneOffset.UTC);
    }

    @Test
    void shouldRenderTemplateAndBuildViewModel() {
        var document = useCase.execute(fullCommand("30d", "30 дней", "22.09.2026–21.10.2026"));

        assertThat(renderer.templates).containsExactly("progress");
        assertThat(new String(document.content(), StandardCharsets.UTF_8)).startsWith("%PDF");
        assertThat(document.fileName()).isEqualTo("progress_анна_30d_20261021-203000-123.pdf");

        assertThat(renderer.model.get("studentName")).isEqualTo("Анна");
        assertThat(renderer.model.get("cefrLevel")).isEqualTo("B1");
        assertThat(renderer.model.get("periodLabel")).isEqualTo("30 дней");
        assertThat(renderer.model.get("periodRange")).isEqualTo("22.09.2026–21.10.2026");
        assertThat(renderer.model.get("generatedAt")).isEqualTo("21.10.2026");

        var dynamics = (ProgressDynamicsView) renderer.model.get("dynamics");
        assertThat(dynamics.getTotalWords()).isEqualTo(10);
        assertThat(dynamics.getAddedInPeriod()).isEqualTo(3);
        assertThat(dynamics.getLearnedInPeriod()).isEqualTo(2);
        assertThat(dynamics.getCurrentTotal()).isEqualTo(10);
        assertThat(dynamics.getCurrentNew()).isEqualTo(3);
        assertThat(dynamics.getCurrentInProgress()).isEqualTo(4);
        assertThat(dynamics.getCurrentLearned()).isEqualTo(3);
        assertThat(dynamics.getAtStartTotal()).isEqualTo(7);
        assertThat(dynamics.getAtStartLearned()).isEqualTo(1);

        var learned = (List<ProgressWordView>) renderer.model.get("learnedWords");
        assertThat(learned).hasSize(2);
        assertThat(learned.get(0).getValue()).isEqualTo("apple");
        assertThat(learned.get(0).getTranslations()).isEqualTo("яблоко, фрукт");
        assertThat(learned.get(0).getPartOfSpeech()).isEqualTo("существительное");

        var lessons = (List<ProgressLessonView>) renderer.model.get("lessons");
        assertThat(lessons).hasSize(1);
        assertThat(lessons.get(0).getDate()).isEqualTo("21.12.2026");
        assertThat(lessons.get(0).getDurationMinutes()).isEqualTo(45);
        assertThat(lessons.get(0).getWordCount()).isEqualTo(2);
        assertThat(lessons.get(0).getWords()).extracting(ProgressWordView::getValue)
                .containsExactly("apple", "run");
    }

    @Test
    void shouldSupportAllPeriodTokensInFileName() {
        for (var token : List.of("7d", "30d", "all")) {
            var document = useCase.execute(fullCommand(token, token, "period"));
            assertThat(document.fileName()).contains("_" + token + "_");
        }
    }

    @Test
    void shouldRenderEmptyReportAndAllTimeRange() {
        var command = new GenerateProgressPdfCommand("Анна", "B1", "all", "Всё время", "за всё время",
                GENERATED_AT, dynamics(), List.of(), List.of());

        var document = useCase.execute(command);

        assertThat(document.fileName()).isEqualTo("progress_анна_all_20261021-203000-123.pdf");
        assertThat(renderer.model.get("learnedWords")).isEqualTo(List.of());
        assertThat(renderer.model.get("lessons")).isEqualTo(List.of());
        assertThat(renderer.model.get("periodRange")).isEqualTo("за всё время");
    }

    @Test
    void shouldSanitizeStudentNameAndHandleEmptyOrSpecialCharacters() {
        var blank = useCase.execute(new GenerateProgressPdfCommand("", "B1", "7d", "7 дней", "range",
                GENERATED_AT, dynamics(), List.of(), List.of()));
        assertThat(blank.fileName()).isEqualTo("progress_7d_20261021-203000-123.pdf")
                .doesNotContain("__");

        var symbols = useCase.execute(new GenerateProgressPdfCommand("!!!", "B1", "7d", "7 дней", "range",
                GENERATED_AT, dynamics(), List.of(), List.of()));
        assertThat(symbols.fileName()).isEqualTo("progress_7d_20261021-203000-123.pdf");

        var special = useCase.execute(new GenerateProgressPdfCommand("Tom & <Jerry>", "B1", "7d", "7 дней",
                "range", GENERATED_AT, dynamics(),
                List.of(new ProgressWordItem("a & b", List.of("<перевод>", "\"цитата\""), PartOfSpeech.NOUN)),
                List.of()));
        assertThat(special.fileName()).contains("tom_jerry").doesNotContain("<", "&");
    }

    @Test
    void shouldMapRussianLabelsForPartsOfSpeechAndStatuses() {
        assertThat(posLabelFor(PartOfSpeech.NOUN)).isEqualTo("существительное");
        assertThat(posLabelFor(PartOfSpeech.VERB)).isEqualTo("глагол");
        assertThat(posLabelFor(PartOfSpeech.ADJECTIVE)).isEqualTo("прилагательное");
        assertThat(posLabelFor(PartOfSpeech.EXPRESSION)).isEqualTo("выражение");
    }

    @Test
    void shouldPropagatePdfRenderException() {
        var failing = new GenerateProgressPdfUseCase(new FailingRenderer(new PdfRenderException("boom")),
                FIXED_CLOCK, ZoneOffset.UTC);

        assertThatThrownBy(() -> failing.execute(fullCommand("30d", "30 дней", "range")))
                .isInstanceOf(PdfRenderException.class)
                .hasMessage("boom");
    }

    @Test
    void shouldWrapUnexpectedRendererFailureIntoPdfRenderException() {
        var failing = new GenerateProgressPdfUseCase(new FailingRenderer(new IllegalStateException("boom")),
                FIXED_CLOCK, ZoneOffset.UTC);

        assertThatThrownBy(() -> failing.execute(fullCommand("30d", "30 дней", "range")))
                .isInstanceOf(PdfRenderException.class)
                .hasCauseInstanceOf(IllegalStateException.class);
    }

    @Test
    void shouldBeDeterministicForSameInputAndFixedClock() {
        var command = fullCommand("30d", "30 дней", "22.09.2026–21.10.2026");

        var first = useCase.execute(command);
        var second = useCase.execute(command);

        assertThat(first.fileName()).isEqualTo(second.fileName());
        assertThat(first.content()).isEqualTo(second.content());
    }

    private String posLabelFor(PartOfSpeech pos) {
        useCase.execute(new GenerateProgressPdfCommand("Анна", "B1", "30d", "30 дней", "range", GENERATED_AT,
                dynamics(), List.of(new ProgressWordItem("word", List.of("перевод"), pos)), List.of()));
        var learned = (List<ProgressWordView>) renderer.model.get("learnedWords");
        return learned.get(0).getPartOfSpeech();
    }

    private static GenerateProgressPdfCommand fullCommand(String token, String label, String range) {
        return new GenerateProgressPdfCommand(
                "Анна",
                "B1",
                token,
                label,
                range,
                GENERATED_AT,
                dynamics(),
                List.of(
                        new ProgressWordItem("apple", List.of("яблоко", "фрукт"), PartOfSpeech.NOUN),
                        new ProgressWordItem("run", List.of("бежать"), PartOfSpeech.VERB)),
                List.of(new ProgressLessonItem(Instant.parse("2026-12-21T10:00:00Z"), 45,
                        List.of(new ProgressWordItem("apple", List.of("яблоко"), PartOfSpeech.NOUN),
                                new ProgressWordItem("run", List.of("бежать"), PartOfSpeech.VERB)))));
    }

    private static ProgressDynamicsData dynamics() {
        return new ProgressDynamicsData(10, 3, 2, 10, 3, 4, 3, 7, 4, 2, 1);
    }

    static class RecordingRenderer implements ExercisePdfRenderer {

        private final List<String> templates = new ArrayList<>();

        private Map<String, Object> model;

        @Override
        public byte[] render(String templateName, Map<String, Object> model) {
            templates.add(templateName);
            this.model = model;
            return ("%PDF-1.4 " + templateName).getBytes(StandardCharsets.UTF_8);
        }
    }

    static class FailingRenderer implements ExercisePdfRenderer {

        private final RuntimeException exception;

        FailingRenderer(RuntimeException exception) {
            this.exception = exception;
        }

        @Override
        public byte[] render(String templateName, Map<String, Object> model) {
            throw exception;
        }
    }
}
