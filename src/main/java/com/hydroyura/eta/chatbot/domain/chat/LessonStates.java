package com.hydroyura.eta.chatbot.domain.chat;

import java.util.Collections;
import java.util.EnumSet;
import java.util.Objects;
import java.util.Set;

/**
 * Единственное определение множества состояний урока чат-бота (issue #151, design D1).
 *
 * <p>Используется и для выбора цели завершения урока ({@code FinishLessonTransition}), и для
 * жизненного цикла reply-клавиатуры урока ({@code ReplyKeyboardPolicy}). Набор задан явно и не
 * выводится из {@link ChatFlow}: флоу — чистая метаданная состояния ({@code ChatFlowGuardTest}),
 * совпадение с ним сегодня не является контрактом.</p>
 */
public final class LessonStates {

    /**
     * Состояния урока: {@code IN_LESSON}, {@code AWAITING_POS},
     * {@code AWAITING_TRANSLATION_CHOICE}, {@code AWAITING_MANUAL_TRANSLATION},
     * {@code AWAITING_DEDUP}.
     */
    public static final Set<ChatState> ALL = Collections.unmodifiableSet(EnumSet.of(
            ChatState.IN_LESSON,
            ChatState.AWAITING_POS,
            ChatState.AWAITING_TRANSLATION_CHOICE,
            ChatState.AWAITING_MANUAL_TRANSLATION,
            ChatState.AWAITING_DEDUP));

    private LessonStates() {
    }

    /**
     * Является ли состояние состоянием урока; {@code null} → {@code false}.
     */
    public static boolean contains(ChatState state) {
        return Objects.nonNull(state) && ALL.contains(state);
    }
}
