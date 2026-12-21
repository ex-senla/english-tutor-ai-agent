package com.hydroyura.eta.exercise.application.topic;

import com.hydroyura.eta.chatbot.view.Callbacks;
import com.hydroyura.eta.chatbot.view.util.ViewUtils;
import com.hydroyura.eta.exercise.api.exercise.AccessTier;
import com.hydroyura.eta.exercise.domain.topic.GrammarNode;
import com.hydroyura.eta.exercise.domain.topic.GrammarSection;
import com.hydroyura.eta.exercise.domain.topic.GrammarTopic;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Пины продового каталога v2 (замена {@code ActiveTopicCatalogTest}): состав 9/38/157, ровно 12
 * опубликованных тем (2 FREE + 10 PREMIUM), инварианты данных и размер callback-payload'ов.
 *
 * <p>Осознанная правка относительно v1: 42 активных узла → 12 видимых листьев, 5 → 2 бесплатных
 * (требование issue #166 §5; D6). Изменение состава опубликованных тем требует обновления
 * эталона ниже в том же PR. Plain unit-тест без Spring-контекста.</p>
 */
class GrammarCatalogContentTest {

    private static final String PROD_INDEX = "/exercise/topics/grammar-topics.json";

    private static final GrammarTopicCatalog CATALOG = new GrammarTopicCatalog(PROD_INDEX);

    private static final List<GrammarNode> NODES = CATALOG.allNodes();

    private static final Map<String, GrammarNode> BY_SLUG = NODES.stream()
            .collect(Collectors.toMap(GrammarNode::slug, Function.identity()));

    private static final List<String> EXPECTED_ROOTS = List.of(
            "tenses-and-aspects", "parts-of-speech", "articles-and-determiners", "verb-forms-and-structures",
            "sentence-structure", "clauses", "conditional-sentences", "reported-speech",
            "comparison-linking-and-usage");

    private static final Set<String> EXPECTED_FREE = Set.of("present-simple", "past-simple");

    private static final Set<String> EXPECTED_PUBLISHED = Set.of(
            "present-simple", "past-simple",
            "present-continuous", "present-perfect", "future-simple", "be-going-to",
            "countable-uncountable-nouns", "comparative-adjectives", "indefinite-article",
            "modal-obligation", "first-conditional", "second-conditional");

    private static final Set<String> CEFR_TOKENS = Set.of("a1", "a2", "b1", "b2", "c1", "c2");

    private static List<GrammarTopic> leaves() {
        return NODES.stream().filter(GrammarTopic.class::isInstance).map(GrammarTopic.class::cast).toList();
    }

    private static List<GrammarSection> sections() {
        return NODES.stream().filter(GrammarSection.class::isInstance).map(GrammarSection.class::cast).toList();
    }

    private static String normalize(String name) {
        return name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", " ").trim();
    }

    @Test
    void shouldContain9RootsAnd38SubsectionsAnd157LeavesIn204Nodes() {
        var roots = sections().stream().filter(section -> section.parentSlug() == null).toList();
        var subsections = sections().stream().filter(section -> section.parentSlug() != null).toList();

        assertThat(roots).extracting(GrammarSection::slug).containsExactlyElementsOf(EXPECTED_ROOTS);
        assertThat(subsections).hasSize(38);
        assertThat(leaves()).hasSize(157);
        assertThat(NODES).hasSize(204);
    }

    @Test
    void everySubsectionShouldBeChildOfRootAndHaveLeaves() {
        for (var section : sections()) {
            if (section.parentSlug() != null) {
                assertThat(EXPECTED_ROOTS).as("parent of subsection %s", section.slug()).contains(section.parentSlug());
                assertThat(leaves()).as("leaves of %s", section.slug())
                        .anyMatch(leaf -> leaf.parentSlug().equals(section.slug()));
            }
        }
    }

    @Test
    void everyLeafShouldHangUnderSubsection() {
        assertThat(leaves()).allSatisfy(leaf -> assertThat(BY_SLUG.get(leaf.parentSlug()).parentSlug())
                .as("leaf %s must be under a subsection, not directly under a root", leaf.slug())
                .isNotNull());
    }

    @Test
    void shouldPinLeafAndPublishedCountsPerRoot() {
        var expected = List.of(
                new RootCounts("tenses-and-aspects", 23, 6),
                new RootCounts("parts-of-speech", 31, 2),
                new RootCounts("articles-and-determiners", 15, 1),
                new RootCounts("verb-forms-and-structures", 28, 1),
                new RootCounts("sentence-structure", 16, 0),
                new RootCounts("clauses", 13, 0),
                new RootCounts("conditional-sentences", 12, 2),
                new RootCounts("reported-speech", 5, 0),
                new RootCounts("comparison-linking-and-usage", 14, 0));

        assertThat(expected).extracting(RootCounts::root).containsExactlyElementsOf(EXPECTED_ROOTS);
        for (var counts : expected) {
            var inRoot = leaves().stream().filter(leaf -> rootOf(leaf.slug()).equals(counts.root())).toList();
            assertThat(inRoot).as("leaves of %s", counts.root()).hasSize(counts.leaves());
            assertThat(inRoot.stream().filter(GrammarTopic::visible).count()).as("published of %s", counts.root())
                    .isEqualTo(counts.published());
        }
    }

    private record RootCounts(String root, int leaves, int published) {
    }

    private static String rootOf(String slug) {
        var node = BY_SLUG.get(slug);
        while (node.parentSlug() != null) {
            node = BY_SLUG.get(node.parentSlug());
        }
        return node.slug();
    }

    @Test
    void shouldPublishExactlyTheTwelveMvpTopics() {
        var published = leaves().stream().filter(GrammarTopic::visible).map(GrammarTopic::slug)
                .collect(Collectors.toSet());

        assertThat(published).isEqualTo(EXPECTED_PUBLISHED);
        assertThat(CATALOG.visibleLeaves()).extracting(GrammarTopic::slug).containsExactlyInAnyOrderElementsOf(
                EXPECTED_PUBLISHED);
    }

    @Test
    void shouldHaveExactlyTwoFreeTopicsAndTenPremiumPublished() {
        var visible = leaves().stream().filter(GrammarTopic::visible).toList();

        var free = visible.stream().filter(leaf -> leaf.accessTier() == AccessTier.FREE).map(GrammarTopic::slug)
                .collect(Collectors.toSet());
        var premium = visible.stream().filter(leaf -> leaf.accessTier() == AccessTier.PREMIUM)
                .map(GrammarTopic::slug).collect(Collectors.toSet());

        assertThat(free).isEqualTo(EXPECTED_FREE);
        assertThat(premium).hasSize(10).doesNotContainAnyElementsOf(EXPECTED_FREE);
    }

    @Test
    void remaining145LeavesShouldBePremiumDrafts() {
        var drafts = leaves().stream().filter(leaf -> !EXPECTED_PUBLISHED.contains(leaf.slug())).toList();

        assertThat(drafts).hasSize(145).allSatisfy(leaf -> {
            assertThat(leaf.accessTier()).as(leaf.slug()).isEqualTo(AccessTier.PREMIUM);
            assertThat(leaf.published()).as(leaf.slug()).isFalse();
            assertThat(leaf.enabled()).as(leaf.slug()).isFalse();
        });
    }

    @Test
    void publishedTopicsShouldBeEnabledAndHaveSpecification() {
        for (var slug : EXPECTED_PUBLISHED) {
            assertThat(CATALOG.findSelectable(slug)).as(slug).isPresent();
            assertThat(CATALOG.topicSpec(slug)).as("specification of %s", slug).isPresent();
        }
    }

    @Test
    void tierAndLevelsShouldBelongToLeavesOnly() {
        // раздел — GrammarSection без этих полей по построению; лист всегда имеет tier и непустые уровни
        assertThat(leaves()).allSatisfy(leaf -> {
            assertThat(leaf.accessTier()).as(leaf.slug()).isNotNull();
            assertThat(leaf.cefrLevels()).as(leaf.slug()).isNotEmpty();
        });
        assertThat(CATALOG.roots()).allSatisfy(root -> {
            assertThat(root.accessTier()).isNull();
            assertThat(root.cefrLevels()).isEmpty();
        });
    }

    @Test
    void slugsShouldBeShortLowercaseAndFreeOfCefrTokens() {
        assertThat(NODES).allSatisfy(node -> {
            assertThat(node.slug()).as(node.slug()).hasSizeLessThanOrEqualTo(40).matches("[a-z0-9-]+");
            assertThat(List.of(node.slug().split("-"))).as("CEFR token in slug %s", node.slug())
                    .doesNotContainAnyElementsOf(CEFR_TOKENS);
        });
    }

    @Test
    void normalizedLeafNamesShouldBeUnique() {
        var names = leaves().stream().map(leaf -> normalize(leaf.name())).toList();

        assertThat(names).doesNotHaveDuplicates();
    }

    @Test
    void noLeafShouldBeNamedLikeItsAncestorSection() {
        for (var leaf : leaves()) {
            var ancestorNames = new HashSet<String>();
            for (var parent = BY_SLUG.get(leaf.parentSlug()); parent != null;
                 parent = parent.parentSlug() == null ? null : BY_SLUG.get(parent.parentSlug())) {
                ancestorNames.add(normalize(parent.name()));
            }
            assertThat(ancestorNames).as("ancestors of %s", leaf.slug()).doesNotContain(normalize(leaf.name()));
        }
    }

    @Test
    void everyNodeShouldHaveEnglishAndRussianName() {
        assertThat(NODES).allSatisfy(node -> {
            assertThat(node.name()).as("name of %s", node.slug()).isNotBlank();
            assertThat(node.nameRu()).as("nameRu of %s", node.slug()).isNotBlank();
        });
    }

    @Test
    void callbackPayloadsOfAllNodesShouldFitTelegramLimit() {
        var tooLong = NODES.stream()
                .flatMap(node -> List.of(Callbacks.TOPIC, Callbacks.TOPIC_NAV, Callbacks.TOPIC_CATALOG).stream()
                        .map(prefix -> ViewUtils.createCallbackData(prefix, node.slug())))
                .filter(payload -> payload.getBytes(StandardCharsets.UTF_8).length > 64)
                .toList();

        assertThat(NODES).hasSize(204);
        assertThat(tooLong).as("callback payloads over 64 bytes").isEmpty();
    }

    @Test
    void shouldHaveNonEmptyPromptFragmentForEverySelectableSlug() {
        // фрагменты тем живут до PR-3 (промпт-архитектура); для 12 опубликованных обязательны
        var missing = CATALOG.visibleLeaves().stream()
                .map(GrammarTopic::slug)
                .filter(slug -> {
                    var fragment = loadFragment(slug);
                    return fragment == null || fragment.isBlank();
                })
                .toList();

        assertThat(missing).as("prompt fragments must exist for every selectable slug; missing: %s", missing).isEmpty();
    }

    private static String loadFragment(String slug) {
        var path = "/exercise/topics/prompts/" + slug + ".txt";
        try (var in = GrammarCatalogContentTest.class.getResourceAsStream(path)) {
            return in == null ? null : new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            return null;
        }
    }
}
