package com.hydroyura.eta.chatbot.application.statemachine.transition.active;

import com.hydroyura.eta.chatbot.application.statemachine.transition.ActiveMenuSupport;
import com.hydroyura.eta.chatbot.application.statemachine.transition.CallbackDispatcher;
import com.hydroyura.eta.chatbot.application.statemachine.transition.Transition;
import com.hydroyura.eta.chatbot.domain.action.Action;
import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.chat.Chat;
import com.hydroyura.eta.chatbot.view.Callbacks;
import java.util.Objects;

/**
 * Композитный callback-переход быстрых кнопок главного меню (issue #128): один префикс
 * {@code mainmenu} с под-действиями {@code list}, {@code new}, {@code find}, {@code account}.
 *
 * <p>Каждое под-действие делегируется тому же экземпляру перехода, что обслуживает одноимённую
 * команду главного меню ({@code /list}, {@code /new}, {@code /find}, {@code /account}), поэтому
 * наблюдаемый результат кнопки и команды совпадает. Под-действие {@code main} (issue #113)
 * возвращает главное меню из экрана справки {@code /help}. Несовпавший payload обрабатывает
 * запасной ответ {@link CallbackDispatcher} ({@code USE_BUTTONS_BELOW}).</p>
 */
public class MainMenuCbActiveTransition implements Transition<Action.Callback> {

    private final CallbackDispatcher dispatcher;

    public MainMenuCbActiveTransition(Transition<Action> studentList, Transition<Action> newStudent,
            Transition<Action> studentSearch, Transition<Action> account, ActiveMenuSupport activeMenuSupport) {
        Objects.requireNonNull(studentList, "studentList must not be null");
        Objects.requireNonNull(newStudent, "newStudent must not be null");
        Objects.requireNonNull(studentSearch, "studentSearch must not be null");
        Objects.requireNonNull(account, "account must not be null");
        Objects.requireNonNull(activeMenuSupport, "activeMenuSupport must not be null");
        this.dispatcher = CallbackDispatcher.builder()
                .exact(Callbacks.MAIN_MENU_LIST, (chat, callback) -> studentList.transit(chat, callback))
                .exact(Callbacks.MAIN_MENU_NEW, (chat, callback) -> newStudent.transit(chat, callback))
                .exact(Callbacks.MAIN_MENU_FIND, (chat, callback) -> studentSearch.transit(chat, callback))
                .exact(Callbacks.MAIN_MENU_ACCOUNT, (chat, callback) -> account.transit(chat, callback))
                .exact(Callbacks.MAIN, (chat, callback) -> activeMenuSupport.render(chat, callback.messageId()))
                .build();
    }

    @Override
    public ActionResult transit(Chat chat, Action.Callback callback) {
        return dispatcher.dispatch(chat, callback);
    }
}
