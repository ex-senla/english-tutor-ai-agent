package com.hydroyura.eta.chatbot.infrastructure.bot;

import com.hydroyura.eta.chatbot.domain.chat.ChatState;
import com.hydroyura.eta.chatbot.domain.chat.LessonStates;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Матричный гард правила снятия reply-клавиатуры (issue #151, R11, design D2/D10).
 *
 * <p>Эталон задан литералами независимо от production-кода ({@link LessonStates} и
 * {@link ReplyKeyboardPolicy}): явный перечень пяти состояний урока и {@code ACTIVE}. Проверка
 * ломается при изменении множества состояний урока или числа состояний {@link ChatState}.</p>
 */
class ReplyKeyboardPolicyTest {

    private static final int GOLDEN_STATES_COUNT = 36;

    private static final Set<ChatState> EXPECTED_LESSON = EnumSet.of(
            ChatState.IN_LESSON,
            ChatState.AWAITING_POS,
            ChatState.AWAITING_TRANSLATION_CHOICE,
            ChatState.AWAITING_MANUAL_TRANSLATION,
            ChatState.AWAITING_DEDUP);

    private static final ChatState ACTIVE = ChatState.ACTIVE;

    @Test
    void shouldRemoveShouldMatchReferenceForAllStatePairs() {
        var mismatches = new ArrayList<String>();

        for (var oldState : ChatState.values()) {
            for (var newState : ChatState.values()) {
                var expected = expected(oldState, newState);
                var actual = ReplyKeyboardPolicy.shouldRemove(oldState, newState);
                if (expected != actual) {
                    mismatches.add(oldState + " -> " + newState + ": expected " + expected + " but was " + actual);
                }
            }
        }

        assertThat(mismatches)
                .as("расхождения с эталоном правила снятия reply-клавиатуры")
                .isEmpty();
    }

    @Test
    void chatStateCountShouldStayGolden() {
        assertThat(ChatState.values()).hasSize(GOLDEN_STATES_COUNT);
    }

    @Test
    void lessonStatesShouldMatchReferenceAndNotContainActive() {
        assertThat(LessonStates.ALL).containsExactlyInAnyOrderElementsOf(EXPECTED_LESSON);
        assertThat(LessonStates.ALL).doesNotContain(ACTIVE);
    }

    @Test
    void sameStateShouldNeverRequireRemoval() {
        for (var state : ChatState.values()) {
            assertThat(ReplyKeyboardPolicy.shouldRemove(state, state))
                    .as("shouldRemove(%s, %s)", state, state)
                    .isFalse();
        }
    }

    @Test
    void pointPairsShouldMatchContract() {
        var expected = List.of(
                new Pair(ChatState.IN_LESSON, ChatState.AWAITING_POS, false),
                new Pair(ChatState.AWAITING_POS, ChatState.AWAITING_DEDUP, false),
                new Pair(ChatState.AWAITING_TRANSLATION_CHOICE, ChatState.IN_LESSON, false),
                new Pair(ChatState.AWAITING_DEDUP, ChatState.STUDENT_OPTIONS, true),
                new Pair(ChatState.AWAITING_POS, ACTIVE, true),
                new Pair(ChatState.IN_LESSON, ACTIVE, true),
                new Pair(ACTIVE, ChatState.IN_LESSON, true),
                new Pair(ACTIVE, ChatState.AWAITING_STUDENT_NAME, true),
                new Pair(ChatState.STUDENT_OPTIONS, ChatState.AWAITING_POS, false),
                new Pair(ChatState.STUDENT_OPTIONS, ChatState.STUDENT_DETAILS, false),
                new Pair(ChatState.INITIAL, ACTIVE, true));

        for (var pair : expected) {
            assertThat(ReplyKeyboardPolicy.shouldRemove(pair.oldState(), pair.newState()))
                    .as("%s -> %s", pair.oldState(), pair.newState())
                    .isEqualTo(pair.expected());
        }
    }

    private static boolean expected(ChatState oldState, ChatState newState) {
        return (EXPECTED_LESSON.contains(oldState) && !EXPECTED_LESSON.contains(newState))
                || (oldState == ACTIVE && newState != ACTIVE)
                || (newState == ACTIVE && oldState != ACTIVE);
    }

    private record Pair(ChatState oldState, ChatState newState, boolean expected) {
    }
}
