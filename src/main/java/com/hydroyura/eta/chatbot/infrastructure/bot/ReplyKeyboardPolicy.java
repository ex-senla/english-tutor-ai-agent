package com.hydroyura.eta.chatbot.infrastructure.bot;

import com.hydroyura.eta.chatbot.domain.chat.ChatState;
import com.hydroyura.eta.chatbot.domain.chat.LessonStates;

/**
 * Чистая политика снятия reply-клавиатуры за апдейт (issue #151, design D2).
 *
 * <p>Отвечает на вопрос «снимать ли reply-клавиатуру при смене состояния {@code old -> new}».
 * Не выполняет I/O и не зависит от Spring: отправку и удаление служебного
 * {@code ReplyKeyboardRemove} делает {@link EnglishTutorBot}.</p>
 *
 * <p>Правило: клавиатура снимается ровно тогда, когда состояние изменилось и выполнено хотя бы
 * одно условие — выход из урока в не-урок, выход из {@code ACTIVE} или вход в {@code ACTIVE}.
 * Внутри урока клавиатура сохраняется; смена состояния сама по себе (в т.ч. из состояния в
 * себя) снятия не требует.</p>
 */
final class ReplyKeyboardPolicy {

    private ReplyKeyboardPolicy() {
    }

    static boolean shouldRemove(ChatState oldState, ChatState newState) {
        if (oldState == newState) {
            return false;
        }
        if (oldState == ChatState.ACTIVE || newState == ChatState.ACTIVE) {
            return true;
        }
        return LessonStates.contains(oldState) && !LessonStates.contains(newState);
    }
}
