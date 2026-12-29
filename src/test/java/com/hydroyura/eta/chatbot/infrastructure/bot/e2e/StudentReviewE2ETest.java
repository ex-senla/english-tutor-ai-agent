package com.hydroyura.eta.chatbot.infrastructure.bot.e2e;

import com.hydroyura.eta.exercise.api.exercise.ExerciseId;
import com.hydroyura.eta.exercise.api.exercise.FindExercise;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import com.hydroyura.eta.chatbot.application.ratelimit.LlmRateGroup;
import com.hydroyura.eta.chatbot.application.ratelimit.LlmRateLimitProperties;
import com.hydroyura.eta.chatbot.application.ratelimit.LlmRateLimiter;
import com.hydroyura.eta.chatbot.view.Buttons;
import com.hydroyura.eta.chatbot.view.Messages;
import com.hydroyura.eta.dictionary.api.dictionary.AddWordCommand;
import com.hydroyura.eta.dictionary.api.dictionary.AddWordToDictionary;
import com.hydroyura.eta.dictionary.api.dictionary.DictionaryId;
import com.hydroyura.eta.dictionary.api.word.PartOfSpeech;
import com.hydroyura.eta.exercise.ExerciseLlmFixtures;
import com.hydroyura.eta.exercise.api.exercise.ExerciseGenerationException;
import com.hydroyura.eta.exercise.api.exercise.ExerciseType;
import com.hydroyura.eta.exercise.api.exercise.ReviewTopic;
import com.hydroyura.eta.exercise.application.usecase.OpenInteractiveExercise;
import com.hydroyura.eta.exercise.application.usecase.SubmitInteractiveExercise;
import com.hydroyura.eta.exercise.application.port.LlmCompletion;
import com.hydroyura.eta.exercise.application.port.LlmRequest;
import com.hydroyura.eta.student.api.student.CefrLevel;
import com.hydroyura.eta.student.api.student.StudentId;
import com.hydroyura.eta.student.api.student.StudentQuery;
import com.hydroyura.eta.teacher.api.teacher.CreateStudentWithDictionary;
import com.hydroyura.eta.teacher.api.teacher.CreateStudentWithDictionaryCommand;
import com.hydroyura.eta.teacher.api.teacher.FindTeacher;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.MatchResult;
import java.util.regex.Pattern;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Bot-E2E экрана «к повторению сегодня» и режима «Повторение» (issue #102, test-plan §3.9, E2E-1…7,
 * RVW-8): кнопка меню со счётчиком N, пустой экран/список/пагинация, «🎯 Повторить сейчас» без
 * темы и без тарифа (FREE), «✅ Одобрить» с PDF и ссылкой, «📝 Замечание» с эффективным числом
 * пунктов, устаревший экран, лимит GENERATE, сбой LLM и обновление дат после ответа ученика.
 */
class StudentReviewE2ETest extends BotE2eTestBase {

    private static final String АННА = "Анна";

    private static final String УЧИТЕЛЬ = "Иван";

    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("dd.MM.yyyy");

    @Autowired
    private CreateStudentWithDictionary createStudentWithDictionary;

    @Autowired
    private AddWordToDictionary addWordToDictionary;

    @Autowired
    private FindTeacher findTeacher;

    @Autowired
    private StudentQuery studentQuery;

    @Autowired
    private LlmRateLimiter llmRateLimiter;

    @Autowired
    private LlmRateLimitProperties llmRateLimitProperties;

    @Autowired
    private SubmitInteractiveExercise submitInteractiveExercise;

    @Autowired
    private OpenInteractiveExercise openInteractiveExercise;

    @Autowired
    @Qualifier("dictionaryClock")
    private Clock dictionaryClock;

    @Autowired
    private FindExercise findExercise;

    @Autowired
    private WebApplicationContext webContext;

