package com.hydroyura.eta.chatbot.infrastructure.bot.e2e;

import com.hydroyura.eta.chatbot.view.Messages;
import com.hydroyura.eta.dictionary.api.dictionary.AddWordCommand;
import com.hydroyura.eta.dictionary.api.dictionary.AddWordToDictionary;
import com.hydroyura.eta.dictionary.api.word.PartOfSpeech;
import com.hydroyura.eta.exercise.ExerciseLlmFixtures;
import com.hydroyura.eta.exercise.api.exercise.ExerciseFeedbackQuery;
import com.hydroyura.eta.exercise.api.exercise.ExerciseType;
import com.hydroyura.eta.exercise.application.port.LlmRequest;
import com.hydroyura.eta.exercise.application.port.TopicValidationVerdict;
import com.hydroyura.eta.student.api.student.CefrLevel;
import com.hydroyura.eta.student.api.student.StudentId;
import com.hydroyura.eta.student.api.student.StudentQuery;
import com.hydroyura.eta.teacher.api.teacher.CreateStudentWithDictionary;
import com.hydroyura.eta.teacher.api.teacher.CreateStudentWithDictionaryCommand;
import com.hydroyura.eta.teacher.api.teacher.FindTeacher;
import com.hydroyura.eta.teacher.api.teacher.TeacherId;
import io.micrometer.core.instrument.MeterRegistry;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

class ExerciseFeedbackE2ETest extends BotE2eTestBase {

    @Autowired
    private CreateStudentWithDictionary createStudentWithDictionary;

    @Autowired
    private AddWordToDictionary addWordToDictionary;

    @Autowired
    private FindTeacher findTeacher;

    @Autowired
    private StudentQuery studentQuery;

    @Autowired
    private MeterRegistry meterRegistry;

    @Autowired
    private ExerciseFeedbackQuery exerciseFeedbackQuery;

    private String studentId;

    private String wordInfoId;

    private TeacherId teacherId;

    @BeforeEach
    void seedDictionary() {
        botTester.command("/register");
        botTester.text("Иван");
        teacherId = findTeacher.findByTelegramChatId(CHAT_ID).orElseThrow();
        studentId = createStudentWithDictionary.execute(
                new CreateStudentWithDictionaryCommand(teacherId, "Иван", "Словарь Иван", CefrLevel.B1))
                .value().toString();
        var dictionaryId = studentQuery.getDictionaryId(new StudentId(UUID.fromString(studentId))).orElseThrow();
        wordInfoId = addWordToDictionary.execute(
                new AddWordCommand(dictionaryId, "apple", List.of("яблоко"), PartOfSpeech.NOUN)).value().toString();
        jdbcTemplate.update("UPDATE teacher SET subscription_plan = 'PREMIUM' WHERE id = ?", teacherId.value());
        botTester.reset();
    }

    @Test
    void goodRatingShouldSaveFeedbackAndKeepStateAndContext() {
        reachReview();
        var exerciseId = onlyExerciseId();
        var contextBefore = botTester.chatContextDecoded();
        var reviewButtons = botTester.lastMessage().inlineButtons().stream().flatMap(List::stream)
                .map(BotButton::label).toList();
        assertThat(reviewButtons).contains("✅ Одобрить", "📝 Замечание", "👍 Хорошо", "👎 Плохо");

        botTester.reset();
        botTester.callback("exreview:good");

        assertThat(botTester.lastMessage().text()).isEqualTo(Messages.EXERCISE_FEEDBACK_SAVED_GOOD);
        assertThat(botTester.chatState()).isEqualTo("EXERCISE_REVIEW");
        assertThat(botTester.chatContextDecoded()).isEqualTo(contextBefore);
        assertThat(botTester.count("exercise_feedback")).isEqualTo(1);
        var row = botTester.rows("exercise_feedback").getFirst();
        assertThat(row.get("rating")).isEqualTo("GOOD");
        assertThat(row.get("exercise_id").toString()).isEqualTo(exerciseId);
        assertThat(row.get("teacher_id").toString()).isEqualTo(teacherId.value().toString());
        assertThat(row.get("rated_at")).isNotNull();
        assertThat(botTester.rows("exercise").getFirst().get("topic_kind")).isEqualTo("catalog");
        assertThat(botTester.rows("exercise").getFirst().get("topic")).isEqualTo("present-simple");
        assertThat(botTester.messages()).noneMatch(message -> Messages.UNEXPECTED_ERROR.equals(message.text()));
    }

