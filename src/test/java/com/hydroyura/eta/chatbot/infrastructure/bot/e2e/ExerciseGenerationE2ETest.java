package com.hydroyura.eta.chatbot.infrastructure.bot.e2e;

import com.hydroyura.eta.chatbot.view.Buttons;
import com.hydroyura.eta.chatbot.view.Messages;
import com.hydroyura.eta.dictionary.api.dictionary.AddWordCommand;
import com.hydroyura.eta.dictionary.api.dictionary.AddWordToDictionary;
import com.hydroyura.eta.dictionary.api.word.PartOfSpeech;
import com.hydroyura.eta.exercise.ExerciseLlmFixtures;
import com.hydroyura.eta.exercise.api.exercise.CustomTopic;
import com.hydroyura.eta.exercise.api.exercise.ExerciseType;
import com.hydroyura.eta.exercise.application.port.LlmCompletion;
import com.hydroyura.eta.exercise.application.port.LlmRequest;
import com.hydroyura.eta.exercise.application.port.TopicValidationVerdict;
import com.hydroyura.eta.student.api.student.CefrLevel;
import com.hydroyura.eta.student.api.student.StudentId;
import com.hydroyura.eta.student.api.student.StudentQuery;
import com.hydroyura.eta.teacher.api.teacher.CreateStudentWithDictionary;
import com.hydroyura.eta.teacher.api.teacher.CreateStudentWithDictionaryCommand;
import com.hydroyura.eta.teacher.api.teacher.FindTeacher;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ExerciseGenerationE2ETest extends BotE2eTestBase {

    @Autowired
    private CreateStudentWithDictionary createStudentWithDictionary;

    @Autowired
    private AddWordToDictionary addWordToDictionary;

    @Autowired
    private FindTeacher findTeacher;

    @Autowired
    private StudentQuery studentQuery;

    private String studentId;

    private String wordInfoId;

    @BeforeEach
    void seedDictionary() {
        botTester.command("/register");
        botTester.text("Иван");

        var teacherId = findTeacher.findByTelegramChatId(CHAT_ID).orElseThrow();
        studentId = createStudentWithDictionary.execute(
                new CreateStudentWithDictionaryCommand(teacherId, "Иван", "Словарь Иван", CefrLevel.B1))
                .value().toString();

        var dictionaryId = studentQuery.getDictionaryId(new StudentId(UUID.fromString(studentId))).orElseThrow();
        var wordId = addWordToDictionary.execute(
                new AddWordCommand(dictionaryId, "apple", List.of("яблоко"), PartOfSpeech.NOUN));
        wordInfoId = wordId.value().toString();

        // E2E «своей темы» и генерации выполняются под PREMIUM-учителем: по умолчанию учитель FREE и
        // «Своя тема» закрыта (#166 PR-2, ledger F5). Сценарии FREE — в exercise-generation.feature.
        jdbcTemplate.update("UPDATE teacher SET subscription_plan = 'PREMIUM' WHERE id = ?", teacherId.value());

        botTester.reset();
    }

    @Test
    void shouldGenerateExerciseAndEnterReview() {
        when(exerciseLlmClient.complete(any(LlmRequest.class))).thenReturn(llmCompletion());

        botTester.command("/list");
        botTester.callback("student:" + studentId);
        assertThat(botTester.chatState()).isEqualTo("STUDENT_OPTIONS");

        botTester.callback("action:exercise");
        assertThat(botTester.chatState()).isEqualTo("AWAITING_EXERCISE_TYPE");

        var typeSelectionEdit = botTester.edits().get(botTester.edits().size() - 1);
        assertThat(typeSelectionEdit.text()).isEqualTo(Messages.CHOOSE_EXERCISE_TYPE_HINT);

        botTester.callback("exercise:fillintheblank");
        assertThat(botTester.chatState()).isEqualTo("AWAITING_EXERCISE_TOPIC");

        botTester.callback("topic:present-simple");
        assertThat(botTester.chatState()).isEqualTo("AWAITING_EXERCISE_THEMATIC_TOPIC");

        botTester.callback("topicskip");
        assertThat(botTester.chatState()).isEqualTo("AWAITING_EXERCISE_WORD_SELECTION");

        botTester.callback("exword:" + wordInfoId);
        botTester.callback("exdone");

        assertThat(botTester.chatState()).isEqualTo("EXERCISE_REVIEW");
        assertThat(botTester.documents()).isEmpty();

        var review = botTester.lastMessage();
        assertThat(review.keyboard()).isEqualTo(KeyboardKind.INLINE);
        assertThat(review.text()).contains("✅ Ответ: eat");
        assertThat(review.inlineButtons().stream().flatMap(List::stream).map(BotButton::label).toList())
                .contains("✅ Одобрить", "📝 Замечание");

        assertThat(botTester.messages()).anyMatch(message -> message.text() != null
                && message.text().contains("Генерирую"));
        assertThat(botTester.deletes()).isNotEmpty();

        assertThat(botTester.count("exercise")).isEqualTo(1);
        assertThat(botTester.rows("exercise").get(0).get("status")).isEqualTo("GENERATED");
        assertThat(botTester.count("exercise_word_info")).isEqualTo(1);

        // запрос к LLM собирается в application: тип, тема, уровень и выбранное слово видны в сообщениях
        var captor = ArgumentCaptor.forClass(LlmRequest.class);
        verify(exerciseLlmClient).complete(captor.capture());
        var request = captor.getValue();
        assertThat(request.systemPrompt())
                .contains("=== EXERCISE TYPE: FILL IN THE BLANK ===")
                .contains("=== GRAMMAR TOPIC: Present Simple ===");
        assertThat(request.userPrompt())
                .contains("Grammar topic: Present Simple\n")
                .contains("Language level: B1 ")
                .doesNotContain("General topic")
                .contains("  - apple (NOUN): яблоко");
        var saved = botTester.rows("exercise").get(0);
        assertThat(saved.get("exercise_type")).isEqualTo(ExerciseType.FILL_IN_THE_BLANK.name());
        assertThat(saved.get("topic")).isEqualTo("present-simple");
    }

    @Test
    void shouldConfirmCustomTopicOutsideCatalogAndContinueFlow() {
        when(customTopicValidator.validate("Reported Speech")).thenReturn(Optional.of(
                new TopicValidationVerdict(true, "Reported Speech", null, null)));

        reachCustomTopicInput();

        botTester.text("Reported Speech");

        assertThat(botTester.chatState()).isEqualTo("AWAITING_EXERCISE_TOPIC_CONFIRM");
        var confirm = botTester.lastMessage();
        assertThat(confirm.keyboard()).isEqualTo(KeyboardKind.INLINE);
        assertThat(confirm.text()).isEqualTo(Messages.TOPIC_CONFIRM.formatted("Reported Speech"));
        var buttons = confirm.inlineButtons().stream().flatMap(List::stream).toList();
        assertThat(buttons).extracting(BotButton::label)
                .contains(Buttons.TOPIC_CONFIRM_USE)
                .doesNotContain(Buttons.TOPIC_CONFIRM_CATALOG);
        assertThat(buttons).extracting(BotButton::callbackData)
                .noneMatch(data -> data.startsWith("topiccatalog:"));
        assertThat(botTester.chatContextDecoded())
                .containsEntry("topicCanonicalName", "Reported Speech")
                .doesNotContainKey("topicMatchedSlug");
        assertThat(botTester.messages()).noneMatch(message -> Messages.UNEXPECTED_ERROR.equals(message.text()));
        var indicator = botTester.messages().stream()
                .filter(message -> Messages.CHECKING_TOPIC.equals(message.text()))
                .findFirst();
        assertThat(indicator).isPresent();
        assertThat(botTester.deletes()).extracting(BotCall.DeletedMessage::messageId)
                .contains(indicator.get().messageId());

        botTester.callback("topicconfirm:use");
        assertThat(botTester.chatState()).isEqualTo("AWAITING_EXERCISE_THEMATIC_TOPIC");
        assertThat(botTester.lastMessage().text()).isEqualTo(Messages.THEMATIC_TOPIC_PROMPT);

        botTester.text("Travel");
        assertThat(botTester.chatState()).isEqualTo("AWAITING_EXERCISE_WORD_SELECTION");
        assertThat(botTester.chatContextDecoded())
                .containsEntry("exerciseTopic", new CustomTopic("Reported Speech"))
                .containsEntry("exerciseThematicTopic", "Travel")
                .doesNotContainKeys("topicCanonicalName", "topicMatchedSlug");
        assertThat(botTester.messages()).noneMatch(message -> Messages.UNEXPECTED_ERROR.equals(message.text()));
    }

    @Test
    void shouldFailOpenToThematicTopicWhenCustomTopicValidatorThrows() {
        when(customTopicValidator.validate(any())).thenThrow(new RuntimeException("llm down"));

        reachCustomTopicInput();

        botTester.text("Reported Speech");

        assertThat(botTester.chatState()).isEqualTo("AWAITING_EXERCISE_THEMATIC_TOPIC");
        assertThat(botTester.lastMessage().text()).isEqualTo(Messages.THEMATIC_TOPIC_PROMPT);
        assertThat(botTester.lastMessage().text()).doesNotContain("Подтвердите использование");
        assertThat(botTester.chatContextDecoded())
                .containsEntry("exerciseTopic", new CustomTopic("Reported Speech"));
        assertThat(botTester.messages()).noneMatch(message -> Messages.UNEXPECTED_ERROR.equals(message.text()));
    }

    private void reachCustomTopicInput() {
        botTester.command("/list");
        botTester.callback("student:" + studentId);
        botTester.callback("action:exercise");
        botTester.callback("exercise:fillintheblank");
        botTester.callback("topicself");
        assertThat(botTester.chatState()).isEqualTo("AWAITING_CUSTOM_TOPIC");
    }

    private LlmCompletion llmCompletion() {
        return new LlmCompletion(ExerciseLlmFixtures.gapFillJson("I ___ (eat) an apple.", "eat",
                ExerciseLlmFixtures.DEFAULT_COUNT));
    }
}
