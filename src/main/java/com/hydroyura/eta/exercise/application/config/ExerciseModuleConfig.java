package com.hydroyura.eta.exercise.application.config;

import com.hydroyura.eta.dictionary.api.dictionary.FindWords;
import com.hydroyura.eta.dictionary.api.dictionary.RecordWordReview;
import com.hydroyura.eta.exercise.api.exercise.CheckExercise;
import com.hydroyura.eta.exercise.api.exercise.ExerciseTopics;
import com.hydroyura.eta.exercise.api.exercise.ExerciseFeedbackQuery;
import com.hydroyura.eta.exercise.api.exercise.FindExercise;
import com.hydroyura.eta.exercise.api.exercise.GenerateExercise;
import com.hydroyura.eta.exercise.api.exercise.RateExercise;
import com.hydroyura.eta.exercise.api.exercise.TopicAccess;
import com.hydroyura.eta.exercise.api.exercise.ValidateCustomTopic;
import com.hydroyura.eta.exercise.api.interactive.InteractiveExerciseNotifier;
import com.hydroyura.eta.exercise.api.interactive.PublishInteractiveExercise;
import com.hydroyura.eta.exercise.application.access.TopicAccessPolicy;
import com.hydroyura.eta.exercise.application.config.properties.ExerciseAccessProperties;
import com.hydroyura.eta.exercise.application.config.properties.ExerciseGenerationProperties;
import com.hydroyura.eta.exercise.application.config.properties.ExerciseTopicsProperties;
import com.hydroyura.eta.exercise.application.config.properties.InteractiveExerciseProperties;
import com.hydroyura.eta.exercise.application.port.CustomTopicValidator;
import com.hydroyura.eta.exercise.application.port.ExerciseLlmClient;
import com.hydroyura.eta.exercise.application.prompt.PromptAssembler;
import com.hydroyura.eta.exercise.application.prompt.PromptResources;
import com.hydroyura.eta.exercise.application.topic.GrammarTopicCatalog;
import com.hydroyura.eta.exercise.application.type.ExerciseTypeContract;
import com.hydroyura.eta.exercise.application.type.ExerciseTypeContracts;
import com.hydroyura.eta.exercise.application.type.GapFillContract;
import com.hydroyura.eta.exercise.application.type.MatchingContract;
import com.hydroyura.eta.exercise.application.type.MultipleChoiceContract;
import com.hydroyura.eta.exercise.application.type.OpenClozeContract;
import com.hydroyura.eta.exercise.application.type.SentenceTransformationContract;
import com.hydroyura.eta.exercise.application.validation.ExerciseValidator;
import com.hydroyura.eta.exercise.application.usecase.CheckExerciseAttempt;
import com.hydroyura.eta.exercise.application.usecase.CheckExerciseUseCase;
import com.hydroyura.eta.exercise.application.usecase.ExerciseDraftComposer;
import com.hydroyura.eta.exercise.application.usecase.ExerciseDraftService;
import com.hydroyura.eta.exercise.application.usecase.ExerciseFeedbackQueryUseCase;
import com.hydroyura.eta.exercise.application.usecase.FindExerciseUseCase;
import com.hydroyura.eta.exercise.application.usecase.GenerateExerciseUseCase;
import com.hydroyura.eta.exercise.application.usecase.MetricsAwareGenerateExercise;
import com.hydroyura.eta.exercise.application.usecase.MetricsAwareRateExercise;
import com.hydroyura.eta.exercise.application.usecase.OpenInteractiveExercise;
import com.hydroyura.eta.exercise.application.usecase.OpenInteractiveExerciseAttempt;
import com.hydroyura.eta.exercise.application.usecase.OpenInteractiveExerciseUseCase;
import com.hydroyura.eta.exercise.application.usecase.PersistGeneratedExercise;
import com.hydroyura.eta.exercise.application.usecase.PublishInteractiveExerciseUseCase;
import com.hydroyura.eta.exercise.application.usecase.RateExerciseUseCase;
import com.hydroyura.eta.exercise.application.usecase.SubmitInteractiveExercise;
import com.hydroyura.eta.exercise.application.usecase.SubmitInteractiveExerciseAttempt;
import com.hydroyura.eta.exercise.application.usecase.SubmitInteractiveExerciseUseCase;
import com.hydroyura.eta.exercise.application.usecase.ValidateCustomTopicUseCase;
import com.hydroyura.eta.exercise.domain.exercise.ExerciseRepository;
import com.hydroyura.eta.exercise.domain.feedback.ExerciseFeedbackRepository;
import com.hydroyura.eta.exercise.domain.interactive.InteractiveExerciseRepository;
import com.hydroyura.eta.exercise.domain.interactive.TokenGenerator;
import com.hydroyura.eta.exercise.domain.interactive.TokenHasher;
import com.hydroyura.eta.teacher.api.teacher.FindSubscriptionPlan;
import io.micrometer.core.instrument.MeterRegistry;
import java.security.SecureRandom;
import java.time.Clock;
import java.util.List;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;

