package com.hydroyura.eta.chatbot.view.videos;

import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.view.Buttons;
import com.hydroyura.eta.chatbot.view.Callbacks;
import com.hydroyura.eta.chatbot.view.Messages;
import java.util.ArrayList;
import java.util.List;

import static com.hydroyura.eta.chatbot.view.util.ViewUtils.createCallbackData;

/**
 * Экран меню обучающих роликов (issue #113, design D8): три ряда по две темы в порядке
 * {@link VideoTopic#values()} и кнопка «🔙 Назад» ({@code videos:back}).
 */
public final class VideoView {

    private static final int TOPICS_PER_ROW = 2;

    private VideoView() {
    }

    /**
     * Меню роликов правкой того же сообщения (состояние и контекст чата не меняются).
     */
    public static ActionResult menu(int messageId) {
        return new ActionResult.EditMessageText(messageId, Messages.VIDEOS_MENU, menuKeyboard());
    }

    /**
     * Единственный источник кнопки входа «🎬 Обучающие ролики» ({@code videos:menu}) для всех
     * трёх точек входа: онбординг-сообщение, справка личного кабинета, экран справки {@code ACTIVE}.
     *
     * <p>Возвращает {@link ActionResult.InlineButton}, поэтому не считается «фабрикой экрана»
     * структурного гарда {@code ScreenCatalog}.</p>
     */
    public static ActionResult.InlineButton entryButton() {
        return new ActionResult.InlineButton(Buttons.LEARNING_VIDEOS,
                createCallbackData(Callbacks.VIDEOS, Callbacks.MENU));
    }

    private static List<List<ActionResult.InlineButton>> menuKeyboard() {
        var rows = new ArrayList<List<ActionResult.InlineButton>>();
        var topics = VideoTopic.values();
        for (var i = 0; i < topics.length; i += TOPICS_PER_ROW) {
            var row = new ArrayList<ActionResult.InlineButton>();
            for (var j = i; j < Math.min(i + TOPICS_PER_ROW, topics.length); j++) {
                row.add(topicButton(topics[j]));
            }
            rows.add(List.copyOf(row));
        }
        rows.add(List.of(new ActionResult.InlineButton(Buttons.NAV_BACK,
                createCallbackData(Callbacks.VIDEOS, Callbacks.BACK))));
        return List.copyOf(rows);
    }

    private static ActionResult.InlineButton topicButton(VideoTopic topic) {
        return new ActionResult.InlineButton(topic.buttonLabel(),
                createCallbackData(Callbacks.VIDEOS, topic.id()));
    }
}
