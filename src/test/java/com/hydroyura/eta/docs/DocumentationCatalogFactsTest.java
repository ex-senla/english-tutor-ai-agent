package com.hydroyura.eta.docs;

import com.hydroyura.eta.exercise.api.exercise.AccessTier;
import com.hydroyura.eta.exercise.application.topic.GrammarTopicCatalog;
import com.hydroyura.eta.exercise.domain.topic.GrammarNode;
import com.hydroyura.eta.exercise.domain.topic.GrammarSection;
import com.hydroyura.eta.exercise.domain.topic.GrammarTopic;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Сверка фактов каталога в документах с самим каталогом (AC-D2, F13): счётчики 9/38/157/22,
 * перечни FREE/PREMIUM, полное дерево узлов и отсутствие устаревших утверждений («5 бесплатных»).
 */
class DocumentationCatalogFactsTest {

    private static final String CATALOG_DOC = "docs/grammar-topics-catalog.md";

    private static final String EXERCISE_MODULE_DOC = "docs/modules/exercise.md";

    private static final String MCP_DOC = "docs/topic-examples-mcp-evaluation.md";

    private static final String ACCESS_MODEL_DOC = "docs/exercise-access-model.md";

    private static final Pattern TREE_LINE = Pattern.compile("^\\s*- .*\\(`([a-z0-9-]+)`\\)\\s*$");

    private static final Pattern BULLET_SLUG = Pattern.compile("^- `([a-z0-9-]+)`\\s*$");

    private static final Pattern BACKTICK_SLUG = Pattern.compile("`([a-z0-9]+(?:-[a-z0-9]+)*)`");

    private static final GrammarTopicCatalog CATALOG = new GrammarTopicCatalog("/exercise/topics/grammar-topics.json");

    private static final List<GrammarNode> NODES = CATALOG.allNodes();

    private static List<GrammarTopic> leaves() {
        return NODES.stream().filter(GrammarTopic.class::isInstance).map(GrammarTopic.class::cast).toList();
    }

    private static Set<String> slugsOf(AccessTier tier) {
        return leaves().stream()
                .filter(GrammarTopic::visible)
                .filter(topic -> topic.accessTier() == tier)
                .map(GrammarTopic::slug)
                .collect(Collectors.toCollection(TreeSet::new));
    }

    @Test
    void catalogDocShouldStateCatalogCounters() {
        var roots = NODES.stream().filter(GrammarSection.class::isInstance)
                .filter(node -> node.parentSlug() == null).count();
        var subsections = NODES.stream().filter(GrammarSection.class::isInstance)
                .filter(node -> node.parentSlug() != null).count();
        var published = leaves().stream().filter(GrammarTopic::visible).count();

        assertThat(roots).isEqualTo(9);
        assertThat(subsections).isEqualTo(38);
        assertThat(leaves()).hasSize(157);
        assertThat(published).isEqualTo(22);
        assertThat(DocsUnderTest.read(CATALOG_DOC)).contains(
                "**Итого:** %d корней, %d подразделов, %d тем, %d опубликованных тем."
                        .formatted(roots, subsections, leaves().size(), published));
        assertThat(DocsUnderTest.read(EXERCISE_MODULE_DOC)).contains(
                "%d корней, %d подразделов, %d тем; опубликованы %d тем"
                        .formatted(roots, subsections, leaves().size(), published));
    }

    @Test
    void catalogDocTreeShouldListEveryNodeExactlyOnceWithTierAndStatus() {
        var section = section(DocsUnderTest.read(CATALOG_DOC), "## 2. Иерархия");
        var treeLines = section.lines().filter(line -> TREE_LINE.matcher(line).matches()).toList();

        var documented = new ArrayList<String>();
        for (var line : treeLines) {
            var matcher = TREE_LINE.matcher(line);
            assertThat(matcher.matches()).isTrue();
            documented.add(matcher.group(1));
        }

        assertThat(documented).as("every node exactly once").doesNotHaveDuplicates()
                .containsExactlyInAnyOrderElementsOf(NODES.stream().map(GrammarNode::slug).toList());

        for (var topic : leaves()) {
            var line = treeLines.stream().filter(candidate -> candidate.endsWith("(`" + topic.slug() + "`)"))
                    .findFirst().orElseThrow();
            assertThat(line).as("tier of %s", topic.slug()).contains("· " + topic.accessTier().name() + " ·");
            if (topic.visible()) {
                assertThat(line).as("status of %s", topic.slug()).contains("✅ опубликована");
            } else {
                assertThat(line).as("status of %s", topic.slug()).contains("черновик")
                        .doesNotContain("опубликована");
            }
        }
    }