    @Test
    void fullReviewFlowShouldGenerateApproveAndUpdateScheduleFromFreeTeacher() {
        var fixture = registerTeacherAndStudent();
        addWord(fixture.dictionaryId(), "travel", List.of("путешествовать"), PartOfSpeech.VERB);
        when(exerciseLlmClient.complete(any(LlmRequest.class)))
                .thenReturn(new LlmCompletion(twoTravelItems()));

        openStudentMenu(fixture.studentId());
        var menu = lastScreen();
        assertThat(labels(menu.buttons())).contains("🔔 К повторению сегодня (1)");
        assertThat(callbacks(menu.buttons())).contains("review:open");
        var menuMessageId = botTester.liveInlineMenuId();
        assertThat(menuMessageId).isNotNull();

        botTester.reset();
        botTester.callback("review:open");
        assertThat(botTester.chatState()).isEqualTo("STUDENT_REVIEW");
        assertThat(botTester.deletes()).isEmpty();
        assertThat(botTester.liveInlineMenuIds()).containsExactly(menuMessageId);
        var list = lastEdit();
        assertThat(list.messageId()).isEqualTo(menuMessageId);
        assertThat(list.text())
                .contains("travel: путешествовать (🏃 Глагол, 🆕 Новое), повтор: " + today().format(DATE_FORMAT))
                .doesNotContain("Страница");
        assertThat(labels(list.buttons())).containsExactly(Buttons.REVIEW_START, Buttons.BACK_TO_STUDENT);
        assertThat(callbacks(list.buttons())).containsExactly("review:now", "review:back");
        assertThat(botTester.chatContextDecoded()).containsEntry("reviewPage", 0);

        botTester.reset();
        botTester.callback("review:now");
        assertThat(botTester.chatState()).isEqualTo("EXERCISE_REVIEW");
        var review = lastScreen();
        assertThat(review.text()).contains("Тема: Повторение слов")
                .contains("I ___ (travel) to the mountains every summer.");
        assertThat(labels(review.buttons())).contains("✅ Одобрить", "📝 Замечание");
        assertThat(botTester.liveInlineMenuIds()).hasSize(1);
        var requestCaptor = ArgumentCaptor.forClass(LlmRequest.class);
        verify(exerciseLlmClient).complete(requestCaptor.capture());
        assertThat(requestCaptor.getValue().systemPrompt())
                .contains("=== EXERCISE TYPE: FILL IN THE BLANK ===")
                .doesNotContain("=== GRAMMAR TOPIC");
        assertThat(requestCaptor.getValue().userPrompt())
                .contains("Task: generate exactly 2 items.")
                .contains("  - travel (VERB): путешествовать")
                .doesNotContain("Grammar topic:");
        var saved = botTester.rows("exercise").getFirst();
        assertThat(saved.get("exercise_type")).isEqualTo(ExerciseType.FILL_IN_THE_BLANK.name());
        assertThat(saved.get("topic")).isEqualTo("review");
        assertThat(saved.get("topic_kind")).isEqualTo("review");
        assertThat(botTester.chatContextDecoded())
                .containsEntry("exerciseTopic", ReviewTopic.INSTANCE)
                .containsEntry("exerciseType", ExerciseType.FILL_IN_THE_BLANK);

        botTester.reset();
        botTester.callback("exreview:approve");
        assertThat(botTester.chatState()).isEqualTo("STUDENT_OPTIONS");
        assertThat(botTester.documents()).hasSize(2);
        assertThat(botTester.documents()).allSatisfy(document -> assertThat(document.fileName())
                .contains("повторение_слов").endsWith(".pdf"));
        assertThat(botTester.documents()).extracting(BotCall.SentDocument::caption)
                .containsExactly(Messages.EXERCISE_PDF_CAPTION, Messages.EXERCISE_ANSWERS_PDF_CAPTION);
        var published = lastMessageText();
        assertThat(published).contains("🔗 Упражнение опубликовано").contains("Ссылка для ученика:");
        var token = published.substring(published.lastIndexOf('/') + 1).strip();
        assertThat(botTester.liveInlineMenuIds()).hasSize(1);

        assertThat(openInteractiveExercise.open(token)).isPresent();
        var result = submitInteractiveExercise.submit(token, Map.of("answer0", "travel", "answer1", "travel"));
        assertThat(result.result().passed()).isTrue();
        assertThat(wordColumn("travel", "current_repetitions")).isEqualTo(1);
        assertThat(nextReview("travel")).isEqualTo(today().plusDays(1));
        assertThat(botTester.messages()).noneMatch(message -> Messages.UNEXPECTED_ERROR.equals(message.text()));
    }

    @Test
    void emptyReviewScreenShouldShowEmptyMessageAndOnlyBackButton() {
        var fixture = registerTeacherAndStudent();
        openStudentMenu(fixture.studentId());
        assertThat(labels(lastScreen().buttons())).contains("🔔 К повторению сегодня (0)");
        var menuMessageId = botTester.liveInlineMenuId();

        botTester.reset();
        botTester.callback("review:open");
        assertThat(botTester.chatState()).isEqualTo("STUDENT_REVIEW");
        var empty = lastEdit();
        assertThat(empty.messageId()).isEqualTo(menuMessageId);
        assertThat(empty.text()).isEqualTo(Messages.REVIEW_EMPTY);
        assertThat(labels(empty.buttons())).containsExactly(Buttons.BACK_TO_STUDENT);
        assertThat(callbacks(empty.buttons())).containsExactly("review:back");
        assertThat(labels(empty.buttons())).doesNotContain(Buttons.REVIEW_START);
        assertThat(botTester.liveInlineMenuIds()).containsExactly(menuMessageId);

        assertEmptyReviewClickAndBack(fixture, menuMessageId);
    }

