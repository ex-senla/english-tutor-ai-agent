package com.hydroyura.eta.exercise.application.usecase;

import com.hydroyura.eta.PostgresIntegrationTestBase;
import com.hydroyura.eta.dictionary.api.dictionary.AddWordCommand;
import com.hydroyura.eta.dictionary.api.dictionary.AddWordToDictionary;
import com.hydroyura.eta.dictionary.api.dictionary.CreateDictionary;
import com.hydroyura.eta.dictionary.api.dictionary.CreateDictionaryCommand;
import com.hydroyura.eta.dictionary.api.dictionary.DictionaryId;
import com.hydroyura.eta.dictionary.api.word.PartOfSpeech;
import com.hydroyura.eta.dictionary.api.word.WordInfoId;
import com.hydroyura.eta.exercise.api.exercise.CatalogTopic;
import com.hydroyura.eta.exercise.api.exercise.ExerciseId;
import com.hydroyura.eta.exercise.api.exercise.ExerciseItem;
import com.hydroyura.eta.exercise.api.exercise.ExerciseType;
import com.hydroyura.eta.exercise.api.exercise.NoTopic;
import com.hydroyura.eta.exercise.api.interactive.InteractiveExerciseAlreadyPublishedException;
import com.hydroyura.eta.exercise.api.interactive.PublishInteractiveExercise;
import com.hydroyura.eta.exercise.api.interactive.PublishInteractiveExerciseCommand;
import com.hydroyura.eta.exercise.domain.exercise.Exercise;
import com.hydroyura.eta.exercise.domain.exercise.ExerciseRepository;
import com.hydroyura.eta.exercise.domain.interactive.TokenHasher;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.transaction.support.DefaultTransactionDefinition;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;

class InteractiveExerciseIntegrationTest extends PostgresIntegrationTestBase {

    private static final Long CHAT_ID = 1L;

    private static final String STUDENT = "Anna";

    @Autowired
    private PublishInteractiveExercise publishInteractiveExercise;

    @Autowired
    private OpenInteractiveExercise openInteractiveExercise;

    @Autowired
    private SubmitInteractiveExercise submitInteractiveExercise;

    @Autowired
    private CreateDictionary createDictionary;

    @Autowired
    private AddWordToDictionary addWordToDictionary;

    @Autowired
    private ExerciseRepository exerciseRepository;

    @Autowired
    private SubmitInteractiveExerciseAttempt submitInteractiveExerciseAttempt;

    @Autowired
    private TokenHasher tokenHasher;

    @Autowired
    @Qualifier("dictionaryClock")
    private Clock dictionaryClock;

    @Test
    void shouldRunFullPublishOpenSubmitRoundTrip() {
        var dictionaryId = createDictionary.execute(new CreateDictionaryCommand("dict"));
        var travelId = addWordToDictionary.execute(
                new AddWordCommand(dictionaryId, "travel", List.of("путешествовать"), PartOfSpeech.VERB));

        var exercise = exercise(dictionaryId, travelId);
        exerciseRepository.save(exercise);

        var published = publishInteractiveExercise.execute(
                new PublishInteractiveExerciseCommand(exercise.getId(), dictionaryId, CHAT_ID, STUDENT));
        var token = tokenOf(published.url());

        assertThatThrownBy(() -> publishInteractiveExercise.execute(
                new PublishInteractiveExerciseCommand(exercise.getId(), dictionaryId, CHAT_ID, STUDENT)))
                .isInstanceOf(InteractiveExerciseAlreadyPublishedException.class);

        var solve = openInteractiveExercise.open(token);
        assertThat(solve).isPresent();
        assertThat(solve.get().items()).hasSize(1);
        assertThat(solve.get().token()).isEqualTo(token);
        verify(interactiveExerciseNotifier).notifyStarted(CHAT_ID, STUDENT);

        openInteractiveExercise.open(token);
        verifyNoMoreInteractions(interactiveExerciseNotifier);

        var result = submitInteractiveExercise.submit(token, Map.of("answer0", "go"));
        assertThat(result.outcome()).isEqualTo(SubmitInteractiveExerciseResult.Outcome.RESULT);
        assertThat(result.result().scorePercent()).isEqualTo(100);
        assertThat(result.result().passed()).isTrue();
        assertThat(result.result().canRetry()).isFalse();
        verify(interactiveExerciseNotifier).notifyCompleted(CHAT_ID, STUDENT, 100, true);
        assertThat(repetitions(travelId)).isEqualTo(1);
        assertThat(nextReview(travelId)).isEqualTo(today().plusDays(1));

        var reSubmit = submitInteractiveExercise.submit(token, Map.of("answer0", "wrong"));
        assertThat(reSubmit.outcome()).isEqualTo(SubmitInteractiveExerciseResult.Outcome.RESULT);
        assertThat(reSubmit.result().scorePercent()).isEqualTo(100);
        verify(interactiveExerciseNotifier, times(1)).notifyCompleted(CHAT_ID, STUDENT, 100, true);
        assertThat(repetitions(travelId)).isEqualTo(1);
    }

