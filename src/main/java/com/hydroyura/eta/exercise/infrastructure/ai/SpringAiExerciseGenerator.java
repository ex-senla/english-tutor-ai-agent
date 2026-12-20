package com.hydroyura.eta.exercise.infrastructure.ai;

import com.hydroyura.eta.exercise.api.exercise.CatalogTopic;
import com.hydroyura.eta.exercise.api.exercise.ExerciseGenerationException;
import com.hydroyura.eta.exercise.api.exercise.ExerciseItem;
import com.hydroyura.eta.exercise.api.exercise.ExerciseTopic;
import com.hydroyura.eta.exercise.api.exercise.ExerciseType;
import com.hydroyura.eta.exercise.api.exercise.GenerateExerciseCommand;
import com.hydroyura.eta.exercise.application.config.properties.ExerciseGenerationProperties;
import com.hydroyura.eta.exercise.application.port.ExerciseDraft;
import com.hydroyura.eta.exercise.application.port.ExerciseGenerator;
import com.hydroyura.eta.exercise.application.port.WordData;
import com.hydroyura.eta.shared.api.LlmMetrics;
import com.hydroyura.eta.shared.api.LlmOperation;
import com.hydroyura.eta.shared.api.LlmUsage;
import com.hydroyura.eta.shared.infrastructure.metrics.LlmUsageRecorder;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class SpringAiExerciseGenerator implements ExerciseGenerator {

    private final ChatClient chatClient;

    private final ExerciseGenerationProperties properties;

    private final MeterRegistry meterRegistry;

    private final LlmUsageRecorder llmUsageRecorder;

    private static final String PROMPTS_PATH = "/exercise/prompts/";

    private static final String TOPIC_FRAGMENTS_PATH = "/exercise/topics/prompts/";

    private static final String FILL_IN_BLANK_PROMPT = "fill-in-blank-system.txt";

    private static final String MULTIPLE_CHOICE_PROMPT = "multiple-choice-system.txt";

    @Override
    public ExerciseDraft generate(GenerateExerciseCommand command, String displayTopic, Set<WordData> words) {
        Objects.requireNonNull(command, "command must not be null");
        Objects.requireNonNull(displayTopic, "displayTopic must not be null");
        Objects.requireNonNull(words, "words must not be null");

        var topic = command.topic();

        var vocabularyBlock = words.isEmpty()
                ? "Target vocabulary: none (build sentences using only the grammar topic)"
                : "Target vocabulary (context only, NOT the answer):\n" + words.stream()
                        .sorted(Comparator.comparing(WordData::value, String.CASE_INSENSITIVE_ORDER)
                                .thenComparing(WordData::value))
                        .map(w -> "  - " + w.value() + " (" + w.partOfSpeech() + "): " + String.join(", ", w
                                .translations()))
                        .collect(Collectors.joining("\n"));

        var userMessage = "Grammar topic: " + displayTopic + "\n"
                + (hasThematicTopic(command) ? "\nGeneral topic: " + command.thematicTopic() + "\n" : "")
                + (hasRemark(command) ? "\nTeacher revision feedback (apply to the new version): "
                        + command.remark().strip() + "\n" : "")
                + "\n" + vocabularyBlock;

        var count = properties.getSentenceCount();
        var systemPrompt = selectSystemPrompt(command.type())
                .replace("{count}", String.valueOf(count))
                .replace("{level}", command.cefrLevel())
                .replace("{topicGuidance}", topicGuidance(topic));

        log.info("Generating {} exercise on topic '{}' with {} words",
                command.type(), displayTopic, words.size());

        var sample = Timer.start(meterRegistry);
        AiExerciseResponse response;
        try {
            var responseEntity = chatClient.prompt()
                    .system(systemPrompt)
                    .user(userMessage)
                    .call()
                    .responseEntity(AiExerciseResponse.class);
            response = responseEntity.entity();
            recordLlmUsage(LlmOperation.GENERATE_EXERCISE, responseEntity.response());
        } catch (Exception e) {
            recordLlmError(LlmOperation.GENERATE_EXERCISE, LlmMetrics.REASON_TRANSPORT);
            log.error("AI exercise generation failed for type={}, topic={}", command.type(), displayTopic, e);
            throw new ExerciseGenerationException(
                    "AI exercise generation failed for type=" + command.type() + ", topic=" + displayTopic, e);
        } finally {
            sample.stop(llmTimer(LlmOperation.GENERATE_EXERCISE));
        }

        if (!isValid(response, command.type())) {
            recordLlmError(LlmOperation.GENERATE_EXERCISE, LlmMetrics.REASON_INVALID_RESPONSE);
            log.warn("AI returned null/invalid response for type={}, topic={}", command.type(), displayTopic);
            throw new ExerciseGenerationException(
                    "AI returned null/invalid response for type=" + command.type() + ", topic=" + displayTopic);
        }

        var content = buildContent(response.items());
        var expectedAnswers = response.items().stream()
                .map(AiExerciseItem::correctAnswer)
                .toList();
        var items = response.items().stream()
                .map(item -> new ExerciseItem(item.sentence(), item.options(), item.correctAnswer()))
                .toList();

        log.info("Generated exercise: type={}, items={}", command.type(), response.items().size());
        return new ExerciseDraft(content, expectedAnswers, items);
    }

    private String topicGuidance(ExerciseTopic topic) {
        if (topic instanceof CatalogTopic catalog) {
            var fragment = loadFragment(catalog.slug());
            if (fragment == null || fragment.isBlank()) {
                log.warn("No prompt fragment for active topic '{}', using base prompt", catalog.slug());
                return "";
            }
            return fragment;
        }
        return "";
    }

    private static boolean hasThematicTopic(GenerateExerciseCommand command) {
        return command.thematicTopic() != null && !command.thematicTopic().isBlank();
    }

    private static boolean hasRemark(GenerateExerciseCommand command) {
        return command.remark() != null && !command.remark().isBlank();
    }

    private String selectSystemPrompt(ExerciseType type) {
        return switch (type) {
            case FILL_IN_THE_BLANK -> loadPrompt(FILL_IN_BLANK_PROMPT);
            case MULTIPLE_CHOICE -> loadPrompt(MULTIPLE_CHOICE_PROMPT);
        };
    }

    private static String loadPrompt(String name) {
        return loadResource(PROMPTS_PATH + name, "Prompt");
    }

    private String loadFragment(String slug) {
        var path = TOPIC_FRAGMENTS_PATH + slug + ".txt";
        try (InputStream in = SpringAiExerciseGenerator.class.getResourceAsStream(path)) {
            if (in == null) {
                return null;
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            log.warn("Failed to load prompt fragment for slug '{}': {}", slug, e.getMessage());
            return null;
        }
    }

    private static String loadResource(String path, String kind) {
        try (var in = SpringAiExerciseGenerator.class.getResourceAsStream(path)) {
            if (in == null) {
                throw new IllegalStateException(kind + " resource not found: " + path);
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalStateException("Failed to load " + kind + ": " + path, e);
        }
    }

    private boolean isValid(AiExerciseResponse response, ExerciseType type) {
        if (response == null || response.items() == null || response.items().isEmpty()) {
            return false;
        }
        return response.items().stream()
                .allMatch(item -> item != null
                        && item.sentence() != null && !item.sentence().isBlank()
                        && item.correctAnswer() != null && !item.correctAnswer().isBlank()
                        && optionsValid(item, type));
    }

    private boolean optionsValid(AiExerciseItem item, ExerciseType type) {
        if (type == ExerciseType.FILL_IN_THE_BLANK) {
            return item.options() == null || item.options().isEmpty();
        }
        return item.options() != null
                && item.options().size() == 4
                && item.options().stream().allMatch(o -> o != null && !o.isBlank())
                && item.options().contains(item.correctAnswer());
    }

    private Timer llmTimer(LlmOperation operation) {
        return Timer.builder(LlmMetrics.CALL_TIMER)
                .tag(LlmMetrics.OPERATION_TAG, operation.tagValue())
                .publishPercentileHistogram()
                .register(meterRegistry);
    }

    private void recordLlmError(LlmOperation operation, String reason) {
        Counter.builder(LlmMetrics.CALL_ERRORS)
                .tag(LlmMetrics.OPERATION_TAG, operation.tagValue())
                .tag(LlmMetrics.REASON_TAG, reason)
                .register(meterRegistry)
                .increment();
    }

    private void recordLlmUsage(LlmOperation operation, ChatResponse chatResponse) {
        if (chatResponse == null || chatResponse.getMetadata() == null) {
            llmUsageRecorder.record(operation, null);
            return;
        }
        var metadata = chatResponse.getMetadata();
        var usage = metadata.getUsage();
        var inputTokens = usage == null ? null : usage.getPromptTokens();
        var outputTokens = usage == null ? null : usage.getCompletionTokens();
        llmUsageRecorder.record(operation, new LlmUsage(inputTokens, outputTokens, metadata.getModel()));
    }

    private String buildContent(List<AiExerciseItem> items) {
        var sb = new StringBuilder();
        for (var i = 0; i < items.size(); i++) {
            var item = items.get(i);
            if (i > 0) {
                sb.append("\n");
            }
            sb.append(i + 1).append(". ").append(item.sentence());
            if (item.options() != null && !item.options().isEmpty()) {
                var letters = new char[]{'A',
                        'B',
                        'C',
                        'D'};
                for (var j = 0; j < item.options().size(); j++) {
                    sb.append("\n").append(letters[j]).append(") ").append(item.options().get(j));
                }
            }
        }
        return sb.toString();
    }

}
