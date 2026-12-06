package com.hydroyura.eta.chatbot.application.statemachine.transition.awaitingpos;

import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.WORD_POS;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.WORD_TRANSLATIONS;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.WORD_VALUE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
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
import com.hydroyura.eta.dictionary.api.word.PartOfSpeech;
import com.hydroyura.eta.dictionary.api.word.WordTranslationCommand;
import com.hydroyura.eta.dictionary.api.word.WordTranslator;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class PosCbAwaitingPosTransitionTest {

    @Test
    void shouldShowTranslationVariants() {
        var wordTranslator = mock(WordTranslator.class);
        when(wordTranslator.translate(any())).thenReturn(List.of("яблоко", "фрукт", "яблочко"));
        var transition = new PosCbAwaitingPosTransition(wordTranslator, allowingSupport());

        var chat = Chat.ofDefaults(new ChatId(1L));
        chat.updateState(ChatState.AWAITING_POS);
        chat.put(WORD_VALUE, "apple");

        var result = transition.transit(chat, Action.callback("pos" + ":" + "noun", 42));

        assertThat(chat.getState()).isEqualTo(ChatState.AWAITING_TRANSLATION_CHOICE);
        assertThat(chat.get(WORD_POS, PartOfSpeech.class)).isEqualTo(PartOfSpeech.NOUN);
        assertThat(chat.getStringList(WORD_TRANSLATIONS)).hasSize(3);

        var edit = (ActionResult.EditMessageText) result;
        assertThat(edit.keyboard()).hasSize(5);
        assertThat(edit.keyboard().get(3).get(0).callbackData()).isEqualTo("translation:own");
    }

    @Test
    void shouldMoveToManualTranslationOnEmptyResult() {
        var wordTranslator = mock(WordTranslator.class);
        when(wordTranslator.translate(any())).thenReturn(List.of());
        var transition = new PosCbAwaitingPosTransition(wordTranslator, allowingSupport());

        var chat = Chat.ofDefaults(new ChatId(1L));
        chat.updateState(ChatState.AWAITING_POS);
        chat.put(WORD_VALUE, "apple");

        var result = transition.transit(chat, Action.callback("pos" + ":" + "verb", 42));

        assertThat(chat.getState()).isEqualTo(ChatState.AWAITING_MANUAL_TRANSLATION);
        assertThat(chat.get(WORD_POS, PartOfSpeech.class)).isEqualTo(PartOfSpeech.VERB);
        assertThat(chat.contextView()).doesNotContainKey(WORD_TRANSLATIONS.getValue());
        assertThat(result).isInstanceOf(ActionResult.EditMessageText.class);
    }

    @Test
    void shouldPassWordAndPosToTranslator() {
        var wordTranslator = mock(WordTranslator.class);
        when(wordTranslator.translate(any())).thenReturn(List.of("яблоко"));
        var transition = new PosCbAwaitingPosTransition(wordTranslator, allowingSupport());

        var chat = Chat.ofDefaults(new ChatId(1L));
        chat.put(WORD_VALUE, "apple");

        transition.transit(chat, Action.callback("pos" + ":" + "adjective", 42));

        var captor = ArgumentCaptor.forClass(WordTranslationCommand.class);
        verify(wordTranslator).translate(captor.capture());
        assertThat(captor.getValue().word()).isEqualTo("apple");
        assertThat(captor.getValue().partOfSpeech()).isEqualTo(PartOfSpeech.ADJECTIVE);
    }

    @Test
    void shouldStayInAwaitingPosAndKeepContextWhenRateLimitExceeded() {
        var wordTranslator = mock(WordTranslator.class);
        var transition = new PosCbAwaitingPosTransition(wordTranslator, rejectingSupport());

        var chat = Chat.ofDefaults(new ChatId(1L));
        chat.updateState(ChatState.AWAITING_POS);
        chat.put(WORD_VALUE, "apple");

        var result = transition.transit(chat, Action.callback("pos" + ":" + "noun", 42));

        assertThat(chat.getState()).isEqualTo(ChatState.AWAITING_POS);
        assertThat(chat.get(WORD_VALUE, String.class)).isEqualTo("apple");
        assertThat(chat.get(WORD_POS, PartOfSpeech.class)).isEqualTo(PartOfSpeech.NOUN);
        assertThat(result).isInstanceOf(ActionResult.EditMessageText.class);
        verify(wordTranslator, never()).translate(any());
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
