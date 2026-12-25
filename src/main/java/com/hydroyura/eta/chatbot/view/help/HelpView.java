package com.hydroyura.eta.chatbot.view.help;

import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.view.Buttons;
import com.hydroyura.eta.chatbot.view.Callbacks;
import com.hydroyura.eta.chatbot.view.Messages;
import com.hydroyura.eta.chatbot.view.videos.VideoView;
import java.util.List;

import static com.hydroyura.eta.chatbot.view.util.ViewUtils.createCallbackData;

/**
 * Экран справки состояния {@code ACTIVE} (issue #113, design D8/D9): текст онбординг-обзора
 * ({@link Messages#ONBOARDING_REVIEW}, без суффикса «Главное меню»), кнопка входа в обучающие
 * ролики и кнопка возврата в главное меню ({@code mainmenu:main}).
 */
public final class HelpView {

    private HelpView() {
    }

    /**
     * Ответ на команду {@code /help} в {@code ACTIVE}: новое сообщение с экраном справки.
     */
    public static ActionResult reference() {
        return new ActionResult.TextWithInlineKeyboard(Messages.ONBOARDING_REVIEW, keyboard());
    }

    /**
     * Возврат из меню роликов: тот же экран справки правкой сообщения.
     */
    public static ActionResult reference(int messageId) {
        return new ActionResult.EditMessageText(messageId, Messages.ONBOARDING_REVIEW, keyboard());
    }

    private static List<List<ActionResult.InlineButton>> keyboard() {
        return List.of(
                List.of(VideoView.entryButton()),
                List.of(new ActionResult.InlineButton(Buttons.NAV_BACK,
                        createCallbackData(Callbacks.MAIN_MENU, Callbacks.MAIN))));
    }
}
