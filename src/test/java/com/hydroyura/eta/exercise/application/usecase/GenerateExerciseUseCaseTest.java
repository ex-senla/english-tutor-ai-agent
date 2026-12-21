package com.hydroyura.eta.exercise.application.usecase;

import com.hydroyura.eta.dictionary.api.dictionary.DictionaryId;
import com.hydroyura.eta.dictionary.api.dictionary.DictionaryStats;
import com.hydroyura.eta.dictionary.api.dictionary.FindWords;
import com.hydroyura.eta.dictionary.api.word.PartOfSpeech;
import com.hydroyura.eta.dictionary.api.word.WordInfoId;
import com.hydroyura.eta.dictionary.api.word.WordProjection;
import com.hydroyura.eta.dictionary.api.word.WordStatus;
import com.hydroyura.eta.exercise.api.exercise.CatalogTopic;
import com.hydroyura.eta.exercise.api.exercise.CustomTopic;
import com.hydroyura.eta.exercise.api.exercise.ExerciseGenerationException;
import com.hydroyura.eta.exercise.api.exercise.ExerciseId;
import com.hydroyura.eta.exercise.api.exercise.ExerciseItem;
import com.hydroyura.eta.exercise.api.exercise.ExerciseType;
import com.hydroyura.eta.exercise.api.exercise.GenerateExerciseCommand;
import com.hydroyura.eta.exercise.api.exercise.TopicUnavailableException;
import com.hydroyura.eta.exercise.application.port.ExerciseDraft;
import com.hydroyura.eta.exercise.application.port.ExerciseGenerator;
import com.hydroyura.eta.exercise.application.port.WordData;
import com.hydroyura.eta.exercise.application.topic.GrammarTopicCatalog;
import com.hydroyura.eta.exercise.domain.exercise.Exercise;
import com.hydroyura.eta.exercise.domain.exercise.ExerciseRepository;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.dao.OptimisticLockingFailureException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class GenerateExerciseUseCaseTest {

    private static final GrammarTopicCatalog CATALOG = new GrammarTopicCatalog(
            "/exercise/topics/v2/standard/grammar-topics.json");

    @Test
    void shouldGenerateOnlyFromSelectedWordIds() {
        var dictId = DictionaryId.generate();
        var appleId = WordInfoId.generate();
        var runId = WordInfoId.generate();
        var bigId = WordInfoId.generate();

        var findWords = new StubFindWords(Set.of(
                new WordProjection(appleId, "apple", List.of("яблоко", "плод"), PartOfSpeech.NOUN, WordStatus.NEW),
                new WordProjection(runId, "run", List.of("бежать"), PartOfSpeech.VERB, WordStatus.IN_PROGRESS),
                new WordProjection(bigId, "big", List.of("большой"), PartOfSpeech.ADJECTIVE, WordStatus.LEARNED)));

        var generator = new RecordingGenerator(exerciseDraft(List.of()));
        var repository = new StubExerciseRepository();
        var useCase = new GenerateExerciseUseCase(generator, findWords, CATALOG,
                new PersistGeneratedExercise(repository));

        var command = new GenerateExerciseCommand(ExerciseType.FILL_IN_THE_BLANK, new CatalogTopic("present-simple"),
                null, dictId, "A2", Set.of(appleId, runId));
        useCase.execute(command);

        assertThat(generator.receivedWords).extracting(WordData::value)
                .containsExactlyInAnyOrder("apple", "run");
        assertThat(generator.receivedWords)
                .filteredOn(word -> word.value().equals("apple"))
                .singleElement()
                .satisfies(word -> assertThat(word.translations()).containsExactly("яблоко", "плод"));
        assertThat(repository.saved.getWordInfoIds()).containsExactlyInAnyOrder(appleId, runId);
    }

    @Test
    void shouldPassRemarkToGenerator() {
        var dictId = DictionaryId.generate();
        var findWords = new StubFindWords(Set.of());
        var generator = new RecordingGenerator(exerciseDraft(List.of()));
        var repository = new StubExerciseRepository();
        var useCase = new GenerateExerciseUseCase(generator, findWords, CATALOG,
                new PersistGeneratedExercise(repository));

        useCase.execute(new GenerateExerciseCommand(ExerciseType.FILL_IN_THE_BLANK,
                new CatalogTopic("present-simple"), null, dictId, "A2", Set.of(), "сделай про путешествия"));

        assertThat(generator.receivedCommand.remark()).isEqualTo("сделай про путешествия");
    }

    @Test
    void shouldBuildDisplayPathForCatalogTopic() {
        var dictId = DictionaryId.generate();
        var findWords = new StubFindWords(Set.of());
        var generator = new RecordingGenerator(exerciseDraft(List.of()));
        var repository = new StubExerciseRepository();
        var useCase = new GenerateExerciseUseCase(generator, findWords, CATALOG,
                new PersistGeneratedExercise(repository));

        var dto = useCase.execute(new GenerateExerciseCommand(ExerciseType.FILL_IN_THE_BLANK,
                new CatalogTopic("present-simple"), null, dictId, "A2", Set.of()));

        assertThat(dto.topic()).isEqualTo(new CatalogTopic("present-simple"));
        assertThat(generator.receivedDisplayTopic).isEqualTo("Tenses and Aspects › Present › Present Simple");
    }

    @Test
    void shouldKeepCustomTopicTextAsDisplay() {
        var dictId = DictionaryId.generate();
        var findWords = new StubFindWords(Set.of());
        var generator = new RecordingGenerator(exerciseDraft(List.of()));
        var repository = new StubExerciseRepository();
        var useCase = new GenerateExerciseUseCase(generator, findWords, CATALOG,
                new PersistGeneratedExercise(repository));

        var dto = useCase.execute(new GenerateExerciseCommand(ExerciseType.FILL_IN_THE_BLANK,
                new CustomTopic("Past Simple"), null, dictId, "A2", Set.of()));

        assertThat(dto.topic()).isEqualTo(new CustomTopic("Past Simple"));
        assertThat(generator.receivedDisplayTopic).isEqualTo("Past Simple");
    }

    @Test
    void shouldPreserveThematicTopic() {
        var dictId = DictionaryId.generate();
        var findWords = new StubFindWords(Set.of());
        var generator = new RecordingGenerator(exerciseDraft(List.of()));
        var repository = new StubExerciseRepository();
        var useCase = new GenerateExerciseUseCase(generator, findWords, CATALOG,
                new PersistGeneratedExercise(repository));

        var dto = useCase.execute(new GenerateExerciseCommand(ExerciseType.FILL_IN_THE_BLANK,
                new CatalogTopic("present-simple"), "Travel", dictId, "A2", Set.of()));

        assertThat(dto.topic()).isEqualTo(new CatalogTopic("present-simple"));
        assertThat(dto.thematicTopic()).isEqualTo("Travel");
        assertThat(repository.saved.getThematicTopic()).isEqualTo("Travel");
    }

    @Test
    void shouldGenerateWithEmptySelection() {
        var dictId = DictionaryId.generate();
        var appleId = WordInfoId.generate();
        var findWords = new StubFindWords(Set.of(
                new WordProjection(appleId, "apple", List.of("яблоко"), PartOfSpeech.NOUN, WordStatus.NEW)));

        var generator = new RecordingGenerator(exerciseDraft(List.of()));
        var repository = new StubExerciseRepository();
        var useCase = new GenerateExerciseUseCase(generator, findWords, CATALOG,
                new PersistGeneratedExercise(repository));

        var command = new GenerateExerciseCommand(ExerciseType.FILL_IN_THE_BLANK, new CatalogTopic("past-simple"),
                null, dictId, "A2", Set.of());
        useCase.execute(command);

        assertThat(generator.receivedWords).isEmpty();
        assertThat(repository.saved.getWordInfoIds()).isEmpty();
    }

    @Test
    void shouldCallLlmOnceAndPersistInsideRetryUnit() {
        var dictId = DictionaryId.generate();
        var findWords = new StubFindWords(Set.of());
        var generator = mock(ExerciseGenerator.class);
        when(generator.generate(any(), any(), any())).thenReturn(exerciseDraft(List.of()));
        var repository = mock(ExerciseRepository.class);

        var useCase = new GenerateExerciseUseCase(generator, findWords, CATALOG,
                new PersistGeneratedExercise(repository));
        useCase.execute(new GenerateExerciseCommand(ExerciseType.FILL_IN_THE_BLANK,
                new CatalogTopic("present-simple"), null, dictId, "A2", Set.of()));

        verify(generator, times(1)).generate(any(), any(), any());
        verify(repository, times(1)).save(any());
    }

    @Test
    void shouldNotRegenerateLlmWhenPersistAttemptConflicts() {
        var dictId = DictionaryId.generate();
        var findWords = new StubFindWords(Set.of());
        var generator = mock(ExerciseGenerator.class);
        when(generator.generate(any(), any(), any())).thenReturn(exerciseDraft(List.of()));

        var failingAttempt = mock(PersistGeneratedExercise.class);
        doThrow(new OptimisticLockingFailureException("conflict"))
                .doNothing()
                .when(failingAttempt).execute(any());

        var useCase = new GenerateExerciseUseCase(generator, findWords, CATALOG, failingAttempt);
        useCase.execute(new GenerateExerciseCommand(ExerciseType.FILL_IN_THE_BLANK,
                new CatalogTopic("present-simple"), null, dictId, "A2", Set.of()));

        verify(generator, times(1)).generate(any(), any(), any());
        verify(failingAttempt, times(2)).execute(any());
    }

    @Test
    void shouldNotSaveWhenGeneratorThrows() {
        var dictId = DictionaryId.generate();
        var findWords = new StubFindWords(Set.of());
        var generator = mock(ExerciseGenerator.class);
        when(generator.generate(any(), any(), any())).thenThrow(new ExerciseGenerationException("AI down"));
        var repository = mock(ExerciseRepository.class);

        var useCase = new GenerateExerciseUseCase(generator, findWords, CATALOG,
                new PersistGeneratedExercise(repository));

        assertThatThrownBy(() -> useCase.execute(new GenerateExerciseCommand(ExerciseType.FILL_IN_THE_BLANK,
                new CatalogTopic("present-simple"), null, dictId, "A2", Set.of())))
                .isInstanceOf(ExerciseGenerationException.class)
                .hasMessage("AI down");

        verify(repository, never()).save(any());
    }

    private static final GrammarTopicCatalog VISIBILITY_CATALOG = new GrammarTopicCatalog(
            "/exercise/topics/v2/visibility/grammar-topics.json");

    static Stream<Arguments> unavailableTopics() {
        return Stream.of(
                Arguments.of("unknown", CATALOG, "unknown-slug"),
                Arguments.of("section (root)", CATALOG, "tenses-and-aspects"),
                Arguments.of("section (sub)", CATALOG, "present"),
                Arguments.of("draft (published=false, enabled=false)", CATALOG, "past-perfect-continuous"),
                Arguments.of("draft hidden in catalog", CATALOG, "future-simple"),
                Arguments.of("published but disabled", VISIBILITY_CATALOG, "leaf-published-only"),
                Arguments.of("enabled but not published", VISIBILITY_CATALOG, "leaf-enabled-only"));
    }

    @ParameterizedTest(name = "{0}: {2}")
    @MethodSource("unavailableTopics")
    void shouldRejectUnavailableCatalogTopicWithTopicUnavailableExceptionBeforeAnyCollaborator(String kind,
            GrammarTopicCatalog catalog, String slug) {
        var generator = mock(ExerciseGenerator.class);
        var findWords = mock(FindWords.class);
        var repository = mock(ExerciseRepository.class);
        var useCase = new GenerateExerciseUseCase(generator, findWords, catalog,
                new PersistGeneratedExercise(repository));

        assertThatThrownBy(() -> useCase.execute(new GenerateExerciseCommand(ExerciseType.FILL_IN_THE_BLANK,
                new CatalogTopic(slug), null, DictionaryId.generate(), "A2", Set.of())))
                .isInstanceOf(TopicUnavailableException.class)
                .isInstanceOf(ExerciseGenerationException.class)
                .hasMessageContaining(slug);

        verifyNoInteractions(generator, findWords, repository);
    }

    private static ExerciseDraft exerciseDraft(List<ExerciseItem> items) {
        return new ExerciseDraft("content", List.of("answer"), items);
    }

    static class RecordingGenerator implements ExerciseGenerator {

        Set<WordData> receivedWords;

        String receivedDisplayTopic;

        GenerateExerciseCommand receivedCommand;

        private final ExerciseDraft draft;

        RecordingGenerator(ExerciseDraft draft) {
            this.draft = draft;
        }

        @Override
        public ExerciseDraft generate(GenerateExerciseCommand command, String displayTopic, Set<WordData> words) {
            this.receivedCommand = command;
            this.receivedWords = words;
            this.receivedDisplayTopic = displayTopic;
            return draft;
        }
    }

    static class StubFindWords implements FindWords {

        private final Set<WordProjection> projections;

        StubFindWords(Set<WordProjection> projections) {
            this.projections = projections;
        }

        @Override
        public Set<WordProjection> findByDictionaryId(DictionaryId dictionaryId) {
            return projections;
        }

        @Override
        public Set<WordProjection> findByDictionaryIdAndWordIds(DictionaryId dictionaryId,
                Set<WordInfoId> wordInfoIds) {
            return projections.stream()
                    .filter(projection -> wordInfoIds.contains(projection.id()))
                    .collect(Collectors.toSet());
        }

        @Override
        public DictionaryStats getStats(DictionaryId dictionaryId) {
            return new DictionaryStats(projections.size(), 0, 0, 0);
        }
    }

    static class StubExerciseRepository implements ExerciseRepository {

        Exercise saved;

        @Override
        public Exercise save(Exercise exercise) {
            this.saved = exercise;
            return exercise;
        }

        @Override
        public Optional<Exercise> findById(ExerciseId id) {
            return Optional.empty();
        }
    }
}