    @Test
    void catalogDocShouldListFreeAndPremiumTopicsOfCatalog() {
        var section = section(DocsUnderTest.read(CATALOG_DOC), "## 4. Доступность FREE / PREMIUM");
        var premiumMarker = section.indexOf("**PREMIUM");
        assertThat(premiumMarker).isPositive();

        var free = bulletSlugs(section.substring(0, premiumMarker));
        var premium = bulletSlugs(section.substring(premiumMarker));

        assertThat(free).containsExactlyInAnyOrderElementsOf(slugsOf(AccessTier.FREE)).hasSize(2);
        assertThat(premium).containsExactlyInAnyOrderElementsOf(slugsOf(AccessTier.PREMIUM)).hasSize(20);
    }

    @Test
    void accessModelDocShouldListFreeAndPremiumTopicsOfCatalog() {
        var text = DocsUnderTest.read(ACCESS_MODEL_DOC);
        var section = section(text, "## 2. Правило");
        var premiumMarker = section.indexOf("**PREMIUM");
        assertThat(premiumMarker).isPositive();

        var free = bulletSlugs(section.substring(0, premiumMarker));
        var premium = bulletSlugs(section.substring(premiumMarker));

        assertThat(free).containsExactlyInAnyOrderElementsOf(slugsOf(AccessTier.FREE)).hasSize(2);
        assertThat(premium).containsExactlyInAnyOrderElementsOf(slugsOf(AccessTier.PREMIUM)).hasSize(20);
    }

    @Test
    void mcpEvaluationDocShouldListSameFreeTopicsAsCatalog() {
        var text = DocsUnderTest.read(MCP_DOC);
        var marker = "**FREE-темы:**";
        var start = text.indexOf(marker);
        assertThat(start).as("marker %s", marker).isNotNegative();
        var end = text.indexOf(';', start);

        var documented = new TreeSet<String>();
        var matcher = BACKTICK_SLUG.matcher(text.substring(start + marker.length(), end));
        while (matcher.find()) {
            documented.add(matcher.group(1));
        }

        assertThat(documented).isEqualTo(slugsOf(AccessTier.FREE));
    }

    @Test
    void documentsShouldNotClaimFiveFreeTopics() {
        for (var document : DocsUnderTest.documents()) {
            assertThat(DocsUnderTest.read(document).toLowerCase(Locale.ROOT))
                    .as("%s must not contain the obsolete claim about 5 free topics", document)
                    .doesNotContain("5 бесплатных", "пять бесплатных");
        }
    }

    @Test
    void documentsShouldNotReferenceRemovedPromptAndCatalogArtifacts() {
        for (var document : DocsUnderTest.documents()) {
            var text = DocsUnderTest.read(document);
            assertThat(text).as("%s must not reference removed prompt fragments", document)
                    .doesNotContain("topics/prompts", "fill-in-blank-system", "multiple-choice-system");
            assertThat(text).as("%s must not reference removed v1 catalog node flags", document)
                    .doesNotContain("isActive");
        }
    }

    private static List<String> bulletSlugs(String text) {
        var result = new ArrayList<String>();
        for (var line : text.split("\n")) {
            var matcher = BULLET_SLUG.matcher(line);
            if (matcher.matches()) {
                result.add(matcher.group(1));
            }
        }
        return result;
    }

    private static String section(String markdown, String heading) {
        var start = markdown.indexOf(heading);
        assertThat(start).as("heading '%s' in document", heading).isNotNegative();
        var next = markdown.indexOf("\n## ", start + heading.length());
        return next < 0 ? markdown.substring(start) : markdown.substring(start, next);
    }
}
