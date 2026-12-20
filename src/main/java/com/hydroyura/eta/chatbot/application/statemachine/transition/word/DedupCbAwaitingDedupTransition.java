package com.hydroyura.eta.chatbot.application.statemachine.transition.word;

import com.hydroyura.eta.chatbot.application.statemachine.transition.StudentSupport;
import com.hydroyura.eta.chatbot.application.statemachine.transition.Transition;
import com.hydroyura.eta.chatbot.domain.action.Action;
import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.chat.Chat;
import com.hydroyura.eta.chatbot.domain.chat.ChatState;
import com.hydroyura.eta.chatbot.view.Callbacks;
import com.hydroyura.eta.chatbot.view.lesson.LessonView;
import com.hydroyura.eta.dictionary.api.dictionary.UpdateWordCommand;
import com.hydroyura.eta.dictionary.api.dictionary.UpdateWordInDictionary;
import com.hydroyura.eta.dictionary.api.word.PartOfSpeech;
import com.hydroyura.eta.student.api.student.StudentQuery;
import java.util.List;
import lombok.RequiredArgsConstructor;

import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.WORD_POS;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.WORD_TRANSLATIONS;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.WORD_VALUE;
import static com.hydroyura.eta.chatbot.view.Messages.LESSON_INSTRUCTION;
import static com.hydroyura.eta.chatbot.view.Messages.WORD_UPDATED;

/**
 * Обработка дубликата слова ({@code dedup:update} / {@code dedup:skip}): обновляет переводы
 * существующего слова либо пропускает, возвращая чат в {@code IN_LESSON}.
 */
@RequiredArgsConstructor
public class DedupCbAwaitingDedupTransition implements Transition<Action.Callback> {

    private final StudentQuery studentQuery;

    private final UpdateWordInDictionary updateWordInDictionary;

    @Override
    public ActionResult transit(Chat chat, Action.Callback callback) {
        if (Callbacks.DEDUP_SKIP.equals(callback.payload())) {
            chat.updateState(ChatState.IN_LESSON);
            return LessonView.lessonKeyboard(LESSON_INSTRUCTION);
        }

        var word = chat.get(WORD_VALUE, String.class);
        var pos = chat.get(WORD_POS, PartOfSpeech.class);
        var translations = chat.getStringList(WORD_TRANSLATIONS);
        var selected = translations == null ? List.<String>of() : List.copyOf(translations);

        var studentId = StudentSupport.selectedStudentId(chat);
        var dictionaryId = studentQuery.getDictionaryId(studentId)
                .orElseThrow(() -> new IllegalStateException("No dictionary for student " + studentId));

        updateWordInDictionary.execute(new UpdateWordCommand(dictionaryId, word, selected, pos));

        chat.updateState(ChatState.IN_LESSON);
        return LessonView.lessonKeyboard(WORD_UPDATED.formatted(word, String.join(", ", selected)));
    }
}