    @Test
    void staleScreenShouldNotGenerateOrConsumeQuota() {
        var fixture = registerTeacherAndStudent();
        addWord(fixture.dictionaryId(), "travel", List.of("путешествовать"), PartOfSpeech.VERB);
        openStudentMenu(fixture.studentId());
        botTester.callback("review:open");
        assertThat(botTester.chatState()).isEqualTo("STUDENT_REVIEW");
        assertThat(lastEdit().text()).contains("travel");
        assertThat(callbacks(lastEdit().buttons())).contains("review:now");
        jdbcTemplate.update("UPDATE word_info SET next_review_at = ? WHERE word_value = 'travel'",
                today().plusDays(1));
        assertThat(nextReview("travel")).isEqualTo(today().plusDays(1));

        assertEmptyReviewClickAndBack(fixture, botTester.liveInlineMenuId());
    }

    private void assertEmptyReviewClickAndBack(Fixture fixture, int menuMessageId) {
        var schedule = wordSchedule();
        botTester.reset();
        botTester.callback("review:now");
        assertThat(botTester.edits()).hasSize(1);
        assertThat(botTester.chatState()).isEqualTo("STUDENT_REVIEW");
        assertThat(lastEdit().messageId()).isEqualTo(menuMessageId);
        assertThat(lastEdit().text()).isEqualTo(Messages.REVIEW_EMPTY);
        assertThat(callbacks(lastEdit().buttons())).containsExactly("review:back");
        assertNoReviewDeliveryOrScheduleChange(schedule);

        botTester.callback("review:back");
        assertThat(botTester.edits()).hasSize(2);
        assertThat(botTester.chatState()).isEqualTo("STUDENT_OPTIONS");
        assertThat(botTester.chatContextDecoded()).containsEntry("selectedStudentId", fixture.studentId().value()
                .toString()).doesNotContainKey("reviewPage");
        assertThat(botTester.deletes()).isEmpty();
        assertThat(lastEdit().messageId()).isEqualTo(menuMessageId);
        assertThat(botTester.liveInlineMenuIds()).containsExactly(menuMessageId);
        assertNoReviewDeliveryOrScheduleChange(schedule);
        verify(exerciseLlmClient, never()).complete(any());
        assertGenerateRemaining(llmRateLimitProperties.getGenerate());
    }

    private void assertNoReviewDeliveryOrScheduleChange(List<Map<String, Object>> schedule) {
        assertThat(botTester.count("exercise")).isZero();
        assertThat(botTester.count("interactive_exercise")).isZero();
        assertThat(botTester.documents()).isEmpty();
        assertThat(wordSchedule()).isEqualTo(schedule);
    }

    @Test
    void exhaustedGenerateLimitShouldReturnToStudentOptions() {
        var fixture = registerTeacherAndStudent();
        addWord(fixture.dictionaryId(), "travel", List.of("путешествовать"), PartOfSpeech.VERB);
        var teacherId = findTeacher.findByTelegramChatId(CHAT_ID).orElseThrow();
        for (var i = 0; i <= llmRateLimitProperties.getGenerate(); i++) {
            llmRateLimiter.tryAcquire(LlmRateGroup.GENERATE, teacherId);
        }
        openStudentMenu(fixture.studentId());
        botTester.callback("review:open");
        botTester.reset();

        botTester.callback("review:now");

        assertThat(botTester.chatState()).isEqualTo("STUDENT_OPTIONS");
        var screen = lastScreen();
        assertThat(screen.text()).isEqualTo(Messages.LLM_RATE_LIMIT_EXCEEDED);
        assertThat(labels(screen.buttons())).contains(Buttons.START_LESSON, Buttons.EXERCISE);
        verify(exerciseLlmClient, never()).complete(any());
        assertThat(botTester.count("exercise")).isZero();
        assertThat(botTester.chatContextDecoded()).doesNotContainKeys("exerciseType", "exerciseTopic",
                "wordSelection");
    }

    @Test
    void llmFailureShouldShowErrorAndReturnToStudentOptionsWithoutExercise() {
        var fixture = registerTeacherAndStudent();
        addWord(fixture.dictionaryId(), "travel", List.of("путешествовать"), PartOfSpeech.VERB);
        when(exerciseLlmClient.complete(any(LlmRequest.class)))
                .thenThrow(new ExerciseGenerationException("AI down"));
        openStudentMenu(fixture.studentId());
        botTester.callback("review:open");
        botTester.reset();

        botTester.callback("review:now");

        assertThat(botTester.chatState()).isEqualTo("STUDENT_OPTIONS");
        var screen = lastScreen();
        assertThat(screen.text()).isEqualTo(
                "⚠️ Не удалось сгенерировать упражнение. Попробуйте, пожалуйста, ещё раз немного позже.");
        assertThat(labels(screen.buttons())).contains(Buttons.START_LESSON, Buttons.EXERCISE);
        assertThat(botTester.count("exercise")).isZero();
        assertThat(botTester.chatContextDecoded()).doesNotContainKeys("exerciseId", "exerciseType", "exerciseTopic",
                "wordSelection");
    }