    @Test
    void shouldNotIncrementProgressWhenFinalAnswerIsWrong() {
        var dictionaryId = createDictionary.execute(new CreateDictionaryCommand("dict"));
        var travelId = addWordToDictionary.execute(
                new AddWordCommand(dictionaryId, "travel", List.of("путешествовать"), PartOfSpeech.VERB));

        var exercise = exercise(dictionaryId, travelId);
        exerciseRepository.save(exercise);

        var published = publishInteractiveExercise.execute(
                new PublishInteractiveExerciseCommand(exercise.getId(), dictionaryId, CHAT_ID, STUDENT));
        var token = tokenOf(published.url());

        openInteractiveExercise.open(token);

        var result = submitInteractiveExercise.submit(token, Map.of("answer0", "wrong"));
        assertThat(result.result().passed()).isFalse();
        assertThat(result.result().canRetry()).isTrue();
        assertThat(repetitions(travelId)).isZero();

        var finalResult = submitInteractiveExercise.submit(token, Map.of("answer0", "also-wrong"));
        assertThat(finalResult.result().passed()).isFalse();
        assertThat(finalResult.result().canRetry()).isFalse();
        assertThat(repetitions(travelId)).isZero();
    }

    private Exercise exercise(DictionaryId dictionaryId, WordInfoId wordId) {
        var exercise = Exercise.create(ExerciseId.generate(), ExerciseType.MULTIPLE_CHOICE,
                new CatalogTopic("present-simple"), null, Set.of(wordId));
        exercise.setContent("1. She ___ to school every day.");
        exercise.setExpectedAnswers(List.of("go"));
        exercise.setItems(List.of(new ExerciseItem("She ___ to school every day.",
                List.of("go", "travel", "run", "stay"), "go")));
        return exercise;
    }

    @Test
    void finalSubmitShouldRecordCorrectAndIncorrectWordsAndLeaveOthersUnchanged() {
        var dictionaryId = createDictionary.execute(new CreateDictionaryCommand("dict"));
        var travelId = addWordToDictionary.execute(
                new AddWordCommand(dictionaryId, "travel", List.of("путешествовать"), PartOfSpeech.VERB));
        var runId = addWordToDictionary.execute(
                new AddWordCommand(dictionaryId, "run", List.of("бежать"), PartOfSpeech.VERB));
        var bookId = addWordToDictionary.execute(
                new AddWordCommand(dictionaryId, "book", List.of("книга"), PartOfSpeech.NOUN));
        var future = today().plusDays(5);
        jdbcTemplate.update("UPDATE word_info SET next_review_at = ? WHERE id IN (?, ?)",
                future, travelId.value(), runId.value());
        jdbcTemplate.update("UPDATE word_info SET next_review_at = ? WHERE id = ?", future, bookId.value());

        var exercise = Exercise.create(ExerciseId.generate(), ExerciseType.MULTIPLE_CHOICE,
                new CatalogTopic("present-simple"), null, Set.of(travelId, runId));
        exercise.setContent("1. I ___ every year.\n2. They ___ every morning.\n3. The sky ___ blue.");
        exercise.setExpectedAnswers(List.of("travel", "run", "is"));
        exercise.setItems(List.of(
                new ExerciseItem("I ___ every year.", List.of("travel", "stay", "eat", "walk"), "travel"),
                new ExerciseItem("They ___ every morning.", List.of("run", "read", "sit", "sleep"), "run"),
                new ExerciseItem("The sky ___ blue.", List.of("is", "are", "am", "be"), "is")));
        exerciseRepository.save(exercise);

        var published = publishInteractiveExercise.execute(
                new PublishInteractiveExerciseCommand(exercise.getId(), dictionaryId, CHAT_ID, STUDENT));
        var token = tokenOf(published.url());
        openInteractiveExercise.open(token);

        // 2 из 3 верных = 66% >= 60% → финальная попытка; travel верно, run неверно, book вне упражнения
        submitInteractiveExercise.submit(token, Map.of("answer0", "travel", "answer1", "sit", "answer2", "is"));

        assertThat(repetitions(travelId)).isEqualTo(1);
        assertThat(nextReview(travelId)).isEqualTo(today().plusDays(1));
        assertThat(repetitions(runId)).isZero();
        assertThat(nextReview(runId)).isEqualTo(today());
        assertThat(repetitions(bookId)).isZero();
        assertThat(nextReview(bookId)).isEqualTo(future);
    }

