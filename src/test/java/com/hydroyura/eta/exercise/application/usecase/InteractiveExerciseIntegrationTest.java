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
import com.hydroyura.eta.exercise.api.interactive.InteractiveExerciseAlreadyPublishedException;
import com.hydroyura.eta.exercise.api.interactive.PublishInteractiveExercise;
import com.hydroyura.eta.exercise.api.interactive.PublishInteractiveExerciseCommand;
import com.hydroyura.eta.exercise.domain.exercise.Exercise;
import com.hydroyura.eta.exercise.domain.exercise.ExerciseRepository;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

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

    private int repetitions(WordInfoId wordId) {
        return jdbcTemplate.queryForObject(
                "SELECT current_repetitions FROM word_info WHERE id = ?", Integer.class, wordId.value());
    }

    private String tokenOf(String url) {
        return url.substring(url.lastIndexOf('/') + 1);
    }
}
