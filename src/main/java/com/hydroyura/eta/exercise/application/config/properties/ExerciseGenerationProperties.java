package com.hydroyura.eta.exercise.application.config.properties;

import com.hydroyura.eta.exercise.domain.topic.CefrLevel;
import java.util.EnumMap;
import java.util.Map;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Getter
@Setter
@ConfigurationProperties(prefix = "eta.exercise.generation")
public class ExerciseGenerationProperties {

    private int sentenceCount = 5;

    /**
     * Число попыток генерации на одно действие (validation-retry, design D8): первая + повторы при
     * невалидном ответе/нарушениях валидации. Допустимо 1…3 (проверяется {@code ExerciseDraftService} при
     * старте); транспорт/доступ/каталог не повторяются. Повторы не расходуют квоту {@code GENERATE}.
     */
    private int maxAttempts = 2;

    /**
     * Предельное число слов в предложении по уровню CEFR ученика (стартовые значения — design (е), проверка
     * №9; уточняются по метрике после релиза). Попадает в секцию {@code Language level} запроса к LLM.
     */
    private Map<CefrLevel, Integer> maxSentenceWords = defaultMaxSentenceWords();

    public int maxSentenceWords(CefrLevel level) {
        return maxSentenceWords.getOrDefault(level, defaultMaxSentenceWords().get(level));
    }

    private static Map<CefrLevel, Integer> defaultMaxSentenceWords() {
        var limits = new EnumMap<CefrLevel, Integer>(CefrLevel.class);
        limits.put(CefrLevel.A1, 10);
        limits.put(CefrLevel.A2, 14);
        limits.put(CefrLevel.B1, 18);
        limits.put(CefrLevel.B2, 24);
        limits.put(CefrLevel.C1, 30);
        limits.put(CefrLevel.C2, 36);
        return limits;
    }
}
