package com.hydroyura.eta.exercise.application.topic;

import com.hydroyura.eta.exercise.domain.topic.CefrLevel;
import com.hydroyura.eta.exercise.domain.topic.GrammarTopic;
import com.hydroyura.eta.exercise.domain.topic.TopicSpecification;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Контентные guard-тесты методических спецификаций 22 опубликованных тем: полнота обязательных
 * полей, покрытие уровней и главное — корпусные тесты якорных шаблонов {@code answerMustNotMatch}
 * (R6, F7): ни один шаблон не отбрасывает слово корпуса «верных ответов» (включая слова-ловушки с
 * тем же суффиксом/началом) и каждая «чужая форма» отбрасывается.
 */
class TopicSpecificationContentTest {

    private static final GrammarTopicCatalog CATALOG = new GrammarTopicCatalog("/exercise/topics/grammar-topics.json");

    private static final List<String> PRESENT_SIMPLE_REQUIRED_VALID = List.of(
            "sing", "bring", "ring", "swing", "wing", "brings", "goes", "studies", "has", "doesn't", "does not",
            "Does", "Do");

    private static final List<String> PRESENT_SIMPLE_REQUIRED_FOREIGN = List.of(
            "was", "will go", "is going", "has gone");

    private record Corpus(List<String> valid, List<String> foreign) {
    }

    static Stream<String> publishedSlugs() {
        return CATALOG.visibleLeaves().stream().map(GrammarTopic::slug);
    }

    private static TopicSpecification spec(String slug) {
        return CATALOG.topicSpec(slug).orElseThrow(() -> new AssertionError("no specification for " + slug));
    }

