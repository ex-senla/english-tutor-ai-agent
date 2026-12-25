package com.hydroyura.eta.exercise.application.usecase;

import com.hydroyura.eta.exercise.api.exercise.CatalogTopic;
import com.hydroyura.eta.exercise.api.exercise.CustomTopic;
import com.hydroyura.eta.exercise.api.exercise.ExerciseGenerationException;
import com.hydroyura.eta.exercise.api.exercise.ExerciseItem;
import com.hydroyura.eta.exercise.api.exercise.ExerciseTopic;
import com.hydroyura.eta.exercise.api.exercise.GenerateExerciseCommand;
import com.hydroyura.eta.exercise.api.exercise.NoTopic;
import com.hydroyura.eta.exercise.api.exercise.ReviewTopic;
import com.hydroyura.eta.exercise.api.exercise.TopicUnavailableException;
import com.hydroyura.eta.exercise.application.port.ExerciseDraft;
import com.hydroyura.eta.exercise.application.port.WordData;
import com.hydroyura.eta.exercise.application.prompt.PromptTopic;
import com.hydroyura.eta.exercise.application.topic.GrammarTopicCatalog;
import com.hydroyura.eta.exercise.application.type.CandidateItem;
import com.hydroyura.eta.exercise.application.type.ExerciseTypeContract;
import com.hydroyura.eta.exercise.application.type.ExerciseTypeContracts;
import com.hydroyura.eta.exercise.application.validation.ExerciseValidator;
import com.hydroyura.eta.exercise.domain.topic.CefrLevel;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Единая точка сборки черновика упражнения (issue #103, design D3): LLM-ветка
 * ({@link ExerciseDraftService} с резолвом {@link PromptTopic}) либо детерминированная
 * ({@code composeDeterministic} контракта + {@link ExerciseValidator}). Общий поток не ветвится по
 * конкретным значениям типа: выбор ветки определяется признаком {@link ExerciseTypeContract#usesLlm()}.
 */
public class ExerciseDraftComposer {

    private final ExerciseTypeContracts contracts;

    private final ExerciseDraftService draftService;

    private final ExerciseValidator validator;

    private final GrammarTopicCatalog topicCatalog;

    public ExerciseDraftComposer(ExerciseTypeContracts contracts, ExerciseDraftService draftService,
            ExerciseValidator validator, GrammarTopicCatalog topicCatalog) {
        this.contracts = Objects.requireNonNull(contracts, "contracts must not be null");
        this.draftService = Objects.requireNonNull(draftService, "draftService must not be null");
        this.validator = Objects.requireNonNull(validator, "validator must not be null");
        this.topicCatalog = Objects.requireNonNull(topicCatalog, "topicCatalog must not be null");
    }

    public ExerciseDraft compose(GenerateExerciseCommand command, Set<WordData> words) {
        Objects.requireNonNull(command, "command must not be null");
        Objects.requireNonNull(words, "words must not be null");

        var contract = contracts.forType(command.type());
        if (contract.usesLlm()) {
            return draftService.generate(command, promptTopic(command.topic()), words);
        }
        return composeDeterministic(command, contract, words);
    }

    private ExerciseDraft composeDeterministic(GenerateExerciseCommand command, ExerciseTypeContract contract,
            Set<WordData> words) {
        var items = contract.composeDeterministic(words)
                .orElseThrow(() -> new IllegalStateException("Exercise type " + command.type()
                        + " is deterministic but does not implement composeDeterministic"));
        var level = CefrLevel.parse(command.cefrLevel());
        var report = validator.validate(command.type(), items, null, level, items.size());
        if (!report.ok()) {
            var summary = report.violations().stream()
                    .map(violation -> violation.code().name())
                    .distinct().sorted().collect(Collectors.joining(", "));
            throw new ExerciseGenerationException("deterministic " + command.type()
                    + " exercise is invalid: violations: " + summary);
        }
        return draft(contract, items);
    }

    private static ExerciseDraft draft(ExerciseTypeContract contract, List<CandidateItem> items) {
        return new ExerciseDraft(contract.renderContent(items),
                items.stream().map(CandidateItem::answer).toList(),
                items.stream().map(item -> new ExerciseItem(item.sentence(), item.options(), item.answer()))
                        .toList());
    }

    /**
     * Грамматическая цель для запроса к LLM: тема каталога со спецификацией, «своя тема» только по
     * названию или режим «Повторение» без грамматической темы. «Без темы» в LLM-ветке недостижимо из
     * UI (детерминированные типы туда не идут) — защитный {@link IllegalStateException}.
     */
    private PromptTopic promptTopic(ExerciseTopic topic) {
        return switch (topic) {
            case CustomTopic custom -> PromptTopic.custom(custom.name());
            case ReviewTopic ignored -> PromptTopic.review();
            case NoTopic ignored -> throw new IllegalStateException("No-topic cannot be sent to an LLM");
            case CatalogTopic catalog -> {
                var grammarTopic = topicCatalog.findSelectable(catalog.slug())
                        .orElseThrow(() -> new TopicUnavailableException(catalog.slug()));
                var specification = topicCatalog.topicSpec(catalog.slug())
                        .orElseThrow(() -> new TopicUnavailableException(catalog.slug()));
                yield PromptTopic.catalog(grammarTopic, specification);
            }
        };
    }
}