@Configuration
@EnableConfigurationProperties({ExerciseAccessProperties.class,
        ExerciseGenerationProperties.class,
        ExerciseTopicsProperties.class,
        InteractiveExerciseProperties.class})
public class ExerciseModuleConfig {

    @Bean
    GrammarTopicCatalog grammarTopicCatalog(ExerciseTopicsProperties properties) {
        return new GrammarTopicCatalog(properties.getPath());
    }

    @Bean
    TopicAccessPolicy topicAccessPolicy(FindSubscriptionPlan findSubscriptionPlan,
            GrammarTopicCatalog topicCatalog, ExerciseAccessProperties properties) {
        return new TopicAccessPolicy(findSubscriptionPlan, topicCatalog, properties.getCustomTopicTier());
    }

    @Bean
    PersistGeneratedExercise persistGeneratedExercise(ExerciseRepository repository) {
        return new PersistGeneratedExercise(repository);
    }

    @Bean
    ExerciseTypeContract gapFillContract() {
        return new GapFillContract();
    }

    @Bean
    ExerciseTypeContract multipleChoiceContract() {
        return new MultipleChoiceContract();
    }

    @Bean
    ExerciseTypeContract openClozeContract() {
        return new OpenClozeContract();
    }

    @Bean
    ExerciseTypeContract sentenceTransformationContract() {
        return new SentenceTransformationContract();
    }

    @Bean
    ExerciseTypeContract matchingContract() {
        return new MatchingContract();
    }

    /** Старт падает, если у какого-либо значения {@code ExerciseType} нет ровно одного контракта. */
    @Bean
    ExerciseTypeContracts exerciseTypeContracts(List<ExerciseTypeContract> contracts) {
        return new ExerciseTypeContracts(contracts);
    }

    @Bean
    PromptResources promptResources(ExerciseTypeContracts contracts) {
        return new PromptResources(contracts);
    }

    @Bean
    PromptAssembler promptAssembler(PromptResources resources, ExerciseGenerationProperties properties) {
        return new PromptAssembler(resources, properties);
    }

    @Bean
    ExerciseValidator exerciseValidator(ExerciseTypeContracts contracts, ExerciseGenerationProperties properties) {
        return new ExerciseValidator(contracts, properties);
    }

    @Bean
    ExerciseDraftService exerciseDraftService(PromptAssembler assembler, ExerciseLlmClient llmClient,
            ExerciseTypeContracts contracts, ExerciseValidator validator, ExerciseGenerationProperties properties,
            MeterRegistry meterRegistry) {
        return new ExerciseDraftService(assembler, llmClient, contracts, validator, properties, meterRegistry);
    }

    @Bean
    ExerciseDraftComposer exerciseDraftComposer(ExerciseTypeContracts contracts, ExerciseDraftService draftService,
            ExerciseValidator validator, GrammarTopicCatalog topicCatalog) {
        return new ExerciseDraftComposer(contracts, draftService, validator, topicCatalog);
    }

    @Bean
    GenerateExerciseUseCase generateExerciseUseCase(ExerciseDraftComposer composer,
            FindWords findWords,
            PersistGeneratedExercise persist,
            TopicAccess topicAccess) {
        return new GenerateExerciseUseCase(composer, findWords, persist, topicAccess);
    }

    @Bean
    @Primary
    GenerateExercise generateExercise(GenerateExerciseUseCase useCase, MeterRegistry meterRegistry) {
        return new MetricsAwareGenerateExercise(useCase, meterRegistry);
    }

