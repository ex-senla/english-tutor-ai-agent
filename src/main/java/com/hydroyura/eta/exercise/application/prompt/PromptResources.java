package com.hydroyura.eta.exercise.application.prompt;

import com.hydroyura.eta.exercise.api.exercise.ExerciseType;
import com.hydroyura.eta.exercise.application.type.ExerciseTypeContract;
import com.hydroyura.eta.exercise.application.type.ExerciseTypeContracts;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;

/**
 * Текстовые ресурсы промптов: Core (слой 1) и правила каждого LLM-типа (слой 2). Читаются один раз при
 * создании — отсутствующий ресурс ломает старт приложения, а не первый запрос пользователя. Для
 * детерминированных типов ({@code promptResource()} пусто) файл правил не требуется и не загружается.
 */
public class PromptResources {

    static final String CORE_RESOURCE = "/exercise/prompts/core.txt";

    private final String core;

    private final Map<ExerciseType, String> typeRules = new EnumMap<>(ExerciseType.class);

    public PromptResources(ExerciseTypeContracts contracts) {
        Objects.requireNonNull(contracts, "contracts must not be null");
        this.core = load(CORE_RESOURCE);
        for (ExerciseTypeContract contract : contracts.all()) {
            contract.promptResource().ifPresent(path -> typeRules.put(contract.type(), load(path)));
        }
    }

    /** Общие правила (слой 1). */
    public String core() {
        return core;
    }

    /**
     * Правила типа упражнения, включая формат ответа (слой 2).
     *
     * @throws IllegalStateException у типа нет правил LLM-формата (детерминированный тип)
     */
    public String typeRules(ExerciseType type) {
        Objects.requireNonNull(type, "type must not be null");
        var rules = typeRules.get(type);
        if (rules == null) {
            throw new IllegalStateException("No prompt rules for type " + type);
        }
        return rules;
    }

    private static String load(String path) {
        try (var in = PromptResources.class.getResourceAsStream(path)) {
            if (in == null) {
                throw new IllegalStateException("Prompt resource not found: " + path);
            }
            var text = new String(in.readAllBytes(), StandardCharsets.UTF_8).strip();
            if (text.isEmpty()) {
                throw new IllegalStateException("Prompt resource is empty: " + path);
            }
            return text;
        } catch (IOException e) {
            throw new IllegalStateException("Failed to load prompt resource: " + path, e);
        }
    }
}
