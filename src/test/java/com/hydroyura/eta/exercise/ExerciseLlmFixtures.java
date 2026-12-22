package com.hydroyura.eta.exercise;

import com.hydroyura.eta.exercise.api.exercise.ExerciseType;
import com.hydroyura.eta.exercise.application.config.properties.ExerciseGenerationProperties;
import com.hydroyura.eta.exercise.application.port.ExerciseLlmClient;
import com.hydroyura.eta.exercise.application.port.LlmCompletion;
import com.hydroyura.eta.exercise.application.port.LlmRequest;
import com.hydroyura.eta.exercise.application.prompt.PromptAssembler;
import com.hydroyura.eta.exercise.application.prompt.PromptResources;
import com.hydroyura.eta.exercise.application.topic.GrammarTopicCatalog;
import com.hydroyura.eta.exercise.application.type.ExerciseTypeContracts;
import com.hydroyura.eta.exercise.application.type.GapFillContract;
import com.hydroyura.eta.exercise.application.type.MultipleChoiceContract;
import com.hydroyura.eta.exercise.application.validation.ExerciseValidator;
import com.hydroyura.eta.exercise.application.usecase.ExerciseDraftService;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import tools.jackson.databind.json.JsonMapper;

/**
 * Общая фабрика ответов «LLM» для тестов: валидный JSON Gap Fill / Multiple Choice на N пунктов
 * (N = {@code eta.exercise.generation.sentence-count}, по умолчанию {@link #DEFAULT_COUNT}) и сборка реального
 * {@link ExerciseDraftService} поверх подставного {@link ExerciseLlmClient}.
 *
 * <p>Пункты пула различаются предложением, ответом и (для MC) вариантами, содержат подсказку-лемму у
 * знаменательных ответов Gap Fill и укладываются в лимит длины A1: stub на уровне порта проходит и текущую
 * структурную проверку, и более строгий конвейер валидации без правок E2E-тестов.</p>
 */
public final class ExerciseLlmFixtures {

    public static final int DEFAULT_COUNT = 5;

    private static final JsonMapper MAPPER = JsonMapper.builder().build();

    /** Пара «предложение — ответ» Gap Fill. */
    public record GapFillItem(String sentence, String answer) {
    }

    /** Пункт Multiple Choice: предложение, четыре варианта, ответ — точный текст одного из них. */
    public record ChoiceItem(String sentence, List<String> options, String answer) {
    }

    private static final List<GapFillItem> GAP_FILL_POOL = List.of(
            new GapFillItem("She ___ (go) to work every day.", "goes"),
            new GapFillItem("___ your brother like pizza?", "Does"),
            new GapFillItem("They ___ (play) football on Sundays.", "play"),
            new GapFillItem("My sister ___ (study) in the library.", "studies"),
            new GapFillItem("We ___ (not watch) TV in the morning.", "do not watch"),
            new GapFillItem("He ___ (have) breakfast at seven.", "has"),
            new GapFillItem("The shop ___ (open) at nine.", "opens"),
            new GapFillItem("I ___ (read) a book every night.", "read"),
            new GapFillItem("Our teacher ___ (speak) very slowly.", "speaks"),
            new GapFillItem("___ they live near the school?", "Do"));

    private static final List<ChoiceItem> CHOICE_POOL = List.of(
            new ChoiceItem("She ___ to work every day.", List.of("go", "goes", "going", "gone"), "goes"),
            new ChoiceItem("They ___ football on Sundays.", List.of("plays", "play", "playing", "are play"),
                    "play"),
            new ChoiceItem("My sister ___ in the library.", List.of("study", "studying", "studies", "studied"),
                    "studies"),
            new ChoiceItem("He ___ breakfast at seven.", List.of("have", "has", "having", "haves"), "has"),
            new ChoiceItem("The shop ___ at nine.", List.of("open", "opening", "opened", "opens"), "opens"),
            new ChoiceItem("I ___ a book every night.", List.of("reads", "reading", "read", "am read"), "read"),
            new ChoiceItem("Our teacher ___ very slowly.", List.of("speak", "speaks", "speaking", "spoke"),
                    "speaks"),
            new ChoiceItem("We ___ TV in the morning.", List.of("watch", "watches", "watching", "watched"),
                    "watch"),
            new ChoiceItem("Water ___ at one hundred degrees.", List.of("boil", "boils", "boiling", "boiled"),
                    "boils"),
            new ChoiceItem("The train ___ at noon.", List.of("leave", "leaving", "leaves", "left"), "leaves"));

