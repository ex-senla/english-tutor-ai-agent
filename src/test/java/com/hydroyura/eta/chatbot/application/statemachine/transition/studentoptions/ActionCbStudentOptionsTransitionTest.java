package com.hydroyura.eta.chatbot.application.statemachine.transition.studentoptions;

import com.hydroyura.eta.chatbot.application.config.properties.ChatbotPaginationProperties;
import com.hydroyura.eta.chatbot.application.statemachine.transition.ActingTeacherResolver;
import com.hydroyura.eta.chatbot.application.statemachine.transition.studentdictionary.StudentDictionarySupport;
import com.hydroyura.eta.chatbot.domain.action.Action;
import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.chat.Chat;
import com.hydroyura.eta.chatbot.domain.chat.ChatId;
import com.hydroyura.eta.chatbot.domain.chat.ChatState;
import com.hydroyura.eta.chatbot.view.Callbacks;
import com.hydroyura.eta.dictionary.api.dictionary.DictionaryId;
import com.hydroyura.eta.dictionary.api.dictionary.FindWords;
import com.hydroyura.eta.dictionary.api.word.PartOfSpeech;
import com.hydroyura.eta.dictionary.api.word.WordInfoId;
import com.hydroyura.eta.dictionary.api.word.WordProjection;
import com.hydroyura.eta.dictionary.api.word.WordStatus;
import com.hydroyura.eta.student.api.lesson.ActiveLessonAlreadyExistsException;
import com.hydroyura.eta.student.api.lesson.StartLesson;
import com.hydroyura.eta.student.api.lesson.StartLessonCommand;
import com.hydroyura.eta.student.api.student.StudentId;
import com.hydroyura.eta.student.api.student.StudentQuery;
import com.hydroyura.eta.teacher.api.teacher.FindTeacher;
import com.hydroyura.eta.teacher.api.teacher.TeacherDirectory;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.DICTIONARY_PAGE;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.SELECTED_STUDENT_ID;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.SELECTED_STUDENT_NAME;
import static com.hydroyura.eta.chatbot.view.Messages.LESSON_ALREADY_ACTIVE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ActionCbStudentOptionsTransitionTest {

    @Test
    void shouldOpenDictionary() {
        var startLesson = mock(StartLesson.class);
        var findTeacher = mock(FindTeacher.class);
        var studentQuery = mock(StudentQuery.class);
        var findWords = mock(FindWords.class);

        var studentId = StudentId.generate();
        var dictionaryId = DictionaryId.generate();
        when(studentQuery.getDictionaryId(studentId)).thenReturn(Optional.of(dictionaryId));
        when(findWords.findByDictionaryId(dictionaryId)).thenReturn(Set.of(
                new WordProjection(WordInfoId.generate(), "apple", Set.of("яблоко"), PartOfSpeech.NOUN,
                        WordStatus.NEW)));

        var studentDictionarySupport = new StudentDictionarySupport(studentQuery, findWords,
                new ChatbotPaginationProperties());
        var transition = new ActionCbStudentOptionsTransition(startLesson, resolver(findTeacher), studentQuery,
                studentDictionarySupport);

        var chat = Chat.ofDefaults(new ChatId(1L));
        chat.updateState(ChatState.STUDENT_OPTIONS);
        chat.put(SELECTED_STUDENT_ID, studentId.value().toString());
        chat.put(SELECTED_STUDENT_NAME, "Anna");

        var result = transition.transit(chat, Action.callback(Callbacks.ACTION + ":" + Callbacks.DICTIONARY, 1));

        assertThat(chat.getState()).isEqualTo(ChatState.STUDENT_DICTIONARY);
        assertThat(chat.get(DICTIONARY_PAGE, Integer.class)).isEqualTo(0);
        assertThat(result).isInstanceOf(ActionResult.EditMessageText.class);
    }

    @Test
    void shouldShowLessonAlreadyActiveAndKeepState() {
        var startLesson = mock(StartLesson.class);
        var studentId = StudentId.generate();
        when(startLesson.execute(new StartLessonCommand(studentId, "Урок Anna")))
                .thenThrow(new ActiveLessonAlreadyExistsException(studentId.value().toString()));

        var transition = new ActionCbStudentOptionsTransition(startLesson, resolver(mock(FindTeacher.class)),
                mock(StudentQuery.class), mock(StudentDictionarySupport.class));

        var chat = Chat.ofDefaults(new ChatId(1L));
        chat.updateState(ChatState.STUDENT_OPTIONS);
        chat.put(SELECTED_STUDENT_ID, studentId.value().toString());
        chat.put(SELECTED_STUDENT_NAME, "Anna");

        var result = transition.transit(chat, Action.callback(Callbacks.ACTION + ":" + Callbacks.START_LESSON, 1));

        assertThat(chat.getState()).isEqualTo(ChatState.STUDENT_OPTIONS);
        assertThat(result).isInstanceOf(ActionResult.TextResponse.class);
        assertThat(((ActionResult.TextResponse) result).text()).isEqualTo(LESSON_ALREADY_ACTIVE);
        verify(startLesson).execute(new StartLessonCommand(studentId, "Урок Anna"));
    }

    private ActingTeacherResolver resolver(FindTeacher findTeacher) {
        return new ActingTeacherResolver(findTeacher, mock(TeacherDirectory.class));
    }
}
