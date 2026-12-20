package com.hydroyura.eta.generator.application.usecase;

import com.hydroyura.eta.dictionary.api.word.PartOfSpeech;
import com.hydroyura.eta.dictionary.api.word.WordInfoId;
import com.hydroyura.eta.dictionary.api.word.WordProjection;
import com.hydroyura.eta.dictionary.api.word.WordStatus;
import com.hydroyura.eta.generator.api.document.GenerateDictionaryPdfCommand;
import com.hydroyura.eta.generator.application.view.DictionaryPosGroupView;
import com.hydroyura.eta.generator.application.view.DictionarySectionView;
import com.hydroyura.eta.generator.application.view.DictionarySummaryView;
import com.hydroyura.eta.generator.application.view.DictionaryWordView;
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

class GenerateDictionaryPdfUseCaseTest {

    private static final Clock FIXED_CLOCK = Clock.fixed(Instant.parse("2026-10-21T20:30:00.123Z"), ZoneOffset.UTC);

    private RecordingRenderer renderer;

    private GenerateDictionaryPdfUseCase useCase;

    @BeforeEach
    void setUp() {
        renderer = new RecordingRenderer();
        useCase = new GenerateDictionaryPdfUseCase(renderer, FIXED_CLOCK);
    }

    @Test
    void shouldRenderTemplateWithOrderedSectionsAndPosGroups() {
        useCase.execute(command("Anna", "B1", List.of(
                word("Banana", List.of("банан"), PartOfSpeech.NOUN, WordStatus.NEW),
                word("apple", List.of("яблоко"), PartOfSpeech.NOUN, WordStatus.NEW),
                word("run", List.of("бегать"), PartOfSpeech.VERB, WordStatus.IN_PROGRESS),
                word("big", List.of("большой"), PartOfSpeech.ADJECTIVE, WordStatus.LEARNED),
                word("good morning", List.of("доброе утро"), PartOfSpeech.EXPRESSION, WordStatus.NEW))));

        assertThat(renderer.templates).containsExactly("dictionary");

        var sections = sections();
        assertThat(sections).extracting(DictionarySectionView::getStatusLabel)
                .containsExactly("New", "In progress", "Learned");
        assertThat(sections).extracting(DictionarySectionView::getCount).containsExactly(3, 1, 1);

        var newSection = sections.get(0);
        assertThat(newSection.getPosGroups()).extracting(DictionaryPosGroupView::getPosLabel)
                .containsExactly("Noun", "Expression");

        var nounGroup = newSection.getPosGroups().get(0);
        assertThat(nounGroup.getWords()).extracting(DictionaryWordView::getValue)
                .containsExactly("apple", "Banana");
    }

    @Test
    void shouldComputeSummaryFromWords() {
        useCase.execute(command("Anna", "B1", List.of(
                word("a", List.of("1"), PartOfSpeech.NOUN, WordStatus.NEW),
                word("b", List.of("2"), PartOfSpeech.NOUN, WordStatus.NEW),
                word("c", List.of("3"), PartOfSpeech.NOUN, WordStatus.NEW),
                word("d", List.of("4"), PartOfSpeech.NOUN, WordStatus.IN_PROGRESS),
                word("e", List.of("5"), PartOfSpeech.NOUN, WordStatus.IN_PROGRESS),
                word("f", List.of("6"), PartOfSpeech.NOUN, WordStatus.IN_PROGRESS),
                word("g", List.of("7"), PartOfSpeech.NOUN, WordStatus.IN_PROGRESS),
                word("h", List.of("8"), PartOfSpeech.NOUN, WordStatus.IN_PROGRESS),
                word("i", List.of("9"), PartOfSpeech.NOUN, WordStatus.LEARNED),
                word("j", List.of("10"), PartOfSpeech.NOUN, WordStatus.LEARNED))));

        var summary = (DictionarySummaryView) renderer.model.get("summary");
        assertThat(summary.getTotal()).isEqualTo(10);
        assertThat(summary.getNewCount()).isEqualTo(3);
        assertThat(summary.getInProgressCount()).isEqualTo(5);
        assertThat(summary.getLearnedCount()).isEqualTo(2);
    }

    @Test
    void shouldPutStudentNameAndLevelInModel() {
        useCase.execute(command("Anna", "B1", List.of(word("apple", List.of("яблоко"), PartOfSpeech.NOUN,
                WordStatus.NEW))));

        assertThat(renderer.model.get("studentName")).isEqualTo("Anna");
        assertThat(renderer.model.get("cefrLevel")).isEqualTo("B1");
    }

    @Test
    void shouldJoinTranslationsInStoredOrder() {
        useCase.execute(command("Anna", "B1", List.of(
                word("apple", List.of("яблоко", "фрукт"), PartOfSpeech.NOUN, WordStatus.NEW))));

        var words = firstSectionFirstGroupWords();
        assertThat(words).extracting(DictionaryWordView::getValue).containsExactly("apple");
        assertThat(words.get(0).getTranslations()).isEqualTo("яблоко, фрукт");
    }

    @Test
    void shouldKeepStoredTranslationOrderWhileSortingWordsInPosGroup() {
        useCase.execute(command("Anna", "B1", List.of(
                word("run", List.of("бежать", "бег"), PartOfSpeech.NOUN, WordStatus.NEW),
                word("apple", List.of("яблоко", "фрукт"), PartOfSpeech.NOUN, WordStatus.NEW))));

        var words = firstSectionFirstGroupWords();
        assertThat(words).extracting(DictionaryWordView::getValue).containsExactly("apple", "run");
        assertThat(words).extracting(DictionaryWordView::getTranslations)
                .containsExactly("яблоко, фрукт", "бежать, бег");
    }

