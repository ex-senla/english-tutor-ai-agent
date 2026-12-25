package com.hydroyura.eta.chatbot.view.exercise;

import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.action.CallbackData;
import com.hydroyura.eta.chatbot.view.Buttons;
import com.hydroyura.eta.chatbot.view.Callbacks;
import com.hydroyura.eta.chatbot.view.Messages;
import com.hydroyura.eta.exercise.api.exercise.AccessTier;
import com.hydroyura.eta.exercise.api.exercise.TopicView;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class TopicSelectionViewTest {

    private static final String NEW_PROMPT =
            "🔍 Поиск по темам\n\nВведите фрагмент названия грамматической темы (например, present). "
                    + "Поиск выполняется по всем темам каталога.";

    private static final String NEW_BACK = "🔙 Назад к списку тем";

    private static final String OLD_BACK = "🔙 Назад";

    private static final TopicView TENSES_AND_ASPECTS = new TopicView("tenses-and-aspects", "Tenses and Aspects",
            null, false, null, List.of());

    private static final TopicView PRESENT = new TopicView("present", "Present", null, false, null, List.of());

    private static final TopicView PAST = new TopicView("past", "Past", null, false, null, List.of());

    private static final TopicView PRESENT_SIMPLE = new TopicView("present-simple", "Present Simple", null, true,
            AccessTier.FREE, List.of("A1", "A2", "B1"));

    private static final TopicView PRESENT_CONTINUOUS = new TopicView("present-continuous", "Present Continuous",
            null, true, AccessTier.PREMIUM, List.of("A1", "A2"));

    private static final TopicSelectionView.AccessMarks FREE_PLAN_MARKS =
            new TopicSelectionView.AccessMarks(Set.of(AccessTier.FREE), AccessTier.PREMIUM);

    private static final TopicSelectionView.AccessMarks PREMIUM_PLAN_MARKS =
            new TopicSelectionView.AccessMarks(Set.of(AccessTier.FREE, AccessTier.PREMIUM), AccessTier.PREMIUM);

    @Test
    void freePlanShouldMarkPremiumLeavesAndSelfTopicButNotFreeLeavesOrSections() {
        var edit = (ActionResult.EditMessageText) TopicSelectionView.tree(1, "Present — выберите подтему",
                List.of(PRESENT_SIMPLE, PRESENT_CONTINUOUS, PAST), 0, 1, "present", "tenses-and-aspects",
                FREE_PLAN_MARKS);

        assertThat(rowTexts(edit.keyboard().get(0))).containsExactly(Buttons.SEARCH, "💎 " + Buttons.SELF_TOPIC);
        assertThat(allButtons(edit)).contains(
                new ActionResult.InlineButton("Present Simple", "topic:present-simple"),
                new ActionResult.InlineButton("💎 Present Continuous", "topic:present-continuous"),
                new ActionResult.InlineButton("Past", "topicnav:past"));
        assertThat(buttonTexts(edit)).noneMatch(text -> text.equals("💎 Present Simple"));
    }

    @Test
    void premiumPlanShouldShowNoMarksAndKeepOriginalSelfTopicLabel() {
        var edit = (ActionResult.EditMessageText) TopicSelectionView.tree(1, "Present — выберите подтему",
                List.of(PRESENT_SIMPLE, PRESENT_CONTINUOUS), 0, 1, "present", "tenses-and-aspects",
                PREMIUM_PLAN_MARKS);

        assertThat(buttonTexts(edit)).noneMatch(text -> text.contains("💎"));
        assertThat(rowTexts(edit.keyboard().get(0))).containsExactly(Buttons.SEARCH, Buttons.SELF_TOPIC);
    }

    @Test
    void selfTopicShouldNotBeMarkedWhenItsTierIsFreeForFreePlan() {
        var marks = new TopicSelectionView.AccessMarks(Set.of(AccessTier.FREE), AccessTier.FREE);

        var edit = (ActionResult.EditMessageText) TopicSelectionView.tree(1, "Темы", List.of(PRESENT_CONTINUOUS), 0, 1,
                null, null, marks);

        assertThat(rowTexts(edit.keyboard().get(0))).containsExactly(Buttons.SEARCH, Buttons.SELF_TOPIC);
        assertThat(allButtons(edit)).contains(
                new ActionResult.InlineButton("💎 Present Continuous", "topic:present-continuous"));
    }

    @Test
    void searchResultsShouldMarkPremiumLeavesForFreePlanAndKeepPayload() {
        var results = List.of(
                new TopicSelectionView.TopicButton("present-simple", "Tenses and Aspects › Present › Present Simple",
                        AccessTier.FREE),
                new TopicSelectionView.TopicButton("present-continuous",
                        "Tenses and Aspects › Present › Present Continuous", AccessTier.PREMIUM));

        var edit = (ActionResult.EditMessageText) TopicSelectionView.searchResults(7, results, 0, 1, null,
                FREE_PLAN_MARKS);
        var fresh = (ActionResult.TextWithInlineKeyboard) TopicSelectionView.searchResultsFresh(results, 0, 1, null,
                FREE_PLAN_MARKS);

        for (var keyboard : List.of(edit.keyboard(), fresh.keyboard())) {
            assertThat(keyboard.get(0)).containsExactly(new ActionResult.InlineButton(
                    "Tenses and Aspects › Present › Present Simple", "topic:present-simple"));
            assertThat(keyboard.get(1)).containsExactly(new ActionResult.InlineButton(
                    "💎 Tenses and Aspects › Present › Present Continuous", "topic:present-continuous"));
        }
    }

    @Test
    void premiumMarkShouldSurviveLabelTruncationAndKeepButtonWithinTelegramLimit() {
        var longPath = "Tenses and Aspects › Present › Present Continuous with a very long descriptive suffix "
                + "that certainly exceeds the Telegram button limit";
        var results = List.of(new TopicSelectionView.TopicButton("present-continuous", longPath, AccessTier.PREMIUM));

        var edit = (ActionResult.EditMessageText) TopicSelectionView.searchResults(7, results, 0, 1, null,
                FREE_PLAN_MARKS);

        var label = edit.keyboard().get(0).get(0).text();
        assertThat(label).startsWith("💎 Tenses and Aspects").endsWith("…");
        assertThat(label.getBytes(StandardCharsets.UTF_8).length).isLessThanOrEqualTo(64);
        assertThat(edit.keyboard().get(0).get(0).callbackData().getBytes(StandardCharsets.UTF_8).length)
                .isLessThanOrEqualTo(64);
    }

    @Test
    void rootSectionShouldShowBackToRootWithoutChooseSectionButton() {
        var result = TopicSelectionView.tree(1, "Tenses and Aspects — выберите подтему", List.of(PRESENT, PAST), 0, 1,
                "tenses-and-aspects", null, TopicSelectionView.AccessMarks.NONE);

        assertThat(result).isInstanceOf(ActionResult.EditMessageText.class);
        var edit = (ActionResult.EditMessageText) result;
        assertThat(edit.messageId()).isEqualTo(1);
        assertThat(edit.text()).isEqualTo("Tenses and Aspects — выберите подтему");

        assertThat(edit.keyboard()).hasSize(4);
        assertThat(rowTexts(edit.keyboard().get(0))).containsExactly(Buttons.SEARCH, Buttons.SELF_TOPIC);
        assertThat(edit.keyboard().get(1)).containsExactly(
                new ActionResult.InlineButton("Present", "topicnav:present"));
        assertThat(edit.keyboard().get(2)).containsExactly(
                new ActionResult.InlineButton("Past", "topicnav:past"));
        assertThat(edit.keyboard().get(3)).containsExactly(
                new ActionResult.InlineButton(Buttons.TOPIC_BACK, "topicnav:"));
        assertThat(allButtons(edit)).noneMatch(button -> button.callbackData().equals("topic:tenses-and-aspects"));

        assertThat(backButtons(edit)).hasSize(1);
    }

    @Test
    void subsectionShouldShowBackToParent() {
        var result = TopicSelectionView.tree(1, "Tenses and Aspects › Present — выберите подтему",
                List.of(PRESENT_SIMPLE, PRESENT_CONTINUOUS), 0, 1, "present", "tenses-and-aspects",
                TopicSelectionView.AccessMarks.NONE);

        var edit = (ActionResult.EditMessageText) result;

        assertThat(backButtons(edit)).containsExactly(
                new ActionResult.InlineButton(Buttons.TOPIC_BACK, "topicnav:tenses-and-aspects"));
        assertThat(allButtons(edit)).contains(
                new ActionResult.InlineButton("Present Simple", "topic:present-simple"),
                new ActionResult.InlineButton("Present Continuous", "topic:present-continuous"));
        assertThat(allButtons(edit)).noneMatch(button -> button.callbackData().equals("topic:present"));
    }

    @Test
    void rootListShouldNotShowBackOrChooseButtons() {
        var result = TopicSelectionView.tree(1, Messages.TOPIC_SELECTION, List.of(TENSES_AND_ASPECTS), 0, 1, null,
                null, TopicSelectionView.AccessMarks.NONE);

        var edit = (ActionResult.EditMessageText) result;

        assertThat(buttonTexts(edit)).doesNotContain(Buttons.TOPIC_BACK);
        assertThat(edit.keyboard()).hasSize(2);
        assertThat(rowTexts(edit.keyboard().get(0))).containsExactly(Buttons.SEARCH, Buttons.SELF_TOPIC);
        assertThat(edit.keyboard().get(1)).containsExactly(
                new ActionResult.InlineButton("Tenses and Aspects", "topicnav:tenses-and-aspects"));
    }

    @Test
    void nodeScreenWithNextPageShouldPlaceBackAfterNodesAndBeforePagination() {
        var result = TopicSelectionView.tree(1, "Tenses and Aspects — выберите подтему", List.of(PRESENT), 0, 2,
                "tenses-and-aspects", null, TopicSelectionView.AccessMarks.NONE);

        var edit = (ActionResult.EditMessageText) result;

        assertThat(edit.keyboard()).hasSize(4);
        assertThat(edit.keyboard().get(2)).containsExactly(
                new ActionResult.InlineButton(Buttons.TOPIC_BACK, "topicnav:"));
        assertThat(edit.keyboard().get(3)).containsExactly(
                new ActionResult.InlineButton(Buttons.NEXT, "topicpg:next"));
        assertThat(backButtons(edit)).hasSize(1);
    }

    @Test
    void nodeScreenWithPreviousPageShouldPlaceBackAfterNodesAndBeforePagination() {
        var result = TopicSelectionView.tree(1, "Tenses and Aspects — выберите подтему", List.of(PRESENT), 1, 2,
                "tenses-and-aspects", null, TopicSelectionView.AccessMarks.NONE);

        var edit = (ActionResult.EditMessageText) result;

        assertThat(edit.keyboard()).hasSize(4);
        assertThat(edit.keyboard().get(2)).containsExactly(
                new ActionResult.InlineButton(Buttons.TOPIC_BACK, "topicnav:"));
        assertThat(edit.keyboard().get(3)).containsExactly(
                new ActionResult.InlineButton(Buttons.PREV, "topicpg:prev"));
        assertThat(backButtons(edit)).hasSize(1);
    }

    @Test
    void leafNodeShouldShowBackToParentWithoutChooseButton() {
        var result = TopicSelectionView.tree(1, "Tenses and Aspects › Present › Present Simple — выберите подтему",
                List.of(), 0, 0, "present-simple", "present", TopicSelectionView.AccessMarks.NONE);

        var edit = (ActionResult.EditMessageText) result;

        assertThat(backButtons(edit)).containsExactly(
                new ActionResult.InlineButton(Buttons.TOPIC_BACK, "topicnav:present"));
        assertThat(allButtons(edit)).noneMatch(button -> button.callbackData().startsWith("topic:"));
        assertThat(rowTexts(edit.keyboard().get(0))).containsExactly(Buttons.SEARCH, Buttons.SELF_TOPIC);
        assertThat(edit.keyboard()).hasSize(2);
    }

    @Test
    void unknownSlugShouldShowBackToRootWithoutErrors() {
        var result = TopicSelectionView.tree(1, " — выберите подтему", List.of(), 0, 0, "unknown-slug", null,
                TopicSelectionView.AccessMarks.NONE);

        var edit = (ActionResult.EditMessageText) result;

        assertThat(backButtons(edit)).containsExactly(
                new ActionResult.InlineButton(Buttons.TOPIC_BACK, "topicnav:"));
        assertThat(allButtons(edit)).noneMatch(button -> button.callbackData().startsWith("topic:"));
    }

    @Test
    void backCallbackShouldMatchSearchPromptBackCallback() {
        var tree = (ActionResult.EditMessageText) TopicSelectionView.tree(1,
                "Tenses and Aspects — выберите подтему", List.of(PRESENT, PAST), 0, 1, "tenses-and-aspects", null,
                TopicSelectionView.AccessMarks.NONE);
        var search = (ActionResult.EditMessageText) TopicSelectionView.searchPrompt(1, null);

        assertThat(search.keyboard()).hasSize(1);
        assertThat(search.keyboard().get(0)).hasSize(1);
        var treeBackButtons = buttonsWithText(tree, OLD_BACK);
        var searchBackButtons = buttonsWithText(search, NEW_BACK);
        assertThat(treeBackButtons).hasSize(1);
        assertThat(searchBackButtons).hasSize(1);
        assertThat(treeBackButtons.get(0).callbackData())
                .isEqualTo("topicnav:")
                .isEqualTo(searchBackButtons.get(0).callbackData());
    }

    @Test
    void searchPromptFromRootShouldShowInformativePromptAndBackToListButton() {
        var result = TopicSelectionView.searchPrompt(7, null);

        assertThat(result).isInstanceOf(ActionResult.EditMessageText.class);
        var edit = (ActionResult.EditMessageText) result;
        assertThat(edit.messageId()).isEqualTo(7);
        assertThat(edit.text()).isEqualTo(NEW_PROMPT);
        assertThat(edit.keyboard()).hasSize(1);
        assertThat(edit.keyboard().get(0)).hasSize(1);
        var button = edit.keyboard().get(0).get(0);
        assertThat(button.text()).isEqualTo(NEW_BACK);
        assertThat(button.callbackData()).isEqualTo("topicnav:");
        var parsed = CallbackData.parse(button.callbackData());
        assertThat(parsed.prefix()).isEqualTo(Callbacks.TOPIC_NAV);
        assertThat(parsed.payload()).isEmpty();
        assertThat(parsed.raw()).isEqualTo(button.callbackData());
        assertThat(button.callbackData().getBytes(StandardCharsets.UTF_8).length).isLessThanOrEqualTo(64);
    }

    @Test
    void searchPromptFromNodeShouldShowInformativePromptAndBackToListButton() {
        var result = TopicSelectionView.searchPrompt(7, "present");

        var edit = (ActionResult.EditMessageText) result;
        assertThat(edit.messageId()).isEqualTo(7);
        assertThat(edit.text()).isEqualTo(NEW_PROMPT);
        assertThat(edit.keyboard()).hasSize(1);
        assertThat(edit.keyboard().get(0)).containsExactly(
                new ActionResult.InlineButton(NEW_BACK, "topicnav:present"));
    }

    @Test
    void searchPromptFreshShouldReturnFreshPromptWithBackButton() {
        var fromRoot = TopicSelectionView.searchPromptFresh(null);

        assertThat(fromRoot).isInstanceOf(ActionResult.TextWithInlineKeyboard.class);
        var rootScreen = (ActionResult.TextWithInlineKeyboard) fromRoot;
        assertThat(rootScreen.cleanupMessageId()).isNull();
        assertThat(rootScreen.text()).isEqualTo(NEW_PROMPT);
        assertThat(rootScreen.keyboard()).containsExactly(
                List.of(new ActionResult.InlineButton(NEW_BACK, "topicnav:")));
        var rootParsed = CallbackData.parse(rootScreen.keyboard().get(0).get(0).callbackData());
        assertThat(rootParsed.prefix()).isEqualTo(Callbacks.TOPIC_NAV);
        assertThat(rootParsed.payload()).isEmpty();

        var fromNode = TopicSelectionView.searchPromptFresh("present");

        assertThat(fromNode).isInstanceOf(ActionResult.TextWithInlineKeyboard.class);
        var nodeScreen = (ActionResult.TextWithInlineKeyboard) fromNode;
        assertThat(nodeScreen.cleanupMessageId()).isNull();
        assertThat(nodeScreen.text()).isEqualTo(NEW_PROMPT);
        assertThat(nodeScreen.keyboard()).containsExactly(
                List.of(new ActionResult.InlineButton(NEW_BACK, "topicnav:present")));
        var nodeParsed = CallbackData.parse(nodeScreen.keyboard().get(0).get(0).callbackData());
        assertThat(nodeParsed.prefix()).isEqualTo(Callbacks.TOPIC_NAV);
        assertThat(nodeParsed.payload()).isEqualTo("present");
        assertThat(nodeParsed.raw().getBytes(StandardCharsets.UTF_8).length).isLessThanOrEqualTo(64);
    }

    @Test
    void newPromptAndSearchBackConstantsShouldMatchApprovedLiterals() {
        assertThat(Messages.TOPIC_SEARCH).isEqualTo(NEW_PROMPT);
        assertThat(Buttons.TOPIC_SEARCH_BACK).isEqualTo(NEW_BACK);
        assertThat(Buttons.TOPIC_BACK).isEqualTo(OLD_BACK);
    }

    @Test
    void searchResultsFirstPageShouldKeepTextsAndUseBackToListLabel() {
        var result = TopicSelectionView.searchResults(7, searchResultsFixture(), 0, 2, "present",
                TopicSelectionView.AccessMarks.NONE);

        var edit = (ActionResult.EditMessageText) result;
        assertThat(edit.messageId()).isEqualTo(7);
        assertThat(edit.text()).isEqualTo("🔍 Найдено:");
        assertThat(edit.keyboard()).hasSize(4);
        assertThat(edit.keyboard().get(0)).containsExactly(new ActionResult.InlineButton(
                "Tenses and Aspects › Present › Present Simple", "topic:present-simple"));
        assertThat(edit.keyboard().get(1)).containsExactly(new ActionResult.InlineButton(
                "Tenses and Aspects › Past › Past Simple", "topic:past-simple"));
        assertThat(edit.keyboard().get(2)).containsExactly(
                new ActionResult.InlineButton(NEW_BACK, "topicnav:present"));
        assertThat(edit.keyboard().get(3)).containsExactly(
                new ActionResult.InlineButton("➡️", "topicpg:next"));
    }

    @Test
    void searchResultsSecondPageShouldKeepPrevPaginationAndNullBackSlug() {
        var result = TopicSelectionView.searchResults(7, searchResultsFixture(), 1, 2, null,
                TopicSelectionView.AccessMarks.NONE);

        var edit = (ActionResult.EditMessageText) result;
        assertThat(edit.text()).isEqualTo("🔍 Найдено:");
        assertThat(edit.keyboard()).hasSize(4);
        assertThat(edit.keyboard().get(2)).containsExactly(
                new ActionResult.InlineButton(NEW_BACK, "topicnav:"));
        assertThat(edit.keyboard().get(3)).containsExactly(
                new ActionResult.InlineButton("⬅️", "topicpg:prev"));
    }

    @Test
    void searchResultsFreshShouldKeepTextAndUseBackToListLabel() {
        var result = TopicSelectionView.searchResultsFresh(searchResultsFixture(), 0, 2, "present",
                TopicSelectionView.AccessMarks.NONE);

        assertThat(result).isInstanceOf(ActionResult.TextWithInlineKeyboard.class);
        var screen = (ActionResult.TextWithInlineKeyboard) result;
        assertThat(screen.cleanupMessageId()).isNull();
        assertThat(screen.text()).isEqualTo("🔍 Найдено:");
        assertThat(screen.keyboard()).hasSize(4);
        assertThat(screen.keyboard().get(2)).containsExactly(
                new ActionResult.InlineButton(NEW_BACK, "topicnav:present"));
        assertThat(screen.keyboard().get(3)).containsExactly(
                new ActionResult.InlineButton("➡️", "topicpg:next"));
    }

    @Test
    void searchNothingFoundShouldKeepTextAndUseBackToListLabel() {
        var fromRoot = (ActionResult.EditMessageText) TopicSelectionView.searchNothingFound(7, null);
        assertThat(fromRoot.messageId()).isEqualTo(7);
        assertThat(fromRoot.text()).isEqualTo("🔍 Ничего не найдено");
        assertThat(fromRoot.keyboard()).hasSize(1);
        assertThat(fromRoot.keyboard().get(0)).containsExactly(
                new ActionResult.InlineButton(NEW_BACK, "topicnav:"));

        var fromNode = (ActionResult.EditMessageText) TopicSelectionView.searchNothingFound(7, "present");
        assertThat(fromNode.text()).isEqualTo("🔍 Ничего не найдено");
        assertThat(fromNode.keyboard().get(0)).containsExactly(
                new ActionResult.InlineButton(NEW_BACK, "topicnav:present"));
    }

    @Test
    void searchNothingFoundFreshShouldKeepTextAndUseBackToListLabel() {
        var fromRoot = TopicSelectionView.searchNothingFoundFresh(null);
        assertThat(fromRoot).isInstanceOf(ActionResult.TextWithInlineKeyboard.class);
        var rootScreen = (ActionResult.TextWithInlineKeyboard) fromRoot;
        assertThat(rootScreen.cleanupMessageId()).isNull();
        assertThat(rootScreen.text()).isEqualTo("🔍 Ничего не найдено");
        assertThat(rootScreen.keyboard()).hasSize(1);
        assertThat(rootScreen.keyboard().get(0)).containsExactly(
                new ActionResult.InlineButton(NEW_BACK, "topicnav:"));

        var fromNode = (ActionResult.TextWithInlineKeyboard) TopicSelectionView.searchNothingFoundFresh("present");
        assertThat(fromNode.cleanupMessageId()).isNull();
        assertThat(fromNode.text()).isEqualTo("🔍 Ничего не найдено");
        assertThat(fromNode.keyboard().get(0)).containsExactly(
                new ActionResult.InlineButton(NEW_BACK, "topicnav:present"));
    }

    @Test
    void confirmShouldKeepLiteralBackLabelAndExistingButtons() {
        var withCatalog = (ActionResult.TextWithInlineKeyboard) TopicSelectionView.confirm(
                "Present Simple", true, "present-simple");
        assertThat(withCatalog.keyboard()).hasSize(4);
        assertThat(withCatalog.keyboard().get(0)).containsExactly(
                new ActionResult.InlineButton("✅ Использовать", "topicconfirm:use"));
        assertThat(withCatalog.keyboard().get(1)).containsExactly(
                new ActionResult.InlineButton("🗂️ Использовать тему каталога", "topiccatalog:present-simple"));
        assertThat(withCatalog.keyboard().get(2)).containsExactly(
                new ActionResult.InlineButton("✍️ Ввести заново", "topicconfirm:reenter"));
        assertThat(withCatalog.keyboard().get(3)).containsExactly(
                new ActionResult.InlineButton(OLD_BACK, "topicconfirm:back"));

        var withoutCatalog = (ActionResult.TextWithInlineKeyboard) TopicSelectionView.confirm(
                "Reported Speech", false, null);
        assertThat(withoutCatalog.keyboard()).hasSize(3);
        assertThat(withoutCatalog.keyboard().get(2)).containsExactly(
                new ActionResult.InlineButton(OLD_BACK, "topicconfirm:back"));
        assertThat(withoutCatalog.keyboard().stream().flatMap(List::stream).map(ActionResult.InlineButton::text))
                .doesNotContain("🗂️ Использовать тему каталога", NEW_BACK);
    }

    @Test
    void invalidShouldKeepLiteralBackLabelAndExistingButtons() {
        var result = (ActionResult.TextWithInlineKeyboard) TopicSelectionView.invalid("ошибка");

        assertThat(result.keyboard()).hasSize(2);
        assertThat(result.keyboard().get(0)).containsExactly(
                new ActionResult.InlineButton("✍️ Ввести заново", "topicconfirm:reenter"));
        assertThat(result.keyboard().get(1)).containsExactly(
                new ActionResult.InlineButton(OLD_BACK, "topicconfirm:back"));
        assertThat(result.keyboard().stream().flatMap(List::stream).map(ActionResult.InlineButton::text))
                .doesNotContain(NEW_BACK);
    }

    @Test
    void invalidShouldNormalizeReasonToClassB() {
        assertInvalidText("ошибка", "Ошибка");
        assertInvalidText("  тема не является грамматической.  ", "Тема не является грамматической");
        assertInvalidText("Это не грамматика!", "Это не грамматика");
        assertInvalidText("", "Тема не распознана как грамматическая");
        assertInvalidText("   ", "Тема не распознана как грамматическая");
        assertInvalidText(null, "Тема не распознана как грамматическая");
    }

    private static void assertInvalidText(String reason, String expectedReason) {
        var result = (ActionResult.TextWithInlineKeyboard) TopicSelectionView.invalid(reason);
        var expected = Messages.TOPIC_INVALID.formatted(expectedReason);

        assertThat(result.text()).isEqualTo(expected);
        assertThat(result.text().lines().findFirst().orElseThrow()).isEqualTo("❌ " + expectedReason);
        assertThat(result.text().lines().findFirst().orElseThrow())
                .doesNotEndWith(".").doesNotEndWith("!");
    }

    @Test
    void backCallbackShouldParseBackToTopicNavWithEmptyPayload() {
        var tree = (ActionResult.EditMessageText) TopicSelectionView.tree(1,
                "Tenses and Aspects — выберите подтему", List.of(PRESENT, PAST), 0, 1, "tenses-and-aspects", null,
                TopicSelectionView.AccessMarks.NONE);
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
        return buttonsWithText(edit, OLD_BACK);
    }

    private static List<ActionResult.InlineButton> buttonsWithText(ActionResult.EditMessageText edit, String text) {
        return allButtons(edit).stream()
                .filter(button -> text.equals(button.text()))
                .toList();
    }

    private static List<TopicSelectionView.TopicButton> searchResultsFixture() {
        return List.of(
                new TopicSelectionView.TopicButton("present-simple",
                        "Tenses and Aspects › Present › Present Simple", AccessTier.FREE),
                new TopicSelectionView.TopicButton("past-simple",
                        "Tenses and Aspects › Past › Past Simple", AccessTier.FREE));
    }

    private static List<String> buttonTexts(ActionResult.EditMessageText edit) {
        return allButtons(edit).stream().map(ActionResult.InlineButton::text).toList();
    }

    private static List<String> rowTexts(List<ActionResult.InlineButton> row) {
        return row.stream().map(ActionResult.InlineButton::text).toList();
    }
}
