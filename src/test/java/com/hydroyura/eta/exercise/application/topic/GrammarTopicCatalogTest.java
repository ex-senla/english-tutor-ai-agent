package com.hydroyura.eta.exercise.application.topic;

import com.hydroyura.eta.exercise.api.exercise.AccessTier;
import com.hydroyura.eta.exercise.api.exercise.CatalogTopic;
import com.hydroyura.eta.exercise.api.exercise.CustomTopic;
import com.hydroyura.eta.exercise.api.exercise.ExerciseTopics;
import com.hydroyura.eta.exercise.api.exercise.NoTopic;
import com.hydroyura.eta.exercise.api.exercise.ReviewTopic;
import com.hydroyura.eta.exercise.domain.topic.CefrLevel;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Загрузка каталога: позитивные сценарии и по одной фикстуре на каждое нарушение контракта
 * загрузки (design (б), «Контракты загрузки»). Фикстуры — {@code /exercise/topics/v2/<case>/}.
 */
class GrammarTopicCatalogTest {

    private static final String STANDARD = fixture("standard");

    private static String fixture(String name) {
        return "/exercise/topics/v2/" + name + "/grammar-topics.json";
    }

    // ------------------------------------------------------------------ positive

    @Test
    void shouldLoadRootsSortedBySortOrder() {
        var catalog = new GrammarTopicCatalog(STANDARD);

        assertThat(catalog.roots()).extracting(t -> t.slug()).containsExactly("tenses-and-aspects");
    }

    @Test
    void shouldExposeLeafProjectionWithTierAndLevels() {
        var catalog = new GrammarTopicCatalog(STANDARD);

        var view = catalog.find("present-simple").orElseThrow();

        assertThat(view.name()).isEqualTo("Present Simple");
        assertThat(view.leaf()).isTrue();
        assertThat(view.accessTier()).isEqualTo(AccessTier.FREE);
        assertThat(view.cefrLevels()).containsExactly("A1", "A2", "B1");
        assertThat(catalog.find("present-continuous").orElseThrow().accessTier()).isEqualTo(AccessTier.PREMIUM);
    }

    @Test
    void shouldExposeSectionProjectionWithoutTierAndLevels() {
        var catalog = new GrammarTopicCatalog(STANDARD);

        var view = catalog.find("present").orElseThrow();

        assertThat(view.leaf()).isFalse();
        assertThat(view.accessTier()).isNull();
        assertThat(view.cefrLevels()).isEmpty();
        assertThat(view.nameRu()).isEqualTo("Настоящее время");
    }

    @Test
    void shouldExposeOnlyVisibleChildren() {
        var catalog = new GrammarTopicCatalog(STANDARD);

        assertThat(catalog.children("tenses-and-aspects")).extracting(t -> t.slug()).containsExactly("present", "past");
        assertThat(catalog.children("present")).extracting(t -> t.slug())
                .containsExactly("present-simple", "present-continuous");
        assertThat(catalog.exists("past-simple")).isTrue();
        assertThat(catalog.exists("past-perfect-continuous")).isFalse();
        assertThat(catalog.exists("future-simple")).isFalse();
    }

    @Test
    void shouldSearchByNameCaseInsensitively() {
        var catalog = new GrammarTopicCatalog(STANDARD);

        assertThat(catalog.search("simple")).extracting(t -> t.slug())
                .containsExactlyInAnyOrder("present-simple", "past-simple");
        assertThat(catalog.search("SIMPLE")).isNotEmpty();
        assertThat(catalog.search("perfect continuous")).isEmpty();
    }

    @Test
    void shouldBuildPathFromRoot() {
        var catalog = new GrammarTopicCatalog(STANDARD);

        assertThat(catalog.path("present-simple")).isEqualTo("Tenses and Aspects › Present › Present Simple");
        assertThat(catalog.path("unknown")).isEmpty();
    }

    @Test
    void shouldDisplayLeafTopicAsPath() {
        var catalog = new GrammarTopicCatalog(STANDARD);

        assertThat(catalog.displayTopic(new CatalogTopic("present-simple")))
                .isEqualTo("Tenses and Aspects › Present › Present Simple");
    }

