package com.hydroyura.eta.chatbot.domain.chat;

import com.hydroyura.eta.dictionary.api.word.PartOfSpeech;
import com.hydroyura.eta.exercise.api.exercise.ExerciseId;
import com.hydroyura.eta.exercise.api.exercise.ExerciseTopic;
import com.hydroyura.eta.exercise.api.exercise.ExerciseType;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ContextKeyTest {

    @Test
    void topicNavigationKeysShouldHaveExactComposition() {
        assertThat(ContextKey.TOPIC_NAVIGATION_KEYS).containsExactlyInAnyOrder(
                ContextKey.TOPIC_SEARCH_QUERY,
                ContextKey.TOPIC_PAGE,
                ContextKey.TOPIC_NODE,
                ContextKey.TOPIC_CANONICAL_NAME,
                ContextKey.TOPIC_MATCHED_SLUG);
    }

    @Test
    void wordFlowKeysShouldHaveExactComposition() {
        assertThat(ContextKey.WORD_FLOW_KEYS).containsExactlyInAnyOrder(
                ContextKey.WORD_VALUE,
                ContextKey.WORD_POS,
                ContextKey.WORD_TRANSLATIONS);
    }

    @Test
    void wordSelectionKeysShouldHaveExactComposition() {
        assertThat(ContextKey.WORD_SELECTION_KEYS).containsExactlyInAnyOrder(
                ContextKey.WORD_SELECTION,
                ContextKey.WORD_FILTER,
                ContextKey.SELECTION_PAGE);
    }

    @Test
    void exerciseSetupKeysShouldHaveExactComposition() {
        assertThat(ContextKey.EXERCISE_SETUP_KEYS).containsExactlyInAnyOrder(
                ContextKey.EXERCISE_TYPE,
                ContextKey.EXERCISE_TOPIC,
                ContextKey.EXERCISE_THEMATIC_TOPIC);
    }

    @Test
    void exerciseFlowKeysShouldIncludeSetupAndExerciseId() {
        assertThat(ContextKey.EXERCISE_FLOW_KEYS).containsExactlyInAnyOrder(
                ContextKey.EXERCISE_ID,
                ContextKey.EXERCISE_TYPE,
                ContextKey.EXERCISE_TOPIC,
                ContextKey.EXERCISE_THEMATIC_TOPIC);
    }

    @Test
    void adminSessionKeysShouldHaveExactComposition() {
        assertThat(ContextKey.ADMIN_SESSION_KEYS).containsExactlyInAnyOrder(
                ContextKey.ADMIN_SELECTED_TEACHER_ID,
                ContextKey.ADMIN_SELECTED_TEACHER_NAME,
                ContextKey.SUPPORT_THREAD_ID);
    }

    @Test
    void progressKeysShouldHaveExactComposition() {
        assertThat(ContextKey.PROGRESS_KEYS).containsExactlyInAnyOrder(
                ContextKey.PROGRESS_PERIOD,
                ContextKey.PROGRESS_PAGE);
    }

    @Test
    void teacherBoundKeysShouldHaveExactCompositionAndExcludeSupport() {
        var expected = EnumSet.of(
                ContextKey.SELECTED_STUDENT_ID,
                ContextKey.SELECTED_STUDENT_NAME,
                ContextKey.STUDENT_DELETE_CONFIRMATION,
                ContextKey.ACTIVE_LESSON_ID,
                ContextKey.PENDING_STUDENT_NAME,
                ContextKey.DICTIONARY_PAGE,
                ContextKey.REVIEW_PAGE);
        expected.addAll(ContextKey.WORD_FLOW_KEYS);
        expected.addAll(ContextKey.WORD_SELECTION_KEYS);
        expected.addAll(ContextKey.TOPIC_NAVIGATION_KEYS);
        expected.addAll(ContextKey.EXERCISE_FLOW_KEYS);
        expected.addAll(ContextKey.PROGRESS_KEYS);

        assertThat(ContextKey.TEACHER_BOUND_KEYS).containsExactlyInAnyOrderElementsOf(expected);
        assertThat(ContextKey.TEACHER_BOUND_KEYS).contains(ContextKey.PROGRESS_PERIOD, ContextKey.PROGRESS_PAGE,
                ContextKey.REVIEW_PAGE);
        assertThat(ContextKey.TEACHER_BOUND_KEYS).doesNotContain(ContextKey.SUPPORT_THREAD_ID);
    }

    @Test
    void valueTypesShouldMatchRuntimeValues() {
        assertThat(ContextKey.SELECTED_STUDENT_ID.getValueType()).isEqualTo(String.class);
        assertThat(ContextKey.TOPIC_PAGE.getValueType()).isEqualTo(Integer.class);
        assertThat(ContextKey.WORD_TRANSLATIONS.getValueType()).isEqualTo(List.class);
        assertThat(ContextKey.WORD_SELECTION.getValueType()).isEqualTo(Set.class);
        assertThat(ContextKey.EXERCISE_ID.getValueType()).isEqualTo(ExerciseId.class);
        assertThat(ContextKey.EXERCISE_TYPE.getValueType()).isEqualTo(ExerciseType.class);
        assertThat(ContextKey.EXERCISE_TOPIC.getValueType()).isEqualTo(ExerciseTopic.class);
        assertThat(ContextKey.WORD_POS.getValueType()).isEqualTo(PartOfSpeech.class);
        assertThat(ContextKey.PROGRESS_PERIOD.getValueType()).isEqualTo(ProgressPeriod.class);
        assertThat(ContextKey.PROGRESS_PAGE.getValueType()).isEqualTo(Integer.class);
    }

    @Test
    void fromValueShouldResolveEveryKey() {
        for (var key : ContextKey.values()) {
            assertThat(ContextKey.fromValue(key.getValue())).contains(key);
        }
    }

    @Test
    void fromValueShouldReturnEmptyForUnknownOrNull() {
        assertThat(ContextKey.fromValue("unknown-key")).isEmpty();
        assertThat(ContextKey.fromValue(null)).isEmpty();
    }

    @Test
    void activeInlineMenuIdShouldBeOutsideEveryCleanupGroup() {
        var groups = List.of(
                ContextKey.TOPIC_NAVIGATION_KEYS,
                ContextKey.WORD_FLOW_KEYS,
                ContextKey.WORD_SELECTION_KEYS,
                ContextKey.EXERCISE_SETUP_KEYS,
                ContextKey.EXERCISE_FLOW_KEYS,
                ContextKey.ADMIN_SESSION_KEYS,
                ContextKey.PROGRESS_KEYS,
                ContextKey.TEACHER_BOUND_KEYS);

        assertThat(groups).allSatisfy(group -> assertThat(group).doesNotContain(ContextKey.ACTIVE_INLINE_MENU_ID));
        assertThat(ContextKey.ACTIVE_INLINE_MENU_ID.getValue()).isEqualTo("activeInlineMenuId");
        assertThat(ContextKey.ACTIVE_INLINE_MENU_ID.getValueType()).isEqualTo(Integer.class);
        assertThat(ContextKey.fromValue("activeInlineMenuId")).contains(ContextKey.ACTIVE_INLINE_MENU_ID);
    }

    @Test
    void registryShouldNotContainTeacherSwitchingKey() {
        assertThat(ContextKey.fromValue("actingTeacherId")).isEmpty();
        assertThat(ContextKey.values())
                .extracting(ContextKey::getValue)
                .doesNotContain("actingTeacherId");
    }
}
