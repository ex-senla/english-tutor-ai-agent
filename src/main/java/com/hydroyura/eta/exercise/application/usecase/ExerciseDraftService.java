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
import com.hydroyura.eta.exercise.application.type.ExerciseTypeContract;
import com.hydroyura.eta.exercise.application.type.ExerciseTypeContracts;
import com.hydroyura.eta.exercise.application.type.LlmResponseFormatException;
import com.hydroyura.eta.exercise.application.validation.ExerciseValidator;
import com.hydroyura.eta.exercise.application.validation.Violation;
import com.hydroyura.eta.exercise.application.validation.ViolationCode;
import com.hydroyura.eta.exercise.domain.topic.CefrLevel;
import com.hydroyura.eta.shared.api.LlmMetrics;
import com.hydroyura.eta.shared.api.LlmOperation;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;

/**
 * Сборка запроса, вызов LLM, разбор и валидация результата с ограниченным validation-retry (design D8).
 *
 * <p>Повторяется <b>только</b> невалидный ответ ({@code invalid_response}) или нарушения валидации
 * ({@code validation_failed}): в повторный запрос добавляется блок нарушений предыдущей попытки.
 * Транспортные ошибки/таймаут (исключение порта {@link ExerciseLlmClient}), доступ и каталог не
 * повторяются — исключение пробрасывается сразу. Повторы не расходуют квоту {@code GENERATE} (квота
 * считается на уровне действия, а не вызова провайдера).</p>
 */
@Slf4j
public class ExerciseDraftService {

    private static final LlmOperation OPERATION = LlmOperation.GENERATE_EXERCISE;

    /** Метрика исходной (до перестановки) позиции правильного варианта MC (D24). */
    static final String MC_ANSWER_POSITION = "eta.exercise.mc.answer_position";

    private final PromptAssembler assembler;

    private final ExerciseLlmClient llmClient;

    private final ExerciseTypeContracts contracts;

    private final ExerciseValidator validator;

    private final ExerciseGenerationProperties properties;

    private final MeterRegistry meterRegistry;

    public ExerciseDraftService(PromptAssembler assembler, ExerciseLlmClient llmClient,
            ExerciseTypeContracts contracts, ExerciseValidator validator,
            ExerciseGenerationProperties properties, MeterRegistry meterRegistry) {
        this.assembler = Objects.requireNonNull(assembler, "assembler must not be null");
        this.llmClient = Objects.requireNonNull(llmClient, "llmClient must not be null");
        this.contracts = Objects.requireNonNull(contracts, "contracts must not be null");
        this.validator = Objects.requireNonNull(validator, "validator must not be null");
        this.properties = Objects.requireNonNull(properties, "properties must not be null");
        this.meterRegistry = Objects.requireNonNull(meterRegistry, "meterRegistry must not be null");
        if (properties.getMaxAttempts() < 1 || properties.getMaxAttempts() > 3) {
            throw new IllegalArgumentException(
                    "eta.exercise.generation.max-attempts must be between 1 and 3, was "
                            + properties.getMaxAttempts());
        }
    }

    public ExerciseDraft generate(GenerateExerciseCommand command, PromptTopic topic, Set<WordData> words) {
        Objects.requireNonNull(command, "command must not be null");
        Objects.requireNonNull(topic, "topic must not be null");
        Objects.requireNonNull(words, "words must not be null");

        var contract = contracts.forType(command.type());
        var level = CefrLevel.parse(command.cefrLevel());
        var count = effectiveCount(command);
        var topicSpec = topic.spec().orElse(null);

        List<String> previousProblems = List.of();
        String lastSummary = null;

        for (var attempt = 1; attempt <= properties.getMaxAttempts(); attempt++) {
            var request = assembler.assemble(PromptContext.builder(command.type(), topic, level)
                    .sentenceCount(count)
                    .thematicTopic(command.thematicTopic())
                    .remark(command.remark())
                    .words(words)
                    .previousProblems(previousProblems)
                    .build());

            log.info("Generating {} exercise on topic '{}' (attempt {}/{})", command.type(), topic.label(), attempt,
                    properties.getMaxAttempts());
            var completion = llmClient.complete(request);

            List<CandidateItem> items;
            try {
                items = contract.parse(completion.text());
            } catch (LlmResponseFormatException e) {
                var summary = "invalid response: " + e.getMessage();
                recordError(LlmMetrics.REASON_INVALID_RESPONSE);
                log.warn("AI returned invalid response for type={}, topic={}: {}", command.type(), topic.label(),
                        e.getMessage());
                previousProblems = List.of(new Violation(ViolationCode.INVALID_RESPONSE, null,
                        "The response is not valid JSON in the required format: " + e.getMessage()).message());
                lastSummary = summary;
                continue;
            }

            var report = validator.validate(command.type(), items, topicSpec, level, count);
            if (report.ok()) {
                recordAnswerPositions(items);
                items = contract.normalize(items);
                log.info("Generated exercise: type={}, items={}", command.type(), items.size());
                return draft(contract, items);
            }

            var summary = "violations: " + report.violations().stream()
                    .map(Violation::code).map(ViolationCode::name).distinct().sorted()
                    .collect(Collectors.joining(", "));
            recordError(LlmMetrics.REASON_VALIDATION_FAILED);
            log.warn("AI returned invalid exercise for type={}, topic={}: {}", command.type(), topic.label(),
                    report.messages());
            previousProblems = report.messages();
            lastSummary = summary;
        }

        throw new ExerciseGenerationException("AI failed to generate a valid " + command.type() + " exercise on topic '"
                + topic.label() + "' after " + properties.getMaxAttempts() + " attempt(s): " + lastSummary);
    }

    /**
     * Эффективное число пунктов: {@code min(sentence-count, itemCount)} для режима «Повторение»
     * и {@code sentence-count} для обычного потока ({@code itemCount == null}, issue #102, design D15).
     */
    private int effectiveCount(GenerateExerciseCommand command) {
        var count = command.itemCount() == null
                ? properties.getSentenceCount()
                : Math.min(properties.getSentenceCount(), command.itemCount());
        if (count < 1) {
            throw new IllegalArgumentException("Effective item count must be positive, was " + count);
        }
        return count;
    }

    private static ExerciseDraft draft(ExerciseTypeContract contract, List<CandidateItem> items) {
        return new ExerciseDraft(contract.renderContent(items),
                items.stream().map(CandidateItem::answer).toList(),
                items.stream().map(item -> new ExerciseItem(item.sentence(), item.options(), item.answer()))
                        .toList());
    }

    /** Пишет исходную позицию правильного варианта (для пунктов с вариантами) до перестановки (D24). */
    private void recordAnswerPositions(List<CandidateItem> items) {
        for (var item : items) {
            if (item.options().isEmpty()) {
                continue;
            }
            var position = item.options().indexOf(item.answer());
            if (position >= 0) {
                Counter.builder(MC_ANSWER_POSITION)
                        .tag("position", String.valueOf(position))
                        .register(meterRegistry)
                        .increment();
            }
        }
    }

    private void recordError(String reason) {
        Counter.builder(LlmMetrics.CALL_ERRORS)
                .tag(LlmMetrics.OPERATION_TAG, OPERATION.tagValue())
                .tag(LlmMetrics.REASON_TAG, reason)
                .register(meterRegistry)
                .increment();
    }
}