    @Test
    void badRatingShouldSaveBadAndReRatingShouldUpdateSingleRow() {
        reachReview();
        var exerciseId = onlyExerciseId();

        botTester.reset();
        botTester.callback("exreview:bad");
        assertThat(botTester.lastMessage().text()).isEqualTo(Messages.EXERCISE_FEEDBACK_SAVED_BAD);
        assertThat(botTester.count("exercise_feedback")).isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject("SELECT rating FROM exercise_feedback", String.class))
                .isEqualTo("BAD");

        jdbcTemplate.update("UPDATE exercise_feedback SET rated_at = '2020-01-01T00:00:00Z'::timestamptz");
        botTester.reset();
        botTester.callback("exreview:good");

        assertThat(botTester.lastMessage().text()).isEqualTo(Messages.EXERCISE_FEEDBACK_SAVED_GOOD);
        assertThat(botTester.count("exercise_feedback")).isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject("SELECT rating FROM exercise_feedback", String.class))
                .isEqualTo("GOOD");
        assertThat(jdbcTemplate.queryForObject(
                "SELECT rated_at > '2020-01-02T00:00:00Z'::timestamptz FROM exercise_feedback", Boolean.class))
                .isTrue();
        assertThat(jdbcTemplate.queryForObject("SELECT exercise_id FROM exercise_feedback", UUID.class).toString())
                .isEqualTo(exerciseId);
        assertThat(botTester.chatState()).isEqualTo("EXERCISE_REVIEW");
    }

    @Test
    void repeatedSameRatingShouldBeIdempotentWithoutMetricIncrement() {
        reachReview();
        var typeTag = "fill_in_the_blank";
        var before = feedbackCounter("good", typeTag);

        botTester.callback("exreview:good");

        var afterFirst = feedbackCounter("good", typeTag);
        assertThat(afterFirst).isEqualTo(before + 1);
        jdbcTemplate.update("UPDATE exercise_feedback SET rated_at = '2020-01-01T00:00:00Z'::timestamptz");

        botTester.reset();
        botTester.callback("exreview:good");

        assertThat(botTester.lastMessage().text()).isEqualTo(Messages.EXERCISE_FEEDBACK_SAVED_GOOD);
        assertThat(botTester.count("exercise_feedback")).isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT rated_at = '2020-01-01T00:00:00Z'::timestamptz FROM exercise_feedback", Boolean.class))
                .isTrue();
        assertThat(feedbackCounter("good", typeTag)).isEqualTo(afterFirst);
    }

    @Test
    void approveShouldWorkAfterRating() {
        reachReview();
        var exerciseId = onlyExerciseId();
        botTester.callback("exreview:good");

        botTester.reset();
        botTester.callback("exreview:approve");

        assertThat(botTester.chatState()).isEqualTo("STUDENT_OPTIONS");
        assertThat(botTester.documents()).hasSize(2);
        assertThat(botTester.lastMessage().text()).contains("Упражнение опубликовано");
        assertThat(jdbcTemplate.queryForObject("SELECT rating FROM exercise_feedback WHERE exercise_id = ?",
                String.class, UUID.fromString(exerciseId))).isEqualTo("GOOD");
        assertThat(botTester.messages()).noneMatch(message -> Messages.UNEXPECTED_ERROR.equals(message.text()));
    }

    @Test
    void remarkAfterRatingShouldCreateNewExerciseWithIndependentFeedback() {
        reachReview();
        var oldExerciseId = onlyExerciseId();
        botTester.callback("exreview:good");

        botTester.reset();
        botTester.callback("exreview:remark");
        assertThat(botTester.chatState()).isEqualTo("AWAITING_EXERCISE_REMARK");

        botTester.reset();
        botTester.text("сделай проще");

        assertThat(botTester.chatState()).isEqualTo("EXERCISE_REVIEW");
        assertThat(botTester.count("exercise")).isEqualTo(2);
        var newExerciseId = jdbcTemplate.queryForObject(
                "SELECT id FROM exercise WHERE id <> ?", UUID.class, UUID.fromString(oldExerciseId)).toString();
        assertThat(newExerciseId).isNotEqualTo(oldExerciseId);
        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM exercise_feedback WHERE exercise_id = ?",
                Integer.class, UUID.fromString(newExerciseId))).isZero();
        assertThat(jdbcTemplate.queryForObject("SELECT rating FROM exercise_feedback WHERE exercise_id = ?",
                String.class, UUID.fromString(oldExerciseId))).isEqualTo("GOOD");

        botTester.reset();
        botTester.callback("exreview:bad");

        assertThat(botTester.chatState()).isEqualTo("EXERCISE_REVIEW");
        assertThat(botTester.count("exercise_feedback")).isEqualTo(2);
        assertThat(jdbcTemplate.queryForObject("SELECT rating FROM exercise_feedback WHERE exercise_id = ?",
                String.class, UUID.fromString(oldExerciseId))).isEqualTo("GOOD");
        assertThat(jdbcTemplate.queryForObject("SELECT rating FROM exercise_feedback WHERE exercise_id = ?",
                String.class, UUID.fromString(newExerciseId))).isEqualTo("BAD");
    }

    @Test
    void ratingOfCustomTopicShouldBeSavedAndDisplayedByCustomText() {
        when(customTopicValidator.validate("Reported Speech")).thenReturn(Optional.of(
                new TopicValidationVerdict(true, "Reported Speech", null, null)));
        when(exerciseLlmClient.complete(any(LlmRequest.class)))
                .thenReturn(ExerciseLlmFixtures.completion(ExerciseType.FILL_IN_THE_BLANK,
                        ExerciseLlmFixtures.DEFAULT_COUNT));

        botTester.command("/list");
        botTester.callback("student:" + studentId);
        botTester.callback("action:exercise");
        botTester.callback("exercise:fillintheblank");
        botTester.callback("topicself");
        botTester.text("Reported Speech");
        assertThat(botTester.chatState()).isEqualTo("AWAITING_EXERCISE_TOPIC_CONFIRM");
        botTester.callback("topicconfirm:use");
        botTester.callback("topicskip");
        botTester.callback("exword:" + wordInfoId);
        botTester.callback("exdone");
        assertThat(botTester.chatState()).isEqualTo("EXERCISE_REVIEW");
        var exerciseId = onlyExerciseId();

        botTester.reset();
        botTester.callback("exreview:bad");

        assertThat(botTester.count("exercise_feedback")).isEqualTo(1);
        var exerciseRow = botTester.rows("exercise").getFirst();
        assertThat(exerciseRow.get("id").toString()).isEqualTo(exerciseId);
        assertThat(exerciseRow.get("topic_kind")).isEqualTo("custom");
        assertThat(exerciseRow.get("topic")).isEqualTo("Reported Speech");
        assertThat(exerciseFeedbackQuery.overview().aggregates())
                .anySatisfy(row -> assertThat(row.topicDisplay()).isEqualTo("Reported Speech"));
    }

    @Test
    void staleRatingButtonInOtherStateShouldReturnContextualAnswerAndNotSaveFeedback() {
        reachReview();
        int reviewId = botTester.lastMessageId();
        botTester.command("/cancel");
        assertThat(botTester.chatState()).isEqualTo("STUDENT_OPTIONS");
        var contextBefore = botTester.chatContextDecoded();

        for (var payload : List.of("exreview:good", "exreview:bad")) {
            botTester.reset();
            botTester.callback(reviewId, payload);

            assertThat(botTester.chatState()).isEqualTo("STUDENT_OPTIONS");
            assertThat(botTester.lastMessage().text()).isEqualTo(Messages.BUTTON_NOT_ACTIVE);
            assertThat(botTester.chatContextDecoded()).isEqualTo(contextBefore);
            assertThat(botTester.count("exercise_feedback")).isZero();
            assertThat(botTester.messages()).noneMatch(message -> Messages.UNEXPECTED_ERROR.equals(message.text()));
        }
    }

    private void reachReview() {
        when(exerciseLlmClient.complete(any(LlmRequest.class))).thenReturn(
                ExerciseLlmFixtures.completionForTopic(ExerciseType.FILL_IN_THE_BLANK,
                        ExerciseLlmFixtures.DEFAULT_COUNT, "present-simple"));
        botTester.command("/list");
        botTester.callback("student:" + studentId);
        botTester.callback("action:exercise");
        botTester.callback("exercise:fillintheblank");
        botTester.callback("topic:present-simple");
        botTester.callback("topicskip");
        botTester.callback("exword:" + wordInfoId);
        botTester.callback("exdone");
        assertThat(botTester.chatState()).isEqualTo("EXERCISE_REVIEW");
    }

    private String onlyExerciseId() {
        assertThat(botTester.count("exercise")).isEqualTo(1);
        return botTester.rows("exercise").getFirst().get("id").toString();
    }

    private double feedbackCounter(String rating, String type) {
        var counter = meterRegistry.find("eta.exercise.feedback")
                .tag("rating", rating)
                .tag("type", type)
                .counter();
        return counter == null ? 0.0 : counter.count();
    }
}
