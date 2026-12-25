package com.hydroyura.eta.chatbot.application.statemachine.transition.awaitingexercisetopic;

import com.hydroyura.eta.chatbot.application.statemachine.transition.AccessTestFixtures;
import com.hydroyura.eta.teacher.api.teacher.SubscriptionPlan;
import com.hydroyura.eta.chatbot.application.config.properties.ChatbotPaginationProperties;
import com.hydroyura.eta.chatbot.application.statemachine.transition.awaitingexercisewordselection.ExerciseWordSelectionSupport;
import com.hydroyura.eta.chatbot.domain.action.Action;
import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.chat.Chat;
import com.hydroyura.eta.chatbot.domain.chat.ChatId;
import com.hydroyura.eta.chatbot.domain.chat.ChatState;
import com.hydroyura.eta.dictionary.api.dictionary.FindWords;
import com.hydroyura.eta.exercise.application.topic.GrammarTopicCatalog;
import com.hydroyura.eta.student.api.student.StudentQuery;
import java.util.List;
import org.junit.jupiter.api.Test;

import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.TOPIC_NODE;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.TOPIC_PAGE;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.TOPIC_SEARCH_QUERY;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

class InputAwaitingExerciseTopicTransitionTest {

    private static final String NEW_PROMPT =
            "🔍 Поиск по темам\n\nВведите фрагмент названия грамматической темы (например, present). "
                    + "Поиск выполняется по всем темам каталога.";

    private static final String NEW_BACK = "🔙 Назад к списку тем";

    @Test
    void shouldRepromptOnEmptyQuery() {
        var transition = new InputAwaitingExerciseTopicTransition(support());
        var chat = chat();
        var contextBefore = chat.contextView();

        var result = transition.transit(chat, new Action.Input("   "));

        assertThat(chat.getState()).isEqualTo(ChatState.AWAITING_EXERCISE_TOPIC);
        assertThat(chat.contextView()).isEqualTo(contextBefore);
        var screen = assertRepromptScreen(result);
        assertThat(screen.keyboard()).hasSize(1);
        assertThat(screen.keyboard().get(0)).hasSize(1);
        assertThat(screen.keyboard().get(0).get(0))
                .isEqualTo(new ActionResult.InlineButton(NEW_BACK, "topicnav:"));
    }

    @Test
    void shouldRepromptOnWhitespaceQueryFromNode() {
        var transition = new InputAwaitingExerciseTopicTransition(support());
        var chat = chat();
        chat.put(TOPIC_NODE, "present");
        chat.put(TOPIC_PAGE, 1);
        var contextBefore = chat.contextView();

        var result = transition.transit(chat, new Action.Input(" \t "));

        assertThat(chat.getState()).isEqualTo(ChatState.AWAITING_EXERCISE_TOPIC);
        assertThat(chat.contextView()).isEqualTo(contextBefore);
        assertThat(chat.get(TOPIC_NODE, String.class)).isEqualTo("present");
        assertThat(chat.get(TOPIC_PAGE, Integer.class)).isEqualTo(1);
        assertThat(chat.get(TOPIC_SEARCH_QUERY, String.class)).isNull();
        var screen = assertRepromptScreen(result);
        assertThat(screen.keyboard().get(0)).containsExactly(
                new ActionResult.InlineButton(NEW_BACK, "topicnav:present"));
    }

    @Test
    void shouldRepromptOnEmptyStringAndNullInput() {
        var transition = new InputAwaitingExerciseTopicTransition(support());

        var rootChat = chat();
        var rootContextBefore = rootChat.contextView();
        var rootScreen = assertRepromptScreen(transition.transit(rootChat, new Action.Input("")));
        assertThat(rootChat.getState()).isEqualTo(ChatState.AWAITING_EXERCISE_TOPIC);
        assertThat(rootChat.contextView()).isEqualTo(rootContextBefore);
        assertThat(rootScreen.keyboard().get(0)).containsExactly(
                new ActionResult.InlineButton(NEW_BACK, "topicnav:"));

        var nodeChat = chat();
        nodeChat.put(TOPIC_NODE, "present");
        var nodeContextBefore = nodeChat.contextView();
        var nodeScreen = assertRepromptScreen(transition.transit(nodeChat, new Action.Input(null)));
        assertThat(nodeChat.getState()).isEqualTo(ChatState.AWAITING_EXERCISE_TOPIC);
        assertThat(nodeChat.contextView()).isEqualTo(nodeContextBefore);
        assertThat(nodeScreen.keyboard().get(0)).containsExactly(
                new ActionResult.InlineButton(NEW_BACK, "topicnav:present"));
    }

