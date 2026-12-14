package com.hydroyura.eta.chatbot.application.statemachine.transition.awaitingexercisetopic;

import com.hydroyura.eta.chatbot.application.config.properties.ChatbotPaginationProperties;
import com.hydroyura.eta.chatbot.application.statemachine.transition.awaitingexercisethematictopic.InputAwaitingExerciseThematicTopicTransition;
import com.hydroyura.eta.chatbot.application.statemachine.transition.awaitingexercisewordselection.ExerciseWordSelectionSupport;
import com.hydroyura.eta.chatbot.domain.action.Action;
import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.action.CallbackData;
import com.hydroyura.eta.chatbot.domain.chat.Chat;
import com.hydroyura.eta.chatbot.domain.chat.ChatId;
import com.hydroyura.eta.chatbot.domain.chat.ChatState;
import com.hydroyura.eta.chatbot.view.Buttons;
import com.hydroyura.eta.chatbot.view.Callbacks;
import com.hydroyura.eta.chatbot.view.Messages;
import com.hydroyura.eta.dictionary.api.dictionary.DictionaryId;
import com.hydroyura.eta.dictionary.api.dictionary.FindWords;
import com.hydroyura.eta.dictionary.api.word.PartOfSpeech;
import com.hydroyura.eta.dictionary.api.word.WordInfoId;
import com.hydroyura.eta.dictionary.api.word.WordProjection;
import com.hydroyura.eta.dictionary.api.word.WordStatus;
import com.hydroyura.eta.exercise.api.exercise.CatalogTopic;
import com.hydroyura.eta.exercise.api.exercise.ExerciseTopic;
import com.hydroyura.eta.exercise.application.topic.GrammarTopicCatalog;
import com.hydroyura.eta.student.api.student.StudentId;
import com.hydroyura.eta.student.api.student.StudentQuery;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.EXERCISE_TOPIC;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.SELECTED_STUDENT_ID;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.TOPIC_NODE;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.TOPIC_PAGE;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.TOPIC_SEARCH_QUERY;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.WORD_SELECTION;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class TopicFlowTransitionTest {

    private TopicFlowSupport support;

    private StudentId studentId;

    private DictionaryId dictionaryId;

    @BeforeEach
    void setUp() {
        var studentQuery = mock(StudentQuery.class);
        var findWords = mock(FindWords.class);
        studentId = StudentId.generate();
        dictionaryId = DictionaryId.generate();

        var inProgressId = WordInfoId.generate();
        when(studentQuery.getDictionaryId(studentId)).thenReturn(Optional.of(dictionaryId));
        when(findWords.findByDictionaryId(dictionaryId)).thenReturn(Set.of(
                new WordProjection(inProgressId, "travel", Set.of("путешествовать"), PartOfSpeech.VERB,
                        WordStatus.IN_PROGRESS)));

        support = new TopicFlowSupport(studentQuery, findWords,
                new GrammarTopicCatalog("/exercise/topics/test-grammar-topics.json"),
                new ChatbotPaginationProperties(),
                new ExerciseWordSelectionSupport(studentQuery, findWords, new ChatbotPaginationProperties()));
    }

    @Test
    void shouldNavigateToNodeAndShowChildren() {
        var transition = new TopicNavCbAwaitingExerciseTopicTransition(support);
        var chat = chat(ChatState.AWAITING_EXERCISE_TOPIC);

        var result = transition.transit(chat, Action.callback("topicnav" + ":" + "present", 1));

        assertThat(chat.getState()).isEqualTo(ChatState.AWAITING_EXERCISE_TOPIC);
        assertThat(chat.get(TOPIC_NODE, String.class)).isEqualTo("present");
        assertThat(result).isInstanceOf(ActionResult.EditMessageText.class);
    }

    @Test
    void shouldSelectCatalogTopicAndEnterThematicTopic() {
        var transition = new TopicCbAwaitingExerciseTopicTransition(support);
        var chat = chat(ChatState.AWAITING_EXERCISE_TOPIC);

        var result = transition.transit(chat, Action.callback("topic" + ":" + "present-simple", 1));

        assertThat(chat.getState()).isEqualTo(ChatState.AWAITING_EXERCISE_THEMATIC_TOPIC);
        assertThat(chat.get(EXERCISE_TOPIC, ExerciseTopic.class)).isEqualTo(new CatalogTopic("present-simple"));
        assertThat(result).isInstanceOf(ActionResult.TextWithInlineKeyboard.class);
    }

    @Test
    void shouldSearchByText() {
        var transition = new InputAwaitingExerciseTopicTransition(support);
        var chat = chat(ChatState.AWAITING_EXERCISE_TOPIC);

        var result = transition.transit(chat, new Action.Input("simple"));

        assertThat(chat.get(TOPIC_SEARCH_QUERY, String.class)).isEqualTo("simple");
        assertThat(result).isInstanceOf(ActionResult.TextWithInlineKeyboard.class);
    }

    @Test
    void shouldShowNothingFoundForSearchWithoutResults() {
        var transition = new InputAwaitingExerciseTopicTransition(support);
        var chat = chat(ChatState.AWAITING_EXERCISE_TOPIC);

        var result = transition.transit(chat, new Action.Input("zzz"));

        assertThat(result).isInstanceOf(ActionResult.TextWithInlineKeyboard.class);
        assertThat(((ActionResult.TextWithInlineKeyboard) result).text()).contains("Ничего не найдено");
    }

    @Test
    void shouldEnterSelfTopic() {
        var transition = new TopicSelfCbAwaitingExerciseTopicTransition(support);
        var chat = chat(ChatState.AWAITING_EXERCISE_TOPIC);

        var result = transition.transit(chat, Action.callback("topicself", 1));

        assertThat(chat.getState()).isEqualTo(ChatState.AWAITING_CUSTOM_TOPIC);
        assertThat(result).isInstanceOf(ActionResult.EditMessageText.class);
    }

    @Test
    void shouldPreselectInProgressWordsOnWordSelection() {
        var topicTransition = new TopicCbAwaitingExerciseTopicTransition(support);
        var thematicTransition = new InputAwaitingExerciseThematicTopicTransition(support);
        var chat = chat(ChatState.AWAITING_EXERCISE_TOPIC);

        topicTransition.transit(chat, Action.callback("topic" + ":" + "present-simple", 1));
        thematicTransition.transit(chat, new Action.Input("Travel"));

        var selection = chat.getStringSet(WORD_SELECTION);
        assertThat(selection).isNotEmpty();
        assertThat(chat.getState()).isEqualTo(ChatState.AWAITING_EXERCISE_WORD_SELECTION);
    }

    @Test
    void shouldReturnToRootListFromRootSection() {
        var transition = new TopicNavCbAwaitingExerciseTopicTransition(support);
        var chat = chat(ChatState.AWAITING_EXERCISE_TOPIC);
        chat.put(TOPIC_NODE, "tenses-and-aspects");
        chat.put(TOPIC_PAGE, 1);
        chat.put(TOPIC_SEARCH_QUERY, "pres");

        var result = transition.transit(chat, Action.callback("topicnav:", 7));

        assertThat(chat.getState()).isEqualTo(ChatState.AWAITING_EXERCISE_TOPIC);
        assertThat(chat.get(TOPIC_NODE, String.class)).isNull();
        assertThat(chat.get(TOPIC_PAGE, Integer.class)).isZero();
        assertThat(chat.get(TOPIC_SEARCH_QUERY, String.class)).isNull();

        assertThat(result).isInstanceOf(ActionResult.EditMessageText.class);
        var edit = (ActionResult.EditMessageText) result;
        assertThat(edit.messageId()).isEqualTo(7);
        assertThat(edit.text()).isEqualTo(Messages.TOPIC_SELECTION);
        assertThat(allButtons(result)).contains(
                new ActionResult.InlineButton(Buttons.SEARCH, "topicsearch"),
                new ActionResult.InlineButton(Buttons.SELF_TOPIC, "topicself"),
                new ActionResult.InlineButton("Tenses and Aspects", "topicnav:tenses-and-aspects"));
        assertThat(buttonTexts(result)).doesNotContain(Buttons.TOPIC_BACK, Buttons.TOPIC_CHOOSE);

        var entry = support.enterTopicSelection(chat(ChatState.AWAITING_EXERCISE_TYPE), 7);
        assertThat(result).isEqualTo(entry);
    }

    @Test
    void shouldReturnToParentFromSubsection() {
        var transition = new TopicNavCbAwaitingExerciseTopicTransition(support);
        var chat = chat(ChatState.AWAITING_EXERCISE_TOPIC);
        chat.put(TOPIC_NODE, "present");
        chat.put(TOPIC_PAGE, 2);

        var result = transition.transit(chat, Action.callback("topicnav:tenses-and-aspects", 7));

        assertThat(chat.getState()).isEqualTo(ChatState.AWAITING_EXERCISE_TOPIC);
        assertThat(chat.get(TOPIC_NODE, String.class)).isEqualTo("tenses-and-aspects");
        assertThat(chat.get(TOPIC_PAGE, Integer.class)).isZero();

        var edit = (ActionResult.EditMessageText) result;
        assertThat(edit.text()).isEqualTo("Tenses and Aspects — выберите подтему");
        assertThat(buttonTexts(result)).contains("Present", "Past", Buttons.TOPIC_CHOOSE)
                .doesNotContain("Future Simple");
        assertThat(allButtons(result)).contains(
                new ActionResult.InlineButton(Buttons.TOPIC_CHOOSE, "topic:tenses-and-aspects"),
                new ActionResult.InlineButton(Buttons.TOPIC_BACK, "topicnav:"));
    }

    @Test
    void shouldWalkBackThroughRenderedCallbackData() {
        var transition = new TopicNavCbAwaitingExerciseTopicTransition(support);
        var chat = chat(ChatState.AWAITING_EXERCISE_TOPIC);
        chat.put(TOPIC_NODE, "present");

        var parentBack = backButton(support.renderTree(chat, 7));
        assertThat(parentBack.callbackData()).isEqualTo("topicnav:tenses-and-aspects");

        var parentResult = transition.transit(chat, Action.callback(parentBack.callbackData(), 7));

        assertThat(chat.get(TOPIC_NODE, String.class)).isEqualTo("tenses-and-aspects");
        assertThat(((ActionResult.EditMessageText) parentResult).text())
                .isEqualTo("Tenses and Aspects — выберите подтему");

        var rootBack = backButton(parentResult);
        assertThat(rootBack.callbackData()).isEqualTo("topicnav:");
        var parsed = CallbackData.parse(rootBack.callbackData());
        assertThat(parsed.prefix()).isEqualTo(Callbacks.TOPIC_NAV);
        assertThat(parsed.payload()).isEmpty();

        var rootResult = transition.transit(chat, Action.callback(rootBack.callbackData(), 7));

        assertThat(chat.getState()).isEqualTo(ChatState.AWAITING_EXERCISE_TOPIC);
        assertThat(chat.get(TOPIC_NODE, String.class)).isNull();
        assertThat(chat.get(TOPIC_PAGE, Integer.class)).isZero();
        assertThat(((ActionResult.EditMessageText) rootResult).text()).isEqualTo(Messages.TOPIC_SELECTION);
        assertThat(buttonTexts(rootResult)).doesNotContain(Buttons.TOPIC_BACK, Buttons.TOPIC_CHOOSE);
    }

    @Test
    void shouldReturnToRootFromNodeWithoutActiveParent() {
        var transition = new TopicNavCbAwaitingExerciseTopicTransition(support);
        var chat = chat(ChatState.AWAITING_EXERCISE_TOPIC);
        chat.put(TOPIC_NODE, "unknown-slug");

        var rendered = support.renderTree(chat, 7);
        var back = backButton(rendered);
        assertThat(back.callbackData()).isEqualTo("topicnav:");

        var result = transition.transit(chat, Action.callback(back.callbackData(), 7));

        assertThat(chat.getState()).isEqualTo(ChatState.AWAITING_EXERCISE_TOPIC);
        assertThat(chat.get(TOPIC_NODE, String.class)).isNull();
        assertThat(chat.get(TOPIC_PAGE, Integer.class)).isZero();
        assertThat(chat.get(TOPIC_SEARCH_QUERY, String.class)).isNull();
        assertThat(((ActionResult.EditMessageText) result).text()).isEqualTo(Messages.TOPIC_SELECTION);
        assertThat(buttonTexts(result)).doesNotContain(Buttons.TOPIC_BACK, Buttons.TOPIC_CHOOSE);
    }

    @Test
    void shouldResetPageToZeroWhenPageKeyAbsentOrOutOfRange() {
        var transition = new TopicNavCbAwaitingExerciseTopicTransition(support);

        var withoutPage = chat(ChatState.AWAITING_EXERCISE_TOPIC);
        withoutPage.put(TOPIC_NODE, "tenses-and-aspects");
        transition.transit(withoutPage, Action.callback("topicnav:", 7));

        assertThat(withoutPage.get(TOPIC_PAGE, Integer.class)).isZero();
        assertThat(withoutPage.get(TOPIC_NODE, String.class)).isNull();
        assertThat(withoutPage.get(TOPIC_SEARCH_QUERY, String.class)).isNull();

        var outOfRange = chat(ChatState.AWAITING_EXERCISE_TOPIC);
        outOfRange.put(TOPIC_NODE, "tenses-and-aspects");
        outOfRange.put(TOPIC_PAGE, 5);
        transition.transit(outOfRange, Action.callback("topicnav:", 7));

        assertThat(outOfRange.get(TOPIC_PAGE, Integer.class)).isZero();
        assertThat(outOfRange.get(TOPIC_NODE, String.class)).isNull();
        assertThat(outOfRange.get(TOPIC_SEARCH_QUERY, String.class)).isNull();
    }

    @Test
    void shouldShowFirstRootPageWhenRootListHasSeveralPages() {
        var multiPageSupport = supportFor(new GrammarTopicCatalog("/exercise/topics/test-many-roots-topics.json"));
        var transition = new TopicNavCbAwaitingExerciseTopicTransition(multiPageSupport);
        var chat = chat(ChatState.AWAITING_EXERCISE_TOPIC);
        chat.put(TOPIC_NODE, "root-05");
        chat.put(TOPIC_PAGE, 1);

        var result = transition.transit(chat, Action.callback("topicnav:", 7));

        assertThat(chat.get(TOPIC_NODE, String.class)).isNull();
        assertThat(chat.get(TOPIC_PAGE, Integer.class)).isZero();
        var edit = (ActionResult.EditMessageText) result;
        assertThat(edit.text()).isEqualTo(Messages.TOPIC_SELECTION);
        assertThat(edit.keyboard()).hasSize(10);
        assertThat(edit.keyboard().get(0)).containsExactly(
                new ActionResult.InlineButton(Buttons.SEARCH, "topicsearch"),
                new ActionResult.InlineButton(Buttons.SELF_TOPIC, "topicself"));
        var firstPageRootCallbacks = edit.keyboard().subList(1, 9).stream()
                .map(row -> row.get(0).callbackData())
                .toList();
        assertThat(firstPageRootCallbacks).containsExactly("topic:root-01", "topic:root-02", "topic:root-03",
                "topic:root-04", "topic:root-05", "topic:root-06", "topic:root-07", "topic:root-08");
        assertThat(edit.keyboard().get(9)).containsExactly(
                new ActionResult.InlineButton(Buttons.NEXT, "topicpg:next"));
        assertThat(buttonTexts(result)).doesNotContain(Buttons.PREV, Buttons.TOPIC_BACK, Buttons.TOPIC_CHOOSE);

        assertThat(result)
                .isEqualTo(multiPageSupport.enterTopicSelection(chat(ChatState.AWAITING_EXERCISE_TYPE), 7));
    }

    @Test
    void searchPromptBackShouldUseSameFormatAsTreeNodeBack() {
        var rootChat = chat(ChatState.AWAITING_EXERCISE_TOPIC);
        var rootSectionChat = chat(ChatState.AWAITING_EXERCISE_TOPIC);
        rootSectionChat.put(TOPIC_NODE, "tenses-and-aspects");

        var searchFromRoot = backButton(support.searchPrompt(rootChat, 7));
        var treeFromRootSection = backButton(support.renderTree(rootSectionChat, 7));

        assertThat(searchFromRoot.callbackData()).isEqualTo("topicnav:");
        assertThat(treeFromRootSection.callbackData()).isEqualTo(searchFromRoot.callbackData());

        var nodeChat = chat(ChatState.AWAITING_EXERCISE_TOPIC);
        nodeChat.put(TOPIC_NODE, "present");
        assertThat(backButton(support.searchPrompt(nodeChat, 7)).callbackData()).isEqualTo("topicnav:present");
        assertThat(backButton(support.renderTree(nodeChat, 7)).callbackData())
                .isEqualTo("topicnav:tenses-and-aspects");
    }

    private static TopicFlowSupport supportFor(GrammarTopicCatalog catalog) {
        var studentQuery = mock(StudentQuery.class);
        var findWords = mock(FindWords.class);
        return new TopicFlowSupport(studentQuery, findWords, catalog, new ChatbotPaginationProperties(),
                new ExerciseWordSelectionSupport(studentQuery, findWords, new ChatbotPaginationProperties()));
    }

    private static List<ActionResult.InlineButton> allButtons(ActionResult result) {
        var edit = (ActionResult.EditMessageText) result;
        return edit.keyboard().stream().flatMap(List::stream).toList();
    }

    private static List<ActionResult.InlineButton> backButtons(ActionResult result) {
        return allButtons(result).stream()
                .filter(button -> Buttons.TOPIC_BACK.equals(button.text()))
                .toList();
    }

    private static ActionResult.InlineButton backButton(ActionResult result) {
        var buttons = backButtons(result);
        assertThat(buttons).hasSize(1);
        return buttons.get(0);
    }

    private static List<String> buttonTexts(ActionResult result) {
        return allButtons(result).stream().map(ActionResult.InlineButton::text).toList();
    }

    private Chat chat(ChatState state) {
        var chat = Chat.ofDefaults(new ChatId(1L));
        chat.updateState(state);
        chat.put(SELECTED_STUDENT_ID, studentId.value().toString());
        return chat;
    }
}
