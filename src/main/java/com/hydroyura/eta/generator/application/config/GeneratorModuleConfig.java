package com.hydroyura.eta.generator.application.config;

import com.hydroyura.eta.exercise.api.exercise.ExerciseTopics;
import com.hydroyura.eta.generator.api.document.GenerateDictionaryPdf;
import com.hydroyura.eta.generator.api.document.GenerateExercisePdf;
import com.hydroyura.eta.generator.api.document.GenerateProgressPdf;
import com.hydroyura.eta.generator.application.usecase.GenerateDictionaryPdfUseCase;
import com.hydroyura.eta.generator.application.usecase.GenerateExercisePdfUseCase;
import com.hydroyura.eta.generator.application.usecase.GenerateProgressPdfUseCase;
import com.hydroyura.eta.generator.domain.document.ExercisePdfRenderer;
import com.hydroyura.eta.generator.infrastructure.pdf.ThymeleafPdfRenderer;
import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class GeneratorModuleConfig {

    @Bean
    ExercisePdfRenderer exercisePdfRenderer() {
        return new ThymeleafPdfRenderer();
    }

    @Bean
    GenerateExercisePdf generateExercisePdf(ExercisePdfRenderer renderer, ExerciseTopics exerciseTopics) {
        return new GenerateExercisePdfUseCase(renderer, exerciseTopics, Clock.systemUTC());
    }

    @Bean
    GenerateDictionaryPdf generateDictionaryPdf(ExercisePdfRenderer renderer) {
        return new GenerateDictionaryPdfUseCase(renderer, Clock.systemUTC());
    }

    @Bean
    GenerateProgressPdf generateProgressPdf(ExercisePdfRenderer renderer) {
        return new GenerateProgressPdfUseCase(renderer, Clock.systemUTC());
    }
}
