package com.hydroyura.eta.exercise.application.usecase;

import com.hydroyura.eta.exercise.ExerciseAccessFixtures;
import com.hydroyura.eta.exercise.ExerciseLlmFixtures;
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
import com.hydroyura.eta.exercise.api.exercise.ExerciseType;
import com.hydroyura.eta.exercise.api.exercise.ExerciseTypeUnavailableException;
import com.hydroyura.eta.exercise.api.exercise.GenerateExerciseCommand;
import com.hydroyura.eta.exercise.api.exercise.InsufficientMatchingPairsException;
import com.hydroyura.eta.exercise.api.exercise.NoTopic;
import com.hydroyura.eta.exercise.api.exercise.ReviewTopic;
import com.hydroyura.eta.exercise.api.exercise.TopicUnavailableException;
import com.hydroyura.eta.exercise.application.port.ExerciseLlmClient;
import com.hydroyura.eta.exercise.application.port.LlmCompletion;
import com.hydroyura.eta.exercise.application.port.LlmRequest;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import com.hydroyura.eta.exercise.application.topic.GrammarTopicCatalog;
import com.hydroyura.eta.exercise.domain.exercise.Exercise;
import com.hydroyura.eta.exercise.domain.exercise.ExerciseRepository;
import java.util.ArrayList;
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
import org.junit.jupiter.params.provider.EnumSource;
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
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class GenerateExerciseUseCaseTest {

    private static final GrammarTopicCatalog CATALOG = new GrammarTopicCatalog(
            "/exercise/topics/v2/standard/grammar-topics.json");

    @ParameterizedTest
    @EnumSource(value = ExerciseType.class, names = {"OPEN_CLOZE",
            "SENTENCE_TRANSFORMATION"})
    void shouldRejectRemovedTypesBeforeAnyCollaborator(ExerciseType type) {
        var composer = mock(ExerciseDraftComposer.class);
        var findWords = mock(FindWords.class);
        var persist = mock(PersistGeneratedExercise.class);
        var access = spy(ExerciseAccessFixtures.accessFor(SubscriptionPlan.FREE, CATALOG));
        var useCase = new GenerateExerciseUseCase(composer, findWords, persist, access);
        for (var slug : List.of("present-simple", "present-continuous")) {
            for (var remark : java.util.Arrays.asList(null, "try again")) {
                var command = new GenerateExerciseCommand(ExerciseAccessFixtures.TEACHER_ID, type,
                        new CatalogTopic(slug), null, DictionaryId.generate(), "B1", Set.of(WordInfoId.generate()),
                        remark);
                assertThatThrownBy(() -> useCase.execute(command))
                        .isExactlyInstanceOf(ExerciseTypeUnavailableException.class).hasMessageContaining(type.name());
            }
        }
        verifyNoInteractions(composer, findWords, persist, access);
    }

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

        var llm = new RecordingLlmClient();
        var repository = new StubExerciseRepository();
        var useCase = new GenerateExerciseUseCase(ExerciseLlmFixtures.composer(llm, CATALOG), findWords,
                new PersistGeneratedExercise(repository), ExerciseAccessFixtures.premiumAccess(CATALOG));

        var command = new GenerateExerciseCommand(ExerciseAccessFixtures.TEACHER_ID, ExerciseType.FILL_IN_THE_BLANK,
                new CatalogTopic("present-simple"),
                null, dictId, "A2", Set.of(appleId, runId));
        useCase.execute(command);

        // в запрос попали ровно выбранные слова (с переводами в сохранённом порядке), невыбранное — нет
        assertThat(llm.lastUser()).contains("  - apple (NOUN): яблоко, плод").contains("  - run (VERB): бежать")
                .doesNotContain("big");
        assertThat(repository.saved.getWordInfoIds()).containsExactlyInAnyOrder(appleId, runId);
    }

    @Test
    void shouldPassRemarkToGenerator() {
        var dictId = DictionaryId.generate();
        var findWords = new StubFindWords(Set.of());
        var llm = new RecordingLlmClient();
        var repository = new StubExerciseRepository();
        var useCase = new GenerateExerciseUseCase(ExerciseLlmFixtures.composer(llm, CATALOG), findWords,
                new PersistGeneratedExercise(repository), ExerciseAccessFixtures.premiumAccess(CATALOG));

        useCase.execute(new GenerateExerciseCommand(ExerciseAccessFixtures.TEACHER_ID, ExerciseType.FILL_IN_THE_BLANK,
                new CatalogTopic("present-simple"), null, dictId, "A2", Set.of(), "сделай про путешествия"));

        assertThat(llm.lastUser())
                .contains("Teacher revision feedback (apply to the new version): сделай про путешествия");
    }

    @Test
    void shouldSendOnlyEnglishLeafNameNotCatalogPathToLlmForCatalogTopic() {
        var dictId = DictionaryId.generate();
        var findWords = new StubFindWords(Set.of());
        var llm = new RecordingLlmClient();
        var repository = new StubExerciseRepository();
        var useCase = new GenerateExerciseUseCase(ExerciseLlmFixtures.composer(llm, CATALOG), findWords,
                new PersistGeneratedExercise(repository), ExerciseAccessFixtures.premiumAccess(CATALOG));

        var dto = useCase.execute(new GenerateExerciseCommand(ExerciseAccessFixtures.TEACHER_ID,
                ExerciseType.FILL_IN_THE_BLANK,
                new CatalogTopic("present-simple"), null, dictId, "A2", Set.of()));

        assertThat(dto.topic()).isEqualTo(new CatalogTopic("present-simple"));
        assertThat(llm.lastUser()).contains("Grammar topic: Present Simple\n")
                .doesNotContain("Tenses and Aspects").doesNotContain("раздел");
        assertThat(llm.lastSystem()).contains("=== GRAMMAR TOPIC: Present Simple ===");
    }

    @Test
    void shouldSendCustomTopicTextWithoutTopicLayer() {
        var dictId = DictionaryId.generate();
        var findWords = new StubFindWords(Set.of());
        var llm = new RecordingLlmClient();
        var repository = new StubExerciseRepository();
        var useCase = new GenerateExerciseUseCase(ExerciseLlmFixtures.composer(llm, CATALOG), findWords,
                new PersistGeneratedExercise(repository), ExerciseAccessFixtures.premiumAccess(CATALOG));

        var dto = useCase.execute(new GenerateExerciseCommand(ExerciseAccessFixtures.TEACHER_ID,
                ExerciseType.FILL_IN_THE_BLANK,
                new CustomTopic("Past Simple"), null, dictId, "A2", Set.of()));

        assertThat(dto.topic()).isEqualTo(new CustomTopic("Past Simple"));
        assertThat(llm.lastUser()).contains("Grammar topic: Past Simple\n");
        assertThat(llm.lastSystem()).doesNotContain("=== GRAMMAR TOPIC");
    }

    @Test
    void reviewTopicShouldGenerateWithoutGrammarTopicAndWithoutReadingPlan() {
        var dictId = DictionaryId.generate();
        var wordId = WordInfoId.generate();
        var findWords = new StubFindWords(Set.of(
                new WordProjection(wordId, "go", List.of("идти"), PartOfSpeech.VERB, WordStatus.NEW)));
        var llm = new RecordingLlmClient();
        var repository = new StubExerciseRepository();
        var policy = new TopicAccessPolicy(id -> {
            throw new AssertionError("plan must not be read for review topic");
        }, CATALOG, AccessTier.PREMIUM);
        var useCase = new GenerateExerciseUseCase(ExerciseLlmFixtures.composer(llm, CATALOG), findWords,
                new PersistGeneratedExercise(repository), policy);

        var dto = useCase.execute(new GenerateExerciseCommand(ExerciseAccessFixtures.TEACHER_ID,
                ExerciseType.reviewMode(), ReviewTopic.INSTANCE, null, dictId, "B1", Set.of(wordId)));

        assertThat(dto.topic()).isEqualTo(ReviewTopic.INSTANCE);
        assertThat(repository.saved.getTopic()).isEqualTo(ReviewTopic.INSTANCE);
        assertThat(llm.lastSystem()).doesNotContain("=== GRAMMAR TOPIC");
        assertThat(llm.lastUser()).contains("  - go (VERB): идти")
                .doesNotContain("Grammar topic:");
    }

    @Test
    void shouldPreserveThematicTopic() {
        var dictId = DictionaryId.generate();
        var findWords = new StubFindWords(Set.of());
        var llm = new RecordingLlmClient();
        var repository = new StubExerciseRepository();
        var useCase = new GenerateExerciseUseCase(ExerciseLlmFixtures.composer(llm, CATALOG), findWords,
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

        var llm = new RecordingLlmClient();
        var repository = new StubExerciseRepository();
        var useCase = new GenerateExerciseUseCase(ExerciseLlmFixtures.composer(llm, CATALOG), findWords,
                new PersistGeneratedExercise(repository), ExerciseAccessFixtures.premiumAccess(CATALOG));

        var command = new GenerateExerciseCommand(ExerciseAccessFixtures.TEACHER_ID, ExerciseType.FILL_IN_THE_BLANK,
                new CatalogTopic("past-simple"),
                null, dictId, "A2", Set.of());
        useCase.execute(command);

        assertThat(llm.lastUser()).contains("Target vocabulary: none");
        assertThat(repository.saved.getWordInfoIds()).isEmpty();
    }

    @Test
    void shouldCallLlmOnceAndPersistInsideRetryUnit() {
        var dictId = DictionaryId.generate();
        var findWords = new StubFindWords(Set.of());
        var llm = spy(new RecordingLlmClient());
        var repository = mock(ExerciseRepository.class);

        var useCase = new GenerateExerciseUseCase(ExerciseLlmFixtures.composer(llm, CATALOG), findWords,
                new PersistGeneratedExercise(repository), ExerciseAccessFixtures.premiumAccess(CATALOG));
        useCase.execute(new GenerateExerciseCommand(ExerciseAccessFixtures.TEACHER_ID, ExerciseType.FILL_IN_THE_BLANK,
                new CatalogTopic("present-simple"), null, dictId, "A2", Set.of()));

        verify(llm, times(1)).complete(any());
        verify(repository, times(1)).save(any());
    }

    @Test
    void shouldNotRegenerateLlmWhenPersistAttemptConflicts() {
        var dictId = DictionaryId.generate();
        var findWords = new StubFindWords(Set.of());
        var llm = spy(new RecordingLlmClient());

        var failingAttempt = mock(PersistGeneratedExercise.class);
        doThrow(new OptimisticLockingFailureException("conflict"))
                .doNothing()
                .when(failingAttempt).execute(any());

        var useCase = new GenerateExerciseUseCase(ExerciseLlmFixtures.composer(llm, CATALOG), findWords,
                failingAttempt, ExerciseAccessFixtures.premiumAccess(CATALOG));
        useCase.execute(new GenerateExerciseCommand(ExerciseAccessFixtures.TEACHER_ID, ExerciseType.FILL_IN_THE_BLANK,
                new CatalogTopic("present-simple"), null, dictId, "A2", Set.of()));

        verify(llm, times(1)).complete(any());
        verify(failingAttempt, times(2)).execute(any());
    }

    @Test
    void shouldNotSaveWhenGeneratorThrows() {
        var dictId = DictionaryId.generate();
        var findWords = new StubFindWords(Set.of());
        var llm = mock(ExerciseLlmClient.class);
        when(llm.complete(any())).thenThrow(new ExerciseGenerationException("AI down"));
        var repository = mock(ExerciseRepository.class);

        var useCase = new GenerateExerciseUseCase(ExerciseLlmFixtures.composer(llm, CATALOG), findWords,
                new PersistGeneratedExercise(repository), ExerciseAccessFixtures.premiumAccess(CATALOG));

        assertThatThrownBy(() -> useCase.execute(new GenerateExerciseCommand(ExerciseAccessFixtures.TEACHER_ID,
                ExerciseType.FILL_IN_THE_BLANK,
                new CatalogTopic("present-simple"), null, dictId, "A2", Set.of())))
                .isInstanceOf(ExerciseGenerationException.class)
                .hasMessage("AI down");

        verify(repository, never()).save(any());
    }

    // ------------------------------------------------------------------ matching (deterministic, issue #103)

    private static Set<WordProjection> matchingProjections(int count) {
        var words = new java.util.LinkedHashSet<WordProjection>();
        for (var i = 1; i <= count; i++) {
            words.add(new WordProjection(WordInfoId.generate(), "word" + i, List.of("перевод" + i),
                    PartOfSpeech.NOUN, WordStatus.IN_PROGRESS));
        }
        return words;
    }

    @Test
    void matchingShouldBeBuiltFromDictionaryWithoutCallingLlm() {
        var projections = matchingProjections(5);
        var selectedIds = projections.stream().map(WordProjection::id).collect(Collectors.toSet());
        var registry = new SimpleMeterRegistry();
        var llm = mock(ExerciseLlmClient.class);
        var repository = new StubExerciseRepository();
        var useCase = new GenerateExerciseUseCase(
                ExerciseLlmFixtures.composer(ExerciseLlmFixtures.draftService(llm, registry), CATALOG),
                new StubFindWords(projections), new PersistGeneratedExercise(repository),
                ExerciseAccessFixtures.premiumAccess(CATALOG));

        var dto = useCase.execute(new GenerateExerciseCommand(ExerciseAccessFixtures.TEACHER_ID,
                ExerciseType.MATCHING, NoTopic.INSTANCE, null, DictionaryId.generate(), "B1", selectedIds));

        assertThat(dto.type()).isEqualTo(ExerciseType.MATCHING);
        assertThat(dto.topic()).isEqualTo(NoTopic.INSTANCE);
        assertThat(dto.items()).hasSize(5);
        assertThat(dto.expectedAnswers()).containsExactlyInAnyOrder("перевод1", "перевод2", "перевод3",
                "перевод4", "перевод5");
        verifyNoInteractions(llm);
        assertThat(repository.saved).isNotNull();
        assertThat(repository.saved.getType()).isEqualTo(ExerciseType.MATCHING);
        assertThat(repository.saved.getTopic()).isEqualTo(NoTopic.INSTANCE);
        assertThat(repository.saved.getWordInfoIds()).containsExactlyInAnyOrderElementsOf(selectedIds);
        assertThat(registry.find("eta.llm.call").meters()).isEmpty();
        assertThat(registry.find("eta.llm.call.errors").meters()).isEmpty();
    }

    @Test
    void matchingShouldUseOneItemPerPairRegardlessOfSentenceCount() {
        var projections = matchingProjections(6);
        var selectedIds = projections.stream().map(WordProjection::id).collect(Collectors.toSet());
        var useCase = new GenerateExerciseUseCase(
                ExerciseLlmFixtures.composer(mock(ExerciseLlmClient.class), CATALOG),
                new StubFindWords(projections), new PersistGeneratedExercise(new StubExerciseRepository()),
                ExerciseAccessFixtures.premiumAccess(CATALOG));

        var dto = useCase.execute(new GenerateExerciseCommand(ExerciseAccessFixtures.TEACHER_ID,
                ExerciseType.MATCHING, NoTopic.INSTANCE, null, DictionaryId.generate(), "B1", selectedIds));

        assertThat(dto.items()).hasSize(6);
    }

    @Test
    void matchingWithLessThanFourPairsShouldThrowAndNotPersist() {
        var projections = matchingProjections(3);
        var selectedIds = projections.stream().map(WordProjection::id).collect(Collectors.toSet());
        var llm = mock(ExerciseLlmClient.class);
        var repository = mock(ExerciseRepository.class);
        var useCase = new GenerateExerciseUseCase(ExerciseLlmFixtures.composer(llm, CATALOG),
                new StubFindWords(projections), new PersistGeneratedExercise(repository),
                ExerciseAccessFixtures.premiumAccess(CATALOG));

        assertThatThrownBy(() -> useCase.execute(new GenerateExerciseCommand(
                ExerciseAccessFixtures.TEACHER_ID, ExerciseType.MATCHING, NoTopic.INSTANCE, null,
                DictionaryId.generate(), "B1", selectedIds)))
                .isInstanceOf(InsufficientMatchingPairsException.class)
                .isInstanceOfSatisfying(InsufficientMatchingPairsException.class, e -> {
                    assertThat(e.availablePairs()).isEqualTo(3);
                    assertThat(e.requiredPairs()).isEqualTo(4);
                });
        verifyNoInteractions(llm, repository);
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
        var llm = mock(ExerciseLlmClient.class);
        var findWords = mock(FindWords.class);
        var repository = mock(ExerciseRepository.class);
        var useCase = new GenerateExerciseUseCase(ExerciseLlmFixtures.composer(llm, catalog), findWords,
                new PersistGeneratedExercise(repository), ExerciseAccessFixtures.premiumAccess(catalog));

        assertThatThrownBy(() -> useCase.execute(new GenerateExerciseCommand(ExerciseAccessFixtures.TEACHER_ID,
                ExerciseType.FILL_IN_THE_BLANK,
                new CatalogTopic(slug), null, DictionaryId.generate(), "A2", Set.of())))
                .isInstanceOf(TopicUnavailableException.class)
                .isInstanceOf(ExerciseGenerationException.class)
                .hasMessageContaining(slug);

        verifyNoInteractions(llm, findWords, repository);
    }

    // ------------------------------------------------------------------ access control (#166 PR-2)

    private static final GrammarTopicCatalog REAL_CATALOG = new GrammarTopicCatalog(
            "/exercise/topics/grammar-topics.json");

    private static GenerateExerciseCommand command(String slug) {
        return new GenerateExerciseCommand(ExerciseAccessFixtures.TEACHER_ID, ExerciseType.FILL_IN_THE_BLANK,
                new CatalogTopic(slug), null, DictionaryId.generate(), "A2", Set.of());
    }

    private static GenerateExerciseUseCase useCase(SubscriptionPlan plan, ExerciseLlmClient llm,
            FindWords findWords, ExerciseRepository repository) {
        return new GenerateExerciseUseCase(ExerciseLlmFixtures.composer(llm, REAL_CATALOG), findWords,
                new PersistGeneratedExercise(repository), ExerciseAccessFixtures.accessFor(plan, REAL_CATALOG));
    }

    static Stream<Arguments> freeSlugsAndTypes() {
        return Stream.of("present-simple", "past-simple").flatMap(slug -> ExerciseType.generationTypes().stream()
                .filter(ExerciseType::usesLlm)
                .map(type -> Arguments.of(slug, type)));
    }

    @ParameterizedTest(name = "FREE {0} × {1} (AC-A1)")
    @MethodSource("freeSlugsAndTypes")
    void freeTeacherShouldGenerateFreeTopicsForBothTypes(String slug, ExerciseType type) {
        var llm = mock(ExerciseLlmClient.class);
        when(llm.complete(any())).thenReturn(ExerciseLlmFixtures.completionForTopic(type, 5, slug));
        var repository = mock(ExerciseRepository.class);
        var useCase = useCase(SubscriptionPlan.FREE, llm, new StubFindWords(Set.of()), repository);

        useCase.execute(new GenerateExerciseCommand(ExerciseAccessFixtures.TEACHER_ID, type, new CatalogTopic(slug),
                null, DictionaryId.generate(), "A2", Set.of()));

        verify(llm, times(1)).complete(any());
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
        var llm = mock(ExerciseLlmClient.class);
        var findWords = mock(FindWords.class);
        var repository = mock(ExerciseRepository.class);
        var useCase = useCase(SubscriptionPlan.FREE, llm, findWords, repository);

        assertThatThrownBy(() -> useCase.execute(command(slug)))
                .isInstanceOf(TopicAccessDeniedException.class)
                .isNotInstanceOf(ExerciseGenerationException.class)
                .satisfies(e -> assertThat(((TopicAccessDeniedException) e).requiredTier())
                        .isEqualTo(AccessTier.PREMIUM));

        verifyNoInteractions(llm, findWords, repository);
    }

    @ParameterizedTest(name = "PREMIUM → {0} (AC-A3)")
    @ValueSource(strings = {"present-simple",
            "present-continuous",
            "second-conditional"})
    void premiumTeacherShouldGenerateFreeAndPremiumTopics(String slug) {
        var llm = mock(ExerciseLlmClient.class);
        when(llm.complete(any())).thenReturn(ExerciseLlmFixtures.completionForTopic(ExerciseType.FILL_IN_THE_BLANK, 5,
                slug));
        var repository = mock(ExerciseRepository.class);
        var useCase = useCase(SubscriptionPlan.PREMIUM, llm, new StubFindWords(Set.of()), repository);

        useCase.execute(command(slug));

        verify(llm, times(1)).complete(any());
        verify(repository, times(1)).save(any());
    }

    @ParameterizedTest(name = "PREMIUM → unavailable {0} (AC-A4)")
    @ValueSource(strings = {"unknown-slug",
            "tenses-and-aspects",
            "past-perfect-continuous",
            "wh-questions"})
    void premiumTeacherShouldStillGetTopicUnavailableForHiddenTopics(String slug) {
        var llm = mock(ExerciseLlmClient.class);
        var findWords = mock(FindWords.class);
        var repository = mock(ExerciseRepository.class);
        var useCase = useCase(SubscriptionPlan.PREMIUM, llm, findWords, repository);

        assertThatThrownBy(() -> useCase.execute(command(slug)))
                .isInstanceOf(TopicUnavailableException.class);

        verifyNoInteractions(llm, findWords, repository);
    }

    @Test
    void shouldCheckTopicAvailabilityBeforePlanForFreeTeacherToo() {
        var llm = mock(ExerciseLlmClient.class);
        var useCase = useCase(SubscriptionPlan.FREE, llm, mock(FindWords.class), mock(ExerciseRepository.class));

        assertThatThrownBy(() -> useCase.execute(command("wh-questions")))
                .isInstanceOf(TopicUnavailableException.class)
                .isNotInstanceOf(TopicAccessDeniedException.class);
        verifyNoInteractions(llm);
    }

    @Test
    void directCallOfUseCaseByFreeTeacherShouldBeDeniedWithoutTelegramLayer() {
        // AC-A5: авторитетная защита на самом use case, без chatbot и его предпроверок
        var llm = mock(ExerciseLlmClient.class);
        var repository = mock(ExerciseRepository.class);
        var useCase = useCase(SubscriptionPlan.FREE, llm, mock(FindWords.class), repository);

        assertThatThrownBy(() -> useCase.execute(command("present-continuous")))
                .isInstanceOf(TopicAccessDeniedException.class);

        verifyNoInteractions(llm, repository);
    }

    @Test
    void remarkRegenerationShouldBeDeniedByTheSameRules() {
        // AC-A7
        var llm = mock(ExerciseLlmClient.class);
        var repository = mock(ExerciseRepository.class);
        var useCase = useCase(SubscriptionPlan.FREE, llm, mock(FindWords.class), repository);

        assertThatThrownBy(() -> useCase.execute(new GenerateExerciseCommand(ExerciseAccessFixtures.TEACHER_ID,
                ExerciseType.MULTIPLE_CHOICE, new CatalogTopic("present-continuous"), null,
                DictionaryId.generate(), "A2", Set.of(), "сделай проще")))
                .isInstanceOf(TopicAccessDeniedException.class);

        verifyNoInteractions(llm, repository);
    }

    @Test
    void freeTeacherShouldBeDeniedCustomTopicWhenCustomTierIsPremium() {
        // AC-A6
        var llm = mock(ExerciseLlmClient.class);
        var repository = mock(ExerciseRepository.class);
        var useCase = useCase(SubscriptionPlan.FREE, llm, mock(FindWords.class), repository);

        assertThatThrownBy(() -> useCase.execute(new GenerateExerciseCommand(ExerciseAccessFixtures.TEACHER_ID,
                ExerciseType.FILL_IN_THE_BLANK, new CustomTopic("Past Perfect"), null, DictionaryId.generate(), "A2",
                Set.of())))
                .isInstanceOf(TopicAccessDeniedException.class);

        verifyNoInteractions(llm, repository);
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
        ExerciseLlmClient llm = request -> {
            order.add("llm");
            return ExerciseLlmFixtures.completion(ExerciseType.FILL_IN_THE_BLANK, 5);
        };
        var useCase = new GenerateExerciseUseCase(ExerciseLlmFixtures.composer(llm, REAL_CATALOG), findWords,
                new PersistGeneratedExercise(mock(ExerciseRepository.class)), access);

        useCase.execute(command("present-simple"));

        assertThat(order).containsExactly("access", "findWords", "llm");
        verify(access).requireAccess(ExerciseAccessFixtures.TEACHER_ID, new CatalogTopic("present-simple"));
    }

    @Test
    void teacherNotFoundShouldPropagateAndNotBeTurnedIntoSuccess() {
        var llm = mock(ExerciseLlmClient.class);
        var useCase = new GenerateExerciseUseCase(ExerciseLlmFixtures.composer(llm, REAL_CATALOG), mock(
                FindWords.class),
                new PersistGeneratedExercise(mock(ExerciseRepository.class)),
                new TopicAccessPolicy(id -> {
                    throw new TeacherNotFoundException(id);
                }, REAL_CATALOG, AccessTier.PREMIUM));

        assertThatThrownBy(() -> useCase.execute(command("present-simple")))
                .isInstanceOf(TeacherNotFoundException.class);
        verifyNoInteractions(llm);
    }

    /** Подставной клиент LLM: запоминает запросы и отвечает валидным Gap Fill на пять пунктов. */
    static class RecordingLlmClient implements ExerciseLlmClient {

        final List<LlmRequest> requests = new ArrayList<>();

        @Override
        public LlmCompletion complete(LlmRequest request) {
            requests.add(request);
            return ExerciseLlmFixtures.completion(ExerciseType.FILL_IN_THE_BLANK, ExerciseLlmFixtures.DEFAULT_COUNT);
        }

        String lastUser() {
            return requests.getLast().userPrompt();
        }

        String lastSystem() {
            return requests.getLast().systemPrompt();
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
