package com.hydroyura.eta.chatbot.infrastructure.bot.e2e;

import com.hydroyura.eta.chatbot.application.ratelimit.LlmRateLimitProperties;
import com.hydroyura.eta.chatbot.view.Messages;
import com.hydroyura.eta.dictionary.api.dictionary.AddWordCommand;
import com.hydroyura.eta.dictionary.api.dictionary.AddWordToDictionary;
import com.hydroyura.eta.dictionary.api.word.PartOfSpeech;
import com.hydroyura.eta.exercise.ExerciseLlmFixtures;
import com.hydroyura.eta.exercise.api.exercise.ExerciseType;
import com.hydroyura.eta.exercise.application.port.LlmRequest;
import com.hydroyura.eta.student.api.student.CefrLevel;
import com.hydroyura.eta.student.api.student.StudentId;
import com.hydroyura.eta.student.api.student.StudentQuery;
import com.hydroyura.eta.teacher.api.teacher.CreateStudentWithDictionary;
import com.hydroyura.eta.teacher.api.teacher.CreateStudentWithDictionaryCommand;
import com.hydroyura.eta.teacher.api.teacher.FindTeacher;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Доступ к новым опубликованным PREMIUM-темам (#106, E8): правило {@code TopicAccessPolicy} не
 * меняется — FREE-учитель получает {@code PREMIUM_REQUIRED} без списания квоты {@code GENERATE},
 * PREMIUM-учитель генерирует упражнение по новой теме.
 */
class NewTopicAccessE2ETest extends BotE2eTestBase {

    @Autowired
    private CreateStudentWithDictionary createStudentWithDictionary;

    @Autowired
    private AddWordToDictionary addWordToDictionary;

    @Autowired
    private FindTeacher findTeacher;

    @Autowired
    private StudentQuery studentQuery;

    @Autowired
    private LlmRateLimitProperties rateLimitProperties;

    private String studentId;

    private String wordInfoId;

    private UUID teacherId;

    private int originalGenerateLimit;

    @BeforeEach
    void seedDictionary() {
        originalGenerateLimit = rateLimitProperties.getGenerate();
        rateLimitProperties.setGenerate(1);
        botTester.command("/register");
        botTester.text("Иван");
        teacherId = findTeacher.findByTelegramChatId(CHAT_ID).orElseThrow().value();
        studentId = createStudentWithDictionary.execute(
                new CreateStudentWithDictionaryCommand(new com.hydroyura.eta.teacher.api.teacher.TeacherId(teacherId),
                        "Иван", "Словарь Иван", CefrLevel.B1))
                .value().toString();
        var dictionaryId = studentQuery.getDictionaryId(new StudentId(UUID.fromString(studentId))).orElseThrow();
        wordInfoId = addWordToDictionary.execute(
                new AddWordCommand(dictionaryId, "apple", List.of("яблоко"), PartOfSpeech.NOUN)).value().toString();
        botTester.reset();
    }

    @AfterEach
    void restoreRateLimit() {
        rateLimitProperties.setGenerate(originalGenerateLimit);
    }

    @Test
    void freeTeacherShouldGetPremiumRequiredWithoutSpendingQuotaAndPremiumShouldGeneratePastContinuous() {
        when(exerciseLlmClient.complete(any(LlmRequest.class))).thenReturn(
                ExerciseLlmFixtures.completionForTopic(ExerciseType.FILL_IN_THE_BLANK,
                        ExerciseLlmFixtures.DEFAULT_COUNT, "past-continuous"));
        reachTopicSelection();

        botTester.callback("topic:past-continuous");

        assertThat(botTester.chatState()).isEqualTo("AWAITING_EXERCISE_TOPIC");
        assertThat(botTester.lastMessage().text()).isEqualTo(Messages.PREMIUM_REQUIRED);
        assertThat(botTester.count("exercise")).isZero();
        verify(exerciseLlmClient, never()).complete(any());

        // Квота GENERATE не списана отказом (лимит = 1): после выдачи PREMIUM генерация проходит
        grantPremium();
        botTester.reset();
        botTester.callback("topic:past-continuous");
        assertThat(botTester.chatState()).isEqualTo("AWAITING_EXERCISE_THEMATIC_TOPIC");
        botTester.callback("topicskip");
        botTester.callback("exword:" + wordInfoId);
        botTester.callback("exdone");

        assertThat(botTester.chatState()).isEqualTo("EXERCISE_REVIEW");
        assertThat(botTester.count("exercise")).isEqualTo(1);
        assertThat(botTester.rows("exercise").getFirst().get("topic")).isEqualTo("past-continuous");
        assertThat(botTester.messages()).noneMatch(message -> Messages.LLM_RATE_LIMIT_EXCEEDED.equals(
                message.text()));
        assertThat(botTester.messages()).noneMatch(message -> Messages.UNEXPECTED_ERROR.equals(message.text()));
    }

    @Test
    void premiumTeacherShouldGenerateThereIsThereAre() {
        grantPremium();
        when(exerciseLlmClient.complete(any(LlmRequest.class))).thenReturn(
                ExerciseLlmFixtures.completionForTopic(ExerciseType.FILL_IN_THE_BLANK,
                        ExerciseLlmFixtures.DEFAULT_COUNT, "there-is-there-are"));
        reachTopicSelection();

        botTester.callback("topic:there-is-there-are");
        assertThat(botTester.chatState()).isEqualTo("AWAITING_EXERCISE_THEMATIC_TOPIC");
        botTester.callback("topicskip");
        botTester.callback("exword:" + wordInfoId);
        botTester.callback("exdone");

        assertThat(botTester.chatState()).isEqualTo("EXERCISE_REVIEW");
        assertThat(botTester.count("exercise")).isEqualTo(1);
        assertThat(botTester.rows("exercise").getFirst().get("topic")).isEqualTo("there-is-there-are");
        assertThat(botTester.messages()).noneMatch(message -> Messages.UNEXPECTED_ERROR.equals(message.text()));
    }

    private void reachTopicSelection() {
        botTester.command("/list");
        botTester.callback("student:" + studentId);
        botTester.callback("action:exercise");
        botTester.callback("exercise:fillintheblank");
        assertThat(botTester.chatState()).isEqualTo("AWAITING_EXERCISE_TOPIC");
        botTester.reset();
    }

    private void grantPremium() {
        jdbcTemplate.update("UPDATE teacher SET subscription_plan = 'PREMIUM' WHERE id = ?", teacherId);
    }
}