    @Test
    void cancelShouldReturnToStudentOptionsFromReviewAndReviewExercise() {
        var fixture = registerTeacherAndStudent();
        addWord(fixture.dictionaryId(), "travel", List.of("путешествовать"), PartOfSpeech.VERB);
        when(exerciseLlmClient.complete(any(LlmRequest.class)))
                .thenReturn(new LlmCompletion(twoTravelItems()));
        openStudentMenu(fixture.studentId());

        botTester.callback("review:open");
        botTester.command("/cancel");
        assertThat(botTester.chatState()).isEqualTo("STUDENT_OPTIONS");
        assertThat(botTester.chatContextDecoded()).doesNotContainKey("reviewPage");

        botTester.command("/list");
        botTester.callback("student:" + fixture.studentId());
        botTester.callback("review:open");
        botTester.callback("review:now");
        assertThat(botTester.chatState()).isEqualTo("EXERCISE_REVIEW");
        botTester.reset();
        botTester.command("/cancel");
        assertThat(botTester.chatState()).isEqualTo("STUDENT_OPTIONS");
        assertThat(botTester.chatContextDecoded()).doesNotContainKeys("exerciseId", "exerciseType", "exerciseTopic",
                "wordSelection");
    }

    @Test
    void reviewWordsListShouldPaginateAndClampPage() {
        var fixture = registerTeacherAndStudent();
        seedDueWords(fixture.dictionaryId(), 10);
        openStudentMenu(fixture.studentId());
        assertThat(labels(lastScreen().buttons())).contains("🔔 К повторению сегодня (10)");

        botTester.reset();
        botTester.callback("review:open");
        assertThat(botTester.chatState()).isEqualTo("STUDENT_REVIEW");
        var first = lastEdit();
        assertThat(first.text()).contains("Страница 1/2").contains("word0").doesNotContain("word9");
        assertThat(callbacks(first.buttons())).contains("review:page:next").doesNotContain("review:page:prev");

        botTester.reset();
        botTester.callback("review:page:next");
        var second = lastEdit();
        assertThat(second.text()).contains("Страница 2/2").contains("word8", "word9").doesNotContain("word0");
        assertThat(callbacks(second.buttons())).contains("review:page:prev").doesNotContain("review:page:next");
        assertThat(botTester.chatContextDecoded()).containsEntry("reviewPage", 1);

        botTester.callback("review:page:prev");
        assertThat(lastEdit().text()).contains("Страница 1/2");
    }

    @Test
    void remarkRegenerationWithSingleDueWordShouldKeepTwoItemsAndConsumeSingleGenerateQuota() {
        var fixture = registerTeacherAndStudent();
        addWord(fixture.dictionaryId(), "travel", List.of("путешествовать"), PartOfSpeech.VERB);
        when(exerciseLlmClient.complete(any(LlmRequest.class)))
                .thenReturn(new LlmCompletion(twoTravelItems()));
        openStudentMenu(fixture.studentId());
        botTester.callback("review:open");
        botTester.callback("review:now");
        assertThat(botTester.chatState()).isEqualTo("EXERCISE_REVIEW");
        assertThat(lastScreen().text()).contains("Тема: Повторение слов");
        botTester.reset();

        botTester.callback("exreview:remark");
        assertThat(botTester.chatState()).isEqualTo("AWAITING_EXERCISE_REMARK");
        botTester.reset();
        botTester.text("сделай предложения проще");

        assertThat(botTester.chatState()).isEqualTo("EXERCISE_REVIEW");
        var review = lastScreen();
        assertThat(review.text()).contains("Тема: Повторение слов");
        assertThat(botTester.messages()).noneMatch(message -> Messages.UNEXPECTED_ERROR.equals(message.text()));
        var captor = ArgumentCaptor.forClass(LlmRequest.class);
        verify(exerciseLlmClient, times(2)).complete(captor.capture());
        var remarkRequest = captor.getAllValues().get(1);
        assertThat(remarkRequest.userPrompt())
                .contains("Task: generate exactly 2 items.")
                .contains("Teacher revision feedback (apply to the new version): сделай предложения проще")
                .doesNotContain("Grammar topic:");
        assertThat(remarkRequest.systemPrompt()).doesNotContain("=== GRAMMAR TOPIC");
        assertThat(botTester.chatContextDecoded())
                .containsEntry("exerciseTopic", ReviewTopic.INSTANCE);
        assertThat(botTester.rows("exercise"))
                .anyMatch(row -> "review".equals(row.get("topic")) && "review".equals(row.get("topic_kind")));

        var teacherId = findTeacher.findByTelegramChatId(CHAT_ID).orElseThrow();
        var remaining = 0;
        while (llmRateLimiter.tryAcquire(LlmRateGroup.GENERATE, teacherId)) {
            remaining++;
        }
        // 1 GENERATE за первичную генерацию + 1 за действие «Замечание» (D12), retry квоту не тратит
        assertThat(remaining).isEqualTo(llmRateLimitProperties.getGenerate() - 2);
    }

