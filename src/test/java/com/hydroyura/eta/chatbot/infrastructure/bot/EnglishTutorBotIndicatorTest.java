package com.hydroyura.eta.chatbot.infrastructure.bot;

import com.hydroyura.eta.chatbot.application.ChatService;
import com.hydroyura.eta.chatbot.application.statemachine.StateMachine;
import com.hydroyura.eta.chatbot.domain.action.Action;
import com.hydroyura.eta.chatbot.domain.chat.Chat;
import com.hydroyura.eta.chatbot.domain.chat.ChatId;
import com.hydroyura.eta.chatbot.domain.chat.ChatState;
import com.hydroyura.eta.chatbot.view.Buttons;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static com.hydroyura.eta.chatbot.view.Messages.CHECKING_TOPIC;
import static com.hydroyura.eta.chatbot.view.Messages.GENERATING_EXERCISE;
import static com.hydroyura.eta.chatbot.view.Messages.TRANSLATING_WORD;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

/**
 * Таблица решений {@code EnglishTutorBot.indicatorFor}: пара «состояние чата до перехода ×
 * действие» → текст индикатора либо {@code null} (issue #134, design D2/D9).
 */
class EnglishTutorBotIndicatorTest {

    private static final int MESSAGE_ID = 1;

    private EnglishTutorBot bot;

    @BeforeEach
    void setUp() {
        bot = new EnglishTutorBot("test-token", "test-bot", mock(ChatService.class), mock(UpdateParser.class),
                mock(SendMessageConverter.class), mock(StateMachine.class), mock(ResponseSender.class),
                new BotErrorMapper(), mock(BotHealthMetrics.class), mock(CommandMenuSynchronizer.class));
    }

    @Test
    void shouldNotShowIndicatorOnThematicTopicInput() {
        var chat = chat(ChatState.AWAITING_EXERCISE_THEMATIC_TOPIC);

        assertThat(bot.indicatorFor(chat, new Action.Input("Travel"))).isNull();
    }

    @Test
    void shouldNotShowIndicatorOnThematicTopicSkipCallback() {
        var chat = chat(ChatState.AWAITING_EXERCISE_THEMATIC_TOPIC);

        assertThat(bot.indicatorFor(chat, Action.callback("topicskip", MESSAGE_ID))).isNull();
    }

    @Test
    void shouldShowGenerationIndicatorOnWordSelectionDone() {
        var chat = chat(ChatState.AWAITING_EXERCISE_WORD_SELECTION);

        assertThat(bot.indicatorFor(chat, Action.callback("exdone", MESSAGE_ID))).isEqualTo(GENERATING_EXERCISE);
    }

    @Test
    void shouldShowGenerationIndicatorOnWordSelectionContinue() {
        var chat = chat(ChatState.AWAITING_EXERCISE_WORD_SELECTION);

        assertThat(bot.indicatorFor(chat, Action.callback("excont", MESSAGE_ID))).isEqualTo(GENERATING_EXERCISE);
    }

    @Test
    void shouldShowCheckingTopicIndicatorOnCustomTopicInput() {
        var chat = chat(ChatState.AWAITING_CUSTOM_TOPIC);

        assertThat(bot.indicatorFor(chat, new Action.Input("Travel"))).isEqualTo(CHECKING_TOPIC);
    }

    @Test
    void shouldShowTranslationIndicatorOnWordInputInLesson() {
        var chat = chat(ChatState.IN_LESSON);

        assertThat(bot.indicatorFor(chat, new Action.Input("apple"))).isEqualTo(TRANSLATING_WORD);
    }

    @ParameterizedTest
    @ValueSource(strings = {"pos:noun",
            "pos:verb",
            "pos:adjective",
            "pos:expression"})
    void shouldShowTranslationIndicatorOnPosCallback(String callbackData) {
        var chat = chat(ChatState.AWAITING_POS);

        assertThat(bot.indicatorFor(chat, Action.callback(callbackData, MESSAGE_ID))).isEqualTo(TRANSLATING_WORD);
    }

    @Test
    void shouldNotShowIndicatorOnCommandInLesson() {
        var chat = chat(ChatState.IN_LESSON);

        assertThat(bot.indicatorFor(chat, new Action.Command("/finishlesson"))).isNull();
        assertThat(bot.indicatorFor(chat, new Action.Command("/start"))).isNull();
    }

    @Test
    void shouldNotShowIndicatorOnReplyButtonInLesson() {
        var chat = chat(ChatState.IN_LESSON);

        assertThat(Buttons.REPLY_BUTTONS).allSatisfy(
                button -> assertThat(bot.indicatorFor(chat, new Action.Button(button))).isNull());
    }

    @Test
    void shouldNotShowIndicatorOnStalePosCallbackInLesson() {
        var chat = chat(ChatState.IN_LESSON);

        assertThat(bot.indicatorFor(chat, Action.callback("pos:noun", 424242))).isNull();
    }

    @Test
    void shouldNotShowIndicatorOnNonPosActionsInAwaitingPos() {
        var chat = chat(ChatState.AWAITING_POS);

        assertThat(bot.indicatorFor(chat, new Action.Input("apple"))).isNull();
        assertThat(bot.indicatorFor(chat, new Action.Command("/start"))).isNull();
        assertThat(bot.indicatorFor(chat, new Action.Button(Buttons.FINISH_LESSON))).isNull();
        assertThat(bot.indicatorFor(chat, Action.callback("poschange", MESSAGE_ID))).isNull();
        assertThat(bot.indicatorFor(chat, Action.callback("translation:0", MESSAGE_ID))).isNull();
    }

    @Test
    void shouldNotShowIndicatorOnTranslationChoiceCallbacks() {
        var chat = chat(ChatState.AWAITING_TRANSLATION_CHOICE);

        assertThat(bot.indicatorFor(chat, Action.callback("translation:0", MESSAGE_ID))).isNull();
        assertThat(bot.indicatorFor(chat, Action.callback("translation:own", MESSAGE_ID))).isNull();
        assertThat(bot.indicatorFor(chat, Action.callback("poschange", MESSAGE_ID))).isNull();
    }

    @Test
    void shouldNotShowIndicatorOnManualTranslationInput() {
        var chat = chat(ChatState.AWAITING_MANUAL_TRANSLATION);

        assertThat(bot.indicatorFor(chat, new Action.Input("яблоко"))).isNull();
    }

    @Test
    void shouldNotShowIndicatorOnDedupCallbacks() {
        var chat = chat(ChatState.AWAITING_DEDUP);

        assertThat(bot.indicatorFor(chat, Action.callback("dedup:skip", MESSAGE_ID))).isNull();
        assertThat(bot.indicatorFor(chat, Action.callback("dedup:update", MESSAGE_ID))).isNull();
    }

    @Test
    void shouldNotShowIndicatorOnExerciseRemarkInput() {
        var chat = chat(ChatState.AWAITING_EXERCISE_REMARK);

        assertThat(bot.indicatorFor(chat, new Action.Input("сделай проще"))).isNull();
    }

    @Test
    void translatingWordTextShouldBeStable() {
        assertThat(TRANSLATING_WORD).isEqualTo("⏳ Перевожу…");
        assertThat(GENERATING_EXERCISE).isEqualTo("⏳ Генерирую упражнение…");
        assertThat(CHECKING_TOPIC).isEqualTo("⏳ Проверяю тему…");
    }

    private Chat chat(ChatState state) {
        var chat = Chat.ofDefaults(new ChatId(1L));
        chat.updateState(state);
        return chat;
    }
}