    @Test
    void shouldDisplayNonLeafTopicWithSectionMarkerAndSubtopicList() {
        var catalog = new GrammarTopicCatalog(STANDARD);

        assertThat(catalog.displayTopic(new CatalogTopic("present")))
                .startsWith("Tenses and Aspects › Present (раздел: ")
                .contains("Present Simple", "Present Continuous");
    }

    @Test
    void shouldDisplayCustomTopicAsIs() {
        var catalog = new GrammarTopicCatalog(STANDARD);

        assertThat(catalog.displayTopic(new CustomTopic("Past Simple"))).isEqualTo("Past Simple");
    }

    @Test
    void shouldDisplayReviewTopicWithSingleLabel() {
        var catalog = new GrammarTopicCatalog(STANDARD);

        assertThat(catalog.displayTopic(ReviewTopic.INSTANCE)).isEqualTo("Повторение слов");
        assertThat(ReviewTopic.LABEL).isEqualTo("Повторение слов");
    }

    @Test
    void shouldDisplayNoTopicAsEmptyStringWithoutTouchingCatalog() {
        var catalog = new GrammarTopicCatalog(STANDARD);

        assertThat(catalog.displayTopic(NoTopic.INSTANCE)).isEmpty();
    }

    @Test
    void shouldExposeDisplayTopicThroughApiPort() {
        ExerciseTopics topics = new GrammarTopicCatalog(STANDARD);

        assertThat(topics.displayTopic(new CatalogTopic("present-simple")))
                .isEqualTo("Tenses and Aspects › Present › Present Simple");
        assertThat(topics.displayTopic(new CustomTopic("Past Simple"))).isEqualTo("Past Simple");
    }

    @Test
    void shouldReturnParentForNonRoot() {
        var catalog = new GrammarTopicCatalog(STANDARD);

        assertThat(catalog.parent("present-simple").orElseThrow().slug()).isEqualTo("present");
        assertThat(catalog.parent("tenses-and-aspects")).isEmpty();
    }

    @Test
    void shouldLoadSpecificationOfEnabledLeafOnly() {
        var catalog = new GrammarTopicCatalog(STANDARD);

        var spec = catalog.topicSpec("present-simple").orElseThrow();

        assertThat(spec.slug()).isEqualTo("present-simple");
        assertThat(spec.levelScope()).containsOnlyKeys(CefrLevel.A1, CefrLevel.A2, CefrLevel.B1);
        assertThat(catalog.topicSpec("future-simple")).isEmpty();
        assertThat(catalog.topicSpec("present")).isEmpty();
        assertThat(catalog.topicSpec("unknown")).isEmpty();
        assertThat(catalog.topicSpec(null)).isEmpty();
    }

    @Test
    void shouldLoadSingleLevelLeafWithoutLevelScope() {
        var catalog = new GrammarTopicCatalog(STANDARD);

        assertThat(catalog.topicSpec("past-simple").orElseThrow().levelScope()).isEmpty();
    }

    @Test
    void shouldLoadLeafWithAllSixLevels() {
        var catalog = new GrammarTopicCatalog(fixture("six-levels"));

        assertThat(catalog.find("six").orElseThrow().cefrLevels()).containsExactly("A1", "A2", "B1", "B2", "C1", "C2");
        assertThat(catalog.topicSpec("six").orElseThrow().levelScope()).hasSize(6);
    }

    @Test
    void shouldAcceptSlugOfExactlyFortyCharacters() {
        var catalog = new GrammarTopicCatalog(fixture("slug-40-chars"));

        assertThat(catalog.exists("a".repeat(40))).isTrue();
    }

    @Test
    void shouldAcceptLowercaseLevelsAsCaseInsensitive() {
        var catalog = new GrammarTopicCatalog(fixture("cefr-lowercase-ok"));

        assertThat(catalog.allNodes()).isNotEmpty();
    }

    @Test
    void shouldIgnoreIncompleteSpecificationOfNotEnabledLeaf() {
        var catalog = new GrammarTopicCatalog(fixture("draft-with-partial-spec"));

        assertThat(catalog.topicSpec("draft-leaf")).isEmpty();
        assertThat(catalog.roots()).isEmpty();
    }