    private static Corpus corpus(String slug) {
        var path = "/exercise/topics/answer-corpus/" + slug + ".txt";
        try (var in = TopicSpecificationContentTest.class.getResourceAsStream(path)) {
            assertThat(in).as("answer corpus %s", path).isNotNull();
            var valid = new ArrayList<String>();
            var foreign = new ArrayList<String>();
            new String(in.readAllBytes(), StandardCharsets.UTF_8).lines().forEach(line -> {
                if (line.startsWith("+ ")) {
                    valid.add(line.substring(2).trim());
                } else if (line.startsWith("- ")) {
                    foreign.add(line.substring(2).trim());
                } else {
                    assertThat(line).as("corpus line in %s", path).matches("\\s*(#.*)?");
                }
            });
            return new Corpus(valid, foreign);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    @Test
    void shouldCoverExactlyTheTwentyTwoPublishedTopics() {
        assertThat(publishedSlugs()).hasSize(22);
    }

    @Test
    void everyEnabledLeafShouldHaveSpecificationAndCorpus() {
        var enabled = CATALOG.allNodes().stream()
                .filter(GrammarTopic.class::isInstance).map(GrammarTopic.class::cast)
                .filter(GrammarTopic::enabled).toList();

        assertThat(enabled).isNotEmpty().allSatisfy(topic -> {
            assertThat(CATALOG.topicSpec(topic.slug())).as("specification of %s", topic.slug()).isPresent();
            assertThat(TopicSpecificationContentTest.class.getResource(
                    "/exercise/topics/answer-corpus/" + topic.slug() + ".txt"))
                    .as("answer corpus of %s", topic.slug()).isNotNull();
        });
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("publishedSlugs")
    void shouldHaveAllRequiredFieldsWithMinimumCounts(String slug) {
        var spec = spec(slug);

        assertThat(spec.slug()).isEqualTo(slug);
        assertThat(spec.description()).isNotBlank();
        assertThat(spec.learningObjectives()).hasSizeGreaterThanOrEqualTo(2).allSatisfy(text -> assertThat(text)
                .isNotBlank());
        assertThat(spec.grammarRules()).hasSizeGreaterThanOrEqualTo(3).allSatisfy(text -> assertThat(text)
                .isNotBlank());
        assertThat(spec.examples()).hasSizeGreaterThanOrEqualTo(4)
                .allSatisfy(example -> assertThat(example.text()).isNotBlank());
        assertThat(spec.commonErrors()).hasSizeGreaterThanOrEqualTo(2).allSatisfy(error -> {
            assertThat(error.incorrect()).isNotBlank();
            assertThat(error.correct()).isNotBlank().isNotEqualTo(error.incorrect());
            assertThat(error.explanation()).isNotBlank();
        });
        assertThat(spec.constraints().allowed()).isNotEmpty();
        assertThat(spec.constraints().forbidden()).isNotEmpty();
        assertThat(spec.constraints().answerMustNotMatch()).as("at least one answer-form rule").isNotEmpty();
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("publishedSlugs")
    void levelScopeShouldCoverTopicLevelsWhenSeveral(String slug) {
        var topic = CATALOG.findSelectable(slug).orElseThrow();
        var spec = spec(slug);

        if (topic.cefrLevels().size() >= 2) {
            assertThat(spec.levelScope().keySet()).as("levelScope of %s", slug).containsAll(topic.cefrLevels());
        }
        // область применения определена для любого уровня ученика (зажим D19 + ближайший меньший)
        for (var level : CefrLevel.values()) {
            if (!spec.levelScope().isEmpty()) {
                assertThat(spec.scopeFor(topic.clamp(level))).as("scope of %s at %s", slug, level).isPresent();
            }
        }
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("publishedSlugs")
    void shouldNotRejectAnyWordOfValidAnswersCorpus(String slug) {
        var constraints = spec(slug).constraints();

        var rejected = corpus(slug).valid().stream().filter(constraints::forbids).toList();

        assertThat(rejected).as("valid answers wrongly rejected by answerMustNotMatch of %s", slug).isEmpty();
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("publishedSlugs")
    void shouldRejectEveryForeignFormOfCorpus(String slug) {
        var constraints = spec(slug).constraints();

        var accepted = corpus(slug).foreign().stream().filter(form -> !constraints.forbids(form)).toList();

        assertThat(accepted).as("foreign forms not rejected by answerMustNotMatch of %s", slug).isEmpty();
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("publishedSlugs")
    void everyPatternShouldBeExercisedByForeignFormOfCorpus(String slug) {
        var foreign = corpus(slug).foreign();

        for (var pattern : spec(slug).constraints().answerMustNotMatch()) {
            assertThat(foreign).as("a foreign form matching pattern %s of %s (dead pattern otherwise)", pattern, slug)
                    .anyMatch(form -> pattern.matcher(form).find());
        }
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("publishedSlugs")
    void corpusShouldBeRepresentative(String slug) {
        var corpus = corpus(slug);

        assertThat(corpus.valid()).as("valid answers of %s", slug).hasSizeGreaterThanOrEqualTo(8).doesNotContain("");
        assertThat(corpus.foreign()).as("foreign forms of %s", slug).hasSizeGreaterThanOrEqualTo(4).doesNotContain("");
        assertThat(corpus.valid()).doesNotContainAnyElementsOf(corpus.foreign());
    }

    @Test
    void presentSimpleCorpusShouldContainMandatoryTrapsAndForeignForms() {
        var corpus = corpus("present-simple");

        assertThat(corpus.valid()).containsAll(PRESENT_SIMPLE_REQUIRED_VALID);
        assertThat(corpus.foreign()).containsAll(PRESENT_SIMPLE_REQUIRED_FOREIGN);
    }

    @Test
    void presentSimpleShouldNotRejectIngWordsThatAreVerbs() {
        var constraints = spec("present-simple").constraints();

        assertThat(List.of("sing", "bring", "ring", "swing", "wing", "sting", "cling", "fling", "spring", "string"))
                .noneMatch(constraints::forbids);
        assertThat(List.of("going", "working", "is going", "was", "will go", "has gone", "have been"))
                .allMatch(constraints::forbids);
    }

    @Test
    void presentSimpleAndPastSimpleShouldNotRejectRareIngVerbs() {
        for (var slug : List.of("present-simple", "past-simple")) {
            var constraints = spec(slug).constraints();

            assertThat(List.of("sling", "wring", "ping", "ding", "zing")).as("rare -ing verbs in %s", slug)
                    .noneMatch(constraints::forbids);
        }
    }

    @Test
    void presentPerfectShouldNotRejectHadAsPastParticiple() {
        var constraints = spec("present-perfect").constraints();

        assertThat(List.of("had", "has had", "have had", "Had")).noneMatch(constraints::forbids);
        assertThat(List.of("had gone", "had been", "hadn't", "has been working")).allMatch(constraints::forbids);
    }

    @Test
    void prefixIngPatternsShouldNotRejectIngAdjectives() {
        var adjectives = List.of("interesting", "boring", "exciting", "amazing", "tiring", "relaxing", "surprising",
                "frightening");
        var prefixes = java.util.Map.of(
                "future-simple", List.of("will be", "won't be", "shall be"),
                "present-perfect", List.of("have been", "has been"),
                "be-going-to", List.of("am", "is", "are"));

        prefixes.forEach((slug, forms) -> {
            var constraints = spec(slug).constraints();
            for (var prefix : forms) {
                assertThat(adjectives.stream().map(adjective -> prefix + " " + adjective))
                        .as("-ing adjectives after '%s' in %s", prefix, slug).noneMatch(constraints::forbids);
                assertThat(constraints.forbids(prefix + " working")).as("'%s working' in %s", prefix, slug).isTrue();
            }
        });
    }

    @Test
    void patternsShouldBeRejectedWhenUnanchored() {
        // загрузчик отклоняет неякорные шаблоны — продовые данные обязаны быть якорными
        for (var slug : publishedSlugs().toList()) {
            assertThat(spec(slug).constraints().answerMustNotMatch()).allSatisfy(pattern -> assertThat(pattern
                    .pattern()).as("pattern of %s", slug).contains("^").endsWith("$"));
        }
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("publishedSlugs")
    void openSuffixPatternsShouldCarryExceptionList(String slug) {
        // F7: открытый суффикс (-ing/-ed/-est) допустим только со списком исключений (?!…)
        for (var pattern : spec(slug).constraints().answerMustNotMatch()) {
            var text = pattern.pattern();
            if (text.contains("\\w+ing$") || text.contains("\\w{2,}ed)") || text.contains("\\w+est$")) {
                assertThat(text).as("open-suffix pattern of %s must have an exception list", slug).contains("(?!");
            }
        }
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("publishedSlugs")
    void bareIngPatternShouldNotRejectTrapWordsInValidCorpus(String slug) {
        var constraints = spec(slug).constraints();
        var hasBareIngPattern = constraints.answerMustNotMatch().stream()
                .anyMatch(pattern -> pattern.pattern().startsWith("(?i)^(?!") && pattern.pattern().endsWith(
                        "\\w+ing$"));
        if (!hasBareIngPattern) {
            return;
        }

        var traps = corpus(slug).valid().stream()
                .filter(word -> List.of("sing", "bring", "ring", "swing", "wing").contains(word.toLowerCase()))
                .toList();

        assertThat(traps).as("-ing trap words in valid corpus of %s", slug).hasSize(5);
    }
}
