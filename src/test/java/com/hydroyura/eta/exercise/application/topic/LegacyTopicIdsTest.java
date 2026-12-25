package com.hydroyura.eta.exercise.application.topic;

import com.hydroyura.eta.exercise.api.exercise.CatalogTopic;
import com.hydroyura.eta.exercise.domain.topic.GrammarNode;
import com.hydroyura.eta.exercise.domain.topic.GrammarSection;
import com.hydroyura.eta.exercise.domain.topic.GrammarTopic;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Сохранность идентификаторов v1 (D3, AC-C4): 42 активных id остаются валидными узлами с тем же
 * видом (лист/раздел); ничто не исчезает молча ({@code v1 ∖ v2 = removed-ids.txt}).
 */
class LegacyTopicIdsTest {

    private static final String PROD_INDEX = "/exercise/topics/grammar-topics.json";

    private static final int EXPECTED_NEW_IDS = 45;

    private static final GrammarTopicCatalog CATALOG = new GrammarTopicCatalog(PROD_INDEX);

    private static final Map<String, GrammarNode> V2 = CATALOG.allNodes().stream()
            .collect(Collectors.toMap(GrammarNode::slug, Function.identity()));

    private record LegacyActive(String slug, String kind, String expectedPath) {
    }

    private static List<String> lines(String resource) {
        try (var in = LegacyTopicIdsTest.class.getResourceAsStream("/exercise/topics/" + resource)) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8).lines()
                    .map(String::trim)
                    .filter(line -> !line.isEmpty() && !line.startsWith("#"))
                    .toList();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private static List<LegacyActive> legacyActive() {
        return lines("legacy-active-ids.txt").stream()
                .map(line -> line.split("\\|", 3))
                .map(parts -> new LegacyActive(parts[0], parts[1], parts[2]))
                .toList();
    }

    @Test
    void shouldPinExactly42LegacyActiveIds() {
        assertThat(legacyActive()).hasSize(42);
        assertThat(legacyActive()).extracting(LegacyActive::kind).filteredOn("leaf"::equals).hasSize(24);
        assertThat(legacyActive()).extracting(LegacyActive::kind).filteredOn("section"::equals).hasSize(18);
    }

    @Test
    void shouldKeepAll42LegacyActiveIdsAsCatalogNodes() {
        assertThat(legacyActive()).allSatisfy(legacy -> assertThat(V2).as("legacy id %s", legacy.slug()).containsKey(
                legacy.slug()));
    }

    @Test
    void shouldKeepLeavesAsLeavesAndSectionsAsSections() {
        assertThat(legacyActive()).allSatisfy(legacy -> {
            var node = V2.get(legacy.slug());
            if ("leaf".equals(legacy.kind())) {
                assertThat(node).as("%s must stay a leaf", legacy.slug()).isInstanceOf(GrammarTopic.class);
            } else {
                assertThat(node).as("%s must stay a section", legacy.slug()).isInstanceOf(GrammarSection.class);
            }
        });
    }

    @Test
    void shouldDisplayLegacyIdsByNamePathAndNotBySlug() {
        assertThat(legacyActive()).allSatisfy(legacy -> {
            assertThat(CATALOG.path(legacy.slug())).as("path of %s", legacy.slug()).isEqualTo(legacy.expectedPath());
            var display = CATALOG.displayTopic(new CatalogTopic(legacy.slug()));
            assertThat(display).as("display of %s", legacy.slug()).startsWith(legacy.expectedPath())
                    .isNotEqualTo(legacy.slug());
        });
    }

    @Test
    void shouldKeepDisplayingNamesOfLegacyLeavesThatBecameDrafts() {
        var hiddenLegacyLeaves = legacyActive().stream()
                .filter(legacy -> "leaf".equals(legacy.kind()))
                .map(LegacyActive::slug)
                .filter(slug -> CATALOG.findSelectable(slug).isEmpty())
                .toList();

        assertThat(hiddenLegacyLeaves).hasSize(5).contains("wh-questions")
                .doesNotContain("modal-ability", "zero-conditional");
        assertThat(hiddenLegacyLeaves).allSatisfy(slug -> assertThat(CATALOG.displayTopic(new CatalogTopic(slug)))
                .contains(" › "));
    }

    @Test
    void shouldNotLoseAnyV1IdSilently() {
        var v1 = new HashSet<>(lines("v1-ids.txt"));
        var removed = new HashSet<>(lines("removed-ids.txt"));

        var disappeared = new HashSet<>(v1);
        disappeared.removeAll(V2.keySet());

        assertThat(v1).hasSize(262);
        assertThat(removed).hasSize(103);
        assertThat(disappeared).isEqualTo(removed);
    }

    @Test
    void shouldNotReuseRemovedIdsInV2() {
        var removed = Set.copyOf(lines("removed-ids.txt"));

        assertThat(V2.keySet()).doesNotContainAnyElementsOf(removed);
    }

    @Test
    void v2ShouldBeV1MinusRemovedPlusNewIds() {
        var v1 = Set.copyOf(lines("v1-ids.txt"));
        var removed = Set.copyOf(lines("removed-ids.txt"));
        var survivors = new HashSet<>(v1);
        survivors.removeAll(removed);

        var newIds = new HashSet<>(V2.keySet());
        newIds.removeAll(v1);

        assertThat(V2.keySet()).containsAll(survivors);
        assertThat(newIds).hasSize(EXPECTED_NEW_IDS);
        assertThat(survivors.size() + newIds.size()).isEqualTo(V2.size()).isEqualTo(204);
    }

    @Test
    void shouldHaveExactly19SelectableAmongLegacyLeaves() {
        // из 24 листьев v1 опубликованы 19; остальные 5 остаются узлами-заготовками (данные не теряются)
        var legacyLeaves = legacyActive().stream().filter(legacy -> "leaf".equals(legacy.kind())).toList();
        var selectable = legacyLeaves.stream().filter(legacy -> CATALOG.findSelectable(legacy.slug()).isPresent())
                .toList();

        assertThat(selectable).hasSize(19);
    }
}
