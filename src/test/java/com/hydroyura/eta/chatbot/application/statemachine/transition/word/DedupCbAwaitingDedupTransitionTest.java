package com.hydroyura.eta.chatbot.application.statemachine.transition.word;

import com.hydroyura.eta.chatbot.domain.action.Action;
import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.chat.Chat;
import com.hydroyura.eta.chatbot.domain.chat.ChatId;
import com.hydroyura.eta.chatbot.domain.chat.ChatState;
import com.hydroyura.eta.dictionary.api.dictionary.DictionaryId;
import com.hydroyura.eta.dictionary.api.dictionary.UpdateWordCommand;
import com.hydroyura.eta.dictionary.api.dictionary.UpdateWordInDictionary;
import com.hydroyura.eta.dictionary.api.word.PartOfSpeech;
import com.hydroyura.eta.student.api.student.StudentId;
import com.hydroyura.eta.student.api.student.StudentQuery;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.SELECTED_STUDENT_ID;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.WORD_POS;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.WORD_TRANSLATIONS;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.WORD_VALUE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class DedupCbAwaitingDedupTransitionTest {

    private final StudentId studentId = StudentId.generate();

    private final DictionaryId dictionaryId = DictionaryId.generate();

    private Chat chat() {
        var chat = Chat.ofDefaults(new ChatId(1L));
        chat.put(SELECTED_STUDENT_ID, studentId.value().toString());
        chat.put(WORD_VALUE, "apple");
        chat.put(WORD_POS, PartOfSpeech.NOUN);
        chat.putStringList(WORD_TRANSLATIONS, List.of("яблоко"));
        chat.updateState(ChatState.AWAITING_DEDUP);
        return chat;
    }

    @Test
    void updateShouldUpdateWordAndReturnToLesson() {
        var studentQuery = mock(StudentQuery.class);
        var updateWord = mock(UpdateWordInDictionary.class);
        when(studentQuery.getDictionaryId(studentId)).thenReturn(Optional.of(dictionaryId));

        var result = new DedupCbAwaitingDedupTransition(studentQuery, updateWord)
                .transit(chat(), Action.callback("dedup:update", 1));

        var captor = ArgumentCaptor.forClass(UpdateWordCommand.class);
        verify(updateWord).execute(captor.capture());
        assertThat(captor.getValue().dictionaryId()).isEqualTo(dictionaryId);
        assertThat(captor.getValue().value()).isEqualTo("apple");
        assertThat(captor.getValue().partOfSpeech()).isEqualTo(PartOfSpeech.NOUN);
        assertThat(captor.getValue().translations()).containsExactly("яблоко");
        assertThat(((ActionResult.TextWithReplyKeyboard) result).text()).contains("обновлены");
    }

    @Test
    void updateShouldPreserveTranslationOrderAndShowItInMessage() {
        var studentQuery = mock(StudentQuery.class);
        var updateWord = mock(UpdateWordInDictionary.class);
        when(studentQuery.getDictionaryId(studentId)).thenReturn(Optional.of(dictionaryId));
        var chat = chat();
        chat.putStringList(WORD_TRANSLATIONS, List.of("здание", "дом"));

        var result = new DedupCbAwaitingDedupTransition(studentQuery, updateWord)
                .transit(chat, Action.callback("dedup:update", 1));

        var captor = ArgumentCaptor.forClass(UpdateWordCommand.class);
        verify(updateWord).execute(captor.capture());
        assertThat(captor.getValue().translations()).containsExactly("здание", "дом");
        assertThat(((ActionResult.TextWithReplyKeyboard) result).text()).contains("здание, дом");
        assertThat(chat.getState()).isEqualTo(ChatState.IN_LESSON);
    }

    @Test
    void updateWithMissingTranslationsKeyShouldUseEmptyList() {
        var studentQuery = mock(StudentQuery.class);
        var updateWord = mock(UpdateWordInDictionary.class);
        when(studentQuery.getDictionaryId(studentId)).thenReturn(Optional.of(dictionaryId));
        var chat = chat();
        chat.remove(WORD_TRANSLATIONS);

        new DedupCbAwaitingDedupTransition(studentQuery, updateWord)
                .transit(chat, Action.callback("dedup:update", 1));

        var captor = ArgumentCaptor.forClass(UpdateWordCommand.class);
        verify(updateWord).execute(captor.capture());
        assertThat(captor.getValue().translations()).isEmpty();
    }

    @Test
    void skipShouldNotChangeStoredTranslationOrder() {
        var studentQuery = mock(StudentQuery.class);
        var updateWord = mock(UpdateWordInDictionary.class);
        var chat = chat();
        chat.putStringList(WORD_TRANSLATIONS, List.of("дом", "здание"));

        new DedupCbAwaitingDedupTransition(studentQuery, updateWord)
                .transit(chat, Action.callback("dedup:skip", 1));

        assertThat(chat.getStringList(WORD_TRANSLATIONS)).containsExactly("дом", "здание");
    }

    @Test
    void skipShouldReturnToLessonWithoutUpdate() {
        var studentQuery = mock(StudentQuery.class);
        var updateWord = mock(UpdateWordInDictionary.class);

        var chat = chat();
        var result = new DedupCbAwaitingDedupTransition(studentQuery, updateWord)
                .transit(chat, Action.callback("dedup:skip", 1));

        assertThat(chat.getState()).isEqualTo(ChatState.IN_LESSON);
        assertThat(result).isInstanceOf(ActionResult.TextWithReplyKeyboard.class);
        verify(updateWord, org.mockito.Mockito.never()).execute(org.mockito.ArgumentMatchers.any());
    }
}