    @Test
    void intermediateAttemptShouldNotChangeCountersOrSchedule() {
        var dictionaryId = createDictionary.execute(new CreateDictionaryCommand("dict"));
        var travelId = addWordToDictionary.execute(
                new AddWordCommand(dictionaryId, "travel", List.of("путешествовать"), PartOfSpeech.VERB));
        var future = today().plusDays(4);
        jdbcTemplate.update("UPDATE word_info SET next_review_at = ? WHERE id = ?", future, travelId.value());

        var exercise = exercise(dictionaryId, travelId);
        exerciseRepository.save(exercise);
        var published = publishInteractiveExercise.execute(
                new PublishInteractiveExerciseCommand(exercise.getId(), dictionaryId, CHAT_ID, STUDENT));
        var token = tokenOf(published.url());
        openInteractiveExercise.open(token);

        var first = submitInteractiveExercise.submit(token, Map.of("answer0", "wrong"));
        assertThat(first.result().canRetry()).isTrue();
        assertThat(repetitions(travelId)).isZero();
        assertThat(nextReview(travelId)).isEqualTo(future);
    }

    @Test
    void rollbackOfFinalSubmitTransactionShouldNotChangeCountersOrSchedule() {
        var dictionaryId = createDictionary.execute(new CreateDictionaryCommand("dict"));
        var travelId = addWordToDictionary.execute(
                new AddWordCommand(dictionaryId, "travel", List.of("путешествовать"), PartOfSpeech.VERB));
        var future = today().plusDays(3);
        jdbcTemplate.update("UPDATE word_info SET next_review_at = ? WHERE id = ?", future, travelId.value());

        var exercise = exercise(dictionaryId, travelId);
        exerciseRepository.save(exercise);
        var published = publishInteractiveExercise.execute(
                new PublishInteractiveExerciseCommand(exercise.getId(), dictionaryId, CHAT_ID, STUDENT));
        var token = tokenOf(published.url());
        openInteractiveExercise.open(token);

        var definition = new DefaultTransactionDefinition();
        var status = transactionManager.getTransaction(definition);
        try {
            submitInteractiveExerciseAttempt.attempt(token, tokenHasher.hash(token), Map.of("answer0", "go"));
        } finally {
            transactionManager.rollback(status);
        }

        assertThat(repetitions(travelId)).isZero();
        assertThat(nextReview(travelId)).isEqualTo(future);
    }

