package com.hydroyura.eta.exercise.application.config;

import com.hydroyura.eta.dictionary.api.dictionary.FindWords;
import com.hydroyura.eta.dictionary.api.dictionary.IncrementWordRepetitions;
import com.hydroyura.eta.exercise.api.exercise.CheckExercise;
import com.hydroyura.eta.exercise.api.exercise.GenerateExercise;
import com.hydroyura.eta.exercise.api.exercise.ValidateCustomTopic;
import com.hydroyura.eta.exercise.application.config.properties.ExerciseGenerationProperties;
import com.hydroyura.eta.exercise.application.config.properties.ExerciseTopicsProperties;
import com.hydroyura.eta.exercise.application.port.CustomTopicValidator;
import com.hydroyura.eta.exercise.application.port.ExerciseGenerator;
import com.hydroyura.eta.exercise.application.topic.GrammarTopicCatalog;
import com.hydroyura.eta.exercise.application.usecase.CheckExerciseAttempt;
import com.hydroyura.eta.exercise.application.usecase.CheckExerciseUseCase;
import com.hydroyura.eta.exercise.application.usecase.GenerateExerciseUseCase;
import com.hydroyura.eta.exercise.application.usecase.MetricsAwareGenerateExercise;
import com.hydroyura.eta.exercise.application.usecase.PersistGeneratedExerciseAttempt;
import com.hydroyura.eta.exercise.application.usecase.ValidateCustomTopicUseCase;
import com.hydroyura.eta.exercise.domain.exercise.ExerciseRepository;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;

@Configuration
@EnableConfigurationProperties({ExerciseGenerationProperties.class,
        ExerciseTopicsProperties.class})
public class ExerciseModuleConfig {

    @Bean
    GrammarTopicCatalog grammarTopicCatalog(ExerciseTopicsProperties properties) {
        return new GrammarTopicCatalog(properties.getPath());
    }

    @Bean
    PersistGeneratedExerciseAttempt persistGeneratedExerciseAttempt(ExerciseRepository repository,
            IncrementWordRepetitions incrementWordRepetitions) {
        return new PersistGeneratedExerciseAttempt(repository, incrementWordRepetitions);
    }

    @Bean
    GenerateExerciseUseCase generateExerciseUseCase(ExerciseGenerator generator,
            FindWords findWords,
            GrammarTopicCatalog topicCatalog,
            PersistGeneratedExerciseAttempt persistAttempt) {
        return new GenerateExerciseUseCase(generator, findWords, topicCatalog, persistAttempt);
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
}
