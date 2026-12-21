package com.hydroyura.eta.exercise.application.topic;

import com.hydroyura.eta.exercise.api.exercise.CatalogTopic;
import com.hydroyura.eta.exercise.api.exercise.TopicView;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Видимость: лист виден при {@code published ∧ enabled}, раздел — при видимом листе-потомке;
 * {@code displayTopic}/{@code path} строятся по полному каталогу. Фикстура {@code v2/visibility}.
 */
class GrammarTopicCatalogVisibilityTest {

    private final GrammarTopicCatalog catalog = new GrammarTopicCatalog(
            "/exercise/topics/v2/visibility/grammar-topics.json");

    private static List<String> slugs(List<TopicView> views) {
        return views.stream().map(TopicView::slug).toList();
    }

    @Test
    void shouldShowLeafOnlyWhenPublishedAndEnabled() {
        // published × enabled: ✓✓ виден; ✓✗, ✗✓ и ✗✗ скрыты
        assertThat(catalog.exists("leaf-visible")).isTrue();
        assertThat(catalog.exists("leaf-published-only")).isFalse();
        assertThat(catalog.exists("leaf-enabled-only")).isFalse();
        assertThat(catalog.exists("leaf-draft-a")).isFalse();
        assertThat(catalog.find("leaf-published-only")).isEmpty();
        assertThat(catalog.find("leaf-enabled-only")).isEmpty();
    }

    @Test
    void sectionShouldBeVisibleIffItHasVisibleLeafDescendant() {
        assertThat(slugs(catalog.roots())).containsExactly("vis-root");
        assertThat(slugs(catalog.children("vis-root"))).containsExactly("vis-section");
        assertThat(catalog.exists("hidden-section")).isFalse();
        assertThat(catalog.exists("hidden-root")).isFalse();
        assertThat(catalog.exists("hidden-sub")).isFalse();
        assertThat(catalog.find("hidden-section")).isEmpty();
    }

    @Test
    void childrenShouldHideInvisibleLeaves() {
        assertThat(slugs(catalog.children("vis-section"))).containsExactly("leaf-visible");
        assertThat(catalog.children("hidden-section")).isEmpty();
        assertThat(catalog.children("hidden-root")).isEmpty();
        assertThat(catalog.children("leaf-visible")).isEmpty();
        assertThat(catalog.children("unknown")).isEmpty();
        assertThat(catalog.children(null)).isEmpty();
    }

    @Test
    void parentShouldNotLeakHiddenNodes() {
        assertThat(catalog.parent("leaf-visible").orElseThrow().slug()).isEqualTo("vis-section");
        assertThat(catalog.parent("vis-section").orElseThrow().slug()).isEqualTo("vis-root");
        assertThat(catalog.parent("vis-root")).isEmpty();
        assertThat(catalog.parent("leaf-published-only")).isEmpty();
        assertThat(catalog.parent("hidden-section")).isEmpty();
    }

    @Test
    void searchShouldReturnOnlyVisibleLeaves() {
        assertThat(slugs(catalog.search("leaf"))).containsExactly("leaf-visible");
        assertThat(catalog.search("Leaf Published Only")).isEmpty();
        assertThat(catalog.search("Leaf Draft")).isEmpty();
        // совпадение с названием раздела не даёт результата: раздел — не тема
        assertThat(catalog.search("Visible Section")).isEmpty();
        assertThat(catalog.search("Hidden")).isEmpty();
    }

    @Test
    void searchShouldMatchByNameCaseInsensitively() {
        assertThat(slugs(catalog.search("LEAF VISIBLE"))).containsExactly("leaf-visible");
        assertThat(slugs(catalog.search("  leaf visible  "))).containsExactly("leaf-visible");
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ",
            "\t"})
    void searchShouldReturnNothingForBlankQuery(String query) {
        assertThat(catalog.search(query)).isEmpty();
    }

    @Test
    void findSelectableShouldAcceptOnlyVisibleLeaf() {
        assertThat(catalog.findSelectable("leaf-visible")).isPresent();
        assertThat(catalog.findSelectable("vis-section")).isEmpty();
        assertThat(catalog.findSelectable("vis-root")).isEmpty();
        assertThat(catalog.findSelectable("leaf-draft-a")).isEmpty();
        assertThat(catalog.findSelectable("leaf-enabled-only")).isEmpty();
        assertThat(catalog.findSelectable("leaf-published-only")).isEmpty();
        assertThat(catalog.findSelectable("unknown")).isEmpty();
        assertThat(catalog.findSelectable(null)).isEmpty();
        assertThat(catalog.findSelectable("")).isEmpty();
        assertThat(catalog.findSelectable("  ")).isEmpty();
    }

    @Test
    void visibleLeavesShouldBeInTreeOrderWithoutSectionsAndDrafts() {
        assertThat(catalog.visibleLeaves()).extracting(topic -> topic.slug()).containsExactly("leaf-visible");
    }

    @Test
    void allNodesShouldIncludeDraftsAndSections() {
        assertThat(catalog.allNodes()).hasSize(11);
    }

    @Test
    void displayTopicShouldUseFullCatalogForDraftTopic() {
        assertThat(catalog.displayTopic(new CatalogTopic("leaf-draft-b")))
                .isEqualTo("Visible Root › Hidden Section › Leaf Draft B");
        assertThat(catalog.displayTopic(new CatalogTopic("leaf-published-only")))
                .isEqualTo("Visible Root › Hidden Section › Leaf Published Only");
        assertThat(catalog.path("leaf-draft-c")).isEqualTo("Hidden Root › Hidden Sub › Leaf Draft C");
    }

    @Test
    void displayTopicShouldUseNameNotSlugForHiddenSection() {
        assertThat(catalog.displayTopic(new CatalogTopic("hidden-section")))
                .isEqualTo("Visible Root › Hidden Section");
        assertThat(catalog.displayTopic(new CatalogTopic("hidden-root"))).isEqualTo("Hidden Root");
    }

    @Test
    void displayTopicShouldListOnlyVisibleChildrenOfSection() {
        assertThat(catalog.displayTopic(new CatalogTopic("vis-section")))
                .isEqualTo("Visible Root › Visible Section (раздел: Leaf Visible)");
    }

    @Test
    void displayTopicShouldFallBackToSlugOnlyForUnknownNode() {
        assertThat(catalog.displayTopic(new CatalogTopic("no-such-topic"))).isEqualTo("no-such-topic");
    }

    @Test
    void topicSpecShouldExistOnlyForEnabledLeaves() {
        assertThat(catalog.topicSpec("leaf-visible")).isPresent();
        // enabled=true, published=false: спецификация загружена, но тема не выбирается
        assertThat(catalog.topicSpec("leaf-enabled-only")).isPresent();
        assertThat(catalog.findSelectable("leaf-enabled-only")).isEmpty();
        assertThat(catalog.topicSpec("leaf-published-only")).isEmpty();
        assertThat(catalog.topicSpec("vis-section")).isEmpty();
    }
}
