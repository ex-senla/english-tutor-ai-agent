package com.hydroyura.eta.dictionary.infrastructure.ai;

import com.hydroyura.eta.dictionary.api.word.PartOfSpeech;
import com.hydroyura.eta.dictionary.api.word.WordPosTranslations;
import com.hydroyura.eta.dictionary.api.word.WordTranslationCommand;
import com.hydroyura.eta.dictionary.api.word.WordTranslator;
import com.hydroyura.eta.dictionary.application.config.properties.WordInfoSpecificationProperties;
import com.hydroyura.eta.dictionary.application.config.properties.WordTranslationProperties;
import com.hydroyura.eta.shared.api.LlmMetrics;
import com.hydroyura.eta.shared.api.LlmOperation;
import com.hydroyura.eta.shared.api.LlmUsage;
import com.hydroyura.eta.shared.infrastructure.metrics.LlmUsageRecorder;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class SpringAiWordTranslator implements WordTranslator {

    private static final String PROMPT_PATH = "/dictionary/prompts/word-translations-system.txt";

    private static final String ONE_SHOT_PROMPT_PATH = "/dictionary/prompts/word-pos-translations-system.txt";

    private final ChatClient chatClient;

    private final WordTranslationProperties properties;

    private final WordInfoSpecificationProperties specificationProperties;

    private final MeterRegistry meterRegistry;

    private final LlmUsageRecorder llmUsageRecorder;

    @Override
    public List<String> translate(WordTranslationCommand command) {
        Objects.requireNonNull(command, "command must not be null");
        Objects.requireNonNull(command.word(), "word must not be null");
        Objects.requireNonNull(command.partOfSpeech(), "partOfSpeech must not be null");

        var count = properties.getVariantCount();
        var systemPrompt = loadPrompt(PROMPT_PATH).replace("{count}", String.valueOf(count));
        var userMessage = "Word: " + command.word() + "\nPart of speech: " + posLabel(command.partOfSpeech());

        var sample = Timer.start(meterRegistry);
        AiTranslationsResponse response;
        try {
            var responseEntity = chatClient.prompt()
                    .system(systemPrompt)
                    .user(userMessage)
                    .call()
                    .responseEntity(AiTranslationsResponse.class);
            response = responseEntity.entity();
            recordLlmUsage(LlmOperation.TRANSLATE_WORD, responseEntity.response());
        } catch (Exception e) {
            recordLlmError(LlmOperation.TRANSLATE_WORD, LlmMetrics.REASON_TRANSPORT);
            log.error("AI word translation failed for word '{}'", command.word(), e);
            return List.of();
        } finally {
            sample.stop(llmTimer(LlmOperation.TRANSLATE_WORD));
        }

        if (response == null || response.translations() == null || response.translations().isEmpty()) {
            recordLlmError(LlmOperation.TRANSLATE_WORD, LlmMetrics.REASON_INVALID_RESPONSE);
            log.warn("AI returned empty translations for word '{}'", command.word());
            return List.of();
        }

        return validate(response.translations());
    }

    @Override
    public WordPosTranslations suggestPosAndTranslations(String word) {
        Objects.requireNonNull(word, "word must not be null");

        var count = properties.getVariantCount();
        var systemPrompt = loadPrompt(ONE_SHOT_PROMPT_PATH).replace("{count}", String.valueOf(count));
        var userMessage = "Word: " + word;

        var sample = Timer.start(meterRegistry);
        AiPosTranslationsResponse response;
        try {
            var responseEntity = chatClient.prompt()
                    .system(systemPrompt)
                    .user(userMessage)
                    .call()
                    .responseEntity(AiPosTranslationsResponse.class);
            response = responseEntity.entity();
            recordLlmUsage(LlmOperation.SUGGEST_POS_TRANSLATIONS, responseEntity.response());
        } catch (Exception e) {
            recordLlmError(LlmOperation.SUGGEST_POS_TRANSLATIONS, LlmMetrics.REASON_TRANSPORT);
            log.error("AI one-shot POS/translations failed for word '{}'", word, e);
            return failure();
        } finally {
            sample.stop(llmTimer(LlmOperation.SUGGEST_POS_TRANSLATIONS));
        }

        if (response == null || response.partOfSpeech() == null) {
            recordLlmError(LlmOperation.SUGGEST_POS_TRANSLATIONS, LlmMetrics.REASON_INVALID_RESPONSE);
            log.warn("AI returned empty one-shot response for word '{}'", word);
            return failure();
        }

        var pos = mapPartOfSpeech(response.partOfSpeech());
        if (pos == null) {
            recordLlmError(LlmOperation.SUGGEST_POS_TRANSLATIONS, LlmMetrics.REASON_INVALID_RESPONSE);
            log.warn("AI returned unknown part of speech '{}' for word '{}'", response.partOfSpeech(), word);
            return failure();
        }

        var translations = response.translations() == null ? List.<String>of() : validate(response.translations());
        if (translations.isEmpty()) {
            recordLlmError(LlmOperation.SUGGEST_POS_TRANSLATIONS, LlmMetrics.REASON_INVALID_RESPONSE);
            log.warn("AI returned no valid translations for word '{}'", word);
            return failure();
        }
        return new WordPosTranslations(pos, translations);
    }

    private WordPosTranslations failure() {
        return new WordPosTranslations(null, List.of());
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

    private PartOfSpeech mapPartOfSpeech(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        return switch (raw.trim().toLowerCase(Locale.ROOT)) {
            case "noun" -> PartOfSpeech.NOUN;
            case "verb" -> PartOfSpeech.VERB;
            case "adjective" -> PartOfSpeech.ADJECTIVE;
            case "expression" -> PartOfSpeech.EXPRESSION;
            default -> null;
        };
    }

    private List<String> validate(List<String> raw) {
        var pattern = Pattern.compile(specificationProperties.getTranslationAllowedPattern());
        var minLength = specificationProperties.getTranslationMinLength();
        var maxLength = specificationProperties.getTranslationMaxLength();
        var limit = properties.getVariantCount();

        var result = new LinkedHashSet<String>();
        for (var translation : raw) {
            if (translation == null || translation.isBlank()) {
                continue;
            }
            var trimmed = translation.trim();
            if (trimmed.length() < minLength || trimmed.length() > maxLength) {
                continue;
            }
            if (!pattern.matcher(trimmed).matches()) {
                continue;
            }
            result.add(trimmed);
            if (result.size() >= limit) {
                break;
            }
        }
        return List.copyOf(result);
    }

    private static String loadPrompt(String path) {
        try (var in = SpringAiWordTranslator.class.getResourceAsStream(path)) {
            if (in == null) {
                throw new IllegalStateException("Prompt resource not found: " + path);
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalStateException("Failed to load prompt: " + path, e);
        }
    }

    private static String posLabel(PartOfSpeech partOfSpeech) {
        return switch (partOfSpeech) {
            case NOUN -> "noun";
            case VERB -> "verb";
            case ADJECTIVE -> "adjective";
            case EXPRESSION -> "expression";
        };
    }
}
