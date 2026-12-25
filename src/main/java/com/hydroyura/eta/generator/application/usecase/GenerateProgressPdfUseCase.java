package com.hydroyura.eta.generator.application.usecase;

import com.hydroyura.eta.dictionary.api.word.PartOfSpeech;
import com.hydroyura.eta.generator.api.document.GenerateProgressPdf;
import com.hydroyura.eta.generator.api.document.GenerateProgressPdfCommand;
import com.hydroyura.eta.generator.api.document.PdfDocument;
import com.hydroyura.eta.generator.api.document.PdfRenderException;
import com.hydroyura.eta.generator.api.document.ProgressDynamicsData;
import com.hydroyura.eta.generator.api.document.ProgressLessonItem;
import com.hydroyura.eta.generator.api.document.ProgressWordItem;
import com.hydroyura.eta.generator.application.view.ProgressDynamicsView;
import com.hydroyura.eta.generator.application.view.ProgressLessonView;
import com.hydroyura.eta.generator.application.view.ProgressWordView;
import com.hydroyura.eta.generator.domain.document.ExercisePdfRenderer;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Детерминированный PDF-отчёт о прогрессе ученика за период (без LLM и квот).
 */
public class GenerateProgressPdfUseCase implements GenerateProgressPdf {

    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("dd.MM.yyyy");

    private final ExercisePdfRenderer renderer;

    private final Clock clock;

    private final ZoneId zone;

    public GenerateProgressPdfUseCase(ExercisePdfRenderer renderer, Clock clock) {
        this(renderer, clock, ZoneId.systemDefault());
    }

    public GenerateProgressPdfUseCase(ExercisePdfRenderer renderer, Clock clock, ZoneId zone) {
        this.renderer = Objects.requireNonNull(renderer, "renderer must not be null");
        this.clock = Objects.requireNonNull(clock, "clock must not be null");
        this.zone = Objects.requireNonNull(zone, "zone must not be null");
    }

    @Override
    public PdfDocument execute(GenerateProgressPdfCommand command) {
        Objects.requireNonNull(command, "command must not be null");

        Map<String, Object> model = new HashMap<>();
        model.put("studentName", command.studentName());
        model.put("cefrLevel", command.cefrLevel());
        model.put("periodLabel", command.periodLabel());
        model.put("periodRange", command.periodRange());
        model.put("generatedAt", formatDate(command.generatedAt()));
        model.put("dynamics", dynamicsView(command.dynamics()));
        model.put("learnedWords", command.learnedWords().stream()
                .map(GenerateProgressPdfUseCase::wordView)
                .toList());
        model.put("lessons", command.lessons().stream()
                .map(this::lessonView)
                .toList());

        byte[] bytes;
        try {
            bytes = renderer.render("progress", model);
        } catch (PdfRenderException e) {
            throw e;
        } catch (RuntimeException e) {
            throw new PdfRenderException("Failed to render progress PDF", e);
        }
        return new PdfDocument(fileName(command), bytes);
    }

    private String fileName(GenerateProgressPdfCommand command) {
        var student = PdfFileNames.sanitize(command.studentName());
        var token = PdfFileNames.sanitize(command.periodToken());

        var parts = new ArrayList<String>();
        parts.add("progress");
        if (student.codePoints().anyMatch(Character::isLetterOrDigit)) {
            parts.add(student);
        }
        if (token.codePoints().anyMatch(Character::isLetterOrDigit)) {
            parts.add(token);
        }
        parts.add(PdfFileNames.timestamp(clock));
        return String.join("_", parts) + ".pdf";
    }

    private static ProgressDynamicsView dynamicsView(ProgressDynamicsData data) {
        return new ProgressDynamicsView(
                data.totalWords(),
                data.addedInPeriod(),
                data.learnedInPeriod(),
                data.currentTotal(),
                data.currentNew(),
                data.currentInProgress(),
                data.currentLearned(),
                data.atStartTotal(),
                data.atStartNew(),
                data.atStartInProgress(),
                data.atStartLearned());
    }

    private ProgressLessonView lessonView(ProgressLessonItem lesson) {
        var words = lesson.words().stream()
                .map(GenerateProgressPdfUseCase::wordView)
                .toList();
        return new ProgressLessonView(formatDate(lesson.startedAt()), lesson.durationMinutes(), words.size(), words);
    }

    private static ProgressWordView wordView(ProgressWordItem word) {
        return new ProgressWordView(word.value(), String.join(", ", word.translations()),
                posLabel(word.partOfSpeech()));
    }

    private String formatDate(Instant instant) {
        return LocalDate.ofInstant(instant, zone).format(DATE_FORMAT);
    }

    private static String posLabel(PartOfSpeech pos) {
        return switch (pos) {
            case NOUN -> "существительное";
            case VERB -> "глагол";
            case ADJECTIVE -> "прилагательное";
            case EXPRESSION -> "выражение";
        };
    }
}