    @ParameterizedTest
    @CsvSource({"1,2",
            "2,4",
            "3,5",
            "10,5",
            "11,5"})
    void clickingReviewNowRefreshesWordsAndAppliesBothCaps(int dueCount, int itemCount) {
        var fixture = registerTeacherAndStudent();
        addWord(fixture.dictionaryId(), "old", List.of("старый"), PartOfSpeech.ADJECTIVE);
        openStudentMenu(fixture.studentId());
        botTester.callback("review:open");
        assertThat(lastEdit().text()).contains("old:");
        jdbcTemplate.update("UPDATE word_info SET next_review_at = ? WHERE word_value = 'old'", today().plusDays(1));
        seedDueWords(fixture.dictionaryId(), dueCount);
        var expectedIds = jdbcTemplate.queryForList(
                """
                        SELECT id FROM word_info WHERE next_review_at <= ? ORDER BY next_review_at, lower(word_value), id LIMIT 10
                        """,
                UUID.class, today());
        var schedule = wordSchedule();
        when(exerciseLlmClient.complete(any())).thenReturn(ExerciseLlmFixtures.completion(
                ExerciseType.FILL_IN_THE_BLANK, itemCount));
        botTester.callback("review:now");
        assertThat(botTester.chatState()).isEqualTo("EXERCISE_REVIEW");
        assertThat(lastScreen().text()).contains("Тема: Повторение слов");
        assertThat(botTester.chatContextDecoded()).containsEntry("wordSelection",
                expectedIds.stream().map(UUID::toString).collect(java.util.stream.Collectors.toSet()))
                .containsEntry("exerciseType", ExerciseType.FILL_IN_THE_BLANK).doesNotContainKey(
                        "exerciseThematicTopic");
        assertThat(botTester.rows("exercise")).singleElement().satisfies(row -> assertThat(row).containsEntry(
                "topic_kind", "review"));
        assertThat(jdbcTemplate.queryForObject("SELECT jsonb_array_length(items) FROM exercise", Integer.class))
                .isEqualTo(itemCount);
        assertThat(jdbcTemplate.queryForList("SELECT word_info_id FROM exercise_word_info", UUID.class))
                .containsExactlyInAnyOrderElementsOf(expectedIds);
        var request = ArgumentCaptor.forClass(LlmRequest.class);
        verify(exerciseLlmClient).complete(request.capture());
        assertThat(request.getValue().userPrompt()).contains("Task: generate exactly " + itemCount + " items.")
                .doesNotContain("  - old ", "Grammar topic", "General topic");
        for (var id : expectedIds) {
            var value = jdbcTemplate.queryForObject("SELECT word_value FROM word_info WHERE id = ?", String.class, id);
            assertThat(request.getValue().userPrompt()).contains("  - " + value + " (NOUN):");
        }
        assertThat(request.getValue().userPrompt().lines().filter(line -> line.startsWith("  - word")))
                .hasSize(expectedIds.size());
        assertThat(wordSchedule()).isEqualTo(schedule);
        assertGenerateRemaining(llmRateLimitProperties.getGenerate() - 1);
    }

