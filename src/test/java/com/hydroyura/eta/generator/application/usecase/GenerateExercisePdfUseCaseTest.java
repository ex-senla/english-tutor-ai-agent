package com.hydroyura.eta.generator.application.usecase;

import com.hydroyura.eta.dictionary.api.word.PartOfSpeech;
import com.hydroyura.eta.dictionary.api.word.WordInfoId;
import com.hydroyura.eta.dictionary.api.word.WordProjection;
import com.hydroyura.eta.dictionary.api.word.WordStatus;
import com.hydroyura.eta.exercise.api.exercise.CatalogTopic;
import com.hydroyura.eta.exercise.api.exercise.CustomTopic;
import com.hydroyura.eta.exercise.api.exercise.ExerciseDto;
import com.hydroyura.eta.exercise.api.exercise.ExerciseId;
import com.hydroyura.eta.exercise.api.exercise.ExerciseItem;
import com.hydroyura.eta.exercise.api.exercise.ExerciseTopic;
import com.hydroyura.eta.exercise.api.exercise.ExerciseTopics;
import com.hydroyura.eta.exercise.api.exercise.ExerciseType;
import com.hydroyura.eta.exercise.api.exercise.NoTopic;
import com.hydroyura.eta.exercise.api.exercise.ReviewTopic;
import com.hydroyura.eta.exercise.domain.exercise.ExerciseStatus;
import com.hydroyura.eta.generator.api.document.GenerateExercisePdfCommand;
import com.hydroyura.eta.generator.application.view.AnswerItemView;
import com.hydroyura.eta.generator.application.view.ExerciseItemView;
import com.hydroyura.eta.generator.application.view.UsedWordView;
import com.hydroyura.eta.generator.domain.document.ExercisePdfRenderer;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class GenerateExercisePdfUseCaseTest {

    private static final Clock FIXED_CLOCK = Clock.fixed(Instant.parse("2026-10-21T20:30:00.123Z"), ZoneOffset.UTC);

    private RecordingRenderer renderer;

    private ExerciseTopics exerciseTopics;

    private GenerateExercisePdfUseCase useCase;

    @BeforeEach
    void setUp() {
        renderer = new RecordingRenderer();
        exerciseTopics = mock(ExerciseTopics.class);
        when(exerciseTopics.displayTopic(any())).thenAnswer(invocation -> {
            var topic = invocation.getArgument(0, ExerciseTopic.class);
            return switch (topic) {
                case CatalogTopic catalog -> catalog.slug();
                case CustomTopic custom -> custom.name();
                case ReviewTopic ignored -> ReviewTopic.LABEL;
                case NoTopic ignored -> "";
            };
        });
        useCase = new GenerateExercisePdfUseCase(renderer, exerciseTopics, FIXED_CLOCK);
    }

    @Test
    void reviewExerciseShouldUseReviewLabelInBothPdfsAndFileName() {
        var reviewExercise = new ExerciseDto(ExerciseId.generate(), ExerciseType.FILL_IN_THE_BLANK,
                ReviewTopic.INSTANCE, null, "1. I travel to the mountains ___", List.of("travel"),
                List.of(new ExerciseItem("I travel to the mountains ___", List.of(), "travel")),
                ExerciseStatus.GENERATED);

        var bundle = useCase.execute(command(reviewExercise, List.of(word("travel", "путешествовать"))));

        assertThat(renderer.modelFor("exercise").get("topic")).isEqualTo("Повторение слов");
        assertThat(renderer.modelFor("answers").get("topic")).isEqualTo("Повторение слов");
        assertThat(bundle.exercise().fileName()).startsWith("exercise_повторение_слов_b1_alice_");
        assertThat(bundle.answers().fileName()).startsWith("answers_повторение_слов_b1_alice_");
        assertThat(bundle.exercise().fileName()).doesNotContain("animals", "present-simple");
    }

    @Test
    void shouldProduceTwoPdfDocumentsWithDistinctNames() {
        var bundle = useCase.execute(command(exercise("I travel to the mountains ___"),
                List.of(word("travel", "путешествовать"), word("apple", "яблоко"))));

        assertThat(bundle.exercise().fileName()).startsWith("exercise_");
        assertThat(bundle.answers().fileName()).startsWith("answers_");
        assertThat(bundle.exercise().fileName()).isNotEqualTo(bundle.answers().fileName());
        assertThat(new String(bundle.exercise().content(), StandardCharsets.UTF_8)).startsWith("%PDF");
        assertThat(new String(bundle.answers().content(), StandardCharsets.UTF_8)).startsWith("%PDF");
    }

    @Test
    void shouldIncludeMetadataInFileName() {
        var bundle = useCase.execute(command(exercise("I travel to the mountains ___"),
                List.of(word("travel", "путешествовать"))));

        assertThat(bundle.exercise().fileName())
                .startsWith("exercise_animals_b1_alice_")
                .contains("20261021-203000-123")
                .endsWith(".pdf");
        assertThat(bundle.answers().fileName())
                .startsWith("answers_animals_b1_alice_");
    }

    @Test
    void shouldProduceUniqueFileNamesAcrossGenerations() {
        var clock = new MutableClock(Instant.parse("2026-10-21T20:30:00.123Z"));
        var localUseCase = new GenerateExercisePdfUseCase(renderer, exerciseTopics, clock);
        var cmd = command(exercise("I travel to the mountains ___"),
                List.of(word("travel", "путешествовать")));

        var first = localUseCase.execute(cmd);
        clock.set(Instant.parse("2026-10-21T20:30:01.456Z"));
        var second = localUseCase.execute(cmd);

        assertThat(first.exercise().fileName()).isNotEqualTo(second.exercise().fileName());
        assertThat(first.answers().fileName()).isNotEqualTo(second.answers().fileName());
    }

    @Test
    void shouldBoldUsedWordsInStudentDocument() {
        useCase.execute(command(exercise("I travel to the mountains ___"),
                List.of(word("travel", "путешествовать"), word("apple", "яблоко"))));

        var model = renderer.modelFor("exercise");
        var items = (List<ExerciseItemView>) model.get("items");

        assertThat(items.get(0).getSentence()).contains("<b>travel</b>");
        assertThat(items.get(0).getSentence()).doesNotContain("<b>apple</b>");
    }

    @Test
    void shouldListOnlyUsedWordsInTeacherDocument() {
        useCase.execute(command(exercise("I travel to the mountains ___"),
                List.of(word("travel", "путешествовать"), word("apple", "яблоко"))));

        var model = renderer.modelFor("answers");
        var usedWords = (List<UsedWordView>) model.get("usedWords");

        assertThat(usedWords).hasSize(1);
        assertThat(usedWords.get(0).getValue()).isEqualTo("travel");
        assertThat(usedWords.get(0).getTranslations()).isEqualTo("путешествовать");
    }

    @Test
    void shouldListUsedWordTranslationsInStoredOrder() {
        useCase.execute(command(exercise("I read a book ___"),
                List.of(new WordProjection(WordInfoId.generate(), "book", List.of("книга", "том"),
                        PartOfSpeech.NOUN, WordStatus.NEW))));

        var model = renderer.modelFor("answers");
        var usedWords = (List<UsedWordView>) model.get("usedWords");

        assertThat(usedWords).hasSize(1);
        assertThat(usedWords.get(0).getValue()).isEqualTo("book");
        assertThat(usedWords.get(0).getTranslations()).isEqualTo("книга, том");
    }

    @Test
    void shouldMatchVocabularyCaseInsensitive() {
        useCase.execute(command(exercise("We Travel home ___"), List.of(word("travel", "путешествовать"))));

        var model = renderer.modelFor("exercise");
        var items = (List<ExerciseItemView>) model.get("items");

        assertThat(items.get(0).getSentence()).contains("<b>Travel</b>");
    }

    @Test
    void shouldNotMatchWordInsideAnotherWord() {
        useCase.execute(command(exercise("We travelled home ___"), List.of(word("travel", "путешествовать"))));

        var model = renderer.modelFor("exercise");
        var items = (List<ExerciseItemView>) model.get("items");

        assertThat(items.get(0).getSentence()).doesNotContain("<b>");
    }

    @Test
    void shouldNotBoldDictionaryWordsInOptions() {
        useCase.execute(command(
                exerciseWithOptions("We ___ home.", List.of("travel", "travelled", "travels")),
                List.of(word("travel", "путешествовать"))));

        var model = renderer.modelFor("exercise");
        var items = (List<ExerciseItemView>) model.get("items");

        assertThat(items.get(0).getOptions())
                .allSatisfy(option -> assertThat(option).doesNotContain("<b>"));
    }

    @Test
    void shouldIncludeContextBadgeInBothDocumentsWhenThematicTopicPresent() {
        useCase.execute(command(exerciseWithThematicTopic("I travel ___ daily.", "Travel"),
                List.of(word("travel", "путешествовать"))));

        assertThat(renderer.modelFor("exercise").get("thematicTopic")).isEqualTo("Travel");
        assertThat(renderer.modelFor("answers").get("thematicTopic")).isEqualTo("Travel");
    }

    @Test
    void shouldNotIncludeContextBadgeWhenThematicTopicBlank() {
        useCase.execute(command(exercise("I travel ___ daily."), List.of(word("travel", "путешествовать"))));

        assertThat(renderer.modelFor("exercise")).doesNotContainKey("thematicTopic");
        assertThat(renderer.modelFor("answers")).doesNotContainKey("thematicTopic");
    }

    @Test
    void shouldPutRawThematicTopicInModel() {
        useCase.execute(command(exerciseWithThematicTopic("I travel ___ daily.", "Food & <drinks>"),
                List.of(word("travel", "путешествовать"))));

        // Thymeleaf (th:text) is responsible for escaping; the use case must not pre-escape,
        // otherwise the value would be escaped twice in the rendered PDF.
        assertThat(renderer.modelFor("exercise").get("thematicTopic")).isEqualTo("Food & <drinks>");
        assertThat(renderer.modelFor("answers").get("thematicTopic")).isEqualTo("Food & <drinks>");
    }

    @Test
    void shouldPutRawAnswersInTeacherModel() {
        useCase.execute(command(
                exerciseWithItems(List.of(
                        new ExerciseItem("First ___", List.of(), "Tom & Jerry"),
                        new ExerciseItem("Second ___", List.of(), "<tag>"))),
                List.of()));

        var model = renderer.modelFor("answers");
        var answers = (List<AnswerItemView>) model.get("answers");

        // Thymeleaf (th:text) is responsible for escaping; the use case must not pre-escape.
        assertThat(answers).extracting(AnswerItemView::getAnswer)
                .containsExactly("Tom & Jerry", "<tag>");
    }

    @Test
    void shouldPutRawUsedWordValueAndTranslationsInTeacherModel() {
        useCase.execute(command(
                exerciseWithItems(List.of(new ExerciseItem("We watch Tom & Jerry ___", List.of(), "watched"))),
                List.of(word("Tom & Jerry", "перевод & <тест>"))));

        var model = renderer.modelFor("answers");
        var usedWords = (List<UsedWordView>) model.get("usedWords");

        assertThat(usedWords).hasSize(1);
        assertThat(usedWords.get(0).getValue()).isEqualTo("Tom & Jerry");
        assertThat(usedWords.get(0).getTranslations()).isEqualTo("перевод & <тест>");
    }

    @Test
    void shouldPutRawOptionsWithLetterPrefixInStudentModel() {
        useCase.execute(command(
                exerciseWithOptions("We watch ___ home.", List.of("Tom & Jerry", "<tag>")),
                List.of()));

        var model = renderer.modelFor("exercise");
        var items = (List<ExerciseItemView>) model.get("items");

        // The letter prefix is added here; the option text stays raw for th:text to escape once.
        assertThat(items.get(0).getOptions())
                .containsExactly("A) Tom & Jerry", "B) <tag>");
    }

    @Test
    void shouldKeepSentenceEscapedAndBoldedInStudentModel() {
        useCase.execute(command(
                exerciseWithOptions("Tom & <Jerry> ___", List.of("Tom & Jerry")),
                List.of(word("Jerry", "Джерри"))));

        var model = renderer.modelFor("exercise");
        var items = (List<ExerciseItemView>) model.get("items");

        // Documented exception: the sentence is pre-escaped and bolded in the use case,
        // then rendered verbatim via th:utext.
        assertThat(items.get(0).getSentence())
                .contains("Tom &amp; &lt;<b>Jerry</b>&gt; ___")
                .doesNotContain("<Jerry>");
    }

    @Test
    void shouldPassTypeDataToBothDocumentsForGapFill() {
        useCase.execute(command(exercise("I travel ___ daily."), List.of()));

        for (var template : List.of("exercise", "answers")) {
            var model = renderer.modelFor(template);
            assertThat(model.get("typeLabel")).isEqualTo("Fill in the blank");
            assertThat(model.get("studentDirections"))
                    .isEqualTo("Complete each sentence with the missing word or phrase.");
            assertThat(model.get("writeIn")).isEqualTo(true);
        }
    }

    @Test
    void shouldPassTypeDataToBothDocumentsForMultipleChoice() {
        useCase.execute(command(exerciseWithOptions("We ___ home.", List.of("go", "goes")), List.of()));

        for (var template : List.of("exercise", "answers")) {
            var model = renderer.modelFor(template);
            assertThat(model.get("typeLabel")).isEqualTo("Multiple choice");
            assertThat(model.get("studentDirections"))
                    .isEqualTo("Read each sentence and select the correct option.");
            assertThat(model.get("writeIn")).isEqualTo(false);
        }
    }

    @Test
    void shouldNotIncludeThematicTopicInFileName() {
        var bundle = useCase.execute(command(exerciseWithThematicTopic("I travel ___ daily.", "Travel"),
                List.of(word("travel", "путешествовать"))));

        assertThat(bundle.exercise().fileName()).doesNotContain("travel");
        assertThat(bundle.answers().fileName()).doesNotContain("travel");
        assertThat(bundle.exercise().fileName()).startsWith("exercise_animals_b1_alice_");
    }

    @Test
    void shouldPassTypeDataAndEmptyTopicForMatching() {
        var matching = new ExerciseDto(ExerciseId.generate(), ExerciseType.MATCHING, NoTopic.INSTANCE, null,
                "1. apple", List.of("яблоко"),
                List.of(new ExerciseItem("apple", List.of("яблоко", "кот"), "яблоко")),
                ExerciseStatus.GENERATED);

        var bundle = useCase.execute(command(matching, List.of(word("apple", "яблоко"))));

        for (var template : List.of("exercise", "answers")) {
            var model = renderer.modelFor(template);
            assertThat(model.get("typeLabel")).isEqualTo("Matching");
            assertThat(model.get("studentDirections")).isEqualTo("Match each word with its translation.");
            assertThat(model.get("writeIn")).isEqualTo(false);
            assertThat(model.get("topic")).isEqualTo("");
        }
        assertThat(bundle.exercise().fileName()).startsWith("exercise_b1_alice_")
                .contains("20261021-203000-123").endsWith(".pdf")
                .doesNotContain("none").doesNotContain("no_topic");
        assertThat(bundle.answers().fileName()).startsWith("answers_b1_alice_")
                .doesNotContain("none").doesNotContain("no_topic");
    }

    @Test
    void shouldListOnlyPairedWordsInUsedVocabularyForMatching() {
        var pool = List.of("яблоко", "кот");
        var matching = new ExerciseDto(ExerciseId.generate(), ExerciseType.MATCHING, NoTopic.INSTANCE, null,
                "1. apple\n2. cat", List.of("яблоко", "кот"),
                List.of(new ExerciseItem("apple", pool, "яблоко"), new ExerciseItem("cat", pool, "кот")),
                ExerciseStatus.GENERATED);
        var vocabulary = List.of(
                new WordProjection(WordInfoId.generate(), "apple", List.of("яблоко", "плод"), PartOfSpeech.NOUN,
                        WordStatus.IN_PROGRESS),
                new WordProjection(WordInfoId.generate(), "cat", List.of("кот"), PartOfSpeech.NOUN,
                        WordStatus.NEW),
                new WordProjection(WordInfoId.generate(), "book", List.of("книга"), PartOfSpeech.NOUN,
                        WordStatus.NEW));

        useCase.execute(command(matching, vocabulary));

        var used = (List<UsedWordView>) renderer.modelFor("answers").get("usedWords");
        assertThat(used).extracting(UsedWordView::getValue).containsExactlyInAnyOrder("apple", "cat")
                .doesNotContain("book");
        assertThat(used.stream().filter(word -> word.getValue().equals("apple")).findFirst().orElseThrow()
                .getTranslations()).isEqualTo("яблоко, плод");
    }

    @Test
    void shouldPassTypeDataForNewLlmTypes() {
        for (var entry : List.of(
                Map.entry(ExerciseType.OPEN_CLOZE, "Open cloze"),
                Map.entry(ExerciseType.SENTENCE_TRANSFORMATION, "Sentence transformation"))) {
            var exercise = new ExerciseDto(ExerciseId.generate(), entry.getKey(), new CatalogTopic("animals"),
                    null, "1. item", List.of("walks"),
                    List.of(new ExerciseItem("She ___ to school every morning.", List.of(), "walks")),
                    ExerciseStatus.GENERATED);

            var localRenderer = new RecordingRenderer();
            new GenerateExercisePdfUseCase(localRenderer, exerciseTopics, FIXED_CLOCK)
                    .execute(command(exercise, List.of()));

            for (var template : List.of("exercise", "answers")) {
                var model = localRenderer.modelFor(template);
                assertThat(model.get("typeLabel")).as("label of %s", entry.getKey()).isEqualTo(entry.getValue());
                assertThat(model.get("studentDirections")).isEqualTo(entry.getKey().studentDirections());
                assertThat(model.get("writeIn")).isEqualTo(true);
            }
        }
    }

    private ExerciseDto exercise(String sentence) {
        return new ExerciseDto(
                ExerciseId.generate(),
                ExerciseType.FILL_IN_THE_BLANK,
                new CatalogTopic("animals"),
                null,
                "1. " + sentence,
                List.of("travelled"),
                List.of(new ExerciseItem(sentence, List.of(), "travelled")),
                ExerciseStatus.GENERATED
        );
    }

    private ExerciseDto exerciseWithOptions(String sentence, List<String> options) {
        return new ExerciseDto(
                ExerciseId.generate(),
                ExerciseType.MULTIPLE_CHOICE,
                new CustomTopic("Travel"),
                null,
                "1. " + sentence,
                List.of("travelled"),
                List.of(new ExerciseItem(sentence, options, "travelled")),
                ExerciseStatus.GENERATED
        );
    }

    private ExerciseDto exerciseWithThematicTopic(String sentence, String thematicTopic) {
        return new ExerciseDto(
                ExerciseId.generate(),
                ExerciseType.FILL_IN_THE_BLANK,
                new CatalogTopic("animals"),
                thematicTopic,
                "1. " + sentence,
                List.of("travelled"),
                List.of(new ExerciseItem(sentence, List.of(), "travelled")),
                ExerciseStatus.GENERATED
        );
    }

    private ExerciseDto exerciseWithItems(List<ExerciseItem> items) {
        return new ExerciseDto(
                ExerciseId.generate(),
                ExerciseType.FILL_IN_THE_BLANK,
                new CatalogTopic("animals"),
                null,
                String.join(" ", items.stream().map(ExerciseItem::sentence).toList()),
                items.stream().map(ExerciseItem::correctAnswer).toList(),
                items,
                ExerciseStatus.GENERATED
        );
    }

    private WordProjection word(String value, String translation) {
        return new WordProjection(WordInfoId.generate(), value, java.util.List.of(translation), PartOfSpeech.VERB,
                WordStatus.IN_PROGRESS);
    }

    private GenerateExercisePdfCommand command(ExerciseDto exercise, List<WordProjection> vocabulary) {
        return new GenerateExercisePdfCommand(exercise, vocabulary, "Alice", "B1");
    }

    static final class MutableClock extends Clock {

        private final ZoneId zone = ZoneOffset.UTC;

        private Instant instant;

        MutableClock(Instant instant) {
            this.instant = instant;
        }

        void set(Instant instant) {
            this.instant = instant;
        }

        @Override
        public ZoneId getZone() {
            return zone;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return instant;
        }
    }

    static class RecordingRenderer implements ExercisePdfRenderer {

        private final List<String> templates = new ArrayList<>();

        private final List<Map<String, Object>> models = new ArrayList<>();

        @Override
        public byte[] render(String templateName, Map<String, Object> model) {
            templates.add(templateName);
            models.add(model);
            return ("%PDF-1.4 " + templateName).getBytes(StandardCharsets.UTF_8);
        }

        Map<String, Object> modelFor(String template) {
            return models.get(templates.indexOf(template));
        }
    }
}
