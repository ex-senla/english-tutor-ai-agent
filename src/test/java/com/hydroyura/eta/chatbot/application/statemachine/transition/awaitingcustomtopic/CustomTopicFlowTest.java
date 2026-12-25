package com.hydroyura.eta.chatbot.application.statemachine.transition.awaitingcustomtopic;

import com.hydroyura.eta.chatbot.application.statemachine.transition.AccessTestFixtures;
import com.hydroyura.eta.teacher.api.teacher.SubscriptionPlan;
import com.hydroyura.eta.chatbot.application.config.properties.ChatbotPaginationProperties;
import com.hydroyura.eta.chatbot.application.ratelimit.LlmRateGroup;
import com.hydroyura.eta.chatbot.application.statemachine.transition.LlmRateLimitSupport;
import com.hydroyura.eta.chatbot.application.statemachine.transition.awaitingexercisetopic.TopicFlowSupport;
import com.hydroyura.eta.chatbot.application.statemachine.transition.awaitingexercisewordselection.ExerciseWordSelectionSupport;
import com.hydroyura.eta.chatbot.application.statemachine.transition.awaitingexercisetopicconfirm.TopicCatalogCbAwaitingExerciseTopicConfirmTransition;
import com.hydroyura.eta.chatbot.application.statemachine.transition.awaitingexercisetopicconfirm.TopicConfirmCbAwaitingExerciseTopicConfirmTransition;
import com.hydroyura.eta.chatbot.domain.action.Action;
import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.chat.Chat;
import com.hydroyura.eta.chatbot.domain.chat.ChatId;
import com.hydroyura.eta.chatbot.domain.chat.ChatState;
import com.hydroyura.eta.chatbot.view.Buttons;
import com.hydroyura.eta.chatbot.view.Messages;
import com.hydroyura.eta.dictionary.api.dictionary.DictionaryId;
import com.hydroyura.eta.dictionary.api.dictionary.FindWords;
import com.hydroyura.eta.exercise.api.exercise.CatalogTopic;
import com.hydroyura.eta.exercise.api.exercise.CustomTopic;
import com.hydroyura.eta.exercise.api.exercise.ExerciseTopic;
import com.hydroyura.eta.exercise.api.exercise.TopicValidationResult;
import com.hydroyura.eta.exercise.api.exercise.ValidateCustomTopic;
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
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.TOPIC_CANONICAL_NAME;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.TOPIC_MATCHED_SLUG;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class CustomTopicFlowTest {

    /** Нормализованная причина отказа, когда LLM не вернул её текст (#108 F-8). */
    private static final String DEFAULT_INVALID_REASON = "Тема не распознана как грамматическая";

    private ValidateCustomTopic validateCustomTopic;

    private TopicFlowSupport support;

    private StudentId studentId;

    @BeforeEach
    void setUp() {
        var studentQuery = mock(StudentQuery.class);
        var findWords = mock(FindWords.class);
        studentId = StudentId.generate();
        var dictionaryId = DictionaryId.generate();

        when(studentQuery.getDictionaryId(studentId)).thenReturn(Optional.of(dictionaryId));
        when(findWords.findByDictionaryId(dictionaryId)).thenReturn(Set.of());

        validateCustomTopic = mock(ValidateCustomTopic.class);
        var catalog = new GrammarTopicCatalog("/exercise/topics/v2/standard/grammar-topics.json");
        support = new TopicFlowSupport(studentQuery, findWords, catalog,
                new ChatbotPaginationProperties(),
                new ExerciseWordSelectionSupport(studentQuery, findWords, new ChatbotPaginationProperties()),
                AccessTestFixtures.access(SubscriptionPlan.PREMIUM, catalog), AccessTestFixtures.resolver());
    }

    @Test
    void shouldRejectEmptyInput() {
        var transition = new InputAwaitingCustomTopicTransition(validateCustomTopic, support, allowingSupport());
        var chat = chat(ChatState.AWAITING_CUSTOM_TOPIC);

        var result = transition.transit(chat, new Action.Input("   "));

        assertThat(chat.getState()).isEqualTo(ChatState.AWAITING_CUSTOM_TOPIC);
        assertThat(result).isInstanceOf(ActionResult.TextWithInlineKeyboard.class);
    }

    @Test
    void shouldRejectTooLongInput() {
        var transition = new InputAwaitingCustomTopicTransition(validateCustomTopic, support, allowingSupport());
        var chat = chat(ChatState.AWAITING_CUSTOM_TOPIC);

        var result = transition.transit(chat, new Action.Input("a".repeat(101)));

        assertThat(chat.getState()).isEqualTo(ChatState.AWAITING_CUSTOM_TOPIC);
        assertThat(result).isInstanceOf(ActionResult.TextWithInlineKeyboard.class);
    }

    @Test
    void shouldShowConfirmForValidInput() {
        when(validateCustomTopic.validate(any())).thenReturn(
                new TopicValidationResult(true, true, "Past Simple", "past-simple", null));
        var transition = new InputAwaitingCustomTopicTransition(validateCustomTopic, support, allowingSupport());
        var chat = chat(ChatState.AWAITING_CUSTOM_TOPIC);

        var result = transition.transit(chat, new Action.Input("past simple"));

        assertThat(chat.getState()).isEqualTo(ChatState.AWAITING_EXERCISE_TOPIC_CONFIRM);
        assertThat(chat.get(TOPIC_CANONICAL_NAME, String.class)).isEqualTo("Past Simple");
        assertThat(chat.get(TOPIC_MATCHED_SLUG, String.class)).isEqualTo("past-simple");
        assertThat(result).isInstanceOfSatisfying(ActionResult.TextWithInlineKeyboard.class, inline -> {
            assertThat(inline.text()).isEqualTo(Messages.TOPIC_CONFIRM.formatted("Past Simple"));
            assertThat(callbackData(inline)).contains("topicconfirm:use", "topicconfirm:reenter",
                    "topicconfirm:back", "topiccatalog:past-simple");
            assertThat(labels(inline)).contains(Buttons.TOPIC_CONFIRM_CATALOG);
        });
    }

    @Test
    void shouldShowConfirmWithoutCatalogButtonForTopicOutsideCatalog() {
        when(validateCustomTopic.validate(any())).thenReturn(
                new TopicValidationResult(true, true, "Reported Speech", null, null));
        var transition = new InputAwaitingCustomTopicTransition(validateCustomTopic, support, allowingSupport());
        var chat = chat(ChatState.AWAITING_CUSTOM_TOPIC);

        var result = transition.transit(chat, new Action.Input("Reported Speech"));

        assertThat(chat.getState()).isEqualTo(ChatState.AWAITING_EXERCISE_TOPIC_CONFIRM);
        assertThat(chat.get(TOPIC_CANONICAL_NAME, String.class)).isEqualTo("Reported Speech");
        assertThat(chat.contextView()).doesNotContainKey(TOPIC_MATCHED_SLUG.getValue());
        assertThat(result).isInstanceOfSatisfying(ActionResult.TextWithInlineKeyboard.class, inline -> {
            assertThat(inline.text()).isEqualTo(Messages.TOPIC_CONFIRM.formatted("Reported Speech"));
            assertThat(callbackData(inline)).contains("topicconfirm:use", "topicconfirm:reenter",
                    "topicconfirm:back");
            assertThat(callbackData(inline)).noneMatch(data -> data.startsWith("topiccatalog:"));
            assertThat(labels(inline)).doesNotContain(Buttons.TOPIC_CONFIRM_CATALOG);
        });
    }

    @Test
    void shouldRemoveStaleMatchedSlugWhenTopicOutsideCatalog() {
        when(validateCustomTopic.validate(any())).thenReturn(
                new TopicValidationResult(true, true, "Reported Speech", null, null));
        var transition = new InputAwaitingCustomTopicTransition(validateCustomTopic, support, allowingSupport());
        var chat = chat(ChatState.AWAITING_CUSTOM_TOPIC);
        chat.put(TOPIC_MATCHED_SLUG, "past-simple");

        var result = transition.transit(chat, new Action.Input("Reported Speech"));

        assertThat(chat.getState()).isEqualTo(ChatState.AWAITING_EXERCISE_TOPIC_CONFIRM);
        assertThat(chat.get(TOPIC_CANONICAL_NAME, String.class)).isEqualTo("Reported Speech");
        assertThat(chat.contextView()).doesNotContainKey(TOPIC_MATCHED_SLUG.getValue());
        assertThat(callbackData(result)).noneMatch(data -> data.startsWith("topiccatalog:"));
    }

    @Test
    void shouldTreatBlankMatchedSlugAsNoCatalogMatch() {
        when(validateCustomTopic.validate(any())).thenReturn(
                new TopicValidationResult(true, true, "Reported Speech", "", null));
        var transition = new InputAwaitingCustomTopicTransition(validateCustomTopic, support, allowingSupport());
        var chat = chat(ChatState.AWAITING_CUSTOM_TOPIC);

        var result = transition.transit(chat, new Action.Input("Reported Speech"));

        assertThat(chat.getState()).isEqualTo(ChatState.AWAITING_EXERCISE_TOPIC_CONFIRM);
        assertThat(chat.contextView()).doesNotContainKey(TOPIC_MATCHED_SLUG.getValue());
        assertThat(callbackData(result)).noneMatch(data -> data.startsWith("topiccatalog:"));
    }

    @Test
    void shouldTrimCanonicalName() {
        when(validateCustomTopic.validate(any())).thenReturn(
                new TopicValidationResult(true, true, "  Reported Speech  ", null, null));
        var transition = new InputAwaitingCustomTopicTransition(validateCustomTopic, support, allowingSupport());
        var chat = chat(ChatState.AWAITING_CUSTOM_TOPIC);

        var result = transition.transit(chat, new Action.Input("Reported Speech"));

        assertThat(chat.get(TOPIC_CANONICAL_NAME, String.class)).isEqualTo("Reported Speech");
        assertThat(((ActionResult.TextWithInlineKeyboard) result).text())
                .isEqualTo(Messages.TOPIC_CONFIRM.formatted("Reported Speech"));
        assertThat(chat.contextView()).doesNotContainKey(TOPIC_MATCHED_SLUG.getValue());
    }

    @Test
    void shouldStayOnInvalidInput() {
        when(validateCustomTopic.validate(any())).thenReturn(
                new TopicValidationResult(true, false, "asdfgh", null, "Не тема"));
        var transition = new InputAwaitingCustomTopicTransition(validateCustomTopic, support, allowingSupport());
        var chat = chat(ChatState.AWAITING_CUSTOM_TOPIC);

        var result = transition.transit(chat, new Action.Input("asdfgh"));

        assertThat(chat.getState()).isEqualTo(ChatState.AWAITING_CUSTOM_TOPIC);
        assertThat(result).isInstanceOf(ActionResult.TextWithInlineKeyboard.class);
    }

    @Test
    void shouldRejectValidVerdictWithMissingCanonicalName() {
        when(validateCustomTopic.validate(any())).thenReturn(
                new TopicValidationResult(true, true, null, null, null));
        var transition = new InputAwaitingCustomTopicTransition(validateCustomTopic, support, allowingSupport());
        var chat = chat(ChatState.AWAITING_CUSTOM_TOPIC);
        chat.put(TOPIC_CANONICAL_NAME, "Past Simple");
        chat.put(TOPIC_MATCHED_SLUG, "past-simple");

        var result = transition.transit(chat, new Action.Input("Reported Speech"));

        assertThat(chat.getState()).isEqualTo(ChatState.AWAITING_CUSTOM_TOPIC);
        assertThat(chat.contextView()).doesNotContainKeys(TOPIC_CANONICAL_NAME.getValue(),
                TOPIC_MATCHED_SLUG.getValue());
        assertThat(result).isInstanceOfSatisfying(ActionResult.TextWithInlineKeyboard.class, inline -> {
            assertThat(inline.text()).isEqualTo(Messages.TOPIC_INVALID.formatted(DEFAULT_INVALID_REASON));
            assertThat(callbackData(inline)).contains("topicconfirm:reenter", "topicconfirm:back");
        });
    }

    @Test
    void shouldRejectValidVerdictWithBlankCanonicalName() {
        when(validateCustomTopic.validate(any())).thenReturn(
                new TopicValidationResult(true, true, "  ", null, null));
        var transition = new InputAwaitingCustomTopicTransition(validateCustomTopic, support, allowingSupport());
        var chat = chat(ChatState.AWAITING_CUSTOM_TOPIC);
        chat.put(TOPIC_CANONICAL_NAME, "Past Simple");
        chat.put(TOPIC_MATCHED_SLUG, "past-simple");

        var result = transition.transit(chat, new Action.Input("Reported Speech"));

        assertThat(chat.getState()).isEqualTo(ChatState.AWAITING_CUSTOM_TOPIC);
        assertThat(chat.contextView()).doesNotContainKeys(TOPIC_CANONICAL_NAME.getValue(),
                TOPIC_MATCHED_SLUG.getValue());
        assertThat(((ActionResult.TextWithInlineKeyboard) result).text())
                .isEqualTo(Messages.TOPIC_INVALID.formatted(DEFAULT_INVALID_REASON));
    }

    @Test
    void shouldStayOnInvalidInputWithoutReason() {
        when(validateCustomTopic.validate(any())).thenReturn(
                new TopicValidationResult(true, false, "asdfgh", null, null));
        var transition = new InputAwaitingCustomTopicTransition(validateCustomTopic, support, allowingSupport());
        var chat = chat(ChatState.AWAITING_CUSTOM_TOPIC);
        chat.put(TOPIC_CANONICAL_NAME, "Past Simple");
        chat.put(TOPIC_MATCHED_SLUG, "past-simple");

        var result = transition.transit(chat, new Action.Input("asdfgh"));

        assertThat(chat.getState()).isEqualTo(ChatState.AWAITING_CUSTOM_TOPIC);
        assertThat(chat.contextView()).doesNotContainKeys(TOPIC_CANONICAL_NAME.getValue(),
                TOPIC_MATCHED_SLUG.getValue());
        assertThat(result).isInstanceOfSatisfying(ActionResult.TextWithInlineKeyboard.class,
                inline -> assertThat(inline.text()).isEqualTo(Messages.TOPIC_INVALID.formatted(
                        DEFAULT_INVALID_REASON)));
    }

    @Test
    void shouldConfirmAgainOnRepeatedTopicOutsideCatalog() {
        when(validateCustomTopic.validate(any())).thenReturn(
                new TopicValidationResult(true, true, "Reported Speech", null, null));
        var inputTransition = new InputAwaitingCustomTopicTransition(validateCustomTopic, support,
                allowingSupport());
        var confirmTransition = new TopicConfirmCbAwaitingExerciseTopicConfirmTransition(support);
        var chat = chat(ChatState.AWAITING_CUSTOM_TOPIC);

        inputTransition.transit(chat, new Action.Input("Reported Speech"));
        confirmTransition.transit(chat, Action.callback("topicconfirm" + ":" + "reenter", 1));
        var result = inputTransition.transit(chat, new Action.Input("Reported Speech"));

        assertThat(chat.getState()).isEqualTo(ChatState.AWAITING_EXERCISE_TOPIC_CONFIRM);
        assertThat(chat.get(TOPIC_CANONICAL_NAME, String.class)).isEqualTo("Reported Speech");
        assertThat(chat.contextView()).doesNotContainKey(TOPIC_MATCHED_SLUG.getValue());
        assertThat(result).isInstanceOfSatisfying(ActionResult.TextWithInlineKeyboard.class, inline -> {
            assertThat(inline.text()).isEqualTo(Messages.TOPIC_CONFIRM.formatted("Reported Speech"));
            assertThat(callbackData(inline)).noneMatch(data -> data.startsWith("topiccatalog:"));
        });
    }

    @Test
    void shouldFailOpenWhenValidationThrows() {
        when(validateCustomTopic.validate(any())).thenThrow(new RuntimeException("boom"));
        var transition = new InputAwaitingCustomTopicTransition(validateCustomTopic, support, allowingSupport());
        var chat = chat(ChatState.AWAITING_CUSTOM_TOPIC);

        var result = transition.transit(chat, new Action.Input("Reported Speech"));

        assertThat(chat.getState()).isEqualTo(ChatState.AWAITING_EXERCISE_THEMATIC_TOPIC);
        assertThat(chat.get(EXERCISE_TOPIC, ExerciseTopic.class)).isEqualTo(new CustomTopic("Reported Speech"));
        assertThat(result).isInstanceOfSatisfying(ActionResult.TextWithInlineKeyboard.class, inline -> {
            assertThat(inline.text()).isEqualTo(Messages.THEMATIC_TOPIC_PROMPT);
            assertThat(callbackData(inline)).contains("topicskip");
            assertThat(callbackData(inline)).noneMatch(data -> data.startsWith("topicconfirm:"));
        });
    }

    @Test
    void shouldPropagateErrorFromValidation() {
        when(validateCustomTopic.validate(any())).thenThrow(new AssertionError("fatal"));
        var transition = new InputAwaitingCustomTopicTransition(validateCustomTopic, support, allowingSupport());
        var chat = chat(ChatState.AWAITING_CUSTOM_TOPIC);

        assertThatThrownBy(() -> transition.transit(chat, new Action.Input("Reported Speech")))
                .isInstanceOf(AssertionError.class);
    }

    @Test
    void shouldFailOpenToThematicTopic() {
        when(validateCustomTopic.validate(any())).thenReturn(
                new TopicValidationResult(false, true, "Past Simple", null, null));
        var transition = new InputAwaitingCustomTopicTransition(validateCustomTopic, support, allowingSupport());
        var chat = chat(ChatState.AWAITING_CUSTOM_TOPIC);

        var result = transition.transit(chat, new Action.Input("Past Simple"));

        assertThat(chat.getState()).isEqualTo(ChatState.AWAITING_EXERCISE_THEMATIC_TOPIC);
        assertThat(chat.get(EXERCISE_TOPIC, ExerciseTopic.class)).isEqualTo(new CustomTopic("Past Simple"));
        assertThat(result).isInstanceOf(ActionResult.TextWithInlineKeyboard.class);
    }

    @Test
    void shouldFailOpenAndClearConfirmationKeysWhenNotValidated() {
        when(validateCustomTopic.validate(any())).thenReturn(
                new TopicValidationResult(false, true, "Reported Speech", null, null));
        var transition = new InputAwaitingCustomTopicTransition(validateCustomTopic, support, allowingSupport());
        var chat = chat(ChatState.AWAITING_CUSTOM_TOPIC);
        chat.put(TOPIC_CANONICAL_NAME, "Past Simple");
        chat.put(TOPIC_MATCHED_SLUG, "past-simple");

        var result = transition.transit(chat, new Action.Input("Reported Speech"));

        assertThat(chat.getState()).isEqualTo(ChatState.AWAITING_EXERCISE_THEMATIC_TOPIC);
        assertThat(chat.get(EXERCISE_TOPIC, ExerciseTopic.class)).isEqualTo(new CustomTopic("Reported Speech"));
        assertThat(chat.contextView()).doesNotContainKeys(TOPIC_CANONICAL_NAME.getValue(),
                TOPIC_MATCHED_SLUG.getValue());
        assertThat(result).isInstanceOf(ActionResult.TextWithInlineKeyboard.class);
    }

    @Test
    void shouldUseTopicOutsideCatalogOnConfirm() {
        var transition = new TopicConfirmCbAwaitingExerciseTopicConfirmTransition(support);
        var chat = chat(ChatState.AWAITING_EXERCISE_TOPIC_CONFIRM);
        chat.put(TOPIC_CANONICAL_NAME, "Reported Speech");

        var result = transition.transit(chat, Action.callback("topicconfirm" + ":" + "use", 1));

        assertThat(chat.getState()).isEqualTo(ChatState.AWAITING_EXERCISE_THEMATIC_TOPIC);
        assertThat(chat.get(EXERCISE_TOPIC, ExerciseTopic.class)).isEqualTo(new CustomTopic("Reported Speech"));
        assertThat(chat.contextView()).doesNotContainKeys(TOPIC_CANONICAL_NAME.getValue(),
                TOPIC_MATCHED_SLUG.getValue());
    }

    @Test
    void shouldUseCanonicalTopicOnConfirm() {
        var transition = new TopicConfirmCbAwaitingExerciseTopicConfirmTransition(support);
        var chat = chat(ChatState.AWAITING_EXERCISE_TOPIC_CONFIRM);
        chat.put(TOPIC_CANONICAL_NAME, "Past Simple");
        chat.put(TOPIC_MATCHED_SLUG, "past-simple");

        var result = transition.transit(chat, Action.callback("topicconfirm" + ":" + "use", 1));

        assertThat(chat.getState()).isEqualTo(ChatState.AWAITING_EXERCISE_THEMATIC_TOPIC);
        assertThat(chat.get(EXERCISE_TOPIC, ExerciseTopic.class)).isEqualTo(new CustomTopic("Past Simple"));
    }

    @Test
    void shouldReenterCustomTopic() {
        var transition = new TopicConfirmCbAwaitingExerciseTopicConfirmTransition(support);
        var chat = chat(ChatState.AWAITING_EXERCISE_TOPIC_CONFIRM);
        chat.put(TOPIC_CANONICAL_NAME, "Past Simple");

        var result = transition.transit(chat, Action.callback("topicconfirm" + ":" + "reenter", 1));

        assertThat(chat.getState()).isEqualTo(ChatState.AWAITING_CUSTOM_TOPIC);
        assertThat(chat.contextView()).doesNotContainKey(TOPIC_CANONICAL_NAME.getValue());
    }

    @Test
    void shouldBackToTopicSelection() {
        var transition = new TopicConfirmCbAwaitingExerciseTopicConfirmTransition(support);
        var chat = chat(ChatState.AWAITING_EXERCISE_TOPIC_CONFIRM);
        chat.put(TOPIC_CANONICAL_NAME, "Past Simple");

        var result = transition.transit(chat, Action.callback("topicconfirm" + ":" + "back", 1));

        assertThat(chat.getState()).isEqualTo(ChatState.AWAITING_EXERCISE_TOPIC);
        assertThat(chat.contextView()).doesNotContainKey(TOPIC_CANONICAL_NAME.getValue());
    }

    @Test
    void shouldBackToTopicSelectionOnUnknownConfirm() {
        var transition = new TopicConfirmCbAwaitingExerciseTopicConfirmTransition(support);
        var chat = chat(ChatState.AWAITING_EXERCISE_TOPIC_CONFIRM);
        chat.put(TOPIC_CANONICAL_NAME, "Past Simple");

        var result = transition.transit(chat, Action.callback("topicconfirm:whatever", 1));

        assertThat(chat.getState()).isEqualTo(ChatState.AWAITING_EXERCISE_TOPIC);
        assertThat(chat.contextView()).doesNotContainKey(TOPIC_CANONICAL_NAME.getValue());
    }

    @Test
    void shouldUseCatalogTopicOnCatalogConfirm() {
        var transition = new TopicCatalogCbAwaitingExerciseTopicConfirmTransition(support);
        var chat = chat(ChatState.AWAITING_EXERCISE_TOPIC_CONFIRM);
        chat.put(TOPIC_CANONICAL_NAME, "Past Simple");
        chat.put(TOPIC_MATCHED_SLUG, "past-simple");

        var result = transition.transit(chat, Action.callback("topiccatalog" + ":" + "past-simple", 1));

        assertThat(chat.getState()).isEqualTo(ChatState.AWAITING_EXERCISE_THEMATIC_TOPIC);
        assertThat(chat.get(EXERCISE_TOPIC, ExerciseTopic.class)).isEqualTo(new CatalogTopic("past-simple"));
    }

    @Test
    void shouldStayInCustomTopicAndSkipLlmWhenRateLimitExceeded() {
        var transition = new InputAwaitingCustomTopicTransition(validateCustomTopic, support, rejectingSupport());
        var chat = chat(ChatState.AWAITING_CUSTOM_TOPIC);

        var result = transition.transit(chat, new Action.Input("past simple"));

        assertThat(chat.getState()).isEqualTo(ChatState.AWAITING_CUSTOM_TOPIC);
        assertThat(result).isInstanceOf(ActionResult.TextWithInlineKeyboard.class);
        verify(validateCustomTopic, never()).validate(any());
    }

    @Test
    void shouldRejectEmptyInputBeforeRateLimit() {
        var rateLimitSupport = rejectingSupport();
        var transition = new InputAwaitingCustomTopicTransition(validateCustomTopic, support, rateLimitSupport);
        var chat = chat(ChatState.AWAITING_CUSTOM_TOPIC);

        var result = transition.transit(chat, new Action.Input("   "));

        assertThat(chat.getState()).isEqualTo(ChatState.AWAITING_CUSTOM_TOPIC);
        assertThat(result).isInstanceOf(ActionResult.TextWithInlineKeyboard.class);
        verify(rateLimitSupport, never()).allowed(any(), any(LlmRateGroup.class));
        verify(validateCustomTopic, never()).validate(any());
    }

    private static List<ActionResult.InlineButton> buttons(ActionResult result) {
        return ((ActionResult.TextWithInlineKeyboard) result).keyboard().stream()
                .flatMap(List::stream)
                .toList();
    }

    private static List<String> callbackData(ActionResult result) {
        return buttons(result).stream().map(ActionResult.InlineButton::callbackData).toList();
    }

    private static List<String> labels(ActionResult result) {
        return buttons(result).stream().map(ActionResult.InlineButton::text).toList();
    }

    private static LlmRateLimitSupport allowingSupport() {
        var support = mock(LlmRateLimitSupport.class);
        when(support.allowed(any(), any())).thenReturn(true);
        return support;
    }

    private static LlmRateLimitSupport rejectingSupport() {
        var support = mock(LlmRateLimitSupport.class);
        when(support.allowed(any(), any(LlmRateGroup.class))).thenReturn(false);
        return support;
    }

    private Chat chat(ChatState state) {
        var chat = Chat.ofDefaults(new ChatId(1L));
        chat.updateState(state);
        chat.put(SELECTED_STUDENT_ID, studentId.value().toString());
        return chat;
    }
}
