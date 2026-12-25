package com.hydroyura.eta.chatbot.application.statemachine.transition.awaitingexercisetopic;

import com.hydroyura.eta.chatbot.application.statemachine.transition.AccessTestFixtures;
import com.hydroyura.eta.teacher.api.teacher.SubscriptionPlan;
import com.hydroyura.eta.chatbot.application.config.properties.ChatbotPaginationProperties;
import com.hydroyura.eta.chatbot.application.statemachine.transition.awaitingexercisethematictopic.InputAwaitingExerciseThematicTopicTransition;
import com.hydroyura.eta.chatbot.application.statemachine.transition.awaitingexercisetopicconfirm.TopicCatalogCbAwaitingExerciseTopicConfirmTransition;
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
import com.hydroyura.eta.chatbot.view.exercise.TopicSelectionView;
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
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.EXERCISE_TOPIC;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.SELECTED_STUDENT_ID;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.TOPIC_CANONICAL_NAME;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.TOPIC_MATCHED_SLUG;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.TOPIC_NODE;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.TOPIC_PAGE;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.TOPIC_SEARCH_QUERY;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.WORD_SELECTION;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class TopicFlowTransitionTest {

    private static final String NEW_PROMPT =
            "🔍 Поиск по темам\n\nВведите фрагмент названия грамматической темы (например, present). "
                    + "Поиск выполняется по всем темам каталога.";

    private static final String NEW_BACK = "🔙 Назад к списку тем";

    private static final String OLD_BACK = "🔙 Назад";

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
                new WordProjection(inProgressId, "travel", List.of("путешествовать"), PartOfSpeech.VERB,
                        WordStatus.IN_PROGRESS)));

        var catalog = new GrammarTopicCatalog("/exercise/topics/v2/standard/grammar-topics.json");
        support = new TopicFlowSupport(studentQuery, findWords, catalog,
                new ChatbotPaginationProperties(),
                new ExerciseWordSelectionSupport(studentQuery, findWords, new ChatbotPaginationProperties()),
                AccessTestFixtures.access(SubscriptionPlan.PREMIUM, catalog), AccessTestFixtures.resolver());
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
        assertThat(((ActionResult.TextWithInlineKeyboard) result).text()).contains("🔍 Ничего не найдено");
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
        assertThat(edit.text()).isEqualTo(Messages.TOPIC_TREE_ROOT);
        assertThat(allButtons(result)).contains(
                new ActionResult.InlineButton(Buttons.SEARCH, "topicsearch"),
                new ActionResult.InlineButton(Buttons.SELF_TOPIC, "topicself"),
                new ActionResult.InlineButton("Tenses and Aspects", "topicnav:tenses-and-aspects"));
        assertThat(buttonTexts(result)).doesNotContain(Buttons.TOPIC_BACK);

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
        assertThat(edit.text()).isEqualTo("🗂️ Tenses and Aspects:\n\nВыберите подтему:");
        assertThat(buttonTexts(result)).contains("Present", "Past")
                .doesNotContain("Future Simple");
        assertThat(allButtons(result)).contains(
                new ActionResult.InlineButton(Buttons.TOPIC_BACK, "topicnav:"));
        assertNoSectionChooseButton(result);
    }

    @Test
    void shouldWalkBackThroughRenderedCallbackData() {
        var transition = new TopicNavCbAwaitingExerciseTopicTransition(support);
        var chat = chat(ChatState.AWAITING_EXERCISE_TOPIC);
        chat.put(TOPIC_NODE, "present");

        var parentBack = backButton(support.renderTree(chat, 7), OLD_BACK);
        assertThat(parentBack.callbackData()).isEqualTo("topicnav:tenses-and-aspects");

        var parentResult = transition.transit(chat, Action.callback(parentBack.callbackData(), 7));

        assertThat(chat.get(TOPIC_NODE, String.class)).isEqualTo("tenses-and-aspects");
        assertThat(((ActionResult.EditMessageText) parentResult).text())
                .isEqualTo("🗂️ Tenses and Aspects:\n\nВыберите подтему:");

        var rootBack = backButton(parentResult, OLD_BACK);
        assertThat(rootBack.callbackData()).isEqualTo("topicnav:");
        var parsed = CallbackData.parse(rootBack.callbackData());
        assertThat(parsed.prefix()).isEqualTo(Callbacks.TOPIC_NAV);
        assertThat(parsed.payload()).isEmpty();

        var rootResult = transition.transit(chat, Action.callback(rootBack.callbackData(), 7));

        assertThat(chat.getState()).isEqualTo(ChatState.AWAITING_EXERCISE_TOPIC);
        assertThat(chat.get(TOPIC_NODE, String.class)).isNull();
        assertThat(chat.get(TOPIC_PAGE, Integer.class)).isZero();
        assertThat(((ActionResult.EditMessageText) rootResult).text()).isEqualTo(Messages.TOPIC_TREE_ROOT);
        assertThat(buttonTexts(rootResult)).doesNotContain(Buttons.TOPIC_BACK);
    }

    @Test
    void shouldReturnToRootFromNodeWithoutActiveParent() {
        var transition = new TopicNavCbAwaitingExerciseTopicTransition(support);
        var chat = chat(ChatState.AWAITING_EXERCISE_TOPIC);
        chat.put(TOPIC_NODE, "unknown-slug");

        var rendered = support.renderTree(chat, 7);
        var back = backButton(rendered, OLD_BACK);
        assertThat(back.callbackData()).isEqualTo("topicnav:");

        var result = transition.transit(chat, Action.callback(back.callbackData(), 7));

        assertThat(chat.getState()).isEqualTo(ChatState.AWAITING_EXERCISE_TOPIC);
        assertThat(chat.get(TOPIC_NODE, String.class)).isNull();
        assertThat(chat.get(TOPIC_PAGE, Integer.class)).isZero();
        assertThat(chat.get(TOPIC_SEARCH_QUERY, String.class)).isNull();
        assertThat(((ActionResult.EditMessageText) result).text()).isEqualTo(Messages.TOPIC_TREE_ROOT);
        assertThat(buttonTexts(result)).doesNotContain(Buttons.TOPIC_BACK);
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
        var multiPageSupport = supportFor(new GrammarTopicCatalog(
                "/exercise/topics/v2/many-roots/grammar-topics.json"));
        var transition = new TopicNavCbAwaitingExerciseTopicTransition(multiPageSupport);
        var chat = chat(ChatState.AWAITING_EXERCISE_TOPIC);
        chat.put(TOPIC_NODE, "root-05");
        chat.put(TOPIC_PAGE, 1);

        var result = transition.transit(chat, Action.callback("topicnav:", 7));

        assertThat(chat.get(TOPIC_NODE, String.class)).isNull();
        assertThat(chat.get(TOPIC_PAGE, Integer.class)).isZero();
        var edit = (ActionResult.EditMessageText) result;
        assertThat(edit.text()).isEqualTo(Messages.TOPIC_TREE_ROOT);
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
        assertThat(buttonTexts(result)).doesNotContain(Buttons.PREV, Buttons.TOPIC_BACK);

        assertThat(result)
                .isEqualTo(multiPageSupport.enterTopicSelection(chat(ChatState.AWAITING_EXERCISE_TYPE), 7));
    }

    @Test
    void searchPromptBackShouldUseSameFormatAsTreeNodeBack() {
        var rootChat = chat(ChatState.AWAITING_EXERCISE_TOPIC);
        var rootSectionChat = chat(ChatState.AWAITING_EXERCISE_TOPIC);
        rootSectionChat.put(TOPIC_NODE, "tenses-and-aspects");

        var searchFromRoot = backButton(support.searchPrompt(rootChat, 7), NEW_BACK);
        var treeFromRootSection = backButton(support.renderTree(rootSectionChat, 7), OLD_BACK);

        assertThat(searchFromRoot.callbackData()).isEqualTo("topicnav:");
        assertThat(treeFromRootSection.callbackData()).isEqualTo(searchFromRoot.callbackData());

        var nodeChat = chat(ChatState.AWAITING_EXERCISE_TOPIC);
        nodeChat.put(TOPIC_NODE, "present");
        assertThat(backButton(support.searchPrompt(nodeChat, 7), NEW_BACK).callbackData())
                .isEqualTo("topicnav:present");
        assertThat(backButton(support.renderTree(nodeChat, 7), OLD_BACK).callbackData())
                .isEqualTo("topicnav:tenses-and-aspects");
    }

    @Test
    void searchPromptAndSearchPromptFreshShouldRenderSamePrompt() {
        var rootChat = chat(ChatState.AWAITING_EXERCISE_TOPIC);
        var rootBefore = rootChat.contextView();
        var rootEdit = (ActionResult.EditMessageText) support.searchPrompt(rootChat, 7);
        var rootFresh = (ActionResult.TextWithInlineKeyboard) support.searchPromptFresh(rootChat);

        assertThat(rootEdit.text()).isEqualTo(NEW_PROMPT).isEqualTo(rootFresh.text());
        assertThat(rootEdit.keyboard()).isEqualTo(rootFresh.keyboard());
        assertThat(rootFresh.cleanupMessageId()).isNull();
        assertThat(rootEdit.keyboard()).containsExactly(
                List.of(new ActionResult.InlineButton(NEW_BACK, "topicnav:")));
        assertThat(rootChat.contextView()).isEqualTo(rootBefore);

        var nodeChat = chat(ChatState.AWAITING_EXERCISE_TOPIC);
        nodeChat.put(TOPIC_NODE, "present");
        var nodeBefore = nodeChat.contextView();
        var nodeEdit = (ActionResult.EditMessageText) support.searchPrompt(nodeChat, 7);
        var nodeFresh = (ActionResult.TextWithInlineKeyboard) support.searchPromptFresh(nodeChat);

        assertThat(nodeEdit.text()).isEqualTo(NEW_PROMPT).isEqualTo(nodeFresh.text());
        assertThat(nodeEdit.keyboard()).isEqualTo(nodeFresh.keyboard());
        assertThat(nodeFresh.cleanupMessageId()).isNull();
        assertThat(nodeEdit.keyboard()).containsExactly(
                List.of(new ActionResult.InlineButton(NEW_BACK, "topicnav:present")));
        assertThat(nodeChat.contextView()).isEqualTo(nodeBefore);
    }

    @Test
    void topicSearchCbShouldEditMessageWithInformativePromptFromRoot() {
        var transition = new TopicSearchCbAwaitingExerciseTopicTransition(support);

        var withoutNav = chat(ChatState.AWAITING_EXERCISE_TOPIC);
        var contextBefore = withoutNav.contextView();
        var result = transition.transit(withoutNav, Action.callback("topicsearch", 7));

        assertThat(result).isInstanceOf(ActionResult.EditMessageText.class);
        var edit = (ActionResult.EditMessageText) result;
        assertThat(edit.messageId()).isEqualTo(7);
        assertThat(edit.text()).isEqualTo(NEW_PROMPT);
        assertThat(edit.keyboard()).containsExactly(
                List.of(new ActionResult.InlineButton(NEW_BACK, "topicnav:")));
        assertThat(withoutNav.getState()).isEqualTo(ChatState.AWAITING_EXERCISE_TOPIC);
        assertThat(withoutNav.get(TOPIC_NODE, String.class)).isNull();
        assertThat(withoutNav.contextView()).isEqualTo(contextBefore);

        var withPreset = chat(ChatState.AWAITING_EXERCISE_TOPIC);
        withPreset.put(TOPIC_SEARCH_QUERY, "pres");
        withPreset.put(TOPIC_PAGE, 1);
        var presetBefore = withPreset.contextView();
        var presetResult = transition.transit(withPreset, Action.callback("topicsearch", 7));

        assertThat(presetResult).isEqualTo(result);
        assertThat(withPreset.getState()).isEqualTo(ChatState.AWAITING_EXERCISE_TOPIC);
        assertThat(withPreset.get(TOPIC_NODE, String.class)).isNull();
        assertThat(withPreset.get(TOPIC_SEARCH_QUERY, String.class)).isEqualTo("pres");
        assertThat(withPreset.get(TOPIC_PAGE, Integer.class)).isEqualTo(1);
        assertThat(withPreset.contextView()).isEqualTo(presetBefore);
    }

    @Test
    void topicSearchCbOnNodeShouldEditMessageWithInformativePromptAndKeepNode() {
        var transition = new TopicSearchCbAwaitingExerciseTopicTransition(support);
        var chat = chat(ChatState.AWAITING_EXERCISE_TOPIC);
        chat.put(TOPIC_NODE, "present");
        chat.put(TOPIC_PAGE, 2);
        chat.put(TOPIC_SEARCH_QUERY, "pres");
        var contextBefore = chat.contextView();

        var result = transition.transit(chat, Action.callback("topicsearch", 7));

        assertThat(result).isInstanceOf(ActionResult.EditMessageText.class);
        var edit = (ActionResult.EditMessageText) result;
        assertThat(edit.messageId()).isEqualTo(7);
        assertThat(edit.text()).isEqualTo(NEW_PROMPT);
        assertThat(edit.keyboard()).containsExactly(
                List.of(new ActionResult.InlineButton(NEW_BACK, "topicnav:present")));
        assertThat(chat.getState()).isEqualTo(ChatState.AWAITING_EXERCISE_TOPIC);
        assertThat(chat.get(TOPIC_NODE, String.class)).isEqualTo("present");
        assertThat(chat.get(TOPIC_SEARCH_QUERY, String.class)).isEqualTo("pres");
        assertThat(chat.get(TOPIC_PAGE, Integer.class)).isEqualTo(2);
        assertThat(chat.contextView()).isEqualTo(contextBefore);
    }

    @Test
    void topicNavBackFromSearchPromptShouldReturnToRootAndClearSearchState() {
        var transition = new TopicNavCbAwaitingExerciseTopicTransition(support);
        var chat = chat(ChatState.AWAITING_EXERCISE_TOPIC);
        var promptBack = backButton(support.searchPrompt(chat, 7), NEW_BACK);
        assertThat(promptBack.callbackData()).isEqualTo("topicnav:");
        chat.put(TOPIC_SEARCH_QUERY, "present");
        chat.put(TOPIC_PAGE, 2);

        var result = transition.transit(chat, Action.callback(promptBack.callbackData(), 7));

        assertThat(chat.get(TOPIC_NODE, String.class)).isNull();
        assertThat(chat.get(TOPIC_SEARCH_QUERY, String.class)).isNull();
        assertThat(chat.get(TOPIC_PAGE, Integer.class)).isZero();
        assertThat(chat.getState()).isEqualTo(ChatState.AWAITING_EXERCISE_TOPIC);
        var edit = (ActionResult.EditMessageText) result;
        assertThat(edit.messageId()).isEqualTo(7);
        assertThat(edit.text()).isEqualTo(Messages.TOPIC_TREE_ROOT);
        assertThat(allButtons(result)).contains(
                new ActionResult.InlineButton(Buttons.SEARCH, "topicsearch"),
                new ActionResult.InlineButton(Buttons.SELF_TOPIC, "topicself"),
                new ActionResult.InlineButton("Tenses and Aspects", "topicnav:tenses-and-aspects"));
        assertThat(buttonTexts(result)).doesNotContain(NEW_BACK, OLD_BACK);
    }

    @Test
    void topicNavBackFromSearchResultsShouldReturnToSubsectionAndClearSearchState() {
        var transition = new TopicNavCbAwaitingExerciseTopicTransition(support);
        var chat = chat(ChatState.AWAITING_EXERCISE_TOPIC);
        chat.put(TOPIC_NODE, "present");
        chat.put(TOPIC_SEARCH_QUERY, "present");
        chat.put(TOPIC_PAGE, 1);
        var results = support.search(chat, "present");
        var resultsBack = backButton(results, NEW_BACK);
        assertThat(resultsBack.callbackData()).isEqualTo("topicnav:present");

        var result = transition.transit(chat, Action.callback(resultsBack.callbackData(), 7));

        assertThat(chat.get(TOPIC_NODE, String.class)).isEqualTo("present");
        assertThat(chat.get(TOPIC_SEARCH_QUERY, String.class)).isNull();
        assertThat(chat.get(TOPIC_PAGE, Integer.class)).isZero();
        assertThat(chat.getState()).isEqualTo(ChatState.AWAITING_EXERCISE_TOPIC);
        var edit = (ActionResult.EditMessageText) result;
        assertThat(edit.messageId()).isEqualTo(7);
        assertThat(edit.text()).isEqualTo("🗂️ Tenses and Aspects › Present:\n\nВыберите подтему:");
        assertThat(allButtons(result)).contains(
                new ActionResult.InlineButton(OLD_BACK, "topicnav:tenses-and-aspects"));
        assertNoSectionChooseButton(result);
        assertThat(buttonTexts(result)).doesNotContain(NEW_BACK);
    }

    @Test
    void searchFromRootResultsAndNothingFoundBackShouldReturnToRoot() {
        var transition = new TopicNavCbAwaitingExerciseTopicTransition(support);

        var resultsChat = chat(ChatState.AWAITING_EXERCISE_TOPIC);
        var results = support.search(resultsChat, "present");
        assertThat(screenText(results)).isEqualTo("🔍 Найдено:");
        var resultsBack = backButton(results, NEW_BACK);
        assertThat(resultsBack.callbackData()).isEqualTo("topicnav:");
        var resultsReturn = transition.transit(resultsChat, Action.callback(resultsBack.callbackData(), 7));
        assertRootReturn(resultsChat, resultsReturn);

        var emptyChat = chat(ChatState.AWAITING_EXERCISE_TOPIC);
        var nothing = support.search(emptyChat, "zzz");
        assertThat(screenText(nothing)).isEqualTo("🔍 Ничего не найдено");
        var nothingBack = backButton(nothing, NEW_BACK);
        assertThat(nothingBack.callbackData()).isEqualTo("topicnav:");
        var nothingReturn = transition.transit(emptyChat, Action.callback(nothingBack.callbackData(), 7));
        assertRootReturn(emptyChat, nothingReturn);
    }

    @Test
    void searchFromSubsectionShouldSearchWholeCatalogAndSelectResult() {
        var input = new InputAwaitingExerciseTopicTransition(support);
        var select = new TopicCbAwaitingExerciseTopicTransition(support);
        var chat = chat(ChatState.AWAITING_EXERCISE_TOPIC);
        chat.put(TOPIC_NODE, "past");

        var results = input.transit(chat, new Action.Input("present"));

        assertThat(screenText(results)).isEqualTo("🔍 Найдено:");
        assertThat(chat.get(TOPIC_SEARCH_QUERY, String.class)).isEqualTo("present");
        assertThat(chat.get(TOPIC_PAGE, Integer.class)).isZero();
        assertThat(chat.get(TOPIC_NODE, String.class)).isEqualTo("past");
        assertThat(allButtons(results).stream().map(ActionResult.InlineButton::callbackData)
                .filter(data -> data.startsWith("topic:")))
                .as("search returns leaves only, no sections")
                .containsExactly("topic:present-simple", "topic:present-continuous");
        assertThat(allButtons(results)).contains(
                new ActionResult.InlineButton("Tenses and Aspects › Present › Present Simple",
                        "topic:present-simple"),
                new ActionResult.InlineButton("Tenses and Aspects › Present › Present Continuous",
                        "topic:present-continuous"));
        assertThat(backButton(results, NEW_BACK).callbackData()).isEqualTo("topicnav:past");

        var selected = select.transit(chat, Action.callback("topic:present-simple", 7));

        assertThat(chat.getState()).isEqualTo(ChatState.AWAITING_EXERCISE_THEMATIC_TOPIC);
        assertThat(chat.get(EXERCISE_TOPIC, ExerciseTopic.class)).isEqualTo(new CatalogTopic("present-simple"));
        assertThat(selected).isEqualTo(TopicSelectionView.thematicPromptFresh());
    }

    @Test
    void searchPastFromRootShouldReturnVisibleLeavesOnly() {
        var input = new InputAwaitingExerciseTopicTransition(support);
        var select = new TopicCbAwaitingExerciseTopicTransition(support);
        var chat = chat(ChatState.AWAITING_EXERCISE_TOPIC);

        var results = input.transit(chat, new Action.Input("past"));

        assertThat(screenText(results)).isEqualTo("🔍 Найдено:");
        assertThat(chat.get(TOPIC_SEARCH_QUERY, String.class)).isEqualTo("past");
        assertThat(chat.get(TOPIC_PAGE, Integer.class)).isZero();
        var labels = buttonTexts(results);
        assertThat(labels).contains("Tenses and Aspects › Past › Past Simple")
                .as("sections and drafts are not searchable")
                .doesNotContain("Tenses and Aspects › Past")
                .noneMatch(label -> label.contains("Past Perfect Continuous"));
        assertThat(allButtons(results).stream().map(ActionResult.InlineButton::callbackData)
                .filter(data -> data.startsWith("topic:")))
                .containsExactly("topic:past-simple");
        assertThat(backButton(results, NEW_BACK).callbackData()).isEqualTo("topicnav:");

        var selected = select.transit(chat, Action.callback("topic:past-simple", 7));

        assertThat(chat.getState()).isEqualTo(ChatState.AWAITING_EXERCISE_THEMATIC_TOPIC);
        assertThat(chat.get(EXERCISE_TOPIC, ExerciseTopic.class)).isEqualTo(new CatalogTopic("past-simple"));
        assertThat(selected).isEqualTo(TopicSelectionView.thematicPromptFresh());
    }

    @Test
    void staleSectionChooseButtonShouldNavigateIntoSectionWithoutSelectingTopic() {
        var transition = new TopicCbAwaitingExerciseTopicTransition(support);
        var chat = chat(ChatState.AWAITING_EXERCISE_TOPIC);

        var result = transition.transit(chat, Action.callback("topic:tenses-and-aspects", 7));

        assertThat(chat.getState()).isEqualTo(ChatState.AWAITING_EXERCISE_TOPIC);
        assertThat(chat.get(TOPIC_NODE, String.class)).isEqualTo("tenses-and-aspects");
        assertThat(chat.get(TOPIC_PAGE, Integer.class)).isZero();
        assertThat(chat.get(EXERCISE_TOPIC, ExerciseTopic.class)).isNull();
        var edit = (ActionResult.EditMessageText) result;
        assertThat(edit.messageId()).isEqualTo(7);
        assertThat(edit.text()).isEqualTo("🗂️ Tenses and Aspects:\n\nВыберите подтему:");
        assertThat(buttonTexts(result)).contains("Present", "Past");
        assertNoSectionChooseButton(result);
    }

    @Test
    void staleSectionChooseButtonShouldNavigateIntoNestedSection() {
        var transition = new TopicCbAwaitingExerciseTopicTransition(support);
        var chat = chat(ChatState.AWAITING_EXERCISE_TOPIC);
        chat.put(TOPIC_NODE, "tenses-and-aspects");

        var result = transition.transit(chat, Action.callback("topic:present", 7));

        assertThat(chat.getState()).isEqualTo(ChatState.AWAITING_EXERCISE_TOPIC);
        assertThat(chat.get(TOPIC_NODE, String.class)).isEqualTo("present");
        assertThat(chat.get(EXERCISE_TOPIC, ExerciseTopic.class)).isNull();
        assertThat(buttonTexts(result)).contains("Present Simple", "Present Continuous");
    }

    @ParameterizedTest
    @ValueSource(strings = {"future-simple",
            "past-perfect-continuous",
            "no-such-topic",
            ""})
    void hiddenDraftOrUnknownTopicShouldShowUnavailableAndKeepStateAndContext(String slug) {
        var transition = new TopicCbAwaitingExerciseTopicTransition(support);
        var chat = chat(ChatState.AWAITING_EXERCISE_TOPIC);
        chat.put(TOPIC_NODE, "present");
        chat.put(TOPIC_PAGE, 1);
        chat.put(TOPIC_SEARCH_QUERY, "pres");
        var contextBefore = chat.contextView();

        var result = transition.transit(chat, Action.callback("topic:" + slug, 7));

        assertThat(result).isEqualTo(new ActionResult.TextResponse(Messages.TOPIC_UNAVAILABLE));
        assertThat(chat.getState()).isEqualTo(ChatState.AWAITING_EXERCISE_TOPIC);
        assertThat(chat.contextView()).isEqualTo(contextBefore);
        assertThat(chat.get(EXERCISE_TOPIC, ExerciseTopic.class)).isNull();
    }

    @Test
    void searchByDraftNameShouldFindNothing() {
        var chat = chat(ChatState.AWAITING_EXERCISE_TOPIC);

        var result = new InputAwaitingExerciseTopicTransition(support).transit(chat, new Action.Input(
                "Perfect Continuous"));

        assertThat(screenText(result)).isEqualTo("🔍 Ничего не найдено");
    }

    @Test
    void treeShouldUseLeafFlagToChooseCallbackPrefix() {
        var chat = chat(ChatState.AWAITING_EXERCISE_TOPIC);
        chat.put(TOPIC_NODE, "present");

        var buttons = allButtons(support.renderTree(chat, 7));

        assertThat(buttons).contains(
                new ActionResult.InlineButton("Present Simple", "topic:present-simple"),
                new ActionResult.InlineButton("Present Continuous", "topic:present-continuous"));
        var rootButtons = allButtons(support.renderTree(chat(ChatState.AWAITING_EXERCISE_TOPIC), 7));
        assertThat(rootButtons).contains(
                new ActionResult.InlineButton("Tenses and Aspects", "topicnav:tenses-and-aspects"));
    }

    @Test
    void staleSectionChooseButtonFromCatalogSuggestionShouldNavigateInsteadOfSelecting() {
        var transition = new TopicCatalogCbAwaitingExerciseTopicConfirmTransition(support);
        var chat = chat(ChatState.AWAITING_EXERCISE_TOPIC_CONFIRM);
        chat.put(TOPIC_CANONICAL_NAME, "Present");
        chat.put(TOPIC_MATCHED_SLUG, "present");

        var result = transition.transit(chat, Action.callback("topiccatalog:present", 7));

        assertThat(chat.getState()).isEqualTo(ChatState.AWAITING_EXERCISE_TOPIC);
        assertThat(chat.get(TOPIC_NODE, String.class)).isEqualTo("present");
        assertThat(chat.get(EXERCISE_TOPIC, ExerciseTopic.class)).isNull();
        assertThat(chat.get(TOPIC_CANONICAL_NAME, String.class)).isNull();
        assertThat(chat.get(TOPIC_MATCHED_SLUG, String.class)).isNull();
        assertThat(result).isInstanceOf(ActionResult.EditMessageText.class);
    }

    @Test
    void hiddenTopicFromCatalogSuggestionShouldShowUnavailableAndKeepStateAndContext() {
        var transition = new TopicCatalogCbAwaitingExerciseTopicConfirmTransition(support);
        var chat = chat(ChatState.AWAITING_EXERCISE_TOPIC_CONFIRM);
        chat.put(TOPIC_CANONICAL_NAME, "Future Simple");
        chat.put(TOPIC_MATCHED_SLUG, "future-simple");
        var contextBefore = chat.contextView();

        var result = transition.transit(chat, Action.callback("topiccatalog:future-simple", 7));

        assertThat(result).isEqualTo(new ActionResult.TextResponse(Messages.TOPIC_UNAVAILABLE));
        assertThat(chat.getState()).isEqualTo(ChatState.AWAITING_EXERCISE_TOPIC_CONFIRM);
        assertThat(chat.contextView()).isEqualTo(contextBefore);
    }

    @Test
    void availableTopicFromCatalogSuggestionShouldEnterThematicStep() {
        var transition = new TopicCatalogCbAwaitingExerciseTopicConfirmTransition(support);
        var chat = chat(ChatState.AWAITING_EXERCISE_TOPIC_CONFIRM);
        chat.put(TOPIC_CANONICAL_NAME, "Present Simple");
        chat.put(TOPIC_MATCHED_SLUG, "present-simple");

        transition.transit(chat, Action.callback("topiccatalog:present-simple", 7));

        assertThat(chat.getState()).isEqualTo(ChatState.AWAITING_EXERCISE_THEMATIC_TOPIC);
        assertThat(chat.get(EXERCISE_TOPIC, ExerciseTopic.class)).isEqualTo(new CatalogTopic("present-simple"));
        assertThat(chat.get(TOPIC_CANONICAL_NAME, String.class)).isNull();
        assertThat(chat.get(TOPIC_MATCHED_SLUG, String.class)).isNull();
    }

    private static void assertNoSectionChooseButton(ActionResult result) {
        assertThat(allButtons(result).stream().map(ActionResult.InlineButton::callbackData)
                .filter(data -> data.startsWith("topic:")))
                .as("no 'choose this section' button: topic: payload is leaf-only")
                .allSatisfy(data -> assertThat(data).isIn("topic:present-simple", "topic:present-continuous",
                        "topic:past-simple"));
        assertThat(buttonTexts(result)).noneMatch(label -> label.contains("Выбрать"));
    }

    private static TopicFlowSupport supportFor(GrammarTopicCatalog catalog) {
        var studentQuery = mock(StudentQuery.class);
        var findWords = mock(FindWords.class);
        return new TopicFlowSupport(studentQuery, findWords, catalog, new ChatbotPaginationProperties(),
                new ExerciseWordSelectionSupport(studentQuery, findWords, new ChatbotPaginationProperties()),
                AccessTestFixtures.access(SubscriptionPlan.PREMIUM, catalog), AccessTestFixtures.resolver());
    }

    private static List<ActionResult.InlineButton> allButtons(ActionResult result) {
        return switch (result) {
            case ActionResult.EditMessageText edit -> edit.keyboard().stream().flatMap(List::stream).toList();
            case ActionResult.TextWithInlineKeyboard screen ->
                    screen.keyboard().stream().flatMap(List::stream).toList();
            default -> throw new AssertionError("Неожиданный тип результата: " + result);
        };
    }

    private static List<ActionResult.InlineButton> backButtons(ActionResult result, String label) {
        return allButtons(result).stream()
                .filter(button -> label.equals(button.text()))
                .toList();
    }

    private static ActionResult.InlineButton backButton(ActionResult result, String label) {
        var buttons = backButtons(result, label);
        assertThat(buttons).hasSize(1);
        return buttons.get(0);
    }

    private static String screenText(ActionResult result) {
        return switch (result) {
            case ActionResult.EditMessageText edit -> edit.text();
            case ActionResult.TextWithInlineKeyboard screen -> screen.text();
            default -> throw new AssertionError("Неожиданный тип результата: " + result);
        };
    }

    private void assertRootReturn(Chat chat, ActionResult result) {
        assertThat(chat.get(TOPIC_NODE, String.class)).isNull();
        assertThat(chat.get(TOPIC_SEARCH_QUERY, String.class)).isNull();
        assertThat(chat.get(TOPIC_PAGE, Integer.class)).isZero();
        assertThat(chat.getState()).isEqualTo(ChatState.AWAITING_EXERCISE_TOPIC);
        var edit = (ActionResult.EditMessageText) result;
        assertThat(edit.messageId()).isEqualTo(7);
        assertThat(edit.text()).isEqualTo(Messages.TOPIC_TREE_ROOT);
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
