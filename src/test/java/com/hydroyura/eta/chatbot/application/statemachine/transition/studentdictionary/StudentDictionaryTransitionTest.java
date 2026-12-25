package com.hydroyura.eta.chatbot.application.statemachine.transition.studentdictionary;

import java.util.List;
import com.hydroyura.eta.chatbot.application.config.properties.ChatbotPaginationProperties;
import com.hydroyura.eta.chatbot.application.statemachine.transition.StudentOptionsSupport;
import com.hydroyura.eta.chatbot.application.statemachine.transition.StudentOptionsTestFixture;
import com.hydroyura.eta.chatbot.domain.action.Action;
import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.chat.Chat;
import com.hydroyura.eta.chatbot.domain.chat.ChatId;
import com.hydroyura.eta.chatbot.domain.chat.ChatState;
import com.hydroyura.eta.chatbot.view.Buttons;
import com.hydroyura.eta.chatbot.view.Messages;
import com.hydroyura.eta.dictionary.api.dictionary.DictionaryId;
import com.hydroyura.eta.dictionary.api.dictionary.FindWords;
import com.hydroyura.eta.dictionary.api.dictionary.ResetWordLearning;
import com.hydroyura.eta.dictionary.api.word.PartOfSpeech;
import com.hydroyura.eta.dictionary.api.word.WordInfoId;
import com.hydroyura.eta.dictionary.api.word.WordProjection;
import com.hydroyura.eta.dictionary.api.word.WordStatus;
import com.hydroyura.eta.generator.api.document.GenerateDictionaryPdf;
import com.hydroyura.eta.generator.api.document.GenerateDictionaryPdfCommand;
import com.hydroyura.eta.generator.api.document.PdfDocument;
import com.hydroyura.eta.generator.api.document.PdfRenderException;
import com.hydroyura.eta.shared.api.DomainException;
import com.hydroyura.eta.student.api.lesson.LessonId;
import com.hydroyura.eta.student.api.student.CefrLevel;
import com.hydroyura.eta.student.api.student.StudentId;
import com.hydroyura.eta.student.api.student.StudentQuery;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.ACTIVE_LESSON_ID;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.DICTIONARY_PAGE;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.SELECTED_STUDENT_ID;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.SELECTED_STUDENT_NAME;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class StudentDictionaryTransitionTest {

    private StudentQuery studentQuery;

    private FindWords findWords;

    private ResetWordLearning resetWordLearning;

    private GenerateDictionaryPdf generateDictionaryPdf;

    private StudentDictionarySupport support;

    private StudentId studentId;

    private DictionaryId dictionaryId;

    @BeforeEach
    void setUp() {
        studentQuery = mock(StudentQuery.class);
        findWords = mock(FindWords.class);
        resetWordLearning = mock(ResetWordLearning.class);
        generateDictionaryPdf = mock(GenerateDictionaryPdf.class);
        support = new StudentDictionarySupport(studentQuery, findWords, new ChatbotPaginationProperties());

        studentId = StudentId.generate();
        dictionaryId = DictionaryId.generate();
        when(studentQuery.getDictionaryId(studentId)).thenReturn(Optional.of(dictionaryId));
    }

    @Test
    void shouldNavigatePages() {
        var words = IntStream.range(0, 20)
                .mapToObj(i -> new WordProjection(WordInfoId.generate(), "word" + i, List.of("перевод"),
                        PartOfSpeech.NOUN, WordStatus.NEW))
                .collect(Collectors.toSet());
        when(findWords.findByDictionaryId(dictionaryId)).thenReturn(words);

        var transition = new PageCbStudentDictionaryTransition(support);
        var chat = chat(ChatState.STUDENT_DICTIONARY);

        var next = transition.transit(chat, Action.callback("wdpg" + ":" + "next", 1));
        assertThat(chat.get(DICTIONARY_PAGE, Integer.class)).isEqualTo(1);
        assertThat(((ActionResult.EditMessageText) next).text()).startsWith("📚 Словарь:\nСтраница 2/3\n");

        var prev = transition.transit(chat, Action.callback("wdpg" + ":" + "prev", 1));
        assertThat(chat.get(DICTIONARY_PAGE, Integer.class)).isEqualTo(0);
        assertThat(((ActionResult.EditMessageText) prev).text()).startsWith("📚 Словарь:\nСтраница 1/3\n");

        var prevAgain = transition.transit(chat, Action.callback("wdpg" + ":" + "prev", 1));
        assertThat(chat.get(DICTIONARY_PAGE, Integer.class)).isEqualTo(0);
        assertThat(((ActionResult.EditMessageText) prevAgain).text()).startsWith("📚 Словарь:\nСтраница 1/3\n");
    }

    @Test
    void shouldResetWordAndReRender() {
        var wordId = WordInfoId.generate();
        when(findWords.findByDictionaryId(dictionaryId)).thenReturn(Set.of(
                new WordProjection(wordId, "big", List.of("большой"), PartOfSpeech.ADJECTIVE, WordStatus.LEARNED)));

        var transition = new ResetCbStudentDictionaryTransition(studentQuery, resetWordLearning, support);
        var chat = chat(ChatState.STUDENT_DICTIONARY);

        var result = transition.transit(chat, Action.callback("wdreset" + ":" + wordId.value().toString(), 1));

        verify(resetWordLearning).execute(dictionaryId, wordId);
        assertThat(result).isInstanceOf(ActionResult.EditMessageText.class);
        assertThat(chat.getState()).isEqualTo(ChatState.STUDENT_DICTIONARY);
    }

    @Test
    void shouldReRenderWithoutMutationWhenResetIsRejected() {
        var wordId = WordInfoId.generate();
        when(findWords.findByDictionaryId(dictionaryId)).thenReturn(Set.of(
                new WordProjection(wordId, "apple", List.of("яблоко"), PartOfSpeech.NOUN, WordStatus.NEW)));
        doThrow(new DomainException("reset rejected") {
        })
                .when(resetWordLearning).execute(dictionaryId, wordId);

        var transition = new ResetCbStudentDictionaryTransition(studentQuery, resetWordLearning, support);
        var chat = chat(ChatState.STUDENT_DICTIONARY);

        var result = transition.transit(chat, Action.callback("wdreset" + ":" + wordId.value().toString(), 1));

        assertThat(result).isInstanceOf(ActionResult.EditMessageText.class);
        assertThat(chat.getState()).isEqualTo(ChatState.STUDENT_DICTIONARY);
    }

    @Test
    void shouldGoBackToStudentOptions() {
        var transition = new BackCbStudentDictionaryTransition(optionsSupport(false));
        var chat = chat(ChatState.STUDENT_DICTIONARY);
        chat.put(DICTIONARY_PAGE, 3);

        var result = transition.transit(chat, Action.callback("wdback", 7));

        assertThat(chat.getState()).isEqualTo(ChatState.STUDENT_OPTIONS);
        assertThat(result).isInstanceOfSatisfying(ActionResult.EditMessageText.class, edit -> {
            assertThat(edit.messageId()).isEqualTo(7);
            assertThat(edit.text()).isEqualTo("🧑‍🎓 Ученик: Anna");
        });
        var labels = StudentOptionsTestFixture.keyboardOf(result).stream()
                .flatMap(List::stream)
                .map(ActionResult.InlineButton::text)
                .toList();
        assertThat(labels).contains(Buttons.DETAILS, Buttons.DICTIONARY, Buttons.EXERCISE)
                .doesNotContain("Изменить уровень", "Удалить ученика");
        assertThat(StudentOptionsTestFixture.lessonButtonCallbackData(result)).isEqualTo("action:startlesson");
        assertThat(chat.get(SELECTED_STUDENT_ID, String.class)).isEqualTo(studentId.value().toString());
        assertThat(chat.get(SELECTED_STUDENT_NAME, String.class)).isEqualTo("Anna");
        assertThat(chat.contextView()).containsOnlyKeys(SELECTED_STUDENT_ID.getValue(),
                SELECTED_STUDENT_NAME.getValue(), DICTIONARY_PAGE.getValue());
        verifyNoInteractions(findWords, resetWordLearning);
    }

    @Test
    void shouldRenderStartLessonLabelOnBackWithoutActiveLesson() {
        var transition = new BackCbStudentDictionaryTransition(optionsSupport(false));
        var chat = chat(ChatState.STUDENT_DICTIONARY);

        var result = transition.transit(chat, Action.callback("wdback", 1));

        assertThat(StudentOptionsTestFixture.lessonButtonLabel(result)).isEqualTo(Buttons.START_LESSON);
    }

    @Test
    void shouldRenderContinueLessonLabelOnBackWithActiveLesson() {
        var transition = new BackCbStudentDictionaryTransition(optionsSupport(true));
        var chat = chat(ChatState.STUDENT_DICTIONARY);
        chat.put(ACTIVE_LESSON_ID, "lesson");

        var result = transition.transit(chat, Action.callback("wdback", 1));

        assertThat(chat.getState()).isEqualTo(ChatState.STUDENT_OPTIONS);
        assertThat(StudentOptionsTestFixture.lessonButtonLabel(result)).isEqualTo(Buttons.CONTINUE_LESSON);
        assertThat(StudentOptionsTestFixture.lessonButtonCallbackData(result)).isEqualTo("action:startlesson");
        assertThat(chat.get(ACTIVE_LESSON_ID, String.class)).isEqualTo("lesson");
    }

    @Test
    void shouldRenderUnknownNameOnBackWithoutSelectedStudentName() {
        var transition = new BackCbStudentDictionaryTransition(optionsSupport(false));
        var chat = Chat.ofDefaults(new ChatId(1L));
        chat.updateState(ChatState.STUDENT_DICTIONARY);

        var result = transition.transit(chat, Action.callback("wdback", 1));

        assertThat(chat.getState()).isEqualTo(ChatState.STUDENT_OPTIONS);
        assertThat(result).isInstanceOfSatisfying(ActionResult.EditMessageText.class,
                edit -> assertThat(edit.text()).isEqualTo("🧑‍🎓 Ученик: ?"));
    }

    private StudentOptionsSupport optionsSupport(boolean activeLesson) {
        var builder = StudentOptionsTestFixture.chat(1L).student(studentId, "Anna");
        if (activeLesson) {
            builder.activeLesson(studentId, LessonId.generate());
        }
        return builder.build();
    }

    @Test
    void shouldSendDictionaryPdfWithoutMutatingChat() {
        when(studentQuery.getCefrLevel(studentId)).thenReturn(Optional.of(CefrLevel.B1));
        when(findWords.findByDictionaryId(dictionaryId)).thenReturn(Set.of(
                word("apple", "яблоко"), word("run", "бегать")));
        when(generateDictionaryPdf.execute(any()))
                .thenReturn(new PdfDocument("dictionary_anna_b1_x.pdf", new byte[]{1,
                        2,
                        3}));

        var transition = new ExportCbStudentDictionaryTransition(studentQuery, findWords, generateDictionaryPdf);
        var chat = chat(ChatState.STUDENT_DICTIONARY);

        var result = transition.transit(chat, Action.callback("wdpdf", 1));

        assertThat(result).isInstanceOf(ActionResult.SendDocument.class);
        var document = (ActionResult.SendDocument) result;
        assertThat(document.fileName()).startsWith("dictionary_");
        assertThat(document.content()).isNotEmpty();
        assertThat(document.caption()).isEqualTo("📚 Словарь: Anna");
        assertThat(chat.getState()).isEqualTo(ChatState.STUDENT_DICTIONARY);
        assertThat(chat.get(SELECTED_STUDENT_ID, String.class)).isEqualTo(studentId.value().toString());
        assertThat(chat.get(SELECTED_STUDENT_NAME, String.class)).isEqualTo("Anna");

        var captor = ArgumentCaptor.forClass(GenerateDictionaryPdfCommand.class);
        verify(generateDictionaryPdf).execute(captor.capture());
        assertThat(captor.getValue().studentName()).isEqualTo("Anna");
        assertThat(captor.getValue().cefrLevel()).isEqualTo("B1");
        assertThat(captor.getValue().words()).hasSize(2);
    }

    @Test
    void shouldShowErrorAndNotSendDocumentWhenRenderingFails() {
        when(findWords.findByDictionaryId(dictionaryId)).thenReturn(Set.of(word("apple", "яблоко")));
        when(generateDictionaryPdf.execute(any())).thenThrow(new PdfRenderException("boom"));

        var transition = new ExportCbStudentDictionaryTransition(studentQuery, findWords, generateDictionaryPdf);
        var chat = chat(ChatState.STUDENT_DICTIONARY);

        var result = transition.transit(chat, Action.callback("wdpdf", 1));

        assertThat(result).isInstanceOf(ActionResult.TextResponse.class);
        assertThat(((ActionResult.TextResponse) result).text()).isEqualTo(Messages.DICTIONARY_PDF_ERROR);
        assertThat(chat.getState()).isEqualTo(ChatState.STUDENT_DICTIONARY);
    }

    @Test
    void shouldExportEmptyDictionaryAsDocumentWithoutSpecialCase() {
        when(studentQuery.getCefrLevel(studentId)).thenReturn(Optional.empty());
        when(findWords.findByDictionaryId(dictionaryId)).thenReturn(Set.of());
        when(generateDictionaryPdf.execute(any()))
                .thenReturn(new PdfDocument("dictionary___x.pdf", new byte[]{1}));

        var transition = new ExportCbStudentDictionaryTransition(studentQuery, findWords, generateDictionaryPdf);
        var chat = chat(ChatState.STUDENT_DICTIONARY);

        var result = transition.transit(chat, Action.callback("wdpdf", 1));

        assertThat(result).isInstanceOf(ActionResult.SendDocument.class);
        var captor = ArgumentCaptor.forClass(GenerateDictionaryPdfCommand.class);
        verify(generateDictionaryPdf).execute(captor.capture());
        assertThat(captor.getValue().words()).isEmpty();
        assertThat(captor.getValue().cefrLevel()).isEmpty();
    }

    @Test
    void shouldNotSwallowNonRenderDomainException() {
        when(findWords.findByDictionaryId(dictionaryId)).thenReturn(Set.of(word("apple", "яблоко")));
        when(generateDictionaryPdf.execute(any())).thenThrow(new DomainException("other") {
        });

        var transition = new ExportCbStudentDictionaryTransition(studentQuery, findWords, generateDictionaryPdf);
        var chat = chat(ChatState.STUDENT_DICTIONARY);

        assertThatThrownBy(() -> transition.transit(chat, Action.callback("wdpdf", 1)))
                .isInstanceOf(DomainException.class);
    }

    private static WordProjection word(String value, String translation) {
        return new WordProjection(WordInfoId.generate(), value, List.of(translation), PartOfSpeech.NOUN,
                WordStatus.NEW);
    }

    private Chat chat(ChatState state) {
        var chat = Chat.ofDefaults(new ChatId(1L));
        chat.updateState(state);
        chat.put(SELECTED_STUDENT_ID, studentId.value().toString());
        chat.put(SELECTED_STUDENT_NAME, "Anna");
        return chat;
    }
}