    @Test
    void shouldLoadDraftsWithoutSpecificationFiles() {
        var catalog = new GrammarTopicCatalog(fixture("draft-minimal"));

        assertThat(catalog.allNodes()).hasSize(3);
        assertThat(catalog.visibleLeaves()).isEmpty();
    }

    // ------------------------------------------------------------------ negative: one fixture per violation

    static Stream<Arguments> violations() {
        return Stream.of(
                Arguments.of("duplicate-slug", "Duplicate", "present-simple"),
                Arguments.of("broken-parent", "parent", "missing-parent"),
                Arguments.of("cycle", "cycle", "'a'"),
                Arguments.of("self-parent", "cycle", "'a'"),
                Arguments.of("missing-slug", "without slug", "Nameless"),
                Arguments.of("section-with-tier", "section must not declare", "root"),
                Arguments.of("section-with-flags", "section must not declare", "root"),
                Arguments.of("section-with-cefr", "section must not declare", "root"),
                Arguments.of("leaf-without-tier", "accessTier", "leaf"),
                Arguments.of("leaf-without-cefr", "cefrLevels", "leaf"),
                Arguments.of("leaf-empty-cefr", "cefrLevels must not be empty", "leaf"),
                Arguments.of("cefr-a0", "A0", "leaf"),
                Arguments.of("cefr-d1", "D1", "leaf"),
                Arguments.of("invalid-tier", "GOLD", "leaf"),
                Arguments.of("leaf-without-enabled", "enabled", "leaf"),
                Arguments.of("unknown-property", "Failed to load", "grammar-topics.json"),
                Arguments.of("enabled-without-spec", "no specification file", "leaf"),
                Arguments.of("incomplete-description", "description", "leaf"),
                Arguments.of("incomplete-objectives", "learningObjectives", "leaf"),
                Arguments.of("incomplete-rules", "grammarRules", "leaf"),
                Arguments.of("incomplete-examples", "examples", "leaf"),
                Arguments.of("incomplete-errors", "commonErrors", "leaf"),
                Arguments.of("incomplete-allowed", "allowed", "leaf"),
                Arguments.of("incomplete-forbidden", "forbidden", "leaf"),
                Arguments.of("incomplete-constraints", "generationConstraints", "leaf"),
                Arguments.of("incomplete-blank-objective", "learningObjectives", "leaf"),
                Arguments.of("incomplete-error-without-explanation", "explanation", "leaf"),
                Arguments.of("spec-slug-mismatch", "does not match the file name", "specs/leaf.json"),
                Arguments.of("spec-slug-mismatch-draft", "does not match the file name", "specs/leaf.json"),
                Arguments.of("spec-without-index-entry", "no matching leaf topic", "specs/orphan.json"),
                Arguments.of("spec-for-section", "no matching leaf topic", "specs/sub.json"),
                Arguments.of("level-scope-missing", "levelScope does not cover", "leaf"),
                Arguments.of("level-scope-absent", "levelScope does not cover", "leaf"),
                Arguments.of("bad-regex", "does not compile", "leaf"),
                Arguments.of("unanchored-regex", "start with ^ and end with $", "leaf"),
                Arguments.of("regex-without-end-anchor", "start with ^ and end with $", "leaf"),
                Arguments.of("regex-top-level-alternation", "start with ^ and end with $", "leaf"),
                Arguments.of("duplicate-leaf-name", "same normalized name", "first-leaf"),
                Arguments.of("slug-too-long", "must match", "a".repeat(41)),
                Arguments.of("slug-uppercase", "must match", "Present-Simple"),
                Arguments.of("slug-underscore", "must match", "present_simple"),
                Arguments.of("blank-name", "name must not be blank", "leaf"));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("violations")
    void shouldFailFastOnContractViolation(String fixtureName, String reason, String culprit) {
        assertThatThrownBy(() -> new GrammarTopicCatalog(fixture(fixtureName)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining(reason)
                .hasMessageContaining(culprit);
    }

    @Test
    void shouldFailWhenIndexResourceIsMissing() {
        assertThatThrownBy(() -> new GrammarTopicCatalog("/exercise/topics/v2/no-such-fixture/grammar-topics.json"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("not found");
    }
}
