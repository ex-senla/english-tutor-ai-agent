package com.hydroyura.eta.chatbot.domain.action;

import com.hydroyura.eta.chatbot.domain.chat.ChatState;
import java.util.Optional;

/**
 * Контракт контекстного ответа на неактуальную кнопку ({@code Action.Callback} или
 * {@code Action.Button}), для которой в текущем состоянии чата нет зарегистрированного перехода,
 * но сама кнопка известна машине по регистрации в другом состоянии (issue #151).
 *
 * <p>Тексты и правило задаёт presentation-слой, в {@code StateMachine} ответ приходит готовым
 * через инъекцию — routing-слой не импортирует {@code chatbot.view}. Метод получает состояние,
 * а не {@code Chat}, поэтому изменить состояние или контекст чата невозможно.</p>
 */
@FunctionalInterface
public interface UnmatchedButtonResponder {

    /**
     * Возвращает контекстный ответ на неактуальную кнопку; {@link Optional#empty()} — правило
     * не применяется (например, регистрационное состояние), машина возвращает default-ответ
     * состояния.
     *
     * @param state  текущее состояние чата
     * @param action действие пользователя ({@code Action.Callback} или {@code Action.Button})
     * @return контекстный ответ или {@link Optional#empty()}
     */
    Optional<ActionResult> respond(ChatState state, Action action);
}
