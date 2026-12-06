package com.hydroyura.eta.generator.application.usecase;

import com.hydroyura.eta.dictionary.api.word.PartOfSpeech;
import com.hydroyura.eta.dictionary.api.word.WordProjection;
import com.hydroyura.eta.dictionary.api.word.WordStatus;
import com.hydroyura.eta.generator.api.document.GenerateDictionaryPdf;
import com.hydroyura.eta.generator.api.document.GenerateDictionaryPdfCommand;
import com.hydroyura.eta.generator.api.document.PdfDocument;
import com.hydroyura.eta.generator.application.view.DictionaryPosGroupView;
import com.hydroyura.eta.generator.application.view.DictionarySectionView;
import com.hydroyura.eta.generator.application.view.DictionarySummaryView;
import com.hydroyura.eta.generator.application.view.DictionaryWordView;
import com.hydroyura.eta.generator.domain.document.ExercisePdfRenderer;
import java.time.Clock;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

public class GenerateDictionaryPdfUseCase implements GenerateDictionaryPdf {

    private final ExercisePdfRenderer renderer;

    private final Clock clock;

    public GenerateDictionaryPdfUseCase(ExercisePdfRenderer renderer, Clock clock) {
        this.renderer = Objects.requireNonNull(renderer, "renderer must not be null");
        this.clock = Objects.requireNonNull(clock, "clock must not be null");
    }

    @Override
    public PdfDocument execute(GenerateDictionaryPdfCommand command) {
        var words = command.words();
        var model = new HashMap<String, Object>();
        model.put("studentName", command.studentName());
        model.put("cefrLevel", command.cefrLevel());
        model.put("summary", summary(words));
        model.put("sections", sections(words));

        var bytes = renderer.render("dictionary", model);
        return new PdfDocument(fileName(command), bytes);
    }

    private static DictionarySummaryView summary(List<WordProjection> words) {
        var total = words.size();
        var newCount = (int) words.stream().filter(word -> word.status() == WordStatus.NEW).count();
        var inProgressCount = (int) words.stream().filter(word -> word.status() == WordStatus.IN_PROGRESS).count();
        var learnedCount = (int) words.stream().filter(word -> word.status() == WordStatus.LEARNED).count();
        return new DictionarySummaryView(total, newCount, inProgressCount, learnedCount);
    }

    private static List<DictionarySectionView> sections(List<WordProjection> words) {
        var byStatus = new EnumMap<WordStatus, List<WordProjection>>(WordStatus.class);
        for (var status : WordStatus.values()) {
            byStatus.put(status, new ArrayList<>());
        }
        for (var word : words) {
            byStatus.get(word.status()).add(word);
        }

        var sections = new ArrayList<DictionarySectionView>();
        for (var status : WordStatus.values()) {
            var statusWords = byStatus.get(status);
            if (statusWords.isEmpty()) {
                continue;
            }
            var posGroups = posGroups(statusWords);
            sections.add(new DictionarySectionView(statusLabel(status), statusWords.size(), posGroups));
        }
        return sections;
    }

    private static List<DictionaryPosGroupView> posGroups(List<WordProjection> statusWords) {
        var posGroups = new ArrayList<DictionaryPosGroupView>();
        for (var pos : PartOfSpeech.values()) {
            var words = statusWords.stream()
                    .filter(word -> word.partOfSpeech() == pos)
                    .sorted(Comparator.comparing(WordProjection::value, String.CASE_INSENSITIVE_ORDER))
                    .map(GenerateDictionaryPdfUseCase::wordView)
                    .toList();
            if (words.isEmpty()) {
                continue;
            }
            posGroups.add(new DictionaryPosGroupView(posLabel(pos), words));
        }
        return posGroups;
    }

    private static DictionaryWordView wordView(WordProjection word) {
        return new DictionaryWordView(word.value(), translations(word));
    }

    private static String translations(WordProjection word) {
        return word.translations().stream()
                .sorted(String.CASE_INSENSITIVE_ORDER)
                .collect(Collectors.joining(", "));
    }

    private static String statusLabel(WordStatus status) {
        return switch (status) {
            case NEW -> "New";
            case IN_PROGRESS -> "In progress";
            case LEARNED -> "Learned";
        };
    }

    private static String posLabel(PartOfSpeech pos) {
        return switch (pos) {
            case NOUN -> "Noun";
            case VERB -> "Verb";
            case ADJECTIVE -> "Adjective";
            case EXPRESSION -> "Expression";
        };
    }

    private String fileName(GenerateDictionaryPdfCommand command) {
        var student = PdfFileNames.sanitize(command.studentName());
        var cefr = PdfFileNames.sanitize(command.cefrLevel());

        var parts = new ArrayList<String>();
        parts.add("dictionary");
        if (hasAlphanumeric(student)) {
            parts.add(student);
        }
        if (hasAlphanumeric(cefr)) {
            parts.add(cefr);
        }
        parts.add(PdfFileNames.timestamp(clock));

        return String.join("_", parts) + ".pdf";
    }

    private static boolean hasAlphanumeric(String value) {
        return value != null && value.codePoints().anyMatch(Character::isLetterOrDigit);
    }
}
