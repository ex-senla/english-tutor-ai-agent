package com.hydroyura.eta.exercise.application.usecase;

import com.hydroyura.eta.exercise.ExerciseAccessFixtures;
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
import com.hydroyura.eta.exercise.api.exercise.AccessTier;
import com.hydroyura.eta.exercise.api.exercise.TopicAccess;
import com.hydroyura.eta.exercise.api.exercise.TopicAccessDeniedException;
import com.hydroyura.eta.exercise.application.access.TopicAccessPolicy;
import com.hydroyura.eta.teacher.api.teacher.SubscriptionPlan;
import com.hydroyura.eta.teacher.api.teacher.TeacherNotFoundException;
import org.junit.jupiter.params.provider.ValueSource;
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
                new PersistGeneratedExercise(repository), ExerciseAccessFixtures.premiumAccess(CATALOG));

        var command = new GenerateExerciseCommand(ExerciseAccessFixtures.TEACHER_ID, ExerciseType.FILL_IN_THE_BLANK,
                new CatalogTopic("present-simple"),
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
                new PersistGeneratedExercise(repository), ExerciseAccessFixtures.premiumAccess(CATALOG));

        useCase.execute(new GenerateExerciseCommand(ExerciseAccessFixtures.TEACHER_ID, ExerciseType.FILL_IN_THE_BLANK,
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
                new PersistGeneratedExercise(repository), ExerciseAccessFixtures.premiumAccess(CATALOG));

        var dto = useCase.execute(new GenerateExerciseCommand(ExerciseAccessFixtures.TEACHER_ID,
                ExerciseType.FILL_IN_THE_BLANK,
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
                new PersistGeneratedExercise(repository), ExerciseAccessFixtures.premiumAccess(CATALOG));

        var dto = useCase.execute(new GenerateExerciseCommand(ExerciseAccessFixtures.TEACHER_ID,
                ExerciseType.FILL_IN_THE_BLANK,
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
                new PersistGeneratedExercise(repository), ExerciseAccessFixtures.premiumAccess(CATALOG));

        var dto = useCase.execute(new GenerateExerciseCommand(ExerciseAccessFixtures.TEACHER_ID,
                ExerciseType.FILL_IN_THE_BLANK,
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
                new PersistGeneratedExercise(repository), ExerciseAccessFixtures.premiumAccess(CATALOG));

        var command = new GenerateExerciseCommand(ExerciseAccessFixtures.TEACHER_ID, ExerciseType.FILL_IN_THE_BLANK,
                new CatalogTopic("past-simple"),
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
                new PersistGeneratedExercise(repository), ExerciseAccessFixtures.premiumAccess(CATALOG));
        useCase.execute(new GenerateExerciseCommand(ExerciseAccessFixtures.TEACHER_ID, ExerciseType.FILL_IN_THE_BLANK,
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

        var useCase = new GenerateExerciseUseCase(generator, findWords, CATALOG, failingAttempt,
                ExerciseAccessFixtures.premiumAccess(CATALOG));
        useCase.execute(new GenerateExerciseCommand(ExerciseAccessFixtures.TEACHER_ID, ExerciseType.FILL_IN_THE_BLANK,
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
                new PersistGeneratedExercise(repository), ExerciseAccessFixtures.premiumAccess(CATALOG));

        assertThatThrownBy(() -> useCase.execute(new GenerateExerciseCommand(ExerciseAccessFixtures.TEACHER_ID,
                ExerciseType.FILL_IN_THE_BLANK,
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
                new PersistGeneratedExercise(repository), ExerciseAccessFixtures.premiumAccess(catalog));

        assertThatThrownBy(() -> useCase.execute(new GenerateExerciseCommand(ExerciseAccessFixtures.TEACHER_ID,
                ExerciseType.FILL_IN_THE_BLANK,
                new CatalogTopic(slug), null, DictionaryId.generate(), "A2", Set.of())))
                .isInstanceOf(TopicUnavailableException.class)
                .isInstanceOf(ExerciseGenerationException.class)
                .hasMessageContaining(slug);

        verifyNoInteractions(generator, findWords, repository);
    }

    // ------------------------------------------------------------------ access control (#166 PR-2)

    private static final GrammarTopicCatalog REAL_CATALOG = new GrammarTopicCatalog(
            "/exercise/topics/grammar-topics.json");

    private static GenerateExerciseCommand command(String slug) {
        return new GenerateExerciseCommand(ExerciseAccessFixtures.TEACHER_ID, ExerciseType.FILL_IN_THE_BLANK,
                new CatalogTopic(slug), null, DictionaryId.generate(), "A2", Set.of());
    }

    private static GenerateExerciseUseCase useCase(SubscriptionPlan plan, ExerciseGenerator generator,
            FindWords findWords, ExerciseRepository repository) {
        return new GenerateExerciseUseCase(generator, findWords, REAL_CATALOG,
                new PersistGeneratedExercise(repository), ExerciseAccessFixtures.accessFor(plan, REAL_CATALOG));
    }

    static Stream<Arguments> freeSlugsAndTypes() {
        return Stream.of("present-simple", "past-simple").flatMap(slug -> Stream.of(ExerciseType.values())
                .map(type -> Arguments.of(slug, type)));
    }

    @ParameterizedTest(name = "FREE {0} × {1} (AC-A1)")
    @MethodSource("freeSlugsAndTypes")
    void freeTeacherShouldGenerateFreeTopicsForBothTypes(String slug, ExerciseType type) {
        var generator = mock(ExerciseGenerator.class);
        when(generator.generate(any(), any(), any())).thenReturn(exerciseDraft(List.of()));
        var repository = mock(ExerciseRepository.class);
        var useCase = useCase(SubscriptionPlan.FREE, generator, new StubFindWords(Set.of()), repository);

        useCase.execute(new GenerateExerciseCommand(ExerciseAccessFixtures.TEACHER_ID, type, new CatalogTopic(slug),
                null, DictionaryId.generate(), "A2", Set.of()));

        verify(generator, times(1)).generate(any(), any(), any());
        verify(repository, times(1)).save(any());
    }

    // по одной платной теме из каждого из 5 видимых разделов-корней + present-continuous (AC-A2)
    @ParameterizedTest(name = "FREE → PREMIUM {0} (AC-A2)")
    @ValueSource(strings = {"present-continuous",
            "present-perfect",
            "countable-uncountable-nouns",
            "comparative-adjectives",
            "indefinite-article",
            "modal-obligation",
            "first-conditional",
            "second-conditional",
            "future-simple",
            "be-going-to"})
    void freeTeacherShouldBeDeniedEveryPremiumTopicBeforeAnyCollaborator(String slug) {
        var generator = mock(ExerciseGenerator.class);
        var findWords = mock(FindWords.class);
        var repository = mock(ExerciseRepository.class);
        var useCase = useCase(SubscriptionPlan.FREE, generator, findWords, repository);

        assertThatThrownBy(() -> useCase.execute(command(slug)))
                .isInstanceOf(TopicAccessDeniedException.class)
                .isNotInstanceOf(ExerciseGenerationException.class)
                .satisfies(e -> assertThat(((TopicAccessDeniedException) e).requiredTier())
                        .isEqualTo(AccessTier.PREMIUM));

        verifyNoInteractions(generator, findWords, repository);
    }

    @ParameterizedTest(name = "PREMIUM → {0} (AC-A3)")
    @ValueSource(strings = {"present-simple",
            "present-continuous",
            "second-conditional"})
    void premiumTeacherShouldGenerateFreeAndPremiumTopics(String slug) {
        var generator = mock(ExerciseGenerator.class);
        when(generator.generate(any(), any(), any())).thenReturn(exerciseDraft(List.of()));
        var repository = mock(ExerciseRepository.class);
        var useCase = useCase(SubscriptionPlan.PREMIUM, generator, new StubFindWords(Set.of()), repository);

        useCase.execute(command(slug));

        verify(generator, times(1)).generate(any(), any(), any());
        verify(repository, times(1)).save(any());
    }

    @ParameterizedTest(name = "PREMIUM → unavailable {0} (AC-A4)")
    @ValueSource(strings = {"unknown-slug",
            "tenses-and-aspects",
            "past-perfect-continuous",
            "modal-ability"})
    void premiumTeacherShouldStillGetTopicUnavailableForHiddenTopics(String slug) {
        var generator = mock(ExerciseGenerator.class);
        var findWords = mock(FindWords.class);
        var repository = mock(ExerciseRepository.class);
        var useCase = useCase(SubscriptionPlan.PREMIUM, generator, findWords, repository);

        assertThatThrownBy(() -> useCase.execute(command(slug)))
                .isInstanceOf(TopicUnavailableException.class);

        verifyNoInteractions(generator, findWords, repository);
    }

    @Test
    void shouldCheckTopicAvailabilityBeforePlanForFreeTeacherToo() {
        var generator = mock(ExerciseGenerator.class);
        var useCase = useCase(SubscriptionPlan.FREE, generator, mock(FindWords.class), mock(ExerciseRepository.class));

        assertThatThrownBy(() -> useCase.execute(command("modal-ability")))
                .isInstanceOf(TopicUnavailableException.class)
                .isNotInstanceOf(TopicAccessDeniedException.class);
        verifyNoInteractions(generator);
    }

    @Test
    void directCallOfUseCaseByFreeTeacherShouldBeDeniedWithoutTelegramLayer() {
        // AC-A5: авторитетная защита на самом use case, без chatbot и его предпроверок
        var generator = mock(ExerciseGenerator.class);
        var repository = mock(ExerciseRepository.class);
        var useCase = useCase(SubscriptionPlan.FREE, generator, mock(FindWords.class), repository);

        assertThatThrownBy(() -> useCase.execute(command("present-continuous")))
                .isInstanceOf(TopicAccessDeniedException.class);

        verifyNoInteractions(generator, repository);
    }

    @Test
    void remarkRegenerationShouldBeDeniedByTheSameRules() {
        // AC-A7
        var generator = mock(ExerciseGenerator.class);
        var repository = mock(ExerciseRepository.class);
        var useCase = useCase(SubscriptionPlan.FREE, generator, mock(FindWords.class), repository);

        assertThatThrownBy(() -> useCase.execute(new GenerateExerciseCommand(ExerciseAccessFixtures.TEACHER_ID,
                ExerciseType.MULTIPLE_CHOICE, new CatalogTopic("present-continuous"), null,
                DictionaryId.generate(), "A2", Set.of(), "сделай проще")))
                .isInstanceOf(TopicAccessDeniedException.class);

        verifyNoInteractions(generator, repository);
    }

    @Test
    void freeTeacherShouldBeDeniedCustomTopicWhenCustomTierIsPremium() {
        // AC-A6
        var generator = mock(ExerciseGenerator.class);
        var repository = mock(ExerciseRepository.class);
        var useCase = useCase(SubscriptionPlan.FREE, generator, mock(FindWords.class), repository);

        assertThatThrownBy(() -> useCase.execute(new GenerateExerciseCommand(ExerciseAccessFixtures.TEACHER_ID,
                ExerciseType.FILL_IN_THE_BLANK, new CustomTopic("Past Perfect"), null, DictionaryId.generate(), "A2",
                Set.of())))
                .isInstanceOf(TopicAccessDeniedException.class);

        verifyNoInteractions(generator, repository);
    }

    @Test
    void shouldCheckAccessBeforeFindingWordsAndGenerating() {
        var order = new java.util.ArrayList<String>();
        var access = mock(TopicAccess.class);
        org.mockito.Mockito.doAnswer(invocation -> {
            order.add("access");
            return null;
        }).when(access).requireAccess(any(), any());
        var findWords = new StubFindWords(Set.of()) {

            @Override
            public Set<WordProjection> findByDictionaryIdAndWordIds(DictionaryId dictionaryId,
                    Set<WordInfoId> wordInfoIds) {
                order.add("findWords");
                return super.findByDictionaryIdAndWordIds(dictionaryId, wordInfoIds);
            }
        };
        ExerciseGenerator generator = (cmd, displayTopic, words) -> {
            order.add("generator");
            return exerciseDraft(List.of());
        };
        var useCase = new GenerateExerciseUseCase(generator, findWords, REAL_CATALOG,
                new PersistGeneratedExercise(mock(ExerciseRepository.class)), access);

        useCase.execute(command("present-simple"));

        assertThat(order).containsExactly("access", "findWords", "generator");
        verify(access).requireAccess(ExerciseAccessFixtures.TEACHER_ID, new CatalogTopic("present-simple"));
    }

    @Test
    void teacherNotFoundShouldPropagateAndNotBeTurnedIntoSuccess() {
        var generator = mock(ExerciseGenerator.class);
        var useCase = new GenerateExerciseUseCase(generator, mock(FindWords.class), REAL_CATALOG,
                new PersistGeneratedExercise(mock(ExerciseRepository.class)),
                new TopicAccessPolicy(id -> {
                    throw new TeacherNotFoundException(id);
                }, REAL_CATALOG, AccessTier.PREMIUM));

        assertThatThrownBy(() -> useCase.execute(command("present-simple")))
                .isInstanceOf(TeacherNotFoundException.class);
        verifyNoInteractions(generator);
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
