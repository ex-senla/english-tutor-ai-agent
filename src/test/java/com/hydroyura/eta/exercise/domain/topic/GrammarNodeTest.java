package com.hydroyura.eta.exercise.domain.topic;

import com.hydroyura.eta.exercise.api.exercise.AccessTier;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class GrammarNodeTest {

    private static GrammarTopic topic(String slug, List<CefrLevel> levels, boolean published, boolean enabled) {
        return new GrammarTopic(slug, "present", "Present Simple", "Настоящее простое", 1, levels,
                AccessTier.FREE, published, enabled);
    }

    @Test
    void sectionShouldAllowRootWithoutParent() {
        var section = new GrammarSection("tenses-and-aspects", null, "Tenses and Aspects", null, 1);

        assertThat(section.parentSlug()).isNull();
        assertThat(section).isInstanceOf(GrammarNode.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {"",
            "Present-Simple",
            "present_simple",
            "present simple",
            "present.simple"})
    void shouldRejectMalformedSlug(String slug) {
        assertThatThrownBy(() -> new GrammarSection(slug, null, "Name", null, 1))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("slug");
    }

    @Test
    void shouldAcceptSlugOfExactlyFortyCharactersAndRejectFortyOne() {
        assertThat(new GrammarSection("a".repeat(40), null, "Name", null, 1).slug()).hasSize(40);
        assertThatThrownBy(() -> new GrammarSection("a".repeat(41), null, "Name", null, 1))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void shouldRejectBlankName() {
        assertThatThrownBy(() -> new GrammarSection("root", null, "  ", null, 1))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("name");
    }

    @Test
    void shouldRejectMalformedParentSlug() {
        assertThatThrownBy(() -> new GrammarSection("child", "Bad Parent", "Name", null, 1))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("parentSlug");
    }

    @Test
    void topicShouldKeepLevelsSortedWithoutDuplicates() {
        var topic = topic("present-simple", List.of(CefrLevel.B1, CefrLevel.A1, CefrLevel.B1, CefrLevel.A2), true,
                true);

        assertThat(topic.cefrLevels()).containsExactly(CefrLevel.A1, CefrLevel.A2, CefrLevel.B1);
        assertThat(topic.minLevel()).isEqualTo(CefrLevel.A1);
        assertThat(topic.maxLevel()).isEqualTo(CefrLevel.B1);
    }

    @Test
    void topicShouldRejectEmptyLevels() {
        assertThatThrownBy(() -> topic("present-simple", List.of(), true, true))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("cefrLevels");
    }

    @Test
    void topicLevelsShouldBeImmutable() {
        var topic = topic("present-simple", List.of(CefrLevel.A1), true, true);

        assertThatThrownBy(() -> topic.cefrLevels().add(CefrLevel.C2))
                .isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void topicShouldRequireTier() {
        assertThatThrownBy(() -> new GrammarTopic("present-simple", "present", "Present Simple", null, 1,
                List.of(CefrLevel.A1), null, true, true))
                .isInstanceOf(NullPointerException.class)
                .hasMessageContaining("accessTier");
    }

    @Test
    void topicShouldBeVisibleOnlyWhenPublishedAndEnabled() {
        assertThat(topic("t", List.of(CefrLevel.A1), true, true).visible()).isTrue();
        assertThat(topic("t", List.of(CefrLevel.A1), true, false).visible()).isFalse();
        assertThat(topic("t", List.of(CefrLevel.A1), false, true).visible()).isFalse();
        assertThat(topic("t", List.of(CefrLevel.A1), false, false).visible()).isFalse();
    }

    @Test
    void topicShouldClampStudentLevelToItsRange() {
        var topic = topic("second-conditional", List.of(CefrLevel.B1, CefrLevel.B2), true, true);

        assertThat(topic.clamp(CefrLevel.A1)).isEqualTo(CefrLevel.B1);
        assertThat(topic.clamp(CefrLevel.B2)).isEqualTo(CefrLevel.B2);
        assertThat(topic.clamp(CefrLevel.C2)).isEqualTo(CefrLevel.B2);
    }
}