    @Test
    void matchingFinalSubmitShouldIncrementOnlyWordsOfCorrectItems() {
        var dictionaryId = createDictionary.execute(new CreateDictionaryCommand("dict-matching"));
        var appleId = addWordToDictionary.execute(
                new AddWordCommand(dictionaryId, "apple", List.of("яблоко"), PartOfSpeech.NOUN));
        var catId = addWordToDictionary.execute(
                new AddWordCommand(dictionaryId, "cat", List.of("кот"), PartOfSpeech.NOUN));
        var dogId = addWordToDictionary.execute(
                new AddWordCommand(dictionaryId, "dog", List.of("собака"), PartOfSpeech.NOUN));
        var bookId = addWordToDictionary.execute(
                new AddWordCommand(dictionaryId, "book", List.of("книга"), PartOfSpeech.NOUN));
        var sunId = addWordToDictionary.execute(
                new AddWordCommand(dictionaryId, "sun", List.of("солнце"), PartOfSpeech.NOUN));

        var pool = List.of("яблоко", "кот", "собака", "книга", "солнце");
        var exercise = Exercise.create(ExerciseId.generate(), ExerciseType.MATCHING, NoTopic.INSTANCE, null,
                Set.of(appleId, catId, dogId, bookId, sunId));
        exercise.setContent("1. apple\n2. cat\n3. dog\n4. book\n5. sun");
        exercise.setExpectedAnswers(pool);
        exercise.setItems(List.of(
                new ExerciseItem("apple", pool, "яблоко"),
                new ExerciseItem("cat", pool, "кот"),
                new ExerciseItem("dog", pool, "собака"),
                new ExerciseItem("book", pool, "книга"),
                new ExerciseItem("sun", pool, "солнце")));
        exerciseRepository.save(exercise);

        var published = publishInteractiveExercise.execute(
                new PublishInteractiveExerciseCommand(exercise.getId(), dictionaryId, CHAT_ID, STUDENT));
        var token = tokenOf(published.url());
        openInteractiveExercise.open(token);

        // генерация/публикация/открытие не меняют счётчики (контракт #97)
        for (var id : List.of(appleId, catId, dogId, bookId, sunId)) {
            assertThat(repetitions(id)).isZero();
        }

        // 3 из 5 верных = 60% (порог пройден) → финальный сабмит
        submitInteractiveExercise.submit(token, Map.of(
                "answer0", "яблоко", "answer1", "кот", "answer2", "собака",
                "answer3", "солнце", "answer4", "яблоко"));

        assertThat(repetitions(appleId)).isEqualTo(1);
        assertThat(repetitions(catId)).isEqualTo(1);
        assertThat(repetitions(dogId)).isEqualTo(1);
        assertThat(repetitions(bookId)).isZero();
        assertThat(repetitions(sunId)).isZero();
    }

    @Test
    void matchingPartialSubmitShouldKeepPerItemVerdictAndProgress() {
        var dictionaryId = createDictionary.execute(new CreateDictionaryCommand("dict-matching-partial"));
        var appleId = addWordToDictionary.execute(
                new AddWordCommand(dictionaryId, "apple", List.of("яблоко"), PartOfSpeech.NOUN));
        var catId = addWordToDictionary.execute(
                new AddWordCommand(dictionaryId, "cat", List.of("кот"), PartOfSpeech.NOUN));

        var pool = List.of("яблоко", "кот");
        var exercise = Exercise.create(ExerciseId.generate(), ExerciseType.MATCHING, NoTopic.INSTANCE, null,
                Set.of(appleId, catId));
        exercise.setContent("1. apple\n2. cat");
        exercise.setExpectedAnswers(pool);
        exercise.setItems(List.of(
                new ExerciseItem("apple", pool, "яблоко"),
                new ExerciseItem("cat", pool, "кот")));
        exerciseRepository.save(exercise);
        var published = publishInteractiveExercise.execute(
                new PublishInteractiveExerciseCommand(exercise.getId(), dictionaryId, CHAT_ID, STUDENT));
        var token = tokenOf(published.url());
        openInteractiveExercise.open(token);

        var first = submitInteractiveExercise.submit(token, Map.of(
                "answer0", "яблоко", "answer1", "яблоко"));

        assertThat(first.result().itemResults()).containsExactly(true, false);
        assertThat(first.result().scorePercent()).isEqualTo(50);
        assertThat(first.result().passed()).isFalse();
        assertThat(first.result().canRetry()).isTrue();
        // промежуточная попытка не начисляет повторения
        assertThat(repetitions(appleId)).isZero();
        assertThat(repetitions(catId)).isZero();
    }

    private LocalDate today() {
        return LocalDate.ofInstant(dictionaryClock.instant(), ZoneOffset.UTC);
    }

    private LocalDate nextReview(WordInfoId wordId) {
        return jdbcTemplate.queryForObject(
                "SELECT next_review_at FROM word_info WHERE id = ?", LocalDate.class, wordId.value());
    }

    private int repetitions(WordInfoId wordId) {
        return jdbcTemplate.queryForObject(
                "SELECT current_repetitions FROM word_info WHERE id = ?", Integer.class, wordId.value());
    }

    private String tokenOf(String url) {
        return url.substring(url.lastIndexOf('/') + 1);
    }
}
