package com.hydroyura.eta.exercise.application.usecase;

import com.hydroyura.eta.dictionary.api.word.WordInfoId;
import com.hydroyura.eta.exercise.api.exercise.CatalogTopic;
import com.hydroyura.eta.exercise.api.exercise.CheckExerciseCommand;
import com.hydroyura.eta.exercise.api.exercise.ExerciseId;
import com.hydroyura.eta.exercise.api.exercise.ExerciseItem;
import com.hydroyura.eta.exercise.api.exercise.ExerciseNotFoundException;
import com.hydroyura.eta.exercise.api.exercise.ExerciseType;
import com.hydroyura.eta.exercise.domain.exercise.Exercise;
import com.hydroyura.eta.exercise.domain.exercise.ExerciseRepository;
import com.hydroyura.eta.exercise.domain.exercise.ExerciseStatus;
import com.hydroyura.eta.shared.api.Glyphs;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CheckExerciseUseCaseTest {

    private CheckExerciseUseCase useCase;

    private StubExerciseRepository repository;

    @BeforeEach
    void setUp() {
        repository = new StubExerciseRepository();
        useCase = new CheckExerciseUseCase(new CheckExerciseAttempt(repository));
    }

    @Test
    void shouldCheckAllItemsCorrect() {
        var exercise = createExercise(List.of("travelled", "went"));
        repository.save(exercise);

        var result = useCase.execute(new CheckExerciseCommand(exercise.getId(), List.of("travelled", "went")));

        assertThat(result.correct()).isTrue();
        assertThat(result.feedback()).contains("1) ✅").contains("2) ✅");
        assertThat(result.itemResults()).containsExactly(true, true);
        assertThat(repository.findById(exercise.getId()).orElseThrow().getStatus())
                .isEqualTo(ExerciseStatus.CHECKED);
    }

    @Test
    void shouldUseCatalogGlyphsForFeedbackLines() {
        var exercise = createExercise(List.of("travelled", "went"));
        repository.save(exercise);

        var result = useCase.execute(new CheckExerciseCommand(exercise.getId(), List.of("travelled", "gone")));

        assertThat(result.feedback()).isEqualTo("1) " + Glyphs.VERDICT_CORRECT + "\n2) "
                + Glyphs.VERDICT_WRONG + " (ожидалось: went)");
    }

    @Test
    void shouldThrowWhenExerciseNotFound() {
        var exerciseId = ExerciseId.generate();

        assertThatThrownBy(() -> useCase.execute(new CheckExerciseCommand(exerciseId, List.of("answer"))))
                .isInstanceOf(ExerciseNotFoundException.class)
                .hasMessageContaining("Exercise not found");
    }

    @Test
    void shouldMarkWrongItem() {
        var exercise = createExercise(List.of("travelled", "went"));
        repository.save(exercise);

        var result = useCase.execute(new CheckExerciseCommand(exercise.getId(), List.of("travelled", "gone")));

        assertThat(result.correct()).isFalse();
        assertThat(result.feedback()).contains("2) ❌").contains("went");
        assertThat(result.itemResults()).containsExactly(true, false);
        assertThat(repository.findById(exercise.getId()).orElseThrow().getStatus())
                .isEqualTo(ExerciseStatus.ANSWERED);
    }

    @Test
    void shouldMarkWrongWhenAnswerCountDiffers() {
        var exercise = createExercise(List.of("travelled", "went"));
        repository.save(exercise);

        var result = useCase.execute(new CheckExerciseCommand(exercise.getId(), List.of("travelled")));

        assertThat(result.correct()).isFalse();
        assertThat(result.itemResults()).containsExactly(true, false);
    }

    @Test
    void shouldKeepPositionsWhenAnswerSkipped() {
        var exercise = createExercise(List.of("travelled", "went"));
        repository.save(exercise);

        var result = useCase.execute(new CheckExerciseCommand(exercise.getId(), List.of("travelled", "")));

        assertThat(result.correct()).isFalse();
        assertThat(result.feedback()).contains("1) ✅").contains("2) ❌");
        assertThat(result.itemResults()).containsExactly(true, false);
    }

    @Test
    void shouldCompareAnswersIgnoringCaseAndWhitespace() {
        var exercise = createExercise(List.of("travelled", "went"));
        repository.save(exercise);

        var result = useCase.execute(new CheckExerciseCommand(exercise.getId(), List.of("TRAVELLED", "  WENT ")));

        assertThat(result.correct()).isTrue();
    }

    @Test
    void shouldNotSplitAnswerContainingComma() {
        var exercise = createExercise(List.of("yes, please"));
        repository.save(exercise);

        var result = useCase.execute(new CheckExerciseCommand(exercise.getId(), List.of("yes, please")));

        assertThat(result.correct()).isTrue();
        assertThat(result.itemResults()).containsExactly(true);
    }

    @Test
    void shouldPreserveThematicTopicInResult() {
        var exercise = Exercise.create(ExerciseId.generate(), ExerciseType.FILL_IN_THE_BLANK,
                new CatalogTopic("animals"), "Travel", Set.of(WordInfoId.generate()));
        exercise.setContent("1. Last summer, I ___ to the mountains.");
        exercise.setExpectedAnswers(List.of("travelled"));
        repository.save(exercise);

        var result = useCase.execute(new CheckExerciseCommand(exercise.getId(), List.of("travelled")));

        assertThat(result.exercise().topic()).isEqualTo(new CatalogTopic("animals"));
        assertThat(result.exercise().thematicTopic()).isEqualTo("Travel");
    }

    @Test
    void shouldCheckExerciseStoredInOldGapFillFormatWithoutHintOrItems() {
        // T-P3-12: упражнение до рефакторинга — без подсказки-леммы в предложении, только content/expectedAnswers
        var exercise = createExercise(List.of("travelled", "went"));
        repository.save(exercise);

        var result = useCase.execute(new CheckExerciseCommand(exercise.getId(), List.of("Travelled", "went ")));

        assertThat(result.correct()).isTrue();
        assertThat(result.itemResults()).containsExactly(true, true);
    }

    @Test
    void shouldCheckExerciseStoredInOldMultipleChoiceFormat() {
        // T-P3-12: старый MC — варианты в items, ответ — текст правильного варианта
        var exercise = Exercise.create(ExerciseId.generate(), ExerciseType.MULTIPLE_CHOICE,
                new CatalogTopic("animals"), null, Set.of(WordInfoId.generate()));
        exercise.setContent("1. I ___ home yesterday.\nA) go\nB) went\nC) gone\nD) going");
        exercise.setExpectedAnswers(List.of("went"));
        exercise.setItems(List.of(new ExerciseItem("I ___ home yesterday.", List.of("go", "went", "gone", "going"),
                "went")));
        repository.save(exercise);

        var wrong = useCase.execute(new CheckExerciseCommand(exercise.getId(), List.of("gone")));
        var right = useCase.execute(new CheckExerciseCommand(exercise.getId(), List.of("went")));

        assertThat(wrong.itemResults()).containsExactly(false);
        assertThat(right.itemResults()).containsExactly(true);
    }

    // ------------------------------------------------------------------ D4: стяжения (AC-V8)

    @Test
    void shouldTreatUnambiguousContractionsAsEquivalentToFullForms() {
        assertThat(check("does not", "doesn't")).isTrue();
        assertThat(check("will not", "won't")).isTrue();
        assertThat(check("can not", "can't")).isTrue();
        assertThat(check("can not", "cannot")).isTrue();
        assertThat(check("I am", "I'm")).isTrue();
        assertThat(check("you are", "you're")).isTrue();
        assertThat(check("I will", "I'll")).isTrue();
        assertThat(check("I have", "I've")).isTrue();
    }

    @Test
    void shouldTreatCurlyApostropheAsStraight() {
        assertThat(check("don't", "don’t")).isTrue();
        assertThat(check("does not", "doesn’t")).isTrue();
    }

    @Test
    void shouldNotExpandAmbiguousContractions() {
        // 's и 'd неоднозначны (he's = he is / he has) и не раскрываются (D4)
        assertThat(check("he is", "he's")).isFalse();
        assertThat(check("he has", "he's")).isFalse();
        assertThat(check("he would", "he'd")).isFalse();
    }

    @Test
    void shouldNotTreatInflectedFormAsBaseForm() {
        assertThat(check("go", "goes")).isFalse();
    }

    @Test
    void shouldIgnoreTrailingPunctuation() {
        assertThat(check("goes", "goes.")).isTrue();
        assertThat(check("goes", "goes?")).isTrue();
    }

    private boolean check(String expected, String user) {
        var exercise = createExercise(List.of(expected));
        repository.save(exercise);
        return useCase.execute(new CheckExerciseCommand(exercise.getId(), List.of(user))).correct();
    }

    private Exercise createExercise(List<String> expectedAnswers) {
        var exercise = Exercise.create(ExerciseId.generate(), ExerciseType.FILL_IN_THE_BLANK,
                new CatalogTopic("animals"), null, Set.of(WordInfoId.generate()));
        exercise.setContent("1. Last summer, I ___ to the mountains.\n2. We ___ home late.");
        exercise.setExpectedAnswers(expectedAnswers);
        return exercise;
    }

    static class StubExerciseRepository implements ExerciseRepository {

        private final Map<ExerciseId, Exercise> store = new HashMap<>();

        @Override
        public Exercise save(Exercise exercise) {
            store.put(exercise.getId(), exercise);
            return exercise;
        }

        @Override
        public Optional<Exercise> findById(ExerciseId id) {
            return Optional.ofNullable(store.get(id));
        }
    }
}
