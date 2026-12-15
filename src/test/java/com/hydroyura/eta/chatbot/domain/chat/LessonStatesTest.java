package com.hydroyura.eta.chatbot.domain.chat;

import java.util.EnumSet;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Unit-тесты единственного определения состояний урока (issue #151, design D1).
 */
class LessonStatesTest {

    private static final EnumSet<ChatState> EXPECTED = EnumSet.of(
            ChatState.IN_LESSON,
            ChatState.AWAITING_POS,
            ChatState.AWAITING_TRANSLATION_CHOICE,
            ChatState.AWAITING_MANUAL_TRANSLATION,
            ChatState.AWAITING_DEDUP);

    @Test
    void allShouldContainExactlyFiveLessonStates() {
        assertThat(LessonStates.ALL).containsExactlyInAnyOrderElementsOf(EXPECTED);
        assertThat(LessonStates.ALL).hasSize(5);
    }

    @Test
    void containsShouldBeTrueOnlyForLessonStates() {
        for (var state : ChatState.values()) {
            assertThat(LessonStates.contains(state))
                    .as("contains(%s)", state)
                    .isEqualTo(EXPECTED.contains(state));
        }
        assertThat(LessonStates.contains(ChatState.ACTIVE)).isFalse();
        assertThat(LessonStates.contains(ChatState.STUDENT_OPTIONS)).isFalse();
    }

    @Test
    void containsNullShouldBeFalse() {
        assertThat(LessonStates.contains(null)).isFalse();
    }

    @Test
    void allShouldBeUnmodifiable() {
        assertThatThrownBy(() -> LessonStates.ALL.add(ChatState.STUDENT_OPTIONS))
                .isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> LessonStates.ALL.remove(ChatState.AWAITING_DEDUP))
                .isInstanceOf(UnsupportedOperationException.class);
    }
}