    @Bean
    ValidateCustomTopic validateCustomTopic(CustomTopicValidator validator, GrammarTopicCatalog topicCatalog) {
        return new ValidateCustomTopicUseCase(validator, topicCatalog);
    }

    @Bean
    CheckExerciseAttempt checkExerciseAttempt(ExerciseRepository repository) {
        return new CheckExerciseAttempt(repository);
    }

    @Bean
    CheckExercise checkExerciseUseCase(CheckExerciseAttempt attempt) {
        return new CheckExerciseUseCase(attempt);
    }

    @Bean
    FindExercise findExercise(ExerciseRepository repository) {
        return new FindExerciseUseCase(repository);
    }

    @Bean
    RateExerciseUseCase rateExerciseUseCase(ExerciseRepository exerciseRepository,
            ExerciseFeedbackRepository feedbackRepository, Clock clock) {
        return new RateExerciseUseCase(exerciseRepository, feedbackRepository, clock);
    }

    @Bean
    @Primary
    RateExercise rateExercise(RateExerciseUseCase useCase, MeterRegistry meterRegistry) {
        return new MetricsAwareRateExercise(useCase, meterRegistry);
    }

    @Bean
    ExerciseFeedbackQuery exerciseFeedbackQuery(ExerciseFeedbackRepository feedbackRepository,
            ExerciseTopics exerciseTopics) {
        return new ExerciseFeedbackQueryUseCase(feedbackRepository, exerciseTopics);
    }

    @Bean
    TokenGenerator interactiveTokenGenerator() {
        return new TokenGenerator(new SecureRandom());
    }

    @Bean
    TokenHasher interactiveTokenHasher() {
        return new TokenHasher();
    }

    @Bean
    @Primary
    Clock interactiveExerciseClock() {
        return Clock.systemUTC();
    }

    /**
     * Безусловный no-op-портал уведомлений: любой контекст (включая
     * {@code telegram.bot.enabled=false}) стартует с работающим портом; Telegram-адаптер
     * переопределяет его через {@code @Primary} в модуле chatbot (паттерн {@code BotNotifier}).
     */
    @Bean
    InteractiveExerciseNotifier interactiveExerciseNotifier() {
        return new InteractiveExerciseNotifier() {

            @Override
            public void notifyStarted(Long teacherChatId, String studentName) {
                // no-op
            }

            @Override
            public void notifyCompleted(Long teacherChatId, String studentName, int scorePercent, boolean passed) {
                // no-op
            }
        };
    }

    @Bean
    PublishInteractiveExercise publishInteractiveExercise(InteractiveExerciseRepository repository,
            TokenGenerator tokenGenerator, TokenHasher tokenHasher,
            InteractiveExerciseProperties properties, Clock clock) {
        return new PublishInteractiveExerciseUseCase(repository, tokenGenerator, tokenHasher, properties, clock);
    }

    @Bean
    OpenInteractiveExerciseAttempt openInteractiveExerciseAttempt(InteractiveExerciseRepository repository,
            ExerciseRepository exerciseRepository, ExerciseTopics exerciseTopics,
            InteractiveExerciseNotifier notifier, InteractiveExerciseProperties properties, Clock clock) {
        return new OpenInteractiveExerciseAttempt(repository, exerciseRepository, exerciseTopics, notifier,
                properties, clock);
    }

    @Bean
    OpenInteractiveExercise openInteractiveExercise(OpenInteractiveExerciseAttempt attempt, TokenHasher tokenHasher) {
        return new OpenInteractiveExerciseUseCase(attempt, tokenHasher);
    }

    @Bean
    SubmitInteractiveExerciseAttempt submitInteractiveExerciseAttempt(InteractiveExerciseRepository repository,
            ExerciseRepository exerciseRepository, CheckExercise checkExercise, FindWords findWords,
            RecordWordReview recordWordReview, InteractiveExerciseNotifier notifier,
            InteractiveExerciseProperties properties, Clock clock) {
        return new SubmitInteractiveExerciseAttempt(repository, exerciseRepository, checkExercise, findWords,
                recordWordReview, notifier, properties, clock);
    }

    @Bean
    SubmitInteractiveExercise submitInteractiveExercise(SubmitInteractiveExerciseAttempt attempt,
            TokenHasher tokenHasher) {
        return new SubmitInteractiveExerciseUseCase(attempt, tokenHasher);
    }
}
