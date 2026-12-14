package com.hydroyura.eta.chatbot.view.exercise;

import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.action.CallbackData;
import com.hydroyura.eta.chatbot.view.Buttons;
import com.hydroyura.eta.chatbot.view.Callbacks;
import com.hydroyura.eta.chatbot.view.Messages;
import com.hydroyura.eta.exercise.api.exercise.TopicView;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class TopicSelectionViewTest {

    private static final TopicView TENSES_AND_ASPECTS = new TopicView("tenses-and-aspects", "Tenses and Aspects",
            null, true);

    private static final TopicView PRESENT = new TopicView("present", "Present", null, true);

    private static final TopicView PAST = new TopicView("past", "Past", null, true);

    private static final TopicView PRESENT_SIMPLE = new TopicView("present-simple", "Present Simple", null, false);

    private static final TopicView PRESENT_CONTINUOUS = new TopicView("present-continuous", "Present Continuous",
            null, false);

    @Test
    void rootSectionShouldShowBackToRootAndChooseCurrentTopic() {
        var result = TopicSelectionView.tree(1, "Tenses and Aspects — выберите подтему", List.of(PRESENT, PAST), 0, 1,
                "tenses-and-aspects", null);

        assertThat(result).isInstanceOf(ActionResult.EditMessageText.class);
        var edit = (ActionResult.EditMessageText) result;
        assertThat(edit.messageId()).isEqualTo(1);
        assertThat(edit.text()).isEqualTo("Tenses and Aspects — выберите подтему");

        assertThat(edit.keyboard()).hasSize(5);
        assertThat(rowTexts(edit.keyboard().get(0))).containsExactly(Buttons.SEARCH, Buttons.SELF_TOPIC);
        assertThat(edit.keyboard().get(1)).containsExactly(
                new ActionResult.InlineButton(Buttons.TOPIC_CHOOSE, "topic:tenses-and-aspects"));
        assertThat(edit.keyboard().get(2)).containsExactly(
                new ActionResult.InlineButton("Present", "topicnav:present"));
        assertThat(edit.keyboard().get(3)).containsExactly(
                new ActionResult.InlineButton("Past", "topicnav:past"));
        assertThat(edit.keyboard().get(4)).containsExactly(
                new ActionResult.InlineButton(Buttons.TOPIC_BACK, "topicnav:"));

        assertThat(backButtons(edit)).hasSize(1);
    }

    @Test
    void subsectionShouldShowBackToParent() {
        var result = TopicSelectionView.tree(1, "Tenses and Aspects › Present — выберите подтему",
                List.of(PRESENT_SIMPLE, PRESENT_CONTINUOUS), 0, 1, "present", "tenses-and-aspects");

        var edit = (ActionResult.EditMessageText) result;

        assertThat(backButtons(edit)).containsExactly(
                new ActionResult.InlineButton(Buttons.TOPIC_BACK, "topicnav:tenses-and-aspects"));
        assertThat(allButtons(edit)).contains(
                new ActionResult.InlineButton(Buttons.TOPIC_CHOOSE, "topic:present"),
                new ActionResult.InlineButton("Present Simple", "topic:present-simple"),
                new ActionResult.InlineButton("Present Continuous", "topic:present-continuous"));
    }

    @Test
    void rootListShouldNotShowBackOrChooseButtons() {
        var result = TopicSelectionView.tree(1, Messages.TOPIC_SELECTION, List.of(TENSES_AND_ASPECTS), 0, 1, null,
                null);

        var edit = (ActionResult.EditMessageText) result;

        assertThat(buttonTexts(edit)).doesNotContain(Buttons.TOPIC_BACK, Buttons.TOPIC_CHOOSE);
        assertThat(edit.keyboard()).hasSize(2);
        assertThat(rowTexts(edit.keyboard().get(0))).containsExactly(Buttons.SEARCH, Buttons.SELF_TOPIC);
        assertThat(edit.keyboard().get(1)).containsExactly(
                new ActionResult.InlineButton("Tenses and Aspects", "topicnav:tenses-and-aspects"));
    }

    @Test
    void nodeScreenWithNextPageShouldPlaceBackAfterNodesAndBeforePagination() {
        var result = TopicSelectionView.tree(1, "Tenses and Aspects — выберите подтему", List.of(PRESENT), 0, 2,
                "tenses-and-aspects", null);

        var edit = (ActionResult.EditMessageText) result;

        assertThat(edit.keyboard()).hasSize(5);
        assertThat(edit.keyboard().get(3)).containsExactly(
                new ActionResult.InlineButton(Buttons.TOPIC_BACK, "topicnav:"));
        assertThat(edit.keyboard().get(4)).containsExactly(
                new ActionResult.InlineButton(Buttons.NEXT, "topicpg:next"));
        assertThat(backButtons(edit)).hasSize(1);
    }

    @Test
    void nodeScreenWithPreviousPageShouldPlaceBackAfterNodesAndBeforePagination() {
        var result = TopicSelectionView.tree(1, "Tenses and Aspects — выберите подтему", List.of(PRESENT), 1, 2,
                "tenses-and-aspects", null);

        var edit = (ActionResult.EditMessageText) result;

        assertThat(edit.keyboard()).hasSize(5);
        assertThat(edit.keyboard().get(3)).containsExactly(
                new ActionResult.InlineButton(Buttons.TOPIC_BACK, "topicnav:"));
        assertThat(edit.keyboard().get(4)).containsExactly(
                new ActionResult.InlineButton(Buttons.PREV, "topicpg:prev"));
        assertThat(backButtons(edit)).hasSize(1);
    }

    @Test
    void leafNodeShouldShowBackToParentAndChoose() {
        var result = TopicSelectionView.tree(1, "Tenses and Aspects › Present › Present Simple — выберите подтему",
                List.of(), 0, 0, "present-simple", "present");

        var edit = (ActionResult.EditMessageText) result;

        assertThat(backButtons(edit)).containsExactly(
                new ActionResult.InlineButton(Buttons.TOPIC_BACK, "topicnav:present"));
        assertThat(allButtons(edit)).contains(
                new ActionResult.InlineButton(Buttons.TOPIC_CHOOSE, "topic:present-simple"));
        assertThat(rowTexts(edit.keyboard().get(0))).containsExactly(Buttons.SEARCH, Buttons.SELF_TOPIC);
        assertThat(edit.keyboard()).hasSize(3);
    }

    @Test
    void unknownSlugShouldShowBackToRootWithoutErrors() {
        var result = TopicSelectionView.tree(1, " — выберите подтему", List.of(), 0, 0, "unknown-slug", null);

        var edit = (ActionResult.EditMessageText) result;

        assertThat(backButtons(edit)).containsExactly(
                new ActionResult.InlineButton(Buttons.TOPIC_BACK, "topicnav:"));
        assertThat(allButtons(edit)).contains(
                new ActionResult.InlineButton(Buttons.TOPIC_CHOOSE, "topic:unknown-slug"));
    }

    @Test
    void backCallbackShouldMatchSearchPromptBackCallback() {
        var tree = (ActionResult.EditMessageText) TopicSelectionView.tree(1,
                "Tenses and Aspects — выберите подтему", List.of(PRESENT, PAST), 0, 1, "tenses-and-aspects", null);
        var search = (ActionResult.EditMessageText) TopicSelectionView.searchPrompt(1, null);

        assertThat(search.keyboard()).hasSize(1);
        assertThat(search.keyboard().get(0)).hasSize(1);
        assertThat(backButtons(tree)).hasSize(1);
        assertThat(backButtons(tree).get(0).callbackData())
                .isEqualTo("topicnav:")
                .isEqualTo(backButtons(search).get(0).callbackData());
    }

    @Test
    void backCallbackShouldParseBackToTopicNavWithEmptyPayload() {
        var tree = (ActionResult.EditMessageText) TopicSelectionView.tree(1,
                "Tenses and Aspects — выберите подтему", List.of(PRESENT, PAST), 0, 1, "tenses-and-aspects", null);
        var raw = backButtons(tree).get(0).callbackData();

        var parsed = CallbackData.parse(raw);

        assertThat(parsed.prefix()).isEqualTo(Callbacks.TOPIC_NAV);
        assertThat(parsed.payload()).isEmpty();
        assertThat(parsed.raw()).isEqualTo(raw);
        assertThat(raw.getBytes(StandardCharsets.UTF_8).length).isLessThanOrEqualTo(64);
    }

    private static List<ActionResult.InlineButton> allButtons(ActionResult.EditMessageText edit) {
        return edit.keyboard().stream().flatMap(List::stream).toList();
    }

    private static List<ActionResult.InlineButton> backButtons(ActionResult.EditMessageText edit) {
        return allButtons(edit).stream()
                .filter(button -> Buttons.TOPIC_BACK.equals(button.text()))
                .toList();
    }

    private static List<String> buttonTexts(ActionResult.EditMessageText edit) {
        return allButtons(edit).stream().map(ActionResult.InlineButton::text).toList();
    }

    private static List<String> rowTexts(List<ActionResult.InlineButton> row) {
        return row.stream().map(ActionResult.InlineButton::text).toList();
    }
}
