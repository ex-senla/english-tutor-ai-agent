package com.hydroyura.eta.chatbot.infrastructure.bot.e2e;

import com.hydroyura.eta.chatbot.view.Buttons;
import com.hydroyura.eta.chatbot.view.Messages;
import com.hydroyura.eta.dictionary.api.dictionary.AddWordCommand;
import com.hydroyura.eta.dictionary.api.dictionary.AddWordToDictionary;
import com.hydroyura.eta.dictionary.api.word.PartOfSpeech;
import com.hydroyura.eta.exercise.ExerciseLlmFixtures;
import com.hydroyura.eta.exercise.api.exercise.CustomTopic;
import com.hydroyura.eta.exercise.api.exercise.ExerciseType;
import com.hydroyura.eta.exercise.api.interactive.InteractivePageRenderer;
import com.hydroyura.eta.exercise.application.port.LlmCompletion;
import com.hydroyura.eta.exercise.application.port.LlmRequest;
import com.hydroyura.eta.exercise.application.port.TopicValidationVerdict;
import com.hydroyura.eta.exercise.application.usecase.OpenInteractiveExercise;
import com.hydroyura.eta.exercise.application.usecase.SubmitInteractiveExercise;
import com.hydroyura.eta.student.api.student.CefrLevel;
import com.hydroyura.eta.student.api.student.StudentId;
import com.hydroyura.eta.student.api.student.StudentQuery;
import com.hydroyura.eta.teacher.api.teacher.CreateStudentWithDictionary;
import com.hydroyura.eta.teacher.api.teacher.CreateStudentWithDictionaryCommand;
import com.hydroyura.eta.teacher.api.teacher.FindTeacher;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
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

    @Autowired
    private OpenInteractiveExercise openInteractiveExercise;

    @Autowired
    private SubmitInteractiveExercise submitInteractiveExercise;

    @Autowired
    private InteractivePageRenderer interactivePageRenderer;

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

    @Test
    void shouldGenerateMatchingWithoutLlmAndSubmitInteractiveAttempt() {
        var dictionaryId = studentQuery.getDictionaryId(new StudentId(UUID.fromString(studentId))).orElseThrow();
        var catId = addWordToDictionary.execute(
                new AddWordCommand(dictionaryId, "cat", List.of("кот"), PartOfSpeech.NOUN)).value().toString();
        var dogId = addWordToDictionary.execute(
                new AddWordCommand(dictionaryId, "dog", List.of("собака"), PartOfSpeech.NOUN)).value().toString();
        var bookId = addWordToDictionary.execute(
                new AddWordCommand(dictionaryId, "book", List.of("книга"), PartOfSpeech.NOUN)).value().toString();

        botTester.command("/list");
        botTester.callback("student:" + studentId);
        botTester.callback("action:exercise");
        botTester.callback("exercise:matching");
        assertThat(botTester.chatState()).isEqualTo("AWAITING_EXERCISE_WORD_SELECTION");

        for (var id : List.of(wordInfoId, catId, dogId, bookId)) {
            botTester.callback("exword:" + id);
        }
        botTester.callback("exdone");

        assertThat(botTester.chatState()).isEqualTo("EXERCISE_REVIEW");
        var review = botTester.lastMessage();
        assertThat(review.text()).contains("🔗 Matching").doesNotContain("Варианты:");
        var reviewButtons = review.inlineButtons().stream().flatMap(List::stream).map(BotButton::label).toList();
        assertThat(reviewButtons).contains("✅ Одобрить").doesNotContain("📝 Замечание");
        assertThat(botTester.documents()).isEmpty();
        assertThat(botTester.count("exercise")).isEqualTo(1);
        assertThat(botTester.count("exercise_word_info")).isEqualTo(4);
        var saved = botTester.rows("exercise").get(0);
        assertThat(saved.get("exercise_type")).isEqualTo(ExerciseType.MATCHING.name());
        assertThat(saved.get("topic")).isEqualTo("");
        assertThat(saved.get("topic_kind")).isEqualTo("none");
        org.mockito.Mockito.verifyNoInteractions(exerciseLlmClient);

        botTester.callback("exreview:approve");
        assertThat(botTester.documents()).hasSize(2);
        assertThat(botTester.chatState()).isEqualTo("STUDENT_OPTIONS");
        var token = tokenFromLink(botTester.lastMessage().text());

        var page = openInteractiveExercise.open(token);
        assertThat(page).isPresent();
        assertThat(page.get().items()).hasSize(4);
        var html = interactivePageRenderer.renderSolve(page.get());
        assertThat(html).contains("<input type=\"radio\" name=\"answer0\"").doesNotContain("Topic:");

        var translations = Map.of("apple", "яблоко", "cat", "кот", "dog", "собака", "book", "книга");
        var answers = new LinkedHashMap<String, String>();
        for (var item : page.get().items()) {
            answers.put("answer" + item.index(), translations.get(item.sentence()));
        }
        var result = submitInteractiveExercise.submit(token, answers);
        assertThat(result.outcome()).isEqualTo(
                com.hydroyura.eta.exercise.application.usecase.SubmitInteractiveExerciseResult.Outcome.RESULT);
        assertThat(result.result().scorePercent()).isEqualTo(100);
        assertThat(result.result().passed()).isTrue();
    }

    @Test
    void shouldGenerateSentenceTransformationAndSubmitInteractiveAttempt() {
        when(exerciseLlmClient.complete(any(LlmRequest.class)))
                .thenReturn(ExerciseLlmFixtures.completion(ExerciseType.SENTENCE_TRANSFORMATION,
                        ExerciseLlmFixtures.DEFAULT_COUNT));

        botTester.command("/list");
        botTester.callback("student:" + studentId);
        botTester.callback("action:exercise");
        botTester.callback("exercise:sentencetransformation");
        assertThat(botTester.chatState()).isEqualTo("AWAITING_EXERCISE_TOPIC");
        botTester.callback("topic:present-simple");
        botTester.callback("topicskip");
        botTester.callback("exword:" + wordInfoId);
        botTester.callback("exdone");

        assertThat(botTester.chatState()).isEqualTo("EXERCISE_REVIEW");
        assertThat(botTester.lastMessage().text()).contains("✏️ Sentence transformation");
        var saved = botTester.rows("exercise").get(0);
        assertThat(saved.get("exercise_type")).isEqualTo(ExerciseType.SENTENCE_TRANSFORMATION.name());
        assertThat(saved.get("topic")).isEqualTo("present-simple");

        botTester.callback("exreview:approve");
        assertThat(botTester.documents()).hasSize(2);
        var token = tokenFromLink(botTester.lastMessage().text());

        var page = openInteractiveExercise.open(token);
        assertThat(page).isPresent();
        assertThat(page.get().items()).hasSize(5).allSatisfy(item -> assertThat(item.sentence()).doesNotContain("___"));
        var html = interactivePageRenderer.renderSolve(page.get());
        assertThat(html).contains("<input type=\"text\" name=\"answer0\">");

        var result = submitInteractiveExercise.submit(token, Map.of(
                "answer0", "She does not like tea.",
                "answer1", "wrong answer",
                "answer2", "The children are in the garden.",
                "answer3", "The books are on the table.",
                "answer4", "He does not read books."));
        assertThat(result.result().itemResults()).containsExactly(true, false, true, true, true);
        assertThat(result.result().scorePercent()).isEqualTo(80);
        assertThat(result.result().passed()).isTrue();
    }

    @Test
    void shouldGenerateOpenClozeOnCustomTopic() {
        when(customTopicValidator.validate("Reported Speech")).thenReturn(Optional.of(
                new TopicValidationVerdict(true, "Reported Speech", null, null)));
        when(exerciseLlmClient.complete(any(LlmRequest.class)))
                .thenReturn(ExerciseLlmFixtures.completion(ExerciseType.OPEN_CLOZE,
                        ExerciseLlmFixtures.DEFAULT_COUNT));

        botTester.command("/list");
        botTester.callback("student:" + studentId);
        botTester.callback("action:exercise");
        botTester.callback("exercise:opencloze");
        botTester.callback("topicself");
        assertThat(botTester.chatState()).isEqualTo("AWAITING_CUSTOM_TOPIC");
        botTester.text("Reported Speech");
        botTester.callback("topicconfirm:use");
        botTester.callback("topicskip");
        botTester.callback("exword:" + wordInfoId);
        botTester.callback("exdone");

        assertThat(botTester.chatState()).isEqualTo("EXERCISE_REVIEW");
        assertThat(botTester.lastMessage().text()).contains("✏️ Open cloze");

        var captor = ArgumentCaptor.forClass(LlmRequest.class);
        verify(exerciseLlmClient).complete(captor.capture());
        var request = captor.getValue();
        assertThat(request.systemPrompt())
                .contains("=== EXERCISE TYPE: OPEN CLOZE ===")
                .doesNotContain("=== GRAMMAR TOPIC");
        assertThat(request.userPrompt())
                .contains("Grammar topic: Reported Speech")
                .doesNotContain("Grammar scope");
        assertThat(botTester.rows("exercise").get(0).get("topic_kind")).isEqualTo("custom");
    }

    private String tokenFromLink(String text) {
        var marker = "/exercises/";
        var index = text.indexOf(marker);
        assertThat(index).as("link in '%s'", text).isGreaterThanOrEqualTo(0);
        return text.substring(index + marker.length()).trim();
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
