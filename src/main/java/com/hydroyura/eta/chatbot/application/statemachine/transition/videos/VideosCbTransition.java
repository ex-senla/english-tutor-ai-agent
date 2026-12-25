package com.hydroyura.eta.chatbot.application.statemachine.transition.videos;

import com.hydroyura.eta.chatbot.application.config.properties.ChatbotVideoProperties;
import com.hydroyura.eta.chatbot.application.statemachine.transition.CallbackDispatcher;
import com.hydroyura.eta.chatbot.application.statemachine.transition.Transition;
import com.hydroyura.eta.chatbot.domain.action.Action;
import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.chat.Chat;
import com.hydroyura.eta.chatbot.view.Callbacks;
import com.hydroyura.eta.chatbot.view.Messages;
import com.hydroyura.eta.chatbot.view.videos.VideoTopic;
import com.hydroyura.eta.chatbot.view.videos.VideoView;
import java.util.Objects;
import java.util.function.Function;
import lombok.extern.slf4j.Slf4j;

/**
 * Композитный callback-переход обучающих роликов (issue #113, design D4/D7): один префикс
 * {@code videos} с payload {@code menu} (меню роликов), {@code back} (возврат на экран справки)
 * и {@code <topic-id>} (доставка ролика). Общий для состояний {@code ACTIVE} и {@code ACCOUNT}:
 * различие только в экране возврата, который передаётся функцией {@code helpScreen}.
 *
 * <p>Состояние и контекст чата переход не меняет. Недоступный ролик (пустой/незаданный
 * {@code file_id}) обрабатывается локально: WARN в лог и информационный ответ
 * {@link Messages#VIDEO_UNAVAILABLE} без {@code SendVideo} (design D4).</p>
 */
@Slf4j
public class VideosCbTransition implements Transition<Action.Callback> {

    private final ChatbotVideoProperties properties;

    private final CallbackDispatcher dispatcher;

    public VideosCbTransition(ChatbotVideoProperties properties, Function<Integer, ActionResult> helpScreen) {
        this.properties = Objects.requireNonNull(properties, "properties must not be null");
        Objects.requireNonNull(helpScreen, "helpScreen must not be null");
        var builder = CallbackDispatcher.builder()
                .exact(Callbacks.MENU, (chat, callback) -> VideoView.menu(callback.messageId()))
                .exact(Callbacks.BACK, (chat, callback) -> helpScreen.apply(callback.messageId()));
        for (var topic : VideoTopic.values()) {
            builder.exact(topic.id(), (chat, callback) -> play(topic));
        }
        this.dispatcher = builder.build();
    }

    @Override
    public ActionResult transit(Chat chat, Action.Callback callback) {
        return dispatcher.dispatch(chat, callback);
    }

    private ActionResult play(VideoTopic topic) {
        var fileId = properties.fileId(topic.id());
        if (Objects.isNull(fileId)) {
            log.warn("learning video file_id is not configured: topic={}", topic.id());
            return new ActionResult.TextResponse(Messages.VIDEO_UNAVAILABLE);
        }
        return new ActionResult.SendVideo(fileId, topic.caption());
    }
}
