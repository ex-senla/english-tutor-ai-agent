package com.hydroyura.eta.chatbot.domain.chat;

import com.hydroyura.eta.dictionary.api.word.PartOfSpeech;
import com.hydroyura.eta.exercise.api.exercise.ExerciseId;
import com.hydroyura.eta.exercise.api.exercise.ExerciseTopic;
import com.hydroyura.eta.exercise.api.exercise.ExerciseType;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * Единый реестр ключей контекста чата: строковое имя, тип значения и групповые
 * константы ключей для очистки флоу.
 */
@Getter
@RequiredArgsConstructor
public enum ContextKey {

    ACTIVE_LESSON_ID("activeLessonId", String.class),
    EXERCISE_ID("exerciseId", ExerciseId.class),
    EXERCISE_TOPIC("exerciseTopic", ExerciseTopic.class),
    EXERCISE_THEMATIC_TOPIC("exerciseThematicTopic", String.class),
    EXERCISE_TYPE("exerciseType", ExerciseType.class),
    TOPIC_SEARCH_QUERY("topicSearchQuery", String.class),
    TOPIC_PAGE("topicPage", Integer.class),
    TOPIC_NODE("topicNode", String.class),
    TOPIC_CANONICAL_NAME("topicCanonicalName", String.class),
    TOPIC_MATCHED_SLUG("topicMatchedSlug", String.class),
    SELECTED_STUDENT_ID("selectedStudentId", String.class),
    SELECTED_STUDENT_NAME("selectedStudentName", String.class),
    STUDENT_DELETE_CONFIRMATION("studentDeleteConfirmation", List.class),
    TEACHER_NAME("teacherName", String.class),
    PENDING_STUDENT_NAME("pendingStudentName", String.class),
    WORD_POS("wordPos", PartOfSpeech.class),
    WORD_VALUE("wordValue", String.class),
    WORD_TRANSLATIONS("wordTranslations", List.class),
    DICTIONARY_PAGE("dictionaryPage", Integer.class),
    REVIEW_PAGE("reviewPage", Integer.class),
    WORD_SELECTION("wordSelection", Set.class),
    WORD_FILTER("wordFilter", String.class),
    SELECTION_PAGE("selectionPage", Integer.class),
    SUPPORT_THREAD_ID("supportThreadId", String.class),
    ADMIN_SELECTED_TEACHER_ID("adminSelectedTeacherId", String.class),
    ADMIN_SELECTED_TEACHER_NAME("adminSelectedTeacherName", String.class),
    PROGRESS_PERIOD("progressPeriod", ProgressPeriod.class),
    PROGRESS_PAGE("progressPage", Integer.class),
    // id сообщения текущего активного inline-меню (Telegram messageId); вне групп очистки — issue #131
    ACTIVE_INLINE_MENU_ID("activeInlineMenuId", Integer.class);

    public static final EnumSet<ContextKey> TOPIC_NAVIGATION_KEYS;

    public static final EnumSet<ContextKey> WORD_FLOW_KEYS;

    public static final EnumSet<ContextKey> WORD_SELECTION_KEYS;

    public static final EnumSet<ContextKey> EXERCISE_SETUP_KEYS;

    public static final EnumSet<ContextKey> EXERCISE_FLOW_KEYS;

    public static final EnumSet<ContextKey> ADMIN_SESSION_KEYS;

    public static final EnumSet<ContextKey> PROGRESS_KEYS;

    public static final EnumSet<ContextKey> TEACHER_BOUND_KEYS;

    static {
        TOPIC_NAVIGATION_KEYS = EnumSet.of(
                TOPIC_SEARCH_QUERY, TOPIC_PAGE, TOPIC_NODE, TOPIC_CANONICAL_NAME, TOPIC_MATCHED_SLUG);
        WORD_FLOW_KEYS = EnumSet.of(WORD_VALUE, WORD_POS, WORD_TRANSLATIONS);
        WORD_SELECTION_KEYS = EnumSet.of(WORD_SELECTION, WORD_FILTER, SELECTION_PAGE);
        EXERCISE_SETUP_KEYS = EnumSet.of(EXERCISE_TYPE, EXERCISE_TOPIC, EXERCISE_THEMATIC_TOPIC);
        EXERCISE_FLOW_KEYS = EnumSet.of(EXERCISE_ID, EXERCISE_TYPE, EXERCISE_TOPIC, EXERCISE_THEMATIC_TOPIC);
        ADMIN_SESSION_KEYS = EnumSet.of(ADMIN_SELECTED_TEACHER_ID, ADMIN_SELECTED_TEACHER_NAME, SUPPORT_THREAD_ID);
        PROGRESS_KEYS = EnumSet.of(PROGRESS_PERIOD, PROGRESS_PAGE);
        TEACHER_BOUND_KEYS = EnumSet.of(
                SELECTED_STUDENT_ID, SELECTED_STUDENT_NAME, ACTIVE_LESSON_ID, PENDING_STUDENT_NAME, DICTIONARY_PAGE,
                REVIEW_PAGE, STUDENT_DELETE_CONFIRMATION);
        TEACHER_BOUND_KEYS.addAll(WORD_FLOW_KEYS);
        TEACHER_BOUND_KEYS.addAll(WORD_SELECTION_KEYS);
        TEACHER_BOUND_KEYS.addAll(TOPIC_NAVIGATION_KEYS);
        TEACHER_BOUND_KEYS.addAll(EXERCISE_FLOW_KEYS);
        TEACHER_BOUND_KEYS.addAll(PROGRESS_KEYS);
    }

    private final String value;

    private final Class<?> valueType;

    public static Optional<ContextKey> fromValue(String value) {
        if (value == null) {
            return Optional.empty();
        }
        for (var key : values()) {
            if (key.value.equals(value)) {
                return Optional.of(key);
            }
        }
        return Optional.empty();
    }
}