    @Test
    void shouldRenderValueOnlyWhenTranslationsAbsent() {
        useCase.execute(command("Anna", "B1", List.of(
                word("hello", List.of(), PartOfSpeech.EXPRESSION, WordStatus.NEW))));

        var words = firstSectionFirstGroupWords();
        assertThat(words.get(0).getValue()).isEqualTo("hello");
        assertThat(words.get(0).getTranslations()).isEmpty();
    }

    @Test
    void shouldSortWordsCaseInsensitivelyWithinPosGroup() {
        useCase.execute(command("Anna", "B1", List.of(
                word("Banana", List.of("банан"), PartOfSpeech.NOUN, WordStatus.NEW),
                word("apple", List.of("яблоко"), PartOfSpeech.NOUN, WordStatus.NEW),
                word("Cherry", List.of("вишня"), PartOfSpeech.NOUN, WordStatus.NEW))));

        var words = firstSectionFirstGroupWords();
        assertThat(words).extracting(DictionaryWordView::getValue)
                .containsExactly("apple", "Banana", "Cherry");
    }

    @Test
    void shouldOmitEmptyStatusSections() {
        useCase.execute(command("Anna", "B1", List.of(
                word("apple", List.of("яблоко"), PartOfSpeech.NOUN, WordStatus.NEW),
                word("run", List.of("бегать"), PartOfSpeech.VERB, WordStatus.LEARNED))));

        assertThat(sections()).extracting(DictionarySectionView::getStatusLabel)
                .containsExactly("New", "Learned");
    }

    @Test
    void shouldOmitEmptyPosGroups() {
        useCase.execute(command("Anna", "B1", List.of(
                word("apple", List.of("яблоко"), PartOfSpeech.NOUN, WordStatus.NEW),
                word("run", List.of("бегать"), PartOfSpeech.VERB, WordStatus.NEW))));

        var newSection = sections().get(0);
        assertThat(newSection.getPosGroups()).extracting(DictionaryPosGroupView::getPosLabel)
                .containsExactly("Noun", "Verb");
    }

    @Test
    void shouldRenderEmptyDictionaryWithZeroSummary() {
        var document = useCase.execute(command("Anna", "B1", List.of()));

        assertThat(sections()).isEmpty();
        var summary = (DictionarySummaryView) renderer.model.get("summary");
        assertThat(summary.getTotal()).isZero();
        assertThat(summary.getNewCount()).isZero();
        assertThat(summary.getInProgressCount()).isZero();
        assertThat(summary.getLearnedCount()).isZero();
        assertThat(document.fileName()).startsWith("dictionary_");
    }

    @Test
    void shouldSanitizeFileName() {
        var document = useCase.execute(command("Anna S.", "B1", List.of()));

        assertThat(document.fileName())
                .startsWith("dictionary_anna_s__b1_")
                .endsWith(".pdf");
    }

    @Test
    void shouldSkipEmptyOrNonAlphanumericFileNameParts() {
        var emptyDocument = useCase.execute(command("", "", List.of()));
        assertThat(emptyDocument.fileName())
                .startsWith("dictionary_20261021-203000-123")
                .doesNotContain("__");

        var symbolsOnlyDocument = useCase.execute(command("!!!", "", List.of()));
        assertThat(symbolsOnlyDocument.fileName())
                .startsWith("dictionary_20261021-203000-123")
                .doesNotContain("__");
    }

    @Test
    void shouldKeepCyrillicLettersInFileName() {
        var document = useCase.execute(command("Иван", "B1", List.of()));

        assertThat(document.fileName()).startsWith("dictionary_иван_b1_");
    }

    @Test
    void shouldReturnNonEmptyPdfContent() {
        var document = useCase.execute(command("Anna", "B1", List.of(
                word("apple", List.of("яблоко"), PartOfSpeech.NOUN, WordStatus.NEW))));

        assertThat(new String(document.content(), StandardCharsets.UTF_8)).startsWith("%PDF");
    }

    private List<DictionarySectionView> sections() {
        return (List<DictionarySectionView>) renderer.model.get("sections");
    }

    private List<DictionaryWordView> firstSectionFirstGroupWords() {
        return sections().get(0).getPosGroups().get(0).getWords();
    }

    private static GenerateDictionaryPdfCommand command(String name, String cefr, List<WordProjection> words) {
        return new GenerateDictionaryPdfCommand(name, cefr, words);
    }

    private static WordProjection word(String value, List<String> translations, PartOfSpeech pos, WordStatus status) {
        return new WordProjection(WordInfoId.generate(), value, translations, pos, status);
    }

    static class RecordingRenderer implements ExercisePdfRenderer {

        private final List<String> templates = new ArrayList<>();

        private final List<Map<String, Object>> models = new ArrayList<>();

        private Map<String, Object> model;

        @Override
        public byte[] render(String templateName, Map<String, Object> model) {
            templates.add(templateName);
            models.add(model);
            this.model = model;
            return ("%PDF-1.4 " + templateName).getBytes(StandardCharsets.UTF_8);
        }
    }
}
