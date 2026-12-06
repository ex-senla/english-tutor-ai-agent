package com.hydroyura.eta.exercise.application.topic;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.hydroyura.eta.exercise.domain.topic.GrammarTopic;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Сверка активного v1-подмножества каталога с эталоном аналитики и fail-soft проверка
 * покрытия активных тем промпт-фрагментами.
 *
 * <p>Пинится полный активный состав (42 узла: 24 листа + 18 структурных узлов), разметка
 * платности (5 бесплатных / 37 платных активных) и наличие непустых фрагментов для всех
 * активных slug'ов. Plain unit-тесты без Spring-контекста.</p>
 */
class ActiveTopicCatalogTest {

    private static final String CATALOG_RESOURCE = "/exercise/topics/grammar-topics.json";

    private static final Set<String> EXPECTED_ACTIVE_SLUGS = Set.of(
            "parts-of-speech", "nouns", "countable-uncountable-nouns", "singular-plural-nouns",
            "adjectives", "comparative-adjectives", "superlative-adjectives", "adverbs",
            "adverbs-of-frequency", "prepositions", "prepositions-of-time", "tenses-and-aspects",
            "present", "present-simple", "present-continuous", "present-perfect", "past", "past-simple",
            "future", "future-simple", "other-ways-of-expressing-the-future", "be-going-to",
            "verb-forms-and-structures", "modal-verbs", "modal-ability", "modal-obligation",
            "modal-advice", "articles-and-determiners", "articles", "indefinite-article",
            "definite-article", "quantifiers", "some-any", "much-many", "sentence-structure",
            "questions", "yes-no-questions", "wh-questions", "conditional-sentences",
            "zero-conditional", "first-conditional", "second-conditional");

    private static final Set<String> EXPECTED_FREE_SLUGS = Set.of(
            "present-simple", "past-simple", "present-continuous", "present-perfect", "future-simple");

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    @Test
    void shouldContainExactlyTheV1ActiveSlugSet() {
        var catalog = new GrammarTopicCatalog(CATALOG_RESOURCE);
        var actual = catalog.activeTopics().stream()
                .map(GrammarTopic::slug)
                .collect(Collectors.toSet());

        assertThat(actual).isEqualTo(EXPECTED_ACTIVE_SLUGS);
    }

    @Test
    void shouldMarkExactlyFiveFreeAndThirtySevenPaidActiveTopics() {
        var catalog = new GrammarTopicCatalog(CATALOG_RESOURCE);
        var free = catalog.activeTopics().stream()
                .filter(topic -> !topic.paid())
                .map(GrammarTopic::slug)
                .collect(Collectors.toSet());
        var paid = catalog.activeTopics().stream()
                .filter(GrammarTopic::paid)
                .map(GrammarTopic::slug)
                .collect(Collectors.toSet());

        assertThat(free).isEqualTo(EXPECTED_FREE_SLUGS);
        assertThat(paid).hasSize(37);
        assertThat(paid).isEqualTo(EXPECTED_ACTIVE_SLUGS.stream()
                .filter(slug -> !EXPECTED_FREE_SLUGS.contains(slug))
                .collect(Collectors.toSet()));
    }

    @Test
    void shouldHaveNonEmptyPromptFragmentForEveryActiveSlug() {
        var catalog = new GrammarTopicCatalog(CATALOG_RESOURCE);
        var missing = catalog.activeTopics().stream()
                .map(GrammarTopic::slug)
                .filter(slug -> {
                    var fragment = loadFragment(slug);
                    return fragment == null || fragment.isBlank();
                })
                .toList();

        assertThat(missing)
                .as("prompt fragments must exist and be non-empty for every active slug; missing: %s", missing)
                .isEmpty();
    }

    @Test
    void shouldContainExactly262NodesWith220InactiveAllFree() throws IOException {
        var nodes = loadRawNodes();

        assertThat(nodes).hasSize(262);

        var active = 0;
        var inactive = 0;
        var paidInactive = 0;
        for (var node : nodes) {
            if (node.get("isActive").asBoolean()) {
                active++;
            } else {
                inactive++;
                if (node.get("paid").asBoolean()) {
                    paidInactive++;
                }
            }
        }

        assertThat(active).isEqualTo(42);
        assertThat(inactive).isEqualTo(220);
        assertThat(paidInactive).isZero();
    }

    private List<JsonNode> loadRawNodes() throws IOException {
        try (var in = ActiveTopicCatalogTest.class.getResourceAsStream(CATALOG_RESOURCE)) {
            if (in == null) {
                throw new IllegalStateException("Grammar topics resource not found: " + CATALOG_RESOURCE);
            }
            var json = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            var root = OBJECT_MAPPER.readTree(json);
            var nodes = new ArrayList<JsonNode>();
            root.forEach(nodes::add);
            return nodes;
        }
    }

    private String loadFragment(String slug) {
        var path = "/exercise/topics/prompts/" + slug + ".txt";
        try (var in = ActiveTopicCatalogTest.class.getResourceAsStream(path)) {
            if (in == null) {
                return null;
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            return null;
        }
    }
}
