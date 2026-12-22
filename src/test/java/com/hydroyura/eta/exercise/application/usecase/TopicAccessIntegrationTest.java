package com.hydroyura.eta.exercise.application.usecase;

import com.hydroyura.eta.PostgresIntegrationTestBase;
import com.hydroyura.eta.dictionary.api.dictionary.CreateDictionary;
import com.hydroyura.eta.dictionary.api.dictionary.CreateDictionaryCommand;
import com.hydroyura.eta.dictionary.api.dictionary.FindWords;
import com.hydroyura.eta.exercise.ExerciseLlmFixtures;
import com.hydroyura.eta.exercise.api.exercise.CatalogTopic;
import com.hydroyura.eta.exercise.api.exercise.CheckExercise;
import com.hydroyura.eta.exercise.api.exercise.CheckExerciseCommand;
import com.hydroyura.eta.exercise.api.exercise.CustomTopic;
import com.hydroyura.eta.exercise.api.exercise.ExerciseTopic;
import com.hydroyura.eta.exercise.api.exercise.ExerciseType;
import com.hydroyura.eta.exercise.api.exercise.FindExercise;
import com.hydroyura.eta.exercise.api.exercise.GenerateExerciseCommand;
import com.hydroyura.eta.exercise.api.exercise.TopicAccessDeniedException;
import com.hydroyura.eta.exercise.api.exercise.TopicUnavailableException;
import com.hydroyura.eta.exercise.application.access.TopicAccessPolicy;
import com.hydroyura.eta.exercise.application.port.ExerciseLlmClient;
import com.hydroyura.eta.exercise.application.port.LlmRequest;
import com.hydroyura.eta.exercise.application.topic.GrammarTopicCatalog;
import com.hydroyura.eta.teacher.api.teacher.RegisterTeacher;
import com.hydroyura.eta.teacher.api.teacher.RegisterTeacherCommand;
import com.hydroyura.eta.teacher.api.teacher.TeacherId;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Модель доступа поверх реального PostgreSQL (#166 PR-2): настоящие {@link TopicAccessPolicy},
 * {@code FindSubscriptionPlan} и репозитории; LLM-порт заменён счётчиком (без нового Spring-контекста).
 */
class TopicAccessIntegrationTest extends PostgresIntegrationTestBase {

    @Autowired
    private TopicAccessPolicy topicAccessPolicy;

    @Autowired
    private GrammarTopicCatalog catalog;

    @Autowired
    private FindWords findWords;

    @Autowired
    private PersistGeneratedExercise persist;

    @Autowired
    private RegisterTeacher registerTeacher;

    @Autowired
    private CreateDictionary createDictionary;

    @Autowired
    private FindExercise findExercise;

    @Autowired
    private CheckExercise checkExercise;

    private final AtomicInteger llmCalls = new AtomicInteger();

    private GenerateExerciseUseCase useCase;

    @BeforeEach
    void setUpUseCase() {
        ExerciseLlmClient llm = request -> {
            llmCalls.incrementAndGet();
            var slug = topicSlug(request);
            return ExerciseLlmFixtures.completionForTopic(ExerciseType.FILL_IN_THE_BLANK,
                    ExerciseLlmFixtures.DEFAULT_COUNT, slug);
        };
        useCase = new GenerateExerciseUseCase(ExerciseLlmFixtures.draftService(llm), findWords, catalog, persist,
                topicAccessPolicy);
        llmCalls.set(0);
    }

    /** Тема каталога из запроса (по имени листа в system-промпте); «своя тема» — любой валидный ответ. */
    private String topicSlug(LlmRequest request) {
        for (var leaf : catalog.visibleLeaves()) {
            if (request.systemPrompt().contains("=== GRAMMAR TOPIC: " + leaf.name() + " ===")) {
                return leaf.slug();
            }
        }
        return "present-simple";
    }

    @Test
    void freeTeacherShouldBeDeniedPremiumTopicWithoutAnyWriteOrLlmCall() {
        var teacherId = register(31_001L);

        assertThatThrownBy(() -> useCase.execute(command(teacherId, new CatalogTopic("present-continuous"))))
                .isInstanceOf(TopicAccessDeniedException.class);

        assertThat(llmCalls).hasValue(0);
        assertThat(count("exercise")).isZero();
        assertThat(count("exercise_word_info")).isZero();
    }

    @Test
    void freeTeacherShouldGenerateFreeTopic() {
        var teacherId = register(31_002L);

        useCase.execute(command(teacherId, new CatalogTopic("present-simple")));

        assertThat(llmCalls).hasValue(1);
        assertThat(count("exercise")).isEqualTo(1);
    }

    @Test
    void manualPremiumUpdateShouldTakeEffectOnTheNextCallWithoutRestart() {
        var teacherId = register(31_003L);
        assertThatThrownBy(() -> useCase.execute(command(teacherId, new CatalogTopic("second-conditional"))))
                .isInstanceOf(TopicAccessDeniedException.class);

        jdbcTemplate.update("UPDATE teacher SET subscription_plan = 'PREMIUM' WHERE id = ?", teacherId.value());

        useCase.execute(command(teacherId, new CatalogTopic("second-conditional")));
        assertThat(llmCalls).hasValue(1);
        assertThat(count("exercise")).isEqualTo(1);
    }

    @Test
    void adminShouldPassWithoutPlanSqlButHiddenTopicIsStillUnavailable() {
        var teacherId = register(31_004L);
        jdbcTemplate.update("UPDATE teacher SET admin = TRUE WHERE id = ?", teacherId.value());

        useCase.execute(command(teacherId, new CatalogTopic("present-perfect")));
        assertThat(llmCalls).hasValue(1);

        assertThatThrownBy(() -> useCase.execute(command(teacherId, new CatalogTopic("modal-ability"))))
                .isInstanceOf(TopicUnavailableException.class);
        assertThat(llmCalls).hasValue(1);
    }

    @Test
    void customTopicShouldRequirePremiumByDefault() {
        var teacherId = register(31_005L);

        assertThatThrownBy(() -> useCase.execute(command(teacherId, new CustomTopic("Past Perfect"))))
                .isInstanceOf(TopicAccessDeniedException.class);

        jdbcTemplate.update("UPDATE teacher SET subscription_plan = 'PREMIUM' WHERE id = ?", teacherId.value());
        useCase.execute(command(teacherId, new CustomTopic("Past Perfect")));
        assertThat(llmCalls).hasValue(1);
    }

    @Test
    void alreadyGeneratedPremiumExerciseShouldStayReadableAndCheckableForFreeTeacher() {
        var teacherId = register(31_006L);
        jdbcTemplate.update("UPDATE teacher SET subscription_plan = 'PREMIUM' WHERE id = ?", teacherId.value());
        var exercise = useCase.execute(command(teacherId, new CatalogTopic("present-continuous")));

        jdbcTemplate.update("UPDATE teacher SET subscription_plan = 'FREE' WHERE id = ?", teacherId.value());

        assertThat(findExercise.findById(exercise.id())).isPresent();
        var result = checkExercise.execute(new CheckExerciseCommand(exercise.id(), exercise.expectedAnswers()));
        assertThat(result.correct()).isTrue();
    }

    private GenerateExerciseCommand command(TeacherId teacherId, ExerciseTopic topic) {
        return new GenerateExerciseCommand(teacherId, ExerciseType.FILL_IN_THE_BLANK, topic, null,
                createDictionary.execute(new CreateDictionaryCommand("dict-" + System.nanoTime())), "A2", Set.of());
    }

    private TeacherId register(long chatId) {
        return registerTeacher.execute(new RegisterTeacherCommand(chatId, "Teacher" + chatId));
    }

    private long count(String table) {
        return jdbcTemplate.queryForObject("SELECT count(*) FROM " + table, Long.class);
    }
}