    @ParameterizedTest
    @CsvSource({"1,2,0",
            "1,2,1",
            "1,2,2",
            "3,5,0",
            "3,5,1",
            "3,5,2"})
    void srsRemarksKeepOriginalWordsEvenWhenTheDueListChanges(int dueCount, int itemCount, int revisions) {
        var fixture = registerTeacherAndStudent();
        seedDueWords(fixture.dictionaryId(), dueCount);
        var ids = jdbcTemplate.queryForList("SELECT id FROM word_info WHERE dictionary_id = ?", UUID.class,
                fixture.dictionaryId().value());
        assertThat(ids).hasSize(dueCount);
        var firstCompletion = ExerciseLlmFixtures.json(ExerciseType.FILL_IN_THE_BLANK, itemCount);
        when(exerciseLlmClient.complete(any())).thenReturn(new LlmCompletion(firstCompletion),
                new LlmCompletion(firstCompletion.replace("goes", "walks").replace("(go)", "(walk)")),
                new LlmCompletion(firstCompletion.replace("goes", "rides").replace("(go)", "(ride)")));
        openStudentMenu(fixture.studentId());
        botTester.callback("review:open");
        botTester.callback("review:now");
        assertThat(botTester.chatState()).isEqualTo("EXERCISE_REVIEW");
        var initial = (ExerciseId) botTester.chatContextDecoded().get("exerciseId");
        var expectedSelection = ids.stream().map(UUID::toString).collect(java.util.stream.Collectors.toSet());
        assertThat(botTester.chatContextDecoded()).containsEntry("wordSelection", expectedSelection);
        assertThat(jdbcTemplate.queryForList("SELECT word_info_id FROM exercise_word_info WHERE exercise_id = ?",
                UUID.class, initial.value())).containsExactlyInAnyOrderElementsOf(ids);
        var versions = new ArrayList<>(List.of(initial));
        jdbcTemplate.update("UPDATE word_info SET next_review_at = ?", today().plusDays(1));
        addWord(fixture.dictionaryId(), "newword", List.of("новое"), PartOfSpeech.NOUN);
        var schedule = wordSchedule();
        var remarks = List.of("shorter context", "vary the questions");
        for (int i = 0; i < revisions; i++) {
            var oldExercises = botTester.rows("exercise");
            var oldLinks = botTester.rows("exercise_word_info");
            botTester.callback("exreview:remark");
            assertThat(botTester.chatState()).isEqualTo("AWAITING_EXERCISE_REMARK");
            assertThat(botTester.chatContextDecoded()).containsEntry("exerciseId", versions.getLast());
            assertThat(botTester.rows("exercise")).containsExactlyInAnyOrderElementsOf(oldExercises);
            assertThat(botTester.rows("exercise_word_info")).containsExactlyInAnyOrderElementsOf(oldLinks);
            botTester.text(remarks.get(i));
            assertThat(botTester.chatState()).isEqualTo("EXERCISE_REVIEW");
            var current = (ExerciseId) botTester.chatContextDecoded().get("exerciseId");
            assertThat(botTester.chatContextDecoded()).containsEntry("wordSelection", expectedSelection);
            assertThat(versions).doesNotContain(current);
            versions.add(current);
            assertThat(botTester.rows("exercise")).hasSize(oldExercises.size() + 1).containsAll(oldExercises);
            var expectedLinks = new ArrayList<>(oldLinks);
            ids.forEach(id -> expectedLinks.add(Map.of("exercise_id", current.value(), "word_info_id", id)));
            assertThat(botTester.rows("exercise_word_info")).containsExactlyInAnyOrderElementsOf(expectedLinks);
            assertThat(wordSchedule()).isEqualTo(schedule);
            assertThat(botTester.count("interactive_exercise")).isZero();
            assertThat(botTester.documents()).isEmpty();
        }
        assertThat(botTester.rows("exercise")).hasSize(1 + revisions).allSatisfy(row -> assertThat(row)
                .containsEntry("topic_kind", "review").containsEntry("exercise_type", "FILL_IN_THE_BLANK")
                .containsEntry("thematic_topic", null));
        assertThat(versions).extracting(id -> {
            var version = findExercise.findById(id).orElseThrow();
            assertThat(version.items()).hasSize(itemCount);
            assertThat(version.topic()).isEqualTo(ReviewTopic.INSTANCE);
            return version.expectedAnswers().getFirst();
        }).containsExactlyElementsOf(List.of("goes", "walks", "rides").subList(0, 1 + revisions));
        var requests = ArgumentCaptor.forClass(LlmRequest.class);
        verify(exerciseLlmClient, times(1 + revisions)).complete(requests.capture());
        var expectedWords = IntStream.range(0, dueCount).mapToObj(index -> "  - word" + index
                + " (NOUN): перевод" + index).toList();
        assertThat(requests.getAllValues()).allSatisfy(request -> {
            var prompt = request.userPrompt();
            assertThat(prompt).contains("Task: generate exactly " + itemCount + " items.")
                    .doesNotContain("Grammar topic", "General topic");
            assertThat(prompt.lines().filter(line -> line.startsWith("  - ")))
                    .containsExactlyElementsOf(expectedWords);
        });
        for (int i = 0; i < revisions; i++) {
            assertThat(requests.getAllValues().get(i + 1).userPrompt())
                    .contains("feedback (apply to the new version): " + remarks.get(i) + "\n");
        }
        assertThat(botTester.count("interactive_exercise")).isZero();
        assertThat(botTester.documents()).isEmpty();
        // Each prefix runs in its own fixture because reading the remaining quota consumes it.
        assertGenerateRemaining(llmRateLimitProperties.getGenerate() - 1 - revisions);
    }