    private ExerciseLlmFixtures() {
    }

    /** Валидный ответ нужного типа на {@code count} пунктов. */
    public static String json(ExerciseType type, int count) {
        return switch (type) {
            case FILL_IN_THE_BLANK -> gapFillJson(count);
            case MULTIPLE_CHOICE -> multipleChoiceJson(count);
        };
    }

    /**
     * Тема каталога из собранного запроса к LLM (по имени листа в system-промпте); fallback —
     * {@code present-simple}. Единая реализация для E2E-стабов (устраняет дубль {@code topicSlug} в
     * {@code ExerciseSteps} и {@code TopicAccessIntegrationTest}, #166 PR-5, F-4).
     */
    public static String topicSlug(LlmRequest request, GrammarTopicCatalog catalog) {
        for (var leaf : catalog.visibleLeaves()) {
            if (request.systemPrompt().contains("=== GRAMMAR TOPIC: " + leaf.name() + " ===")) {
                return leaf.slug();
            }
        }
        return "present-simple";
    }

    public static LlmCompletion completion(ExerciseType type, int count) {
        return new LlmCompletion(json(type, count));
    }

    /** Валидный Gap Fill на {@code count} пунктов (при count > 10 пул повторяется с номером в предложении). */
    public static String gapFillJson(int count) {
        var items = new ArrayList<GapFillItem>();
        for (var i = 0; i < count; i++) {
            var base = GAP_FILL_POOL.get(i % GAP_FILL_POOL.size());
            items.add(i < GAP_FILL_POOL.size() ? base
                    : new GapFillItem(base.sentence() + " set " + (i + 1) + ".", base.answer()));
        }
        return gapFillJson(items);
    }

    /** Gap Fill на {@code count} пунктов, где первый — заданный, остальные — из пула (без повторов первого). */
    public static String gapFillJson(String firstSentence, String firstAnswer, int count) {
        var items = new ArrayList<GapFillItem>();
        items.add(new GapFillItem(firstSentence, firstAnswer));
        GAP_FILL_POOL.stream()
                .filter(item -> !item.sentence().equals(firstSentence) && !item.answer().equals(firstAnswer))
                .limit(Math.max(0, count - 1))
                .forEach(items::add);
        return gapFillJson(items);
    }

    public static String gapFillJson(List<GapFillItem> items) {
        var maps = new ArrayList<Map<String, Object>>();
        for (var item : items) {
            var map = new LinkedHashMap<String, Object>();
            map.put("sentence", item.sentence());
            map.put("answer", item.answer());
            maps.add(map);
        }
        return write(maps);
    }

    public static String multipleChoiceJson(int count) {
        var items = new ArrayList<ChoiceItem>();
        for (var i = 0; i < count; i++) {
            var base = CHOICE_POOL.get(i % CHOICE_POOL.size());
            items.add(i < CHOICE_POOL.size() ? base
                    : new ChoiceItem(base.sentence() + " set " + (i + 1) + ".", base.options(), base.answer()));
        }
        return multipleChoiceJson(items);
    }

    public static String multipleChoiceJson(List<ChoiceItem> items) {
        var maps = new ArrayList<Map<String, Object>>();
        for (var item : items) {
            var map = new LinkedHashMap<String, Object>();
            map.put("sentence", item.sentence());
            map.put("options", item.options());
            map.put("answer", item.answer());
            maps.add(map);
        }
        return write(maps);
    }

