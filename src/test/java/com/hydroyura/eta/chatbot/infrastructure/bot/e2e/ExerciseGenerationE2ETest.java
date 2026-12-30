package com.hydroyura.eta.chatbot.infrastructure.bot.e2e;

import com.hydroyura.eta.chatbot.application.statemachine.transition.StudentOptionsSupport;
import com.hydroyura.eta.chatbot.application.statemachine.transition.awaitingexercisewordselection.ExerciseWordSelectionSupport;
import com.hydroyura.eta.chatbot.application.statemachine.transition.exercisereview.ApproveCbExerciseReviewTransition;
import com.hydroyura.eta.chatbot.domain.action.Action;
import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.exercise.api.exercise.NoTopic;
import com.hydroyura.eta.exercise.api.exercise.ReviewTopic;
import com.hydroyura.eta.exercise.api.interactive.PublishInteractiveExercise;
import com.hydroyura.eta.generator.api.document.PdfRenderException;
import com.hydroyura.eta.chatbot.application.config.properties.ChatbotExerciseGenerationProperties;
import com.hydroyura.eta.exercise.api.exercise.ExerciseDto;
import com.hydroyura.eta.exercise.api.exercise.ExerciseGenerationException;
import com.hydroyura.eta.chatbot.application.ChatService;
import com.hydroyura.eta.chatbot.application.ratelimit.LlmRateGroup;
import com.hydroyura.eta.chatbot.application.ratelimit.LlmRateLimitProperties;
import com.hydroyura.eta.chatbot.application.ratelimit.LlmRateLimiter;
import com.hydroyura.eta.chatbot.domain.chat.ChatState;
import com.hydroyura.eta.dictionary.api.dictionary.DictionaryId;
import com.hydroyura.eta.dictionary.api.word.WordInfoId;
import com.hydroyura.eta.exercise.api.exercise.CatalogTopic;
import com.hydroyura.eta.exercise.api.exercise.ExerciseId;
import com.hydroyura.eta.exercise.api.exercise.ExerciseItem;
import com.hydroyura.eta.exercise.api.exercise.ExerciseTopic;
import com.hydroyura.eta.exercise.api.exercise.ExerciseTypeUnavailableException;
import com.hydroyura.eta.exercise.api.exercise.FindExercise;
import com.hydroyura.eta.exercise.api.exercise.GenerateExercise;
import com.hydroyura.eta.exercise.api.exercise.GenerateExerciseCommand;
import com.hydroyura.eta.exercise.domain.exercise.Exercise;
import com.hydroyura.eta.exercise.domain.exercise.ExerciseRepository;
import java.util.Set;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import com.hydroyura.eta.chatbot.view.Buttons;
import com.hydroyura.eta.chatbot.view.Messages;
import com.hydroyura.eta.dictionary.api.dictionary.AddWordCommand;
import com.hydroyura.eta.dictionary.api.dictionary.AddWordToDictionary;
import com.hydroyura.eta.dictionary.api.word.PartOfSpeech;
import com.hydroyura.eta.exercise.ExerciseLlmFixtures;
import com.hydroyura.eta.exercise.api.exercise.CustomTopic;
import com.hydroyura.eta.exercise.api.exercise.ExerciseType;
import com.hydroyura.eta.exercise.api.interactive.ExerciseSolvePageModel;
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
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;
import java.util.stream.IntStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.util.HtmlUtils;
import tools.jackson.databind.json.JsonMapper;

