package com.hydroyura.eta.chatbot.domain.chat;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * Состояния чат-бота. Каждая константа объявляет ровно один {@link ChatFlow} —
 * обязательный параметр конструктора гарантирует тотальность назначения.
 */
@Getter
@RequiredArgsConstructor
public enum ChatState {

    INITIAL(ChatFlow.REGISTRATION),
    AWAITING_REGISTRATION_NAME(ChatFlow.REGISTRATION),
    ACTIVE(ChatFlow.MAIN),
    AWAITING_STUDENT_NAME(ChatFlow.MAIN),
    AWAITING_STUDENT_LEVEL(ChatFlow.MAIN),
    STUDENTS_LIST(ChatFlow.MAIN),
    STUDENT_OPTIONS(ChatFlow.MAIN),
    STUDENT_DETAILS(ChatFlow.MAIN),
    AWAITING_STUDENT_LEVEL_CHANGE(ChatFlow.MAIN),
    AWAITING_STUDENT_DELETE(ChatFlow.MAIN),
    IN_LESSON(ChatFlow.LESSON),
    AWAITING_POS(ChatFlow.LESSON),
    AWAITING_TRANSLATION_CHOICE(ChatFlow.LESSON),
    AWAITING_MANUAL_TRANSLATION(ChatFlow.LESSON),
    AWAITING_DEDUP(ChatFlow.LESSON),
    STUDENT_SEARCH(ChatFlow.MAIN),
    AWAITING_EXERCISE_TYPE(ChatFlow.EXERCISE),
    AWAITING_EXERCISE_TOPIC(ChatFlow.EXERCISE),
    AWAITING_CUSTOM_TOPIC(ChatFlow.EXERCISE),
    AWAITING_EXERCISE_TOPIC_CONFIRM(ChatFlow.EXERCISE),
    AWAITING_EXERCISE_THEMATIC_TOPIC(ChatFlow.EXERCISE),
    AWAITING_EXERCISE_WORD_SELECTION(ChatFlow.EXERCISE),
    EXERCISE_REVIEW(ChatFlow.EXERCISE),
    AWAITING_EXERCISE_REMARK(ChatFlow.EXERCISE),
    STUDENT_DICTIONARY(ChatFlow.MAIN),
    STUDENT_REVIEW(ChatFlow.MAIN),
    ACCOUNT(ChatFlow.MAIN),
    SUPPORT(ChatFlow.MAIN),
    ADMIN_MENU(ChatFlow.MAIN),
    ADMIN_TEACHERS(ChatFlow.MAIN),
    ADMIN_TEACHER_STUDENTS(ChatFlow.MAIN),
    ADMIN_THREADS(ChatFlow.MAIN),
    ADMIN_THREAD_VIEW(ChatFlow.MAIN),
    ADMIN_FEEDBACK(ChatFlow.MAIN),
    STUDENT_PROGRESS(ChatFlow.MAIN),
    STUDENT_PROGRESS_LESSON(ChatFlow.MAIN);

    private final ChatFlow flow;
}
