package com.hydroyura.eta.exercise.application.prompt;

import com.hydroyura.eta.exercise.application.config.properties.ExerciseGenerationProperties;
import com.hydroyura.eta.exercise.application.port.LlmRequest;
import com.hydroyura.eta.exercise.application.port.WordData;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.stream.Collectors;
import org.springframework.util.StringUtils;

/**
 * Собирает запрос к LLM из слоёв: {@code system = Core + Exercise Type + Grammar Topic},
 * {@code user = Task · Grammar topic (+scope) · Language level · General topic · Teacher revision feedback ·
 * Target vocabulary · Previous-attempt problems}.
 *
 * <p>Тексты слоёв — ресурсы ({@link PromptResources}) и спецификация темы ({@link TopicSpecRenderer}); здесь
 * только порядок и подстановки. Шаблонизатор не используется: фигурные скобки в JSON-примерах и во вводе
 * учителя проходят дословно. Для «своей темы» слой 3 отсутствует. Ввод учителя (тематика, замечание, своя тема)
 * попадает только в user-сообщение.</p>
 */
public class PromptAssembler {

    static final int MAX_PROBLEM_LINES = 10;

    private final PromptResources resources;

    private final ExerciseGenerationProperties properties;

    public PromptAssembler(PromptResources resources, ExerciseGenerationProperties properties) {
        this.resources = Objects.requireNonNull(resources, "resources must not be null");
        this.properties = Objects.requireNonNull(properties, "properties must not be null");
    }

    public LlmRequest assemble(PromptContext context) {
        Objects.requireNonNull(context, "context must not be null");
        return new LlmRequest(system(context), user(context));
    }

    private String system(PromptContext context) {
        var system = new StringBuilder();
        system.append("=== CORE ===\n").append(resources.core());
        system.append("\n\n=== EXERCISE TYPE: ").append(context.type().label().toUpperCase(Locale.ROOT))
                .append(" ===\n").append(resources.typeRules(context.type()));
        if (context.topic().hasGrammarTopic()) {
            context.topic().spec().ifPresent(spec -> system
                    .append("\n\n=== GRAMMAR TOPIC: ").append(context.topic().name()).append(" ===\n")
                    .append(TopicSpecRenderer.render(spec)));
        }
        return system.toString();
    }

    private String user(PromptContext context) {
        var count = context.sentenceCount();
        var sections = new ArrayList<String>();
        sections.add("Task: generate exactly " + count + " items.");

        if (context.topic().hasGrammarTopic()) {
            var grammar = new StringBuilder("Grammar topic: ").append(context.topic().name());
            context.topic().scopeFor(context.level()).ifPresent(scope -> grammar
                    .append("\nGrammar scope for level ").append(scope.level()).append(": ")
                    .append(scope.text().strip()));
            sections.add(grammar.toString());
        }

        sections.add("Language level: " + context.level() + " — every sentence at most "
                + properties.maxSentenceWords(context.level()) + " words.");
        if (StringUtils.hasText(context.thematicTopic())) {
            sections.add("General topic: " + context.thematicTopic().strip());
        }
        if (StringUtils.hasText(context.remark())) {
            sections.add("Teacher revision feedback (apply to the new version): " + context.remark().strip());
        }
        sections.add(vocabulary(context.words()));
        if (!context.previousProblems().isEmpty()) {
            sections.add(previousProblems(context.previousProblems(), count));
        }
        return String.join("\n\n", sections);
    }

    private static String vocabulary(Collection<WordData> words) {
        if (words.isEmpty()) {
            return "Target vocabulary: none (build sentences using only the grammar topic)";
        }
        return "Target vocabulary (context only, NOT the answer):\n" + words.stream()
                .sorted(Comparator.comparing(WordData::value, String.CASE_INSENSITIVE_ORDER)
                        .thenComparing(WordData::value))
                .map(PromptAssembler::wordLine)
                .collect(Collectors.joining("\n"));
    }

    private static String wordLine(WordData word) {
        var line = "  - " + word.value() + " (" + word.partOfSpeech() + ")";
        return word.translations().isEmpty() ? line : line + ": " + String.join(", ", word.translations());
    }

    private static String previousProblems(List<String> problems, int count) {
        return "Previous attempt was rejected. Fix these problems:\n"
                + problems.stream().limit(MAX_PROBLEM_LINES).map(problem -> "- " + problem)
                        .collect(Collectors.joining("\n"))
                + "\nGenerate the full set of " + count + " items again.";
    }
}