import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.*;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ExerciseGenerationE2ETest extends BotE2eTestBase {

    private static final Map<String, String> MATCHING_WORDS = Map.of(
            "apple", "яблоко", "pear", "груша", "cat", "кот", "dog", "собака", "book", "книга", "sun", "солнце");

    private static final List<String> MATCHING_ORDER = List.of("apple", "pear", "cat", "dog", "book", "sun");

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
    private ChatService chatService;

    @Autowired
    private ExerciseRepository exerciseRepository;

    @Autowired
    private FindExercise findExercise;

    @Autowired
    private GenerateExercise generateExercise;

    @Autowired
    private LlmRateLimiter llmRateLimiter;

    @Autowired
    private LlmRateLimitProperties rateLimits;

    @Autowired
    private WebApplicationContext webContext;

    @Autowired
    private PublishInteractiveExercise publish;

    @Autowired
    private ExerciseWordSelectionSupport selectionSupport;

    @Autowired
    private StudentOptionsSupport optionsSupport;

    @Autowired
    private ChatbotExerciseGenerationProperties exerciseGenerationProperties;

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
        var generationStart = botTester.calls().size();
        botTester.callback("exdone");

        assertThat(botTester.chatState()).isEqualTo("EXERCISE_REVIEW");
        assertThat(botTester.documents()).isEmpty();

        var review = botTester.lastMessage();
        assertThat(review.keyboard()).isEqualTo(KeyboardKind.INLINE);
        assertThat(review.text()).contains("✅ Ответ: eat");
        assertThat(review.inlineButtons().stream().flatMap(List::stream).map(BotButton::label).toList())
                .contains("✅ Одобрить", "📝 Замечание");

        assertThat(botTester.messages()).filteredOn(message -> "⏳ Генерирую упражнение…".equals(message.text()))
                .singleElement().satisfies(indicator -> {
                    assertThat(indicator.chatId()).isEqualTo(CHAT_ID);
                    var deletion = new BotCall.DeletedMessage(indicator.messageId());
                    assertThat(botTester.deletes()).containsOnlyOnce(deletion);
                    int indicatorSendIndex = callIndex(indicator::equals);
                    assertThat(indicatorSendIndex).isGreaterThanOrEqualTo(generationStart);
                    assertThat(callIndex(deletion::equals)).isGreaterThan(indicatorSendIndex)
                            .isLessThan(callIndex(review::equals));
                });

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
    void shouldGenerateMatchingWithoutLlmAndSubmitInteractiveAttempt() throws Exception {
        var dictionaryId = studentQuery.getDictionaryId(new StudentId(UUID.fromString(studentId))).orElseThrow();
        var catId = addWordToDictionary.execute(
                new AddWordCommand(dictionaryId, "cat", List.of("кот"), PartOfSpeech.NOUN)).value().toString();
        var dogId = addWordToDictionary.execute(
                new AddWordCommand(dictionaryId, "dog", List.of("собака"), PartOfSpeech.NOUN)).value().toString();
        var bookId = addWordToDictionary.execute(
                new AddWordCommand(dictionaryId, "book", List.of("книга"), PartOfSpeech.NOUN)).value().toString();

        var studentOptions = openTypeMenu();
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

        var current = activeExercise();
        var before = exerciseRows();
        var publication = messageAfter(() -> botTester.callback("exreview:approve"));
        assertThat(publication.inlineButtons()).isEqualTo(studentOptions);
        var delivery = assertDelivery(current);
        assertNeutralFallback("exreview:approve", Messages.BUTTON_NOT_ACTIVE);
        assertNeutralFallback("exreview:remark", Messages.BUTTON_NOT_ACTIVE);
        assertThat(botTester.count("interactive_exercise")).isEqualTo(1);
        assertThat(botTester.documents()).hasSize(2);
        assertThat(exerciseRows()).isEqualTo(before);
        assertQuotaRemaining(LlmRateGroup.GENERATE, rateLimits.getGenerate());
        assertThat(delivery.page().items()).hasSize(4);
        assertThat(delivery.html()).contains("<input type=\"radio\" name=\"answer0\"").doesNotContain("Topic:");

        var translations = Map.of("apple", "яблоко", "cat", "кот", "dog", "собака", "book", "книга");
        var answers = new LinkedHashMap<String, String>();
        for (var item : delivery.page().items()) {
            answers.put("answer" + item.index(), translations.get(item.sentence()));
        }
        var result = submitInteractiveExercise.submit(delivery.page().token(), answers);
        assertThat(result.outcome()).isEqualTo(
                com.hydroyura.eta.exercise.application.usecase.SubmitInteractiveExerciseResult.Outcome.RESULT);
        assertThat(result.result().scorePercent()).isEqualTo(100);
        assertThat(result.result().passed()).isTrue();
    }

    @ParameterizedTest
    @EnumSource(value = ExerciseType.class, names = {"OPEN_CLOZE",
            "SENTENCE_TRANSFORMATION"})
    void decoratedPortShouldRejectWithoutChangingPersistedExercises(ExerciseType type) {
        var first = legacyExercise(ExerciseType.OPEN_CLOZE);
        var second = legacyExercise(ExerciseType.SENTENCE_TRANSFORMATION);
        var control = legacyExercise(ExerciseType.FILL_IN_THE_BLANK);
        var rows = exerciseRows();
        var reads = List.of(first, second, control).stream().map(findExercise::findById).toList();
        assertThat(reads).allSatisfy(found -> assertThat(found).isPresent());
        for (var remark : java.util.Arrays.asList(null, "try again")) {
            var command = new GenerateExerciseCommand(findTeacher.findByTelegramChatId(CHAT_ID).orElseThrow(),
                    type, new CatalogTopic("present-simple"), null, dictionaryId(), "B1", Set.of(wordId()), remark);
            assertThatThrownBy(() -> generateExercise.execute(command))
                    .isExactlyInstanceOf(ExerciseTypeUnavailableException.class).hasMessageContaining(type.name());
            assertThat(exerciseRows()).isEqualTo(rows);
            assertThat(List.of(first, second, control).stream().map(findExercise::findById).toList()).isEqualTo(reads);
        }
        verifyNoInteractions(exerciseLlmClient);
    }

    @ParameterizedTest
    @CsvSource({"FREE",
            "PREMIUM"})
    void typeMenuShouldHaveExactlyThreeFormatsOnEitherPlan(String plan) {
        jdbcTemplate.update("UPDATE teacher SET subscription_plan = ? WHERE id = ?", plan, findTeacher
                .findByTelegramChatId(CHAT_ID).orElseThrow().value());
        openTypeMenu();
        var menu = botTester.edits().getLast();
        assertThat(menu.buttons()).containsExactly(List.of(new BotButton("✏️ Fill in the blank",
                "exercise:fillintheblank")),
                List.of(new BotButton("🔤 Multiple choice", "exercise:multiplechoice")),
                List.of(new BotButton("🔗 Matching", "exercise:matching")));
        assertThat(menu.text()).contains("She ___ (go) to school every day.", "goes / go / going / gone",
                "apple — яблоко", "без грамматической темы").doesNotContain("Open cloze", "Sentence transformation");
        assertThat(botTester.chatContextDecoded()).containsEntry("selectedStudentId", studentId);
        assertThat(botTester.count("exercise")).isZero();
    }

    @ParameterizedTest
    @CsvSource({"opencloze,fillintheblank",
            "opencloze,multiplechoice",
            "opencloze,matching",
            "sentencetransformation,fillintheblank",
            "sentencetransformation,multiplechoice",
            "sentencetransformation,matching"})
    void oldChoicesShouldRejectRepeatedlyUntilAnExplicitCurrentChoice(String stale, String current) {
        openTypeMenu();
        var menu = botTester.edits().getLast();
        for (int attempt = 0; attempt < 2; attempt++) {
            var refusal = messageAfter(() -> botTester.callback("exercise:" + stale));
            assertThat(refusal.text()).isEqualTo(Messages.EXERCISE_TYPE_UNAVAILABLE + "\n\n" + menu.text());
            assertThat(refusal.inlineButtons()).isEqualTo(menu.buttons());
            assertThat(botTester.chatState()).isEqualTo("AWAITING_EXERCISE_TYPE");
            assertThat(botTester.chatContextDecoded()).containsEntry("selectedStudentId", studentId)
                    .doesNotContainKey("exerciseType");
            assertThat(botTester.count("exercise")).isZero();
        }
        botTester.callback("exercise:" + current);
        var matching = current.equals("matching");
        assertThat(botTester.chatState()).isEqualTo(matching ? "AWAITING_EXERCISE_WORD_SELECTION"
                : "AWAITING_EXERCISE_TOPIC");
        assertThat(botTester.chatContextDecoded()).containsEntry("selectedStudentId", studentId)
                .containsEntry("exerciseType", matching ? ExerciseType.MATCHING
                        : current.equals("fillintheblank") ? ExerciseType.FILL_IN_THE_BLANK
                                : ExerciseType.MULTIPLE_CHOICE);
        assertNoGeneration();
        assertThat(botTester.count("exercise")).isZero();
    }

    @Test
    void unknownPayloadsShouldKeepTheTypeSelectionFallback() {
        openTypeMenu();
        for (var data : List.of("exercise:not-a-type", "exercise:", "exercise", "exercise:opencloze:extra",
                "unknown188:x")) {
            assertNeutralFallback(data, Messages.CHOOSE_EXERCISE_TYPE);
        }
        assertThat(botTester.count("exercise")).isZero();
        assertNoGeneration();
    }

    @Test
    void unknownPayloadShouldKeepTheTopicSelectionFallback() {
        openTypeMenu();
        botTester.callback("exercise:fillintheblank");
        assertNeutralFallback("unknown188:x", Messages.TOPIC_SELECTION);
        assertThat(botTester.count("exercise")).isZero();
        assertNoGeneration();
    }

    @Test
    void unknownPayloadsShouldKeepTheReviewFallback() {
        var id = legacyExercise(ExerciseType.OPEN_CLOZE);
        saveOldChat(ChatState.AWAITING_EXERCISE_REMARK, ExerciseType.OPEN_CLOZE, id);
        botTester.text("make it easier");
        assertThat(activeExercise().id()).isEqualTo(id);
        assertThat(botTester.liveInlineMenuId()).isEqualTo(botTester.lastMessageId());

        assertNeutralFallback("unknown188:x", Messages.USE_BUTTONS_BELOW);
        assertNeutralFallback("exreview:unknown", Messages.USE_BUTTONS_BELOW);
        assertThat(botTester.count("exercise")).isEqualTo(1);
        assertNoGeneration();
    }

    @ParameterizedTest
    @EnumSource(value = ExerciseType.class, names = {"OPEN_CLOZE",
            "SENTENCE_TRANSFORMATION"})
    void removedSetupShouldBeClearedAfterReload(ExerciseType type) {
        legacyExercise(type);
        savedExercise(ExerciseType.FILL_IN_THE_BLANK, new CatalogTopic("present-simple"));
        var teacher = findTeacher.findByTelegramChatId(CHAT_ID).orElseThrow();
        var other = createStudentWithDictionary.execute(new CreateStudentWithDictionaryCommand(teacher,
                "Control", "Control dictionary", CefrLevel.B1));
        var otherDictionary = studentQuery.getDictionaryId(other).orElseThrow();
        var controlWord = addWordToDictionary.execute(new AddWordCommand(otherDictionary, "peach",
                List.of("персик"), PartOfSpeech.NOUN));
        savedExercise(ExerciseType.FILL_IN_THE_BLANK, new CatalogTopic("present-simple"), controlWord);
        var original = exerciseRows();
        openTypeMenu();
        var menu = botTester.edits().getLast();
        var cases = Map.of(ChatState.AWAITING_EXERCISE_TOPIC, "topic:present-simple",
                ChatState.AWAITING_CUSTOM_TOPIC, "Reported Speech", ChatState.AWAITING_EXERCISE_TOPIC_CONFIRM,
                "topicconfirm:use",
                ChatState.AWAITING_EXERCISE_THEMATIC_TOPIC, "topicskip", ChatState.AWAITING_EXERCISE_WORD_SELECTION,
                "exdone");
        cases.forEach((state, input) -> assertResumedSetup(type, state, input, original, menu));
        assertResumedSetup(type, ChatState.AWAITING_EXERCISE_WORD_SELECTION, "excont", original, menu);
        assertNoGeneration();
    }

    private void assertResumedSetup(ExerciseType type, ChatState state, String input,
            List<List<Map<String, Object>>> original, BotCall.EditedMessage menu) {
        saveOldChat(state, type, null);
        var refusal = messageAfter(() -> continueSetup(state, input));
        assertThat(refusal.text()).isEqualTo(Messages.EXERCISE_TYPE_UNAVAILABLE + "\n\n" + menu.text());
        assertThat(refusal.inlineButtons()).isEqualTo(menu.buttons());
        assertThat(botTester.chatState()).isEqualTo("AWAITING_EXERCISE_TYPE");
        var cleanContext = botTester.chatContextDecoded();
        assertThat(cleanContext).containsExactlyInAnyOrderEntriesOf(Map.of("selectedStudentId", studentId,
                "selectedStudentName", "Иван", "teacherName", "Иван", "activeInlineMenuId", refusal.messageId()));
        assertUnpublishedExercises(original);

        var repeated = messageAfter(() -> continueSetup(state, input));
        assertThat(repeated.text()).isEqualTo(state == ChatState.AWAITING_CUSTOM_TOPIC
                ? Messages.CHOOSE_EXERCISE_TYPE : Messages.BUTTON_NOT_ACTIVE);
        assertThat(repeated.inlineButtons()).isEmpty();
        assertThat(botTester.liveInlineMenuId()).isEqualTo(refusal.messageId());
        assertThat(botTester.chatState()).isEqualTo("AWAITING_EXERCISE_TYPE");
        assertThat(botTester.chatContextDecoded()).isEqualTo(cleanContext);
        assertUnpublishedExercises(original);

        botTester.callback("exercise:matching");
        assertThat(botTester.chatState()).isEqualTo("AWAITING_EXERCISE_WORD_SELECTION");
        assertThat(botTester.chatContextDecoded()).containsEntry("selectedStudentId", studentId)
                .containsEntry("exerciseType", ExerciseType.MATCHING);
        assertUnpublishedExercises(original);
    }

    @ParameterizedTest
    @CsvSource({"OPEN_CLOZE,false",
            "SENTENCE_TRANSFORMATION,false",
            "OPEN_CLOZE,true",
            "SENTENCE_TRANSFORMATION,true"})
    void shouldApproveAndCheckTheSavedVersion(ExerciseType type, boolean afterRefusals) throws Exception {
        var id = legacyExercise(type);
        var adjacent = findExercise.findById(legacyExercise(type)).orElseThrow();
        var original = exerciseRows();
        var dto = findExercise.findById(id).orElseThrow();
        saveOldChat(ChatState.EXERCISE_REVIEW, type, id);
        if (afterRefusals) {
            var sentence = dto.items().getFirst().sentence();
            Runnable remark = () -> botTester.callback("exreview:remark");
            for (int attempt = 0; attempt < 2; attempt++) {
                assertRemarkRefused(id, sentence, remark);
                assertUnpublishedExercises(original);
            }
            for (int attempt = 0; attempt < 2; attempt++) {
                saveOldChat(ChatState.AWAITING_EXERCISE_REMARK, type, id);
                assertRemarkRefused(id, sentence, () -> botTester.text("make it easier"));
                assertUnpublishedExercises(original);
                assertRemarkRefused(id, sentence, remark);
                assertUnpublishedExercises(original);
            }
        }
        botTester.callback("exreview:approve");
        var delivery = assertDelivery(dto);
        assertThat(exerciseRows()).isEqualTo(original);
        assertThat(delivery.studentPdf()).doesNotContain(adjacent.items().getFirst().sentence());
        assertThat(delivery.teacherPdf()).doesNotContain(adjacent.expectedAnswers().getFirst());
        assertThat(delivery.html()).contains("<input type=\"text\" name=\"answer0\">");
        assertThat(delivery.page().items()).hasSize(5);
        if (type == ExerciseType.SENTENCE_TRANSFORMATION) {
            assertThat(delivery.page().items()).allSatisfy(item -> assertThat(item.sentence()).doesNotContain("___"));
        }
        var answers = new LinkedHashMap<String, String>();
        for (int i = 0; i < dto.items().size(); i++) {
            answers.put("answer" + i, dto.items().get(i).correctAnswer());
        }
        answers.put("answer1", "wrong answer");
        var result = submitInteractiveExercise.submit(delivery.page().token(), answers);
        assertThat(result.result().itemResults()).containsExactly(true, false, true, true, true);
        assertThat(result.result().scorePercent()).isEqualTo(80);
        assertThat(result.result().passed()).isTrue();
        verifyNoInteractions(exerciseLlmClient, customTopicValidator);
        assertQuotaRemaining(LlmRateGroup.GENERATE, rateLimits.getGenerate());
    }

    @ParameterizedTest
    @EnumSource(value = ExerciseType.class, names = {"OPEN_CLOZE",
            "SENTENCE_TRANSFORMATION"})
    void missingOldDraftShouldNotBeReplaced(ExerciseType type) {
        legacyExercise(type);
        var original = exerciseRows();
        for (var state : List.of(ChatState.EXERCISE_REVIEW, ChatState.AWAITING_EXERCISE_REMARK)) {
            for (var id : java.util.Arrays.asList(null, ExerciseId.generate())) {
                saveOldChat(state, type, id);
                if (state == ChatState.EXERCISE_REVIEW) {
                    botTester.callback("exreview:remark");
                } else {
                    botTester.text("make it easier");
                }
                assertThat(botTester.lastMessage().text()).isEqualTo(Messages.EXERCISE_REMARK_UNAVAILABLE);
                assertThat(botTester.lastMessage().inlineButtons().stream().flatMap(List::stream).map(
                        BotButton::callbackData))
                        .contains("action:exercise");
                assertStudentOptionsWithoutExerciseContext();
                assertThat(exerciseRows()).isEqualTo(original);
            }
        }
        assertNoGeneration();
    }

    @ParameterizedTest
    @CsvSource({"OPEN_CLOZE,false",
            "SENTENCE_TRANSFORMATION,false",
            "MATCHING,false",
            "MULTIPLE_CHOICE,false",
            "FILL_IN_THE_BLANK,false",
            "FILL_IN_THE_BLANK,true"})
    void pdfFailureShouldNotUndoThePublishedCurrentId(ExerciseType type, boolean reviewMode) throws Exception {
        var topic = reviewMode ? ReviewTopic.INSTANCE : type == ExerciseType.MATCHING ? NoTopic.INSTANCE
                : new CatalogTopic("present-simple");
        var id = savedExercise(type, topic);
        var before = exerciseRows();
        saveOldChat(ChatState.EXERCISE_REVIEW, type, id);
        var chat = chatService.getOrCreate(CHAT_ID);
        var reply = new ApproveCbExerciseReviewTransition(publish, selectionSupport, findExercise,
                command -> {
                    throw new PdfRenderException("PDF down");
                }, optionsSupport)
                .transit(chat, Action.callback("exreview:approve", 1));
        assertThat(chat.getState()).isEqualTo(ChatState.STUDENT_OPTIONS);
        assertThat(chat.contextView()).containsEntry("selectedStudentId", studentId);
        var text = (ActionResult.TextWithInlineKeyboard) reply;
        assertThat(text.keyboard().stream().flatMap(List::stream).map(ActionResult.InlineButton::callbackData))
                .contains("action:exercise");
        assertThat(botTester.rows("interactive_exercise")).singleElement().satisfies(row -> assertThat(row)
                .containsEntry("exercise_id", id.value()));
        assertThat(exerciseRows()).isEqualTo(before);
        MockMvcBuilders.webAppContextSetup(webContext).build().perform(get("/exercises/{token}", tokenFromLink(text
                .text())))
                .andExpect(status().isOk()).andExpect(content().string(containsString("example " + id.value().toString()
                        .substring(0, 8))));
        verifyNoInteractions(exerciseLlmClient);
    }

    @ParameterizedTest
    @CsvSource({"fillintheblank,false,false",
            "multiplechoice,false,false",
            "fillintheblank,true,false",
            "multiplechoice,true,false",
            "fillintheblank,false,true",
            "multiplechoice,false,true",
            "fillintheblank,true,true",
            "multiplechoice,true,true"})
    void eitherTopicPathCanContinueWithoutWords(String format, boolean ownTopic, boolean thematicContext) {
        var type = llmType(format);
        var topic = ownTopic ? new CustomTopic("Reported Speech") : new CatalogTopic("present-simple");
        when(exerciseLlmClient.complete(any())).thenReturn(ExerciseLlmFixtures.completion(type, 5));
        if (!ownTopic) {
            setPlan("FREE");
        }
        openTypeMenu();
        botTester.callback("exercise:" + format);
        if (ownTopic) {
            when(customTopicValidator.validate("Reported Speech")).thenReturn(Optional.of(
                    new TopicValidationVerdict(true, "Reported Speech", null, null)));
            botTester.callback("topicself");
            botTester.text("Reported Speech");
            botTester.callback("topicconfirm:use");
        } else {
            botTester.callback("topicsearch");
            botTester.text("Present Simple");
            botTester.callback("topic:present-simple");
        }
        if (thematicContext) {
            botTester.text("Travel");
        } else {
            botTester.callback("topicskip");
        }
        var editsBefore = botTester.edits().size();
        botTester.callback("exdone");
        assertThat(botTester.edits()).hasSize(editsBefore + 1);
        assertThat(botTester.edits().getLast().text()).isEqualTo(Messages.WORD_SELECTION_EMPTY_WARNING);
        assertThat(botTester.count("exercise")).isZero();
        verifyNoInteractions(exerciseLlmClient);
        var messagesBefore = botTester.messages().size();
        var review = messageAfter(() -> botTester.callback("excont"));
        var dto = activeExercise();
        assertReviewItems(messagesBefore, dto.items());
        assertThat(dto.type()).isEqualTo(type);
        assertThat(dto.topic()).isEqualTo(topic);
        assertThat(dto.thematicTopic()).isEqualTo(thematicContext ? "Travel" : null);
        assertThat(botTester.count("exercise")).isEqualTo(1);
        assertThat(botTester.count("exercise_word_info")).isZero();
        assertThat(review.inlineButtons().stream().flatMap(List::stream).map(BotButton::callbackData))
                .contains("exreview:remark");
        verify(exerciseLlmClient).complete(any());
        assertQuotaRemaining(LlmRateGroup.GENERATE, rateLimits.getGenerate() - 1);
        assertQuotaRemaining(LlmRateGroup.VALIDATE, rateLimits.getValidate() - (ownTopic ? 1 : 0));
    }

    @ParameterizedTest
    @CsvSource({"fillintheblank",
            "multiplechoice"})
    void unavailableChoicesDoNotLeaveTopicSelection(String format) {
        setPlan("FREE");
        openTypeMenu();
        botTester.callback("exercise:" + format);
        for (var callback : List.of("topic:verb-to-be", "topic:missing-188", "topic:present-continuous", "topicself")) {
            assertNeutralFallback(callback, callback.equals("topicself") || callback.endsWith("continuous")
                    ? Messages.PREMIUM_REQUIRED : Messages.TOPIC_UNAVAILABLE);
        }
        assertNoGeneration();
        assertThat(botTester.count("exercise")).isZero();
    }

    @ParameterizedTest
    @EnumSource(value = ExerciseType.class, names = {"FILL_IN_THE_BLANK",
            "MULTIPLE_CHOICE"})
    void savedUnavailableTopicsRejectBothCreationAndRemarksBeforeQuota(ExerciseType type) {
        setPlan("FREE");
        for (var topic : List.of(new CatalogTopic("verb-to-be"), new CatalogTopic("missing-188"),
                new CatalogTopic("present-continuous"), new CustomTopic("Reported Speech"))) {
            var id = savedExercise(type, topic);
            for (var trigger : List.of("exdone", "excont", "remark")) {
                var remark = trigger.equals("remark");
                var original = exerciseRows();
                saveOldChat(remark ? ChatState.AWAITING_EXERCISE_REMARK : ChatState.AWAITING_EXERCISE_WORD_SELECTION,
                        type, remark ? id : null);
                var chat = chatService.getOrCreate(CHAT_ID);
                chat.put(EXERCISE_TOPIC, topic);
                chatService.save(chat);
                if (remark) {
                    botTester.text("change it");
                } else {
                    botTester.callback(trigger);
                }
                assertThat(botTester.lastMessage().text()).isEqualTo(topic instanceof CustomTopic
                        || topic.equals(new CatalogTopic("present-continuous")) ? Messages.PREMIUM_REQUIRED
                                : Messages.TOPIC_UNAVAILABLE);
                assertStudentOptionsWithoutExerciseContext();
                assertThat(exerciseRows()).isEqualTo(original);
            }
        }
        assertNoGeneration();
    }

    @ParameterizedTest
    @CsvSource({"fillintheblank,0,false",
            "fillintheblank,1,false",
            "fillintheblank,2,false",
            "multiplechoice,0,false",
            "multiplechoice,1,false",
            "multiplechoice,2,false",
            "fillintheblank,2,true",
            "multiplechoice,2,true",
            "srs,2,true"})
    void authorizedRevisionsShouldReplaceOnlyTheActiveIdAndPublishItsOwnMaterials(String format, int revisions,
            boolean approve) throws Exception {
        var type = llmType(format);
        var original = ExerciseLlmFixtures.json(type, isSrs(format) ? 2 : 5);
        var completions = List.of(original,
                original.replace("goes", "walks").replace("(go)", "(walk)").replace("to work", "to school"),
                original.replace("goes", "rides").replace("(go)", "(ride)").replace("to work", "to the park"));
        when(exerciseLlmClient.complete(any())).thenReturn(new LlmCompletion(completions.get(0)),
                new LlmCompletion(completions.get(1)), new LlmCompletion(completions.get(2)));
        var messagesBefore = botTester.messages().size();
        var studentOptions = startGeneration(format);
        var first = activeExercise();
        assertThat(first.type()).isEqualTo(type);
        assertThat(first.topic()).isEqualTo(isSrs(format) ? ReviewTopic.INSTANCE : new CatalogTopic("present-simple"));
        assertThat(first.thematicTopic()).isEqualTo(isSrs(format) ? null : "Travel");
        assertThat(exerciseRows().getLast()).containsExactly(Map.of("exercise_id", first.id().value(),
                "word_info_id", wordId().value()));
        assertItemsFromCompletion(first, completions.getFirst());
        assertReviewItems(messagesBefore, first.items());
        var versions = new ArrayList<>(List.of(first));
        var remarks = List.of("simpler please", "add detail");
        for (int i = 0; i < revisions; i++) {
            var before = exerciseRows();
            botTester.callback("exreview:remark");
            assertThat(botTester.chatState()).isEqualTo("AWAITING_EXERCISE_REMARK");
            assertThat(botTester.chatContextDecoded()).containsEntry("exerciseId", versions.getLast().id());
            assertUnpublishedExercises(before);
            messagesBefore = botTester.messages().size();
            botTester.text("  " + remarks.get(i) + "  ");
            var current = activeExercise();
            assertThat(versions).extracting(ExerciseDto::id).doesNotContain(current.id());
            assertThat(current.type()).isEqualTo(type);
            assertThat(current.topic()).isEqualTo(first.topic());
            assertThat(current.thematicTopic()).isEqualTo(first.thematicTopic());
            assertItemsFromCompletion(current, completions.get(i + 1));
            assertReviewItems(messagesBefore, current.items());
            var after = exerciseRows();
            assertThat(after.get(0)).hasSize(before.get(0).size() + 1).containsAll(before.get(0));
            var oldLinks = new ArrayList<>(before.get(1));
            oldLinks.add(Map.of("exercise_id", current.id().value(), "word_info_id", wordId().value()));
            assertThat(after.get(1)).containsExactlyInAnyOrderElementsOf(oldLinks);
            assertThat(versions).allSatisfy(version -> assertThat(findExercise.findById(version.id())).contains(
                    version));
            assertThat(botTester.count("interactive_exercise")).isZero();
            assertThat(botTester.documents()).isEmpty();
            versions.add(current);
        }
        var requests = ArgumentCaptor.forClass(LlmRequest.class);
        verify(exerciseLlmClient, org.mockito.Mockito.times(1 + revisions)).complete(requests.capture());
        for (int i = 0; i < revisions; i++) {
            var prompt = requests.getAllValues().get(i + 1).userPrompt();
            assertThat(prompt).contains("feedback (apply to the new version): " + remarks.get(i) + "\n",
                    "  - apple (NOUN): яблоко");
            if (!isSrs(format)) {
                assertThat(prompt).contains("Grammar topic: Present Simple", "General topic: Travel");
            }
        }
        if (approve) {
            var before = exerciseRows();
            var publication = messageAfter(() -> botTester.callback("exreview:approve"));
            assertThat(publication.inlineButtons()).isEqualTo(studentOptions);
            assertDelivery(versions.getLast());
            for (var stale : List.of("exreview:approve", "exreview:remark")) {
                assertNeutralFallback(stale, Messages.BUTTON_NOT_ACTIVE);
                assertThat(botTester.count("interactive_exercise")).isEqualTo(1);
                assertThat(botTester.documents()).hasSize(2);
                assertThat(exerciseRows()).isEqualTo(before);
            }
            org.mockito.Mockito.verifyNoMoreInteractions(exerciseLlmClient);
        }
        // tryAcquire consumes quota: measure only at the end of each isolated prefix.
        assertQuotaRemaining(LlmRateGroup.GENERATE, rateLimits.getGenerate() - 1 - revisions);
    }

    @ParameterizedTest
    @CsvSource({"fillintheblank",
            "srs"})
    void gapFillMaterialsKeepWrittenLemmaAndTheFunctionWordException(String format) throws Exception {
        when(exerciseLlmClient.complete(any())).thenReturn(ExerciseLlmFixtures.completion(
                ExerciseType.FILL_IN_THE_BLANK,
                format.equals("srs") ? 2 : 5));
        startGeneration(format);
        var current = activeExercise();
        assertThat(current.type()).isEqualTo(ExerciseType.FILL_IN_THE_BLANK);
        assertThat(current.items()).allSatisfy(item -> assertThat(item.options()).isEmpty());
        assertThat(current.expectedAnswers()).startsWith("goes", "Does");
        botTester.callback("exreview:approve");
        var delivery = assertDelivery(current);
        assertThat(delivery.html()).contains("She <input type=\"text\" name=\"answer0\"> (go) to work every day.",
                "<input type=\"text\" name=\"answer1\"> your brother like pizza?").doesNotContain("type=\"radio\"",
                        "goes", "Does");
        assertThat(delivery.studentPdf()).contains("She ___ (go) to work every day.",
                "___ your brother like pizza?").doesNotContain("goes", "Does");
        verify(exerciseLlmClient).complete(any());
    }

    @ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(ints = {0,
            1,
            2,
            3})
    void multipleChoiceShouldOnlyScoreTheKeyAcrossAllPositions(int position) throws Exception {
        when(exerciseLlmClient.complete(any())).thenReturn(ExerciseLlmFixtures.completion(ExerciseType.MULTIPLE_CHOICE,
                5));
        startGeneration("multiplechoice");
        var current = activeExercise();
        botTester.callback("exreview:approve");
        var delivery = assertDelivery(current);
        var form = org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/exercises/{token}/submit",
                delivery.page().token());
        var expected = new java.util.ArrayList<Boolean>();
        for (int i = 0; i < current.items().size(); i++) {
            var item = current.items().get(i);
            assertThat(item.options()).hasSize(4).doesNotHaveDuplicates().contains(item.correctAnswer());
            var option = item.options().get(position);
            form.param("answer" + i, option);
            expected.add(option.equals(item.correctAnswer()));
            var field = "name=\"answer" + i + "\" value=\"";
            var actualOptions = java.util.regex.Pattern.compile(java.util.regex.Pattern.quote(field) + "([^\"]+)\"")
                    .matcher(delivery.html()).results().map(match -> match.group(1)).toList();
            assertThat(actualOptions).containsExactlyElementsOf(item.options());
        }
        var labels = List.of("A)", "B)", "C)", "D)");
        var expectedPdfItems = IntStream.range(0, current.items().size()).mapToObj(index -> {
            var item = current.items().get(index);
            var labelled = IntStream.range(0, labels.size())
                    .mapToObj(option -> labels.get(option) + " " + item.options().get(option)).toList();
            return (index + 1) + " " + item.sentence() + " " + String.join(" ", labelled);
        }).toList();
        var pdf = delivery.studentPdf().replaceAll("English practice · \\d+", "");
        assertThat(pdf).containsSubsequence("YOUR PRACTICE", "Before you finish:").doesNotContain("Correct answers");
        var practice = pdf.substring(pdf.indexOf("YOUR PRACTICE") + "YOUR PRACTICE".length(),
                pdf.indexOf("Before you finish:"));
        assertThat(practice.strip().replaceAll("\\s+", " ")).isEqualTo(String.join(" ", expectedPdfItems));
        assertThat(delivery.html()).doesNotContain("checked=", "Correct answers");
        var resultHtml = MockMvcBuilders.webAppContextSetup(webContext).build().perform(form)
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        var score = 100 * expected.stream().filter(Boolean::booleanValue).count() / expected.size();
        assertThat(resultHtml).contains(score + "%");
        var verdicts = java.util.regex.Pattern.compile("✅ Верно|❌ Неверно").matcher(resultHtml).results()
                .map(match -> match.group().startsWith("✅")).toList();
        assertThat(verdicts).isEqualTo(expected);
        assertThat(botTester.count("exercise")).isEqualTo(1);
        verify(exerciseLlmClient).complete(any());
    }

    @ParameterizedTest
    @org.junit.jupiter.params.provider.MethodSource("retryCases")
    void retriesSpendTheSingleRemainingGenerateAndSaveOnlyValidatedContent(String format, boolean remark,
            boolean malformed) {
        var type = llmType(format);
        var count = isSrs(format) ? 2 : 5;
        var original = ExerciseLlmFixtures.json(type, count);
        var good = original.replace("to work", "to the park").replace("goes", "walks").replace("(go)", "(walk)");
        var rejectedMarker = "Yesterday, ";
        var bad = malformed ? "not JSON" : invalidCompletion(type, original)
                .replace("\"sentence\":\"", "\"sentence\":\"" + rejectedMarker);
        var before = remark ? prepareRemark(format) : null;
        var oldRows = exerciseRows();
        fillGenerateQuota(1);
        when(exerciseLlmClient.complete(any())).thenReturn(new LlmCompletion(bad), new LlmCompletion(good));
        var messagesBefore = botTester.messages().size();
        if (remark) {
            botTester.text("try again");
        } else {
            startGeneration(format);
        }
        var current = activeExercise();
        assertThat(current.type()).isEqualTo(type);
        assertThat(current.items()).hasSize(count);
        assertItemsFromCompletion(current, good);
        assertReviewItems(messagesBefore, current.items());
        assertThat(recentMessages(messagesBefore)).doesNotContain(rejectedMarker);
        assertThat(exerciseRows().getFirst()).hasSize(oldRows.getFirst().size() + 1).containsAll(oldRows.getFirst())
                .allSatisfy(row -> assertThat(row.toString()).doesNotContain(rejectedMarker));
        assertThat(exerciseRows().getLast()).containsAll(oldRows.getLast());
        if (remark) {
            assertThat(current.id()).isNotEqualTo(before.id());
            assertThat(findExercise.findById(before.id())).contains(before);
        }
        assertThat(botTester.count("exercise")).isEqualTo(remark ? 2 : 1);
        assertThat(botTester.count("interactive_exercise")).isZero();
        verify(exerciseLlmClient, org.mockito.Mockito.times(2)).complete(any());
        assertQuotaRemaining(LlmRateGroup.GENERATE, 0);
    }

    static java.util.stream.Stream<org.junit.jupiter.params.provider.Arguments> retryCases() {
        return java.util.stream.Stream.of("fillintheblank", "multiplechoice", "srs").flatMap(
                format -> java.util.stream.Stream.of(false, true).flatMap(remark -> java.util.stream.Stream.of(false,
                        true)
                        .map(malformed -> org.junit.jupiter.params.provider.Arguments.of(format, remark, malformed))));
    }

    @ParameterizedTest
    @org.junit.jupiter.params.provider.MethodSource("firstFailureCases")
    void firstGenerationFailureShouldLeaveOnlyStudentOptions(String format, String failure) {
        var type = llmType(format);
        var count = isSrs(format) ? 2 : 5;
        var schedule = jdbcTemplate.queryForList("SELECT * FROM word_info ORDER BY id");
        var events = jdbcTemplate.queryForList("SELECT * FROM word_info_status_event ORDER BY id");
        var calls = switch (failure) {
            case "quota" -> {
                fillGenerateQuota(0);
                yield 0;
            }
            case "transport" -> {
                when(exerciseLlmClient.complete(any())).thenThrow(new ExerciseGenerationException(
                        "test transport failure"));
                yield 1;
            }
            default -> {
                var good = ExerciseLlmFixtures.json(type, count);
                var bad = type == ExerciseType.MULTIPLE_CHOICE ? good.replace("\"goes\",\"going\"",
                        "\"runs\",\"going\"")
                        : invalidCompletion(type, good);
                assertThat(bad).isNotEqualTo(good);
                when(exerciseLlmClient.complete(any())).thenReturn(new LlmCompletion(bad));
                yield 2;
            }
        };
        startGeneration(format);
        assertThat(botTester.lastMessage().text()).isEqualTo(calls == 0 ? Messages.LLM_RATE_LIMIT_EXCEEDED
                : exerciseGenerationProperties.getErrorMessage());
        assertStudentOptionsWithoutExerciseContext();
        assertThat(botTester.count("exercise")).isZero();
        assertThat(botTester.count("interactive_exercise")).isZero();
        assertThat(botTester.documents()).isEmpty();
        assertThat(jdbcTemplate.queryForList("SELECT * FROM word_info ORDER BY id")).isEqualTo(schedule);
        assertThat(jdbcTemplate.queryForList("SELECT * FROM word_info_status_event ORDER BY id")).isEqualTo(events);
        verify(exerciseLlmClient, org.mockito.Mockito.times(calls)).complete(any());
        assertQuotaRemaining(LlmRateGroup.GENERATE, calls == 0 ? 0 : rateLimits.getGenerate() - 1);
    }

    static java.util.stream.Stream<org.junit.jupiter.params.provider.Arguments> firstFailureCases() {
        return java.util.stream.Stream.of("fillintheblank", "multiplechoice", "srs").flatMap(
                format -> java.util.stream.Stream.of("quota", "transport", "invalid")
                        .map(reason -> org.junit.jupiter.params.provider.Arguments.of(format, reason)));
    }

    @ParameterizedTest
    @CsvSource({"fillintheblank,false",
            "multiplechoice,false",
            "srs,false",
            "fillintheblank,true",
            "multiplechoice,true",
            "srs,true"})
    void failedRemarkShouldStillApproveTheSameSavedVersion(String format, boolean quota) throws Exception {
        var current = prepareRemark(format);
        var before = exerciseRows();
        var schedule = jdbcTemplate.queryForList("SELECT * FROM word_info ORDER BY id");
        if (quota) {
            fillGenerateQuota(0);
        } else {
            when(exerciseLlmClient.complete(any())).thenThrow(new ExerciseGenerationException(
                    "test transport failure"));
        }
        botTester.text("make it easier");
        assertThat(activeExercise()).isEqualTo(current);
        assertThat(botTester.lastMessage().text()).startsWith(quota ? Messages.LLM_RATE_LIMIT_EXCEEDED
                : exerciseGenerationProperties.getErrorMessage()).contains(current.items().getFirst().correctAnswer());
        assertThat(botTester.count("interactive_exercise")).isZero();
        assertThat(botTester.documents()).isEmpty();
        botTester.callback("exreview:approve");
        assertDelivery(current);
        assertThat(exerciseRows()).isEqualTo(before);
        assertThat(jdbcTemplate.queryForList("SELECT * FROM word_info ORDER BY id")).isEqualTo(schedule);
        verify(exerciseLlmClient, org.mockito.Mockito.times(quota ? 0 : 1)).complete(any());
        assertQuotaRemaining(LlmRateGroup.GENERATE, quota ? 0 : rateLimits.getGenerate() - 2);
    }

    private ExerciseDto prepareRemark(String format) {
        when(exerciseLlmClient.complete(any())).thenReturn(ExerciseLlmFixtures.completion(llmType(format), isSrs(format)
                ? 2 : 5));
        startGeneration(format);
        var current = activeExercise();
        botTester.callback("exreview:remark");
        assertThat(botTester.chatState()).isEqualTo("AWAITING_EXERCISE_REMARK");
        org.mockito.Mockito.reset(exerciseLlmClient);
        return current;
    }

    private String invalidCompletion(ExerciseType type, String good) {
        var bad = type == ExerciseType.MULTIPLE_CHOICE ? good.replace(",\"gone\"", "") : good.replace("(go)", "()");
        assertThat(bad).isNotEqualTo(good);
        return bad;
    }

    private void fillGenerateQuota(int remaining) {
        var alreadyUsed = botTester.count("exercise");
        var teacherId = findTeacher.findByTelegramChatId(CHAT_ID).orElseThrow();
        for (int i = alreadyUsed; i < rateLimits.getGenerate() - remaining; i++) {
            assertThat(llmRateLimiter.tryAcquire(LlmRateGroup.GENERATE, teacherId)).isTrue();
        }
    }

    @ParameterizedTest
    @CsvSource({"4,0",
            "6,0",
            "6,2"})
    void matchingUsesAllAndOnlyUnambiguousFirstTranslations(int pairs, int colliding) {
        setPlan("FREE");
        for (int i = 1; i < pairs; i++) {
            addWordToDictionary.execute(new AddWordCommand(dictionaryId(), MATCHING_ORDER.get(i),
                    List.of(MATCHING_WORDS.get(MATCHING_ORDER.get(i)), "другой перевод"), PartOfSpeech.NOUN));
        }
        for (int i = 0; i < colliding; i++) {
            addWordToDictionary.execute(new AddWordCommand(dictionaryId(), List.of("star", "moon").get(i),
                    List.of("совпадение"), PartOfSpeech.NOUN));
        }
        openTypeMenu();
        botTester.callback("exercise:matching");
        assertThat(botTester.chatState()).isEqualTo("AWAITING_EXERCISE_WORD_SELECTION");
        assertThat(botTester.chatContextDecoded()).containsEntry("exerciseTopic", NoTopic.INSTANCE)
                .doesNotContainKey("exerciseThematicTopic");
        for (var row : botTester.rows("word_info")) {
            botTester.callback("exword:" + row.get("id"));
        }
        if (pairs == 4) {
            var context = botTester.chatContextDecoded();
            botTester.callback("excont");
            assertThat(botTester.edits().getLast().text()).contains(Messages.MATCHING_WORDS_REQUIRED);
            assertThat(botTester.chatContextDecoded()).isEqualTo(context);
            assertThat(botTester.count("exercise")).isZero();
        }
        botTester.callback("exdone");
        var current = activeExercise();
        assertThat(current.type()).isEqualTo(ExerciseType.MATCHING);
        assertThat(current.topic()).isEqualTo(NoTopic.INSTANCE);
        assertThat(current.thematicTopic()).isNull();
        assertThat(current.items()).hasSize(pairs);
        var expectedPairs = new LinkedHashMap<String, String>();
        MATCHING_ORDER.subList(0, pairs).forEach(word -> expectedPairs.put(word, MATCHING_WORDS.get(word)));
        assertThat(current.items()).extracting(ExerciseItem::sentence, ExerciseItem::correctAnswer)
                .containsExactlyInAnyOrderElementsOf(expectedPairs.entrySet().stream()
                        .map(pair -> org.assertj.core.groups.Tuple.tuple(pair.getKey(), pair.getValue())).toList());
        var pool = current.items().getFirst().options();
        assertThat(pool).hasSize(pairs).doesNotHaveDuplicates().containsExactlyInAnyOrderElementsOf(
                expectedPairs.values());
        for (int i = 0; i < pairs; i++) {
            var item = current.items().get(i);
            assertThat(item.options()).isEqualTo(pool);
            assertThat(item.correctAnswer()).isEqualTo(MATCHING_WORDS.get(item.sentence())).isNotEqualTo(pool.get(i));
        }
        assertThat(botTester.lastMessage().text()).doesNotContain("Замечание");
        assertThat(botTester.lastMessage().inlineButtons().stream().flatMap(List::stream).map(BotButton::callbackData))
                .doesNotContain("exreview:remark");
        assertThat(botTester.count("exercise")).isEqualTo(1);
        assertNoGeneration();
    }

    @ParameterizedTest
    @CsvSource({"1,1",
            "2,2",
            "3,3",
            "4,2",
            "4,0"})
    void matchingShortfallPreservesSelectionAndDoesNotOfferContinuation(int words, int remaining) {
        if (words == 4) {
            jdbcTemplate.update(
                    "UPDATE word_info_translation SET translation = 'совпадение первое' WHERE word_info_id = ?",
                    wordId().value());
        }
        for (int i = 1; i < words; i++) {
            var translation = words == 4 && i == 1 ? "совпадение первое"
                    : words == 4 && remaining == 0 ? "совпадение второе" : MATCHING_WORDS.get(MATCHING_ORDER.get(i));
            addWordToDictionary.execute(new AddWordCommand(dictionaryId(), MATCHING_ORDER.get(i), List.of(translation),
                    PartOfSpeech.NOUN));
        }
        openTypeMenu();
        botTester.callback("exercise:matching");
        botTester.callback("exfilter:all");
        var ids = botTester.rows("word_info").stream().map(row -> row.get("id").toString()).toList();
        ids.forEach(id -> botTester.callback("exword:" + id));
        var before = botTester.chatContextDecoded();
        botTester.callback("exdone");
        assertThat(botTester.chatState()).isEqualTo("AWAITING_EXERCISE_WORD_SELECTION");
        assertThat(botTester.chatContextDecoded()).isEqualTo(before);
        var edit = botTester.edits().getLast();
        assertThat(edit.text()).contains(Messages.MATCHING_NOT_ENOUGH_PAIRS.formatted(remaining, 4));
        var buttons = edit.buttons().stream().flatMap(List::stream).toList();
        assertThat(buttons).extracting(BotButton::callbackData).doesNotContain("excont");
        assertThat(buttons.stream().filter(button -> button.callbackData().startsWith("exword:")))
                .hasSize(words).allSatisfy(button -> assertThat(button.label()).startsWith("✓"));
        botTester.callback("exword:" + ids.getFirst());
        assertThat((Set<?>) botTester.chatContextDecoded().get("wordSelection")).hasSize(words - 1);
        assertThat(botTester.count("exercise")).isZero();
        assertNoGeneration();
    }

    private boolean isSrs(String format) {
        return format.startsWith("srs");
    }

    private ExerciseType llmType(String format) {
        return format.equals("multiplechoice") ? ExerciseType.MULTIPLE_CHOICE : ExerciseType.FILL_IN_THE_BLANK;
    }

    private List<List<BotButton>> startGeneration(String format) {
        if (isSrs(format)) {
            setPlan("FREE");
            var studentOptions = openStudentOptions();
            botTester.callback("review:open");
            botTester.callback("review:now");
            return studentOptions;
        }
        var studentOptions = openTypeMenu();
        botTester.callback("exercise:" + format);
        botTester.callback("topic:present-simple");
        botTester.text("Travel");
        botTester.callback("exword:" + wordInfoId);
        botTester.callback("exdone");
        return studentOptions;
    }

    private ExerciseDto activeExercise() {
        assertThat(botTester.chatState()).isEqualTo("EXERCISE_REVIEW");
        var id = (ExerciseId) botTester.chatContextDecoded().get("exerciseId");
        return findExercise.findById(id).orElseThrow();
    }

    private void assertItemsFromCompletion(ExerciseDto exercise, String completion) {
        var items = JsonMapper.builder().build().readTree(completion).get("items");
        assertThat(exercise.items()).hasSize(items.size());
        for (int i = 0; i < items.size(); i++) {
            var source = items.get(i);
            var saved = exercise.items().get(i);
            assertThat(saved.sentence()).isEqualTo(source.get("sentence").stringValue());
            assertThat(saved.correctAnswer()).isEqualTo(source.get("answer").stringValue());
            var expectedOptions = new ArrayList<String>();
            if (source.has("options")) {
                source.get("options").forEach(option -> expectedOptions.add(option.stringValue()));
            }
            assertThat(saved.options()).containsExactlyInAnyOrderElementsOf(expectedOptions);
        }
        assertThat(exercise.expectedAnswers()).containsExactlyElementsOf(
                exercise.items().stream().map(ExerciseItem::correctAnswer).toList());
    }

    private void assertReviewItems(int messagesBefore, List<ExerciseItem> items) {
        var text = recentMessages(messagesBefore);
        assertThat(text).contains(Messages.EXERCISE_REVIEW_HEADER);
        var itemLines = text.substring(text.indexOf(Messages.EXERCISE_REVIEW_HEADER)).lines().map(String::strip)
                .filter(line -> line.matches("\\d+\\. .+") || line.startsWith("Варианты:")
                        || line.startsWith("✅ Ответ:"))
                .toList();
        var expectedLines = new ArrayList<String>();
        for (int i = 0; i < items.size(); i++) {
            var item = items.get(i);
            expectedLines.add((i + 1) + ". " + item.sentence());
            if (!item.options().isEmpty()) {
                expectedLines.add("Варианты: " + String.join(", ", item.options()));
            }
            expectedLines.add("✅ Ответ: " + item.correctAnswer());
        }
        assertThat(itemLines).containsExactlyElementsOf(expectedLines);
    }

    private String recentMessages(int messagesBefore) {
        var messages = botTester.messages();
        assertThat(messages).hasSizeGreaterThan(messagesBefore);
        return String.join("\n", messages.subList(messagesBefore, messages.size()).stream()
                .map(BotCall.SentMessage::text).filter(java.util.Objects::nonNull).toList());
    }

    private record Delivery(ExerciseSolvePageModel page, String html, String studentPdf, String teacherPdf) {
    }

    private Delivery assertDelivery(ExerciseDto current) throws Exception {
        assertStudentOptionsWithoutExerciseContext();
        assertThat(botTester.documents()).hasSize(2);
        var studentPdf = pdfText(botTester.documents().getFirst());
        var teacherPdf = pdfText(botTester.documents().getLast());
        assertThat(studentPdf).contains(current.type().label(), current.type().studentDirections());
        assertThat(teacherPdf).contains("Correct answers");
        for (int i = 0; i < current.items().size(); i++) {
            assertThat(studentPdf).contains(current.items().get(i).sentence());
            var key = current.items().get(i).correctAnswer();
            assertThat(teacherPdf).contains((i + 1) + " " + key);
            if (current.items().get(i).options().isEmpty() && !current.items().get(i).sentence().contains(key)) {
                assertThat(studentPdf).doesNotContain(key);
            }
        }
        assertThat(botTester.rows("interactive_exercise")).singleElement().satisfies(row -> assertThat(row)
                .containsEntry("exercise_id", current.id().value()));
        var token = tokenFromLink(botTester.lastMessage().text());
        var result = MockMvcBuilders.webAppContextSetup(webContext).build().perform(get("/exercises/{token}", token))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        var page = openInteractiveExercise.open(token).orElseThrow();
        assertThat(page.items().stream().map(item -> item.sentence())).containsExactlyElementsOf(
                current.items().stream().map(ExerciseItem::sentence).toList());
        var renderedItems = Pattern.compile("<div class=\"sentence\">([^\\r\\n]*?)</div>").matcher(result).results()
                .map(match -> HtmlUtils.htmlUnescape(match.group(1))).toList();
        var expectedItems = IntStream.range(0, current.items().size()).mapToObj(index -> {
            var item = current.items().get(index);
            var sentence = item.sentence();
            if (!item.options().isEmpty()) {
                return sentence;
            }
            var input = "<input type=\"text\" name=\"answer" + index + "\">";
            return sentence.contains("___") ? sentence.replace("___", input) : sentence + " " + input;
        }).toList();
        assertThat(renderedItems).containsExactlyElementsOf(expectedItems);
        for (int i = 0; i < current.items().size(); i++) {
            var radioOptions = Pattern.compile("name=\"answer" + i
                    + "\" value=\"([^\"]*)\"[^>]*>\\s*<span>([^<]*)</span>")
                    .matcher(result).results().toList();
            var options = current.items().get(i).options();
            assertThat(radioOptions).extracting(match -> HtmlUtils.htmlUnescape(match.group(1)))
                    .containsExactlyElementsOf(options);
            assertThat(radioOptions).extracting(match -> HtmlUtils.htmlUnescape(match.group(2)))
                    .containsExactlyElementsOf(options);
        }
        assertThat(result).doesNotContain("checked=", "Correct answers");
        return new Delivery(page, result, studentPdf, teacherPdf);
    }

    private void assertStudentOptionsWithoutExerciseContext() {
        assertThat(botTester.chatState()).isEqualTo("STUDENT_OPTIONS");
        assertThat(botTester.chatContextDecoded()).containsEntry("selectedStudentId", studentId)
                .doesNotContainKeys("exerciseId", "exerciseType", "exerciseTopic", "wordSelection");
    }

    private void setPlan(String plan) {
        jdbcTemplate.update("UPDATE teacher SET subscription_plan = ? WHERE id = ?", plan,
                findTeacher.findByTelegramChatId(CHAT_ID).orElseThrow().value());
    }

    private List<List<BotButton>> openStudentOptions() {
        botTester.command("/list");
        var before = botTester.edits().size();
        botTester.callback("student:" + studentId);
        assertThat(botTester.edits()).hasSize(before + 1);
        var menu = botTester.edits().getLast();
        assertThat(menu.buttons()).isNotEmpty();
        return menu.buttons();
    }

    private List<List<BotButton>> openTypeMenu() {
        var studentOptions = openStudentOptions();
        botTester.callback("action:exercise");
        assertThat(botTester.chatState()).isEqualTo("AWAITING_EXERCISE_TYPE");
        return studentOptions;
    }

    private void assertNeutralFallback(String data, String expected) {
        var context = botTester.chatContextDecoded();
        var state = botTester.chatState();
        var response = messageAfter(() -> botTester.callback(data));
        assertThat(response.text()).isEqualTo(expected);
        assertThat(botTester.chatContextDecoded()).isEqualTo(context);
        assertThat(botTester.chatState()).isEqualTo(state);
    }

    private BotCall.SentMessage messageAfter(Runnable action) {
        var before = botTester.messages().size();
        action.run();
        assertThat(botTester.messages()).size().isGreaterThan(before);
        return botTester.lastMessage();
    }

    private void continueSetup(ChatState state, String input) {
        if (state == ChatState.AWAITING_CUSTOM_TOPIC) {
            botTester.text(input);
        } else {
            botTester.callback(input);
        }
    }

    private void assertRemarkRefused(ExerciseId id, String sentence, Runnable action) {
        var refusal = messageAfter(action);
        assertThat(botTester.chatState()).isEqualTo("EXERCISE_REVIEW");
        assertThat(botTester.chatContextDecoded()).containsEntry("exerciseId", id)
                .containsEntry("selectedStudentId", studentId).containsEntry("wordSelection", Set.of(wordInfoId));
        assertThat(refusal.text()).contains(Messages.EXERCISE_REMARK_UNAVAILABLE, sentence);
        assertThat(refusal.inlineButtons().stream().flatMap(List::stream).map(BotButton::callbackData))
                .contains("exreview:approve").doesNotContain("exreview:remark");
    }

    private void saveOldChat(ChatState state, ExerciseType type, ExerciseId id) {
        var chat = chatService.getOrCreate(CHAT_ID);
        chat.updateState(state);
        chat.put(SELECTED_STUDENT_ID, studentId);
        chat.put(SELECTED_STUDENT_NAME, "Иван");
        chat.put(EXERCISE_TYPE, type);
        chat.put(EXERCISE_TOPIC, new CatalogTopic("present-simple"));
        chat.put(TOPIC_CANONICAL_NAME, "Reported Speech");
        chat.put(WORD_FILTER, "ALL");
        chat.putStringSet(WORD_SELECTION, Set.of(wordInfoId));
        if (id == null) {
            chat.remove(EXERCISE_ID);
        } else {
            chat.put(EXERCISE_ID, id);
        }
        chatService.save(chat);
    }

    private ExerciseId legacyExercise(ExerciseType type) {
        return savedExercise(type, type == ExerciseType.OPEN_CLOZE ? new CustomTopic("Reported Speech")
                : new CatalogTopic("present-simple"));
    }

    private ExerciseId savedExercise(ExerciseType type, ExerciseTopic topic) {
        return savedExercise(type, topic, wordId());
    }

    private ExerciseId savedExercise(ExerciseType type, ExerciseTopic topic, WordInfoId word) {
        var id = ExerciseId.generate();
        var marker = id.value().toString().substring(0, 8);
        var exercise = Exercise.create(id, type, topic, null, Set.of(word));
        var prefix = type == ExerciseType.SENTENCE_TRANSFORMATION ? "Rewrite this: I like" : "I ___";
        var items = java.util.stream.IntStream.rangeClosed(1, 5)
                .mapToObj(index -> new ExerciseItem(prefix + " example " + marker + " " + index + ".",
                        List.of(), "key " + marker + " " + index)).toList();
        exercise.setContent(String.join("\n", items.stream().map(ExerciseItem::sentence).toList()));
        exercise.setExpectedAnswers(items.stream().map(ExerciseItem::correctAnswer).toList());
        exercise.setItems(items);
        exerciseRepository.save(exercise);
        return id;
    }

    private List<List<Map<String, Object>>> exerciseRows() {
        return List.of(jdbcTemplate.queryForList("SELECT * FROM exercise ORDER BY id"),
                jdbcTemplate.queryForList("SELECT * FROM exercise_word_info ORDER BY exercise_id, word_info_id"));
    }

    private void assertUnpublishedExercises(List<List<Map<String, Object>>> original) {
        assertThat(exerciseRows()).isEqualTo(original);
        assertThat(botTester.count("interactive_exercise")).isZero();
        assertThat(botTester.documents()).isEmpty();
    }

    private void assertNoGeneration() {
        assertThat(botTester.count("interactive_exercise")).isZero();
        assertThat(botTester.documents()).isEmpty();
        verifyNoInteractions(exerciseLlmClient, customTopicValidator);
        assertQuotaRemaining(LlmRateGroup.GENERATE, rateLimits.getGenerate());
        assertQuotaRemaining(LlmRateGroup.VALIDATE, rateLimits.getValidate());
    }

    private void assertQuotaRemaining(LlmRateGroup group, int expected) {
        var teacherId = findTeacher.findByTelegramChatId(CHAT_ID).orElseThrow();
        var remaining = 0;
        while (llmRateLimiter.tryAcquire(group, teacherId)) {
            remaining++;
        }
        assertThat(remaining).isEqualTo(expected);
    }

    private DictionaryId dictionaryId() {
        return studentQuery.getDictionaryId(new StudentId(UUID.fromString(studentId))).orElseThrow();
    }

    private WordInfoId wordId() {
        return new WordInfoId(UUID.fromString(wordInfoId));
    }

    private static String pdfText(BotCall.SentDocument document) throws Exception {
        try (var pdf = PDDocument.load(document.content())) {
            return new PDFTextStripper().getText(pdf).replaceAll("\\s+", " ");
        }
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
