package com.hydroyura.eta.chatbot.application.statemachine.transition.inlesson;

import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.WORD_POS;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.WORD_TRANSLATIONS;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.WORD_VALUE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.hydroyura.eta.chatbot.application.ratelimit.LlmRateGroup;
import com.hydroyura.eta.chatbot.application.statemachine.transition.LlmRateLimitSupport;
import com.hydroyura.eta.chatbot.domain.action.Action;
import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.chat.Chat;
import com.hydroyura.eta.chatbot.domain.chat.ChatId;
import com.hydroyura.eta.chatbot.domain.chat.ChatState;
import com.hydroyura.eta.dictionary.api.dictionary.CheckWord;
import com.hydroyura.eta.dictionary.api.word.PartOfSpeech;
import com.hydroyura.eta.dictionary.api.word.WordPosTranslations;
import com.hydroyura.eta.dictionary.api.word.WordTranslator;
import java.util.List;
import org.junit.jupiter.api.Test;

class InputInLessonTransitionTest {

    @Test
    void shouldMoveToConfirmationOnOneShotSuccess() {
        var checkWord = mock(CheckWord.class);
        var wordTranslator = mock(WordTranslator.class);
        when(checkWord.isValid(any())).thenReturn(true);
        when(wordTranslator.suggestPosAndTranslations(anyString())).thenReturn(
                new WordPosTranslations(PartOfSpeech.NOUN, List.of("яблоко", "фрукт")));
        var transition = new InputInLessonTransition(checkWord, wordTranslator, allowingSupport());

        var chat = Chat.ofDefaults(new ChatId(1L));
        chat.updateState(ChatState.IN_LESSON);

        var result = transition.transit(chat, new Action.Input("apple"));

        assertThat(chat.getState()).isEqualTo(ChatState.AWAITING_TRANSLATION_CHOICE);
        assertThat(chat.get(WORD_VALUE, String.class)).isEqualTo("apple");
        assertThat(chat.get(WORD_POS, PartOfSpeech.class)).isEqualTo(PartOfSpeech.NOUN);
        assertThat(chat.getStringList(WORD_TRANSLATIONS)).hasSize(2);
        assertThat(result).isInstanceOf(ActionResult.TextWithInlineKeyboard.class);
    }

    @Test
    void shouldNormalizeValueBeforeOneShotAndStorage() {
        var checkWord = mock(CheckWord.class);
        var wordTranslator = mock(WordTranslator.class);
        when(checkWord.isValid(any())).thenReturn(true);
        when(wordTranslator.suggestPosAndTranslations(anyString())).thenReturn(
                new WordPosTranslations(PartOfSpeech.EXPRESSION, List.of("ждать с нетерпением")));
        var transition = new InputInLessonTransition(checkWord, wordTranslator, allowingSupport());

        var chat = Chat.ofDefaults(new ChatId(1L));
        chat.updateState(ChatState.IN_LESSON);

        transition.transit(chat, new Action.Input("  look   forward   to  "));

        assertThat(chat.get(WORD_VALUE, String.class)).isEqualTo("look forward to");
    }

    @Test
    void shouldFallbackToPosMenuOnOneShotFailure() {
        var checkWord = mock(CheckWord.class);
        var wordTranslator = mock(WordTranslator.class);
        when(checkWord.isValid(any())).thenReturn(true);
        when(wordTranslator.suggestPosAndTranslations(anyString())).thenReturn(
                new WordPosTranslations(null, List.of()));
        var transition = new InputInLessonTransition(checkWord, wordTranslator, allowingSupport());

        var chat = Chat.ofDefaults(new ChatId(1L));
        chat.updateState(ChatState.IN_LESSON);

        var result = transition.transit(chat, new Action.Input("apple"));

        assertThat(chat.getState()).isEqualTo(ChatState.AWAITING_POS);
        assertThat(chat.get(WORD_VALUE, String.class)).isEqualTo("apple");
        assertThat(result).isInstanceOf(ActionResult.TextWithInlineKeyboard.class);
    }

    @Test
    void shouldStayInLessonOnInvalidWord() {
        var checkWord = mock(CheckWord.class);
        var wordTranslator = mock(WordTranslator.class);
        when(checkWord.isValid(any())).thenReturn(false);
        var transition = new InputInLessonTransition(checkWord, wordTranslator, allowingSupport());

        var chat = Chat.ofDefaults(new ChatId(1L));
        chat.updateState(ChatState.IN_LESSON);

        var result = transition.transit(chat, new Action.Input("123!!"));

        assertThat(chat.getState()).isEqualTo(ChatState.IN_LESSON);
        assertThat(chat.contextView()).doesNotContainKey(WORD_VALUE.getValue());
        assertThat(result).isInstanceOf(ActionResult.TextResponse.class);
    }

    @Test
    void shouldStayInLessonAndSkipLlmWhenRateLimitExceeded() {
        var checkWord = mock(CheckWord.class);
        var wordTranslator = mock(WordTranslator.class);
        when(checkWord.isValid(any())).thenReturn(true);
        var transition = new InputInLessonTransition(checkWord, wordTranslator, rejectingSupport());

        var chat = Chat.ofDefaults(new ChatId(1L));
        chat.updateState(ChatState.IN_LESSON);

        var result = transition.transit(chat, new Action.Input("apple"));

        assertThat(chat.getState()).isEqualTo(ChatState.IN_LESSON);
        assertThat(chat.contextView()).doesNotContainKey(WORD_VALUE.getValue());
        assertThat(result).isInstanceOf(ActionResult.TextWithReplyKeyboard.class);
        verify(wordTranslator, never()).suggestPosAndTranslations(anyString());
    }

    private static LlmRateLimitSupport allowingSupport() {
        var support = mock(LlmRateLimitSupport.class);
        when(support.allowed(any(), any(), any())).thenReturn(true);
        return support;
    }

    private static LlmRateLimitSupport rejectingSupport() {
        var support = mock(LlmRateLimitSupport.class);
        when(support.allowed(any(), any(), any(LlmRateGroup.class))).thenReturn(false);
        return support;
    }
}