    /** Валидный ответ нужного типа на {@code count} пунктов для заданной темы (ответы из корпуса «верных форм»). */
    public static LlmCompletion completionForTopic(ExerciseType type, int count, String slug) {
        return new LlmCompletion(jsonForTopic(type, count, slug));
    }

    public static String jsonForTopic(ExerciseType type, int count, String slug) {
        return switch (type) {
            case FILL_IN_THE_BLANK -> gapFillJsonForTopic(slug, count);
            case MULTIPLE_CHOICE -> multipleChoiceJsonForTopic(slug, count);
        };
    }

    public static String gapFillJsonForTopic(String slug, int count) {
        var answers = topicAnswers(slug, count);
        var items = new ArrayList<GapFillItem>();
        for (var i = 0; i < answers.size(); i++) {
            var answer = answers.get(i);
            var sentence = "In lesson number " + (i + 1) + " the learners ___ (" + answer + ") this form.";
            items.add(new GapFillItem(sentence, answer));
        }
        return gapFillJson(items);
    }

    public static String multipleChoiceJsonForTopic(String slug, int count) {
        var answers = topicAnswers(slug, count);
        var items = new ArrayList<ChoiceItem>();
        for (var i = 0; i < answers.size(); i++) {
            var answer = answers.get(i);
            var options = List.of(answer, "distractor a" + (i + 1), "distractor b" + (i + 1),
                    "distractor c" + (i + 1));
            items.add(new ChoiceItem("In lesson number " + (i + 1) + " the learners ___ this form.", options,
                    answer));
        }
        return multipleChoiceJson(items);
    }

    /** Первый верный ответ из корпуса темы (для сильного E2E-ассерта ответа ревью). */
    public static String firstAnswerForTopic(String slug) {
        return topicAnswers(slug, 1).getFirst();
    }

    /** Первые {@code count} различных верных ответов из корпуса темы (без разделителей/скобок и ≤ 4 слов). */
    private static List<String> topicAnswers(String slug, int count) {
        var path = "/exercise/topics/answer-corpus/" + slug + ".txt";
        try (var in = ExerciseLlmFixtures.class.getResourceAsStream(path)) {
            if (in == null) {
                throw new IllegalStateException("No answer corpus for topic " + slug + " at " + path);
            }
            var answers = new ArrayList<String>();
            new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8).lines()
                    .filter(line -> line.startsWith("+ "))
                    .map(line -> line.substring(2).trim())
                    .filter(answer -> !answer.isBlank())
                    .filter(answer -> !answer.contains("/") && !answer.contains(" or ") && !answer.contains("("))
                    .filter(answer -> answer.split("\\s+").length <= 4)
                    .forEach(answer -> {
                        if (answers.size() < count
                                && answers.stream().noneMatch(existing -> existing.toLowerCase().equals(
                                        answer.toLowerCase()))) {
                            answers.add(answer);
                        }
                    });
            if (answers.size() < count) {
                throw new IllegalStateException("Not enough distinct corpus answers for topic " + slug
                        + ": needed " + count + " but found " + answers.size());
            }
            return answers;
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Реальный {@link ExerciseDraftService} с настоящими контрактами/промптами поверх подставного клиента LLM. */
    public static ExerciseDraftService draftService(ExerciseLlmClient client) {
        return draftService(client, new SimpleMeterRegistry());
    }

    public static ExerciseDraftService draftService(ExerciseLlmClient client,
            io.micrometer.core.instrument.MeterRegistry meterRegistry) {
        var properties = new ExerciseGenerationProperties();
        var contracts = new ExerciseTypeContracts(List.of(new GapFillContract(), new MultipleChoiceContract()));
        var assembler = new PromptAssembler(new PromptResources(contracts), properties);
        var validator = new ExerciseValidator(contracts, properties);
        return new ExerciseDraftService(assembler, client, contracts, validator, properties, meterRegistry);
    }

    private static String write(List<Map<String, Object>> items) {
        return MAPPER.writeValueAsString(Map.of("items", items));
    }
}
