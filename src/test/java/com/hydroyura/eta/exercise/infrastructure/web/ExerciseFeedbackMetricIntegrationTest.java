package com.hydroyura.eta.exercise.infrastructure.web;

import com.hydroyura.eta.PostgresIntegrationTestBase;
import com.hydroyura.eta.exercise.api.exercise.CatalogTopic;
import com.hydroyura.eta.exercise.api.exercise.ExerciseId;
import com.hydroyura.eta.exercise.api.exercise.ExerciseType;
import com.hydroyura.eta.exercise.api.exercise.FeedbackRating;
import com.hydroyura.eta.exercise.api.exercise.RateExercise;
import com.hydroyura.eta.exercise.api.exercise.RateExerciseCommand;
import com.hydroyura.eta.exercise.application.usecase.MetricsAwareRateExercise;
import com.hydroyura.eta.exercise.domain.exercise.Exercise;
import com.hydroyura.eta.exercise.domain.exercise.ExerciseRepository;
import com.hydroyura.eta.teacher.api.teacher.TeacherId;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Экспорт {@code eta_exercise_feedback_total{rating,type}} на {@code /actuator/prometheus} и
 * дельта-проверки счётчика (реестр живёт весь контекст, поэтому только дельты — F8).
 */
class ExerciseFeedbackMetricIntegrationTest extends PostgresIntegrationTestBase {

    private static final Pattern TAG = Pattern.compile("([a-zA-Z_]+)=\"([^\"]*)\"");

    @Autowired
    private WebApplicationContext webApplicationContext;

    @Autowired
    private ExerciseRepository exerciseRepository;

    @Autowired
    private RateExercise rateExercise;

    private MockMvc mockMvc;

    private final TeacherId teacherId = TeacherId.generate();

    @BeforeEach
    void setUpMockMvc() {
        mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext).build();
    }

    @Test
    void rateExerciseBeanShouldBeMetricsDecorator() {
        assertThat(rateExercise).isInstanceOf(MetricsAwareRateExercise.class);
    }

    @Test
    void prometheusShouldExposeFeedbackCounterDeltasWithTags() throws Exception {
        var fillExercise = saveExercise(ExerciseType.FILL_IN_THE_BLANK);
        var choiceExercise = saveExercise(ExerciseType.MULTIPLE_CHOICE);

        var before = scrape();
        rateExercise.execute(new RateExerciseCommand(fillExercise.getId(), teacherId, FeedbackRating.GOOD));
        var afterGood = scrape();
        assertThat(delta(before, afterGood, "good", "fill_in_the_blank")).isEqualTo(1.0);
        assertThat(find(afterGood, "good", "fill_in_the_blank")).isPositive();

        rateExercise.execute(new RateExerciseCommand(choiceExercise.getId(), teacherId, FeedbackRating.BAD));
        var afterBad = scrape();
        assertThat(delta(afterGood, afterBad, "bad", "multiple_choice")).isEqualTo(1.0);

        // повтор той же оценки не меняет ни одну строку
        rateExercise.execute(new RateExerciseCommand(choiceExercise.getId(), teacherId, FeedbackRating.BAD));
        var afterRepeat = scrape();
        assertThat(afterRepeat).isEqualTo(afterBad);

        // смена BAD -> GOOD увеличивает только счётчик нового значения
        rateExercise.execute(new RateExerciseCommand(choiceExercise.getId(), teacherId, FeedbackRating.GOOD));
        var afterChange = scrape();
        assertThat(delta(afterRepeat, afterChange, "good", "multiple_choice")).isEqualTo(1.0);
        assertThat(delta(afterRepeat, afterChange, "bad", "multiple_choice")).isZero();
    }

    private Exercise saveExercise(ExerciseType type) {
        var exercise = Exercise.create(ExerciseId.generate(), type, new CatalogTopic("present-simple"), null,
                Set.of());
        exercise.setContent("content");
        exercise.setExpectedAnswers(List.of("answer"));
        exercise.setItems(List.of());
        return exerciseRepository.save(exercise);
    }

    private Map<String, Double> scrape() throws Exception {
        var body = mockMvc.perform(get("/actuator/prometheus"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        var result = new HashMap<String, Double>();
        for (var line : body.split("\n")) {
            if (!line.startsWith("eta_exercise_feedback_total{")) {
                continue;
            }
            var close = line.indexOf('}');
            var tags = new HashMap<String, String>();
            var matcher = TAG.matcher(line.substring(0, close + 1));
            while (matcher.find()) {
                tags.put(matcher.group(1), matcher.group(2));
            }
            var value = Double.parseDouble(line.substring(close + 1).trim());
            if (tags.containsKey("rating") && tags.containsKey("type")) {
                result.put(key(tags.get("rating"), tags.get("type")), value);
            }
        }
        return result;
    }

    private static double find(Map<String, Double> values, String rating, String type) {
        return values.getOrDefault(key(rating, type), 0.0);
    }

    private static double delta(Map<String, Double> before, Map<String, Double> after, String rating, String type) {
        return find(after, rating, type) - find(before, rating, type);
    }

    private static String key(String rating, String type) {
        return rating + "|" + type;
    }
}
