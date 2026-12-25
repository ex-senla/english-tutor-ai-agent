package com.hydroyura.eta.chatbot.application.statemachine.transition.videos;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.hydroyura.eta.chatbot.application.config.properties.ChatbotVideoProperties;
import com.hydroyura.eta.chatbot.domain.action.Action;
import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.chat.Chat;
import com.hydroyura.eta.chatbot.domain.chat.ChatId;
import com.hydroyura.eta.chatbot.domain.chat.ChatState;
import com.hydroyura.eta.chatbot.view.Messages;
import com.hydroyura.eta.chatbot.view.help.HelpView;
import com.hydroyura.eta.chatbot.view.videos.VideoTopic;
import com.hydroyura.eta.chatbot.view.videos.VideoView;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.slf4j.LoggerFactory;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit-тесты callback-перехода обучающих роликов (issue #113, design D4/D7): меню, возврат в
 * справку, доставка ролика по {@code file_id} темы, fail-soft пустого {@code file_id} с WARN без
 * {@code ERROR}, неизвестный payload, неизменность состояния и контекста чата.
 */
class VideosCbTransitionTest {

    private static final String USE_BUTTONS_BELOW = "Используйте кнопки ниже";

    private final ChatbotVideoProperties properties = new ChatbotVideoProperties();

    private final VideosCbTransition transition = new VideosCbTransition(properties, HelpView::reference);

    private ListAppender<ILoggingEvent> appender;

    @BeforeEach
    void setUp() {
        appender = new ListAppender<>();
        appender.start();
        logger().addAppender(appender);
    }

    @AfterEach
    void tearDown() {
        logger().detachAppender(appender);
    }

    @Test
    void menuPayloadShouldRenderVideosMenuWithCallbackMessageId() {
        var chat = chat();

        var result = transition.transit(chat, Action.callback("videos:menu", 42));

        assertThat(result).isEqualTo(VideoView.menu(42));
        assertUnchanged(chat);
    }

    @Test
    void backPayloadShouldDelegateToHelpScreenWithCallbackMessageId() {
        var chat = chat();

        var result = transition.transit(chat, Action.callback("videos:back", 42));

        assertThat(result).isEqualTo(HelpView.reference(42));
        assertUnchanged(chat);
    }

    @Test
    void backPayloadShouldUseGivenHelpScreenFunction() {
        var accountScreen = new VideosCbTransition(properties, messageId -> new ActionResult.TextResponse(
                "account-screen:" + messageId));

        var result = accountScreen.transit(chat(), Action.callback("videos:back", 7));

        assertThat(result).isEqualTo(new ActionResult.TextResponse("account-screen:7"));
    }

    @ParameterizedTest
    @EnumSource(VideoTopic.class)
    void topicPayloadShouldSendVideoWithConfiguredFileIdAndCatalogCaption(VideoTopic topic) {
        properties.getFileIds().put(topic.id(), "file-id-" + topic.id());
        var chat = chat();
        var stateBefore = chat.getState();
        var contextBefore = chat.contextView();

        var result = transition.transit(chat, Action.callback("videos:" + topic.id(), 42));

        assertThat(result).isEqualTo(new ActionResult.SendVideo("file-id-" + topic.id(), topic.caption()));
        assertThat(chat.getState()).isEqualTo(stateBefore);
        assertThat(chat.contextView()).isEqualTo(contextBefore);
    }

    @ParameterizedTest
    @EnumSource(VideoTopic.class)
    void blankFileIdShouldFailSoftWithoutSendVideo(VideoTopic topic) {
        properties.getFileIds().put(topic.id(), "   ");
        var chat = chat();
        var stateBefore = chat.getState();
        var contextBefore = chat.contextView();

        var result = transition.transit(chat, Action.callback("videos:" + topic.id(), 42));

        assertThat(result).isEqualTo(new ActionResult.TextResponse(Messages.VIDEO_UNAVAILABLE));
        assertThat(((ActionResult.TextResponse) result).text()).contains("Ролик временно недоступен");
        assertThat(chat.getState()).isEqualTo(stateBefore);
        assertThat(chat.contextView()).isEqualTo(contextBefore);
        assertThat(appender.list).anySatisfy(event -> {
            assertThat(event.getLevel()).isEqualTo(Level.WARN);
            assertThat(event.getFormattedMessage()).contains(topic.id());
        });
        assertThat(appender.list).noneMatch(event -> event.getLevel() == Level.ERROR);
    }

    @Test
    void missingFileIdShouldFailSoftWithWarnAndNoError() {
        var chat = chat();

        var result = transition.transit(chat, Action.callback("videos:exercise", 42));

        assertThat(result).isEqualTo(new ActionResult.TextResponse(Messages.VIDEO_UNAVAILABLE));
        assertThat(appender.list).anySatisfy(event -> {
            assertThat(event.getLevel()).isEqualTo(Level.WARN);
            assertThat(event.getFormattedMessage()).contains("learning video file_id is not configured")
                    .contains("exercise");
        });
        assertThat(appender.list).noneMatch(event -> event.getLevel() == Level.ERROR);
    }

    @Test
    void unknownOrRawPayloadShouldReturnUseButtonsBelowWithoutMutation() {
        properties.getFileIds().put("exercise", "file-id-exercise");

        for (var raw : List.of("videos:unknown", "videos", "videos:", "videos:menu:extra", "videos:back:x")) {
            var chat = chat();

            var result = transition.transit(chat, Action.callback(raw, 42));

            assertThat(result).as(raw).isEqualTo(new ActionResult.TextResponse(USE_BUTTONS_BELOW));
            assertUnchanged(chat);
        }
    }

    private void assertUnchanged(Chat chat) {
        assertThat(chat.getState()).isEqualTo(ChatState.ACTIVE);
        assertThat(chat.contextView()).isEmpty();
    }

    private static Chat chat() {
        var chat = Chat.ofDefaults(new ChatId(1L));
        chat.updateState(ChatState.ACTIVE);
        return chat;
    }

    private static Logger logger() {
        return (Logger) LoggerFactory.getLogger(VideosCbTransition.class);
    }
}
