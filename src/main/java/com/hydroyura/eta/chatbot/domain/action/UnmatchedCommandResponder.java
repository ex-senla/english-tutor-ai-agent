package com.hydroyura.eta.chatbot.domain.action;

import com.hydroyura.eta.chatbot.domain.chat.ChatState;
import java.util.Optional;

/**
 * Контракт контекстного ответа на команду нативного Telegram-меню, для которой в текущем
 * состоянии чата нет зарегистрированного перехода (issue #129).
 *
 * <p>Тексты и правило задаёт presentation-слой, в {@code StateMachine} ответ приходит готовым
 * через инъекцию — как и карта default-ответов, routing-слой не импортирует {@code chatbot.view}.</p>
 */
@FunctionalInterface
public interface UnmatchedCommandResponder {

    /**
     * Возвращает контекстный ответ на команду без перехода; {@link Optional#empty()} — правило
     * не применяется, машина возвращает default-ответ состояния.
     *
     * <p>Метод получает состояние, а не {@code Chat}, поэтому изменить состояние или контекст
     * чата невозможно (требование R3).</p>
     *
     * @param state   текущее состояние чата
     * @param command команда в том виде, в каком её отправил пользователь
     * @return контекстный ответ или {@link Optional#empty()}
     */
    Optional<ActionResult> respond(ChatState state, Action.Command command);
}
