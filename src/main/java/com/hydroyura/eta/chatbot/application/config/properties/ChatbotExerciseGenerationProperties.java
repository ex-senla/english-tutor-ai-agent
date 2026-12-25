package com.hydroyura.eta.chatbot.application.config.properties;

import com.hydroyura.eta.shared.api.Glyphs;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Getter
@Setter
@ConfigurationProperties(prefix = "eta.chatbot.exercise-generation")
public class ChatbotExerciseGenerationProperties {

    private String errorMessage =
            Glyphs.WARNING + " Не удалось сгенерировать упражнение\n\nПопробуйте, пожалуйста, ещё раз немного позже.";
}
