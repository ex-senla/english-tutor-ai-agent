package com.hydroyura.eta.exercise.application.usecase;

import com.hydroyura.eta.exercise.api.exercise.ExerciseGenerationException;
import com.hydroyura.eta.exercise.api.exercise.ExerciseItem;
import com.hydroyura.eta.exercise.api.exercise.GenerateExerciseCommand;
import com.hydroyura.eta.exercise.application.config.properties.ExerciseGenerationProperties;
import com.hydroyura.eta.exercise.application.port.ExerciseDraft;
import com.hydroyura.eta.exercise.application.port.ExerciseLlmClient;
import com.hydroyura.eta.exercise.application.port.WordData;
import com.hydroyura.eta.exercise.application.prompt.PromptAssembler;
import com.hydroyura.eta.exercise.application.prompt.PromptContext;
import com.hydroyura.eta.exercise.application.prompt.PromptTopic;
import com.hydroyura.eta.exercise.application.type.CandidateItem;
import com.hydroyura.eta.exercise.application.type.ExerciseTypeContracts;
import com.hydroyura.eta.exercise.application.type.LlmResponseFormatException;
import com.hydroyura.eta.exercise.domain.topic.CefrLevel;
import com.hydroyura.eta.shared.api.LlmMetrics;
import com.hydroyura.eta.shared.api.LlmOperation;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import lombok.extern.slf4j.Slf4j;

/**
 * Один проход генерации: сборка запроса → вызов LLM → разбор по контракту типа → структурная проверка →
 * {@link ExerciseDraft}. Одна попытка: повторы и полный конвейер проверок добавляются отдельно; ошибка
 * транспорта проходит без изменений, нераспознанный/неструктурный ответ — контролируемая
 * {@link ExerciseGenerationException} и метрика {@code eta.llm.call.errors{reason=invalid_response}}.
 *
 * <p>Не знает о доступе к теме и каталоге: тему приходит уже разрешённой ({@link PromptTopic}).</p>
 */
@Slf4j
public class ExerciseDraftService {

    private static final LlmOperation OPERATION = LlmOperation.GENERATE_EXERCISE;

    private final PromptAssembler assembler;

    private final ExerciseLlmClient llmClient;

    private final ExerciseTypeContracts contracts;

    private final ExerciseGenerationProperties properties;

    private final MeterRegistry meterRegistry;

    public ExerciseDraftService(PromptAssembler assembler, ExerciseLlmClient llmClient,
            ExerciseTypeContracts contracts, ExerciseGenerationProperties properties, MeterRegistry meterRegistry) {
        this.assembler = Objects.requireNonNull(assembler, "assembler must not be null");
        this.llmClient = Objects.requireNonNull(llmClient, "llmClient must not be null");
        this.contracts = Objects.requireNonNull(contracts, "contracts must not be null");
        this.properties = Objects.requireNonNull(properties, "properties must not be null");
        this.meterRegistry = Objects.requireNonNull(meterRegistry, "meterRegistry must not be null");
    }

    public ExerciseDraft generate(GenerateExerciseCommand command, PromptTopic topic, Set<WordData> words) {
        Objects.requireNonNull(command, "command must not be null");
        Objects.requireNonNull(topic, "topic must not be null");
        Objects.requireNonNull(words, "words must not be null");

        var contract = contracts.forType(command.type());
        var request = assembler.assemble(PromptContext.builder(command.type(), topic,
                CefrLevel.parse(command.cefrLevel()))
                .sentenceCount(properties.getSentenceCount())
                .thematicTopic(command.thematicTopic())
                .remark(command.remark())
                .words(words)
                .build());

        log.info("Generating {} exercise on topic '{}' with {} words", command.type(), topic.name(), words.size());
        var completion = llmClient.complete(request);

        List<CandidateItem> items;
        try {
            items = contract.parse(completion.text());
        } catch (LlmResponseFormatException e) {
            throw invalidResponse(command, topic, e.getMessage(), e);
        }
        var problems = contract.checkStructure(items);
        if (!problems.isEmpty()) {
            throw invalidResponse(command, topic, String.join("; ", problems), null);
        }

        log.info("Generated exercise: type={}, items={}", command.type(), items.size());
        return new ExerciseDraft(contract.renderContent(items),
                items.stream().map(CandidateItem::answer).toList(),
                items.stream().map(item -> new ExerciseItem(item.sentence(), item.options(), item.answer()))
                        .toList());
    }

    private ExerciseGenerationException invalidResponse(GenerateExerciseCommand command, PromptTopic topic,
            String reason, Throwable cause) {
        Counter.builder(LlmMetrics.CALL_ERRORS)
                .tag(LlmMetrics.OPERATION_TAG, OPERATION.tagValue())
                .tag(LlmMetrics.REASON_TAG, LlmMetrics.REASON_INVALID_RESPONSE)
                .register(meterRegistry)
                .increment();
        log.warn("AI returned invalid response for type={}, topic={}: {}", command.type(), topic.name(), reason);
        var message = "AI returned invalid response for type=" + command.type() + ", topic=" + topic.name() + ": "
                + reason;
        return cause == null ? new ExerciseGenerationException(message)
                : new ExerciseGenerationException(message, cause);
    }
}
