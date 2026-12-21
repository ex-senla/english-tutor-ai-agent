package com.hydroyura.eta.exercise.domain.topic;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CefrLevelTest {

    @Test
    void shouldBeOrderedFromA1ToC2() {
        assertThat(CefrLevel.values()).containsExactly(
                CefrLevel.A1, CefrLevel.A2, CefrLevel.B1, CefrLevel.B2, CefrLevel.C1, CefrLevel.C2);
        assertThat(CefrLevel.A2).isLessThan(CefrLevel.B1);
    }

    @ParameterizedTest
    @ValueSource(strings = {"A1",
            "a1",
            " b2 ",
            "C2"})
    void shouldParseCaseInsensitivelyIgnoringSurroundingSpaces(String value) {
        assertThat(CefrLevel.parse(value).name()).isEqualTo(value.trim().toUpperCase());
    }

    @ParameterizedTest
    @ValueSource(strings = {"",
            " ",
            "A0",
            "D1",
            "A3",
            "B",
            "beginner",
            "A 1"})
    void shouldRejectGarbage(String value) {
        assertThatThrownBy(() -> CefrLevel.parse(value))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Unknown CEFR level");
    }

    @Test
    void shouldRejectNull() {
        assertThatThrownBy(() -> CefrLevel.parse(null)).isInstanceOf(NullPointerException.class);
    }

    @Test
    void shouldClampBelowRangeToMin() {
        assertThat(CefrLevel.A1.clamp(CefrLevel.B1, CefrLevel.B2)).isEqualTo(CefrLevel.B1);
    }

    @Test
    void shouldClampAboveRangeToMax() {
        assertThat(CefrLevel.C2.clamp(CefrLevel.A1, CefrLevel.B1)).isEqualTo(CefrLevel.B1);
    }

    @Test
    void shouldKeepLevelInsideRange() {
        assertThat(CefrLevel.A2.clamp(CefrLevel.A1, CefrLevel.B1)).isEqualTo(CefrLevel.A2);
        assertThat(CefrLevel.A1.clamp(CefrLevel.A1, CefrLevel.B1)).isEqualTo(CefrLevel.A1);
        assertThat(CefrLevel.B1.clamp(CefrLevel.A1, CefrLevel.B1)).isEqualTo(CefrLevel.B1);
    }

    @Test
    void shouldClampToSingleLevelRange() {
        assertThat(CefrLevel.A1.clamp(CefrLevel.B1, CefrLevel.B1)).isEqualTo(CefrLevel.B1);
        assertThat(CefrLevel.C2.clamp(CefrLevel.B1, CefrLevel.B1)).isEqualTo(CefrLevel.B1);
    }

    @Test
    void shouldRejectInvertedRange() {
        assertThatThrownBy(() -> CefrLevel.A1.clamp(CefrLevel.B2, CefrLevel.A2))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("above max");
    }
}