    @Test
    void onlyFinalSrsPostChangesProgressAndItsReplayDoesNotRepeatIt() throws Exception {
        var fixture = registerTeacherAndStudent();
        addWord(fixture.dictionaryId(), "travel", List.of("путешествовать"), PartOfSpeech.VERB);
        addWord(fixture.dictionaryId(), "paint", List.of("рисовать"), PartOfSpeech.VERB);
        addWord(fixture.dictionaryId(), "dance", List.of("танцевать"), PartOfSpeech.VERB);
        jdbcTemplate.update("UPDATE word_info SET next_review_at = ? WHERE word_value <> 'dance'", today().minusDays(
                1));
        jdbcTemplate.update("UPDATE word_info SET next_review_at = ? WHERE word_value = 'dance'", today().plusDays(1));
        var schedule = wordSchedule();
        var fixtureJson = ExerciseLlmFixtures.gapFillJson(List.of(
                new ExerciseLlmFixtures.GapFillItem("I ___ (travel) to the mountains every summer.", "travel"),
                new ExerciseLlmFixtures.GapFillItem("We ___ (travel) by train on holidays.", "travel"),
                new ExerciseLlmFixtures.GapFillItem("They ___ (paint) houses in spring.", "paint"),
                new ExerciseLlmFixtures.GapFillItem("I ___ (paint) pictures on Saturdays.", "paint")));
        when(exerciseLlmClient.complete(any())).thenReturn(new LlmCompletion(fixtureJson));
        openStudentMenu(fixture.studentId());
        botTester.callback("review:open");
        botTester.callback("review:now");
        assertThat(wordSchedule()).isEqualTo(schedule);
        botTester.callback("exreview:remark");
        botTester.text("make it easier");
        assertThat(wordSchedule()).isEqualTo(schedule);
        botTester.callback("exreview:approve");
        assertThat(wordSchedule()).isEqualTo(schedule);
        var published = lastMessageText();
        var token = published.substring(published.lastIndexOf('/') + 1).strip();
        var mvc = MockMvcBuilders.webAppContextSetup(webContext).build();
        mvc.perform(get("/exercises/{token}", token)).andExpect(status().isOk());
        assertThat(wordSchedule()).isEqualTo(schedule);
        var postPath = "/exercises/{token}/submit";
        mvc.perform(post(postPath, token).param("answer0", "wrong").param("answer1", "wrong")
                .param("answer2", "wrong").param("answer3", "wrong")).andExpect(status().isOk())
                .andExpect(content().string(containsString("0%")));
        assertThat(wordSchedule()).isEqualTo(schedule);
        var finalHtml = mvc.perform(post(postPath, token).param("answer0", "travel").param("answer1", "travel")
                .param("answer2", "wrong").param("answer3", "wrong")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertCompletedSrsResult(finalHtml);
        assertThat(wordColumn("travel", "current_repetitions")).isEqualTo(1);
        assertThat(nextReview("travel")).isEqualTo(today().plusDays(1));
        assertThat(wordColumn("paint", "current_repetitions")).isZero();
        assertThat(nextReview("paint")).isEqualTo(today());
        assertThat(wordColumn("dance", "current_repetitions")).isZero();
        assertThat(nextReview("dance")).isEqualTo(today().plusDays(1));
        var finalSchedule = wordSchedule();
        var finalEvents = jdbcTemplate.queryForList("SELECT * FROM word_info_status_event ORDER BY id");
        var finalPublication = botTester.rows("interactive_exercise");
        assertThat(finalPublication).singleElement().satisfies(row -> assertThat(row)
                .containsEntry("status", "COMPLETED").containsEntry("attempts_used", 2));
        var notifications = botTester.messages().size();
        var replayHtml = mvc.perform(post(postPath, token).param("answer0", "travel").param("answer1", "travel")
                .param("answer2", "paint").param("answer3", "paint")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertCompletedSrsResult(replayHtml);
        assertThat(wordSchedule()).isEqualTo(finalSchedule);
        assertThat(jdbcTemplate.queryForList("SELECT * FROM word_info_status_event ORDER BY id")).isEqualTo(
                finalEvents);
        assertThat(botTester.rows("interactive_exercise")).isEqualTo(finalPublication);
        assertThat(botTester.messages()).hasSize(notifications);
        verify(exerciseLlmClient, times(2)).complete(any());
    }

    private void assertCompletedSrsResult(String html) {
        assertThat(html).contains("50%").containsPattern("Попыток использовано: <span>2</span> из\\s*<span>2</span>");
        assertThat(Pattern.compile("✅ Верно|❌ Неверно").matcher(html).results().map(MatchResult::group))
                .containsExactly("✅ Верно", "✅ Верно", "❌ Неверно", "❌ Неверно");
    }

    private List<Map<String, Object>> wordSchedule() {
        return jdbcTemplate.queryForList("SELECT id, next_review_at, current_repetitions FROM word_info ORDER BY id");
    }

    private void assertGenerateRemaining(int expected) {
        var teacherId = findTeacher.findByTelegramChatId(CHAT_ID).orElseThrow();
        var remaining = 0;
        while (llmRateLimiter.tryAcquire(LlmRateGroup.GENERATE, teacherId)) {
            remaining++;
        }
        assertThat(remaining).isEqualTo(expected);
    }

    // ------------------------------------------------------------------ helpers

    private record Fixture(StudentId studentId, DictionaryId dictionaryId) {
    }

    private Fixture registerTeacherAndStudent() {
        botTester.command("/register");
        botTester.text(УЧИТЕЛЬ);
        var teacherId = findTeacher.findByTelegramChatId(CHAT_ID).orElseThrow();
        var studentId = createStudentWithDictionary.execute(
                new CreateStudentWithDictionaryCommand(teacherId, АННА, "Словарь " + АННА, CefrLevel.B1));
        var dictionaryId = studentQuery.getDictionaryId(studentId).orElseThrow();
        botTester.reset();
        return new Fixture(studentId, dictionaryId);
    }

    private void addWord(DictionaryId dictionaryId, String value, List<String> translations, PartOfSpeech pos) {
        addWordToDictionary.execute(new AddWordCommand(dictionaryId, value, translations, pos));
    }

    private void seedDueWords(DictionaryId dictionaryId, int count) {
        for (var i = 0; i < count; i++) {
            var id = UUID.randomUUID();
            jdbcTemplate.update("""
                    INSERT INTO word_info (id, dictionary_id, word_value, part_of_speech, target_repetitions,
                            current_repetitions, reset_count, created_at, next_review_at)
                    VALUES (?, ?, ?, 'NOUN', 3, 0, 0, now(), ?)
                    """, id, dictionaryId.value(), "word" + i, today());
            jdbcTemplate.update(
                    "INSERT INTO word_info_translation (word_info_id, translation, position) VALUES (?, ?, 0)",
                    id, "перевод" + i);
        }
    }

    private void openStudentMenu(StudentId studentId) {
        botTester.command("/list");
        botTester.callback("student:" + studentId.value());
    }

    private LocalDate today() {
        return LocalDate.ofInstant(dictionaryClock.instant(), ZoneOffset.UTC);
    }

    private int wordColumn(String value, String column) {
        return jdbcTemplate.queryForObject(
                "SELECT " + column + " FROM word_info WHERE word_value = ?", Integer.class, value);
    }

    private LocalDate nextReview(String value) {
        return jdbcTemplate.queryForObject(
                "SELECT next_review_at FROM word_info WHERE word_value = ?", LocalDate.class, value);
    }

    private static String twoTravelItems() {
        return ExerciseLlmFixtures.gapFillJson(List.of(
                new ExerciseLlmFixtures.GapFillItem("I ___ (travel) to the mountains every summer.", "travel"),
                new ExerciseLlmFixtures.GapFillItem("We ___ (travel) by train to the sea.", "travel")));
    }

    private Screen lastScreen() {
        var calls = botTester.calls();
        for (var i = calls.size() - 1; i >= 0; i--) {
            if (calls.get(i) instanceof BotCall.SentMessage message) {
                return new Screen(message.text(), message.inlineButtons());
            }
            if (calls.get(i) instanceof BotCall.EditedMessage edit) {
                return new Screen(edit.text(), edit.buttons());
            }
        }
        throw new AssertionError("No screen call in " + calls);
    }

    private record Screen(String text, List<List<BotButton>> buttons) {
    }

    private String lastMessageText() {
        var messages = botTester.messages();
        assertThat(messages).isNotEmpty();
        return messages.get(messages.size() - 1).text();
    }

    private BotCall.EditedMessage lastEdit() {
        var edits = botTester.edits();
        assertThat(edits).isNotEmpty();
        return edits.get(edits.size() - 1);
    }

    private static List<String> labels(List<List<BotButton>> buttons) {
        return buttons.stream().flatMap(List::stream).map(BotButton::label).toList();
    }

    private static List<String> callbacks(List<List<BotButton>> buttons) {
        return buttons.stream().flatMap(List::stream).map(BotButton::callbackData).toList();
    }
}