    @Test
    void shouldContinueSearchAfterEmptyInput() {
        var transition = new InputAwaitingExerciseTopicTransition(support());
        var chat = chat();
        chat.put(TOPIC_NODE, "present");

        var reprompt = assertRepromptScreen(transition.transit(chat, new Action.Input("   ")));
        assertThat(reprompt.keyboard().get(0)).containsExactly(
                new ActionResult.InlineButton(NEW_BACK, "topicnav:present"));
        assertThat(chat.get(TOPIC_SEARCH_QUERY, String.class)).isNull();

        var result = transition.transit(chat, new Action.Input("present"));

        assertThat(chat.getState()).isEqualTo(ChatState.AWAITING_EXERCISE_TOPIC);
        assertThat(chat.get(TOPIC_SEARCH_QUERY, String.class)).isEqualTo("present");
        assertThat(chat.get(TOPIC_PAGE, Integer.class)).isZero();
        assertThat(result).isInstanceOf(ActionResult.TextWithInlineKeyboard.class);
        var screen = (ActionResult.TextWithInlineKeyboard) result;
        assertThat(screen.text()).isEqualTo("🔍 Найдено:");
        var buttons = allButtons(screen.keyboard());
        assertThat(buttons).contains(new ActionResult.InlineButton(NEW_BACK, "topicnav:present"));
        assertThat(buttons.stream().map(ActionResult.InlineButton::text))
                .contains("Tenses and Aspects › Present › Present Simple");
    }

    @Test
    void shouldSearchAndStoreQuery() {
        var transition = new InputAwaitingExerciseTopicTransition(support());

        var chat = chat();
        var result = transition.transit(chat, new Action.Input("simple"));

        assertThat(chat.get(TOPIC_SEARCH_QUERY, String.class)).isEqualTo("simple");
        assertThat(chat.get(TOPIC_PAGE, Integer.class)).isZero();
        assertThat(result).isInstanceOf(ActionResult.TextWithInlineKeyboard.class);
    }

    private static ActionResult.TextWithInlineKeyboard assertRepromptScreen(ActionResult result) {
        assertThat(result).isInstanceOf(ActionResult.TextWithInlineKeyboard.class);
        var screen = (ActionResult.TextWithInlineKeyboard) result;
        assertThat(screen.cleanupMessageId()).isNull();
        assertThat(screen.text()).isEqualTo(NEW_PROMPT);
        return screen;
    }

    private static List<ActionResult.InlineButton> allButtons(List<List<ActionResult.InlineButton>> keyboard) {
        return keyboard.stream().flatMap(List::stream).toList();
    }

    private TopicFlowSupport support() {
        var studentQuery = mock(StudentQuery.class);
        var findWords = mock(FindWords.class);
        var exerciseTopics = new GrammarTopicCatalog("/exercise/topics/v2/standard/grammar-topics.json");
        return new TopicFlowSupport(studentQuery, findWords, exerciseTopics, new ChatbotPaginationProperties(),
                new ExerciseWordSelectionSupport(studentQuery, findWords, new ChatbotPaginationProperties()),
                AccessTestFixtures.access(SubscriptionPlan.PREMIUM, exerciseTopics), AccessTestFixtures.resolver());
    }

    private Chat chat() {
        var chat = Chat.ofDefaults(new ChatId(1L));
        chat.updateState(ChatState.AWAITING_EXERCISE_TOPIC);
        return chat;
    }
}
