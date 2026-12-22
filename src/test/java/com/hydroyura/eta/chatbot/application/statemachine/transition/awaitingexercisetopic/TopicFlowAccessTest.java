package com.hydroyura.eta.chatbot.application.statemachine.transition.awaitingexercisetopic;

import com.hydroyura.eta.chatbot.application.config.properties.ChatbotPaginationProperties;
import com.hydroyura.eta.chatbot.application.statemachine.transition.AccessTestFixtures;
import com.hydroyura.eta.chatbot.application.statemachine.transition.ChatTeacherResolver;
import com.hydroyura.eta.chatbot.application.statemachine.transition.awaitingexercisetopicconfirm.TopicCatalogCbAwaitingExerciseTopicConfirmTransition;
import com.hydroyura.eta.chatbot.application.statemachine.transition.awaitingexercisewordselection.ExerciseWordSelectionSupport;
import com.hydroyura.eta.chatbot.domain.action.Action;
import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.chat.Chat;
import com.hydroyura.eta.chatbot.domain.chat.ChatId;
import com.hydroyura.eta.chatbot.domain.chat.ChatState;
import com.hydroyura.eta.chatbot.view.Buttons;
import com.hydroyura.eta.chatbot.view.Messages;
import com.hydroyura.eta.dictionary.api.dictionary.FindWords;
import com.hydroyura.eta.exercise.api.exercise.AccessTier;
import com.hydroyura.eta.exercise.api.exercise.CatalogTopic;
import com.hydroyura.eta.exercise.api.exercise.ExerciseTopic;
import com.hydroyura.eta.exercise.api.exercise.TopicAccess;
import com.hydroyura.eta.exercise.application.access.TopicAccessPolicy;
import com.hydroyura.eta.exercise.application.topic.GrammarTopicCatalog;
import com.hydroyura.eta.student.api.student.StudentQuery;
import com.hydroyura.eta.teacher.api.teacher.FindTeacher;
import com.hydroyura.eta.teacher.api.teacher.SubscriptionPlan;
import com.hydroyura.eta.teacher.api.teacher.TeacherId;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.EXERCISE_TOPIC;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.TOPIC_CANONICAL_NAME;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.TOPIC_MATCHED_SLUG;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Модель доступа FREE/PREMIUM на шагах выбора темы (#166 PR-2): отметки 💎 в дереве и поиске, отказ
 * без смены состояния и контекста, «Своя тема», один запрос тарифа на рендер. Правило не мокается —
 * используется настоящая {@link TopicAccessPolicy} над тестовым каталогом
 * (present-simple/past-simple — FREE, present-continuous — PREMIUM, future-simple — черновик).
 */
class TopicFlowAccessTest {

    private static final GrammarTopicCatalog CATALOG =
            new GrammarTopicCatalog("/exercise/topics/v2/standard/grammar-topics.json");

    private static TopicFlowSupport support(TopicAccess access, ChatTeacherResolver resolver) {
        var studentQuery = mock(StudentQuery.class);
        var findWords = mock(FindWords.class);
        return new TopicFlowSupport(studentQuery, findWords, CATALOG, new ChatbotPaginationProperties(),
                new ExerciseWordSelectionSupport(studentQuery, findWords, new ChatbotPaginationProperties()),
                access, resolver);
    }

    private static TopicFlowSupport support(SubscriptionPlan plan) {
        return support(AccessTestFixtures.access(plan, CATALOG), AccessTestFixtures.resolver());
    }

    private static Chat chat(ChatState state) {
        var chat = Chat.ofDefaults(new ChatId(1L));
        chat.updateState(state);
        return chat;
    }

    private static List<String> labels(ActionResult result) {
        var keyboard = switch (result) {
            case ActionResult.EditMessageText edit -> edit.keyboard();
            case ActionResult.TextWithInlineKeyboard inline -> inline.keyboard();
            default -> throw new AssertionError("unexpected " + result);
        };
        return keyboard.stream().flatMap(List::stream).map(ActionResult.InlineButton::text).toList();
    }

    // ------------------------------------------------------------------ marks

    @Test
    void freeTeacherShouldSeeDiamondOnPremiumLeafAndSelfTopicInTree() {
        var support = support(SubscriptionPlan.FREE);
        var chat = chat(ChatState.AWAITING_EXERCISE_TOPIC);
        support.navigate(chat, "present", 1);

        var labels = labels(support.renderTree(chat, 1));

        assertThat(labels).contains("Present Simple", "💎 Present Continuous", "💎 " + Buttons.SELF_TOPIC);
        assertThat(labels).doesNotContain("💎 Present Simple");
    }

    @Test
    void premiumTeacherShouldSeeNoMarksInTree() {
        var support = support(SubscriptionPlan.PREMIUM);
        var chat = chat(ChatState.AWAITING_EXERCISE_TOPIC);
        support.navigate(chat, "present", 1);

        var labels = labels(support.renderTree(chat, 1));

        assertThat(labels).contains("Present Simple", "Present Continuous", Buttons.SELF_TOPIC);
        assertThat(labels).noneMatch(label -> label.contains("💎"));
    }

    @Test
    void sectionsShouldNeverBeMarked() {
        var support = support(SubscriptionPlan.FREE);

        var labels = labels(support.renderTree(chat(ChatState.AWAITING_EXERCISE_TOPIC), 1));

        assertThat(labels).contains("Tenses and Aspects");
        assertThat(labels).doesNotContain("💎 Tenses and Aspects");
    }

    @Test
    void freeTeacherShouldSeeDiamondOnPremiumLeafInSearchResults() {
        var support = support(SubscriptionPlan.FREE);
        var chat = chat(ChatState.AWAITING_EXERCISE_TOPIC);

        var labels = labels(support.search(chat, "present"));

        assertThat(labels).anyMatch(label -> label.startsWith("💎 ") && label.contains("Present Continuous"));
        assertThat(labels).anyMatch(label -> !label.startsWith("💎") && label.contains("Present Simple"));
    }

    @Test
    void shouldAskPlanOncePerRenderAndResolveTeacherOnce() {
        var access = mock(TopicAccess.class);
        when(access.availableTiers(any())).thenReturn(Set.of(AccessTier.FREE));
        when(access.customTopicTier()).thenReturn(AccessTier.PREMIUM);
        var findTeacher = mock(FindTeacher.class);
        when(findTeacher.findByTelegramChatId(any())).thenReturn(Optional.of(TeacherId.generate()));
        var support = support(access, new ChatTeacherResolver(findTeacher));
        var chat = chat(ChatState.AWAITING_EXERCISE_TOPIC);
        support.navigate(chat, "present", 1);
        clearInvocations(access, findTeacher);

        support.renderTree(chat, 1);

        verify(access, times(1)).availableTiers(any());
        verify(findTeacher, times(1)).findByTelegramChatId(any());
    }

    @Test
    void searchRenderShouldAskPlanOnceRegardlessOfResultCount() {
        var access = mock(TopicAccess.class);
        when(access.availableTiers(any())).thenReturn(Set.of(AccessTier.FREE));
        when(access.customTopicTier()).thenReturn(AccessTier.PREMIUM);
        var support = support(access, AccessTestFixtures.resolver());

        support.search(chat(ChatState.AWAITING_EXERCISE_TOPIC), "present");

        verify(access, times(1)).availableTiers(any());
    }

    // ------------------------------------------------------------------ selection

    @Test
    void freeTeacherSelectingPremiumTopicShouldGetPremiumRequiredWithoutStateOrContextChange() {
        var support = support(SubscriptionPlan.FREE);
        var chat = chat(ChatState.AWAITING_EXERCISE_TOPIC);
        var contextBefore = chat.contextView();

        var result = new TopicCbAwaitingExerciseTopicTransition(support)
                .transit(chat, Action.callback("topic:present-continuous", 1));

        assertThat(result).isEqualTo(new ActionResult.TextResponse(Messages.PREMIUM_REQUIRED));
        assertThat(chat.getState()).isEqualTo(ChatState.AWAITING_EXERCISE_TOPIC);
        assertThat(chat.get(EXERCISE_TOPIC, ExerciseTopic.class)).isNull();
        assertThat(chat.contextView()).isEqualTo(contextBefore);
    }

    @Test
    void freeTeacherSelectingFreeTopicShouldEnterThematicStep() {
        var support = support(SubscriptionPlan.FREE);
        var chat = chat(ChatState.AWAITING_EXERCISE_TOPIC);

        new TopicCbAwaitingExerciseTopicTransition(support).transit(chat, Action.callback("topic:past-simple", 1));

        assertThat(chat.getState()).isEqualTo(ChatState.AWAITING_EXERCISE_THEMATIC_TOPIC);
        assertThat(chat.get(EXERCISE_TOPIC, ExerciseTopic.class)).isEqualTo(new CatalogTopic("past-simple"));
    }

    @Test
    void premiumTeacherSelectingPremiumTopicShouldEnterThematicStep() {
        var support = support(SubscriptionPlan.PREMIUM);
        var chat = chat(ChatState.AWAITING_EXERCISE_TOPIC);

        new TopicCbAwaitingExerciseTopicTransition(support)
                .transit(chat, Action.callback("topic:present-continuous", 1));

        assertThat(chat.getState()).isEqualTo(ChatState.AWAITING_EXERCISE_THEMATIC_TOPIC);
    }

    @Test
    void hiddenTopicShouldBeUnavailableEvenForPremiumTeacher() {
        var support = support(SubscriptionPlan.PREMIUM);
        var chat = chat(ChatState.AWAITING_EXERCISE_TOPIC);

        var result = new TopicCbAwaitingExerciseTopicTransition(support)
                .transit(chat, Action.callback("topic:future-simple", 1));

        assertThat(result).isEqualTo(new ActionResult.TextResponse(Messages.TOPIC_UNAVAILABLE));
        assertThat(chat.getState()).isEqualTo(ChatState.AWAITING_EXERCISE_TOPIC);
    }

    @Test
    void catalogSuggestionOfPremiumTopicShouldBeDeniedForFreeTeacherKeepingConfirmContext() {
        var support = support(SubscriptionPlan.FREE);
        var chat = chat(ChatState.AWAITING_EXERCISE_TOPIC_CONFIRM);
        chat.put(TOPIC_CANONICAL_NAME, "Present Continuous");
        chat.put(TOPIC_MATCHED_SLUG, "present-continuous");
        var contextBefore = chat.contextView();

        var result = new TopicCatalogCbAwaitingExerciseTopicConfirmTransition(support)
                .transit(chat, Action.callback("topiccatalog:present-continuous", 7));

        assertThat(result).isEqualTo(new ActionResult.TextResponse(Messages.PREMIUM_REQUIRED));
        assertThat(chat.getState()).isEqualTo(ChatState.AWAITING_EXERCISE_TOPIC_CONFIRM);
        assertThat(chat.contextView()).isEqualTo(contextBefore);
    }

    // ------------------------------------------------------------------ custom topic

    @Test
    void freeTeacherPressingSelfTopicShouldGetPremiumRequiredAndInputModeStaysOff() {
        var support = support(SubscriptionPlan.FREE);
        var chat = chat(ChatState.AWAITING_EXERCISE_TOPIC);

        var result = new TopicSelfCbAwaitingExerciseTopicTransition(support)
                .transit(chat, Action.callback("topicself", 1));

        assertThat(result).isEqualTo(new ActionResult.TextResponse(Messages.PREMIUM_REQUIRED));
        assertThat(chat.getState()).isEqualTo(ChatState.AWAITING_EXERCISE_TOPIC);
    }

    @Test
    void premiumTeacherPressingSelfTopicShouldEnterCustomTopicInput() {
        var support = support(SubscriptionPlan.PREMIUM);
        var chat = chat(ChatState.AWAITING_EXERCISE_TOPIC);

        var result = new TopicSelfCbAwaitingExerciseTopicTransition(support)
                .transit(chat, Action.callback("topicself", 1));

        assertThat(result).isInstanceOf(ActionResult.EditMessageText.class);
        assertThat(chat.getState()).isEqualTo(ChatState.AWAITING_CUSTOM_TOPIC);
    }

    @Test
    void selfTopicShouldBeOpenForFreeTeacherWhenConfiguredTierIsFree() {
        var access = new TopicAccessPolicy(teacherId -> SubscriptionPlan.FREE, CATALOG, AccessTier.FREE);
        var support = support(access, AccessTestFixtures.resolver());
        var chat = chat(ChatState.AWAITING_EXERCISE_TOPIC);

        new TopicSelfCbAwaitingExerciseTopicTransition(support).transit(chat, Action.callback("topicself", 1));

        assertThat(chat.getState()).isEqualTo(ChatState.AWAITING_CUSTOM_TOPIC);
        assertThat(labels(support.renderTree(chat(ChatState.AWAITING_EXERCISE_TOPIC), 1)))
                .contains(Buttons.SELF_TOPIC);
    }
}
