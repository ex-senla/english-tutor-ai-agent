package com.hydroyura.eta.chatbot.application.statemachine.transition.studentprogress;

import com.hydroyura.eta.chatbot.application.config.properties.ChatbotPaginationProperties;
import com.hydroyura.eta.chatbot.application.progress.ProgressPeriods;
import com.hydroyura.eta.chatbot.domain.action.Action;
import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.chat.Chat;
import com.hydroyura.eta.chatbot.domain.chat.ChatId;
import com.hydroyura.eta.chatbot.domain.chat.ChatState;
import com.hydroyura.eta.chatbot.domain.chat.ProgressPeriod;
import com.hydroyura.eta.chatbot.view.Buttons;
import com.hydroyura.eta.chatbot.view.Messages;
import com.hydroyura.eta.chatbot.view.students.StudentProgressView;
import com.hydroyura.eta.dictionary.api.dictionary.DictionaryStats;
import com.hydroyura.eta.dictionary.api.word.PartOfSpeech;
import com.hydroyura.eta.generator.api.document.GenerateProgressPdf;
import com.hydroyura.eta.generator.api.document.GenerateProgressPdfCommand;
import com.hydroyura.eta.generator.api.document.PdfDocument;
import com.hydroyura.eta.generator.api.document.PdfRenderException;
import com.hydroyura.eta.student.api.lesson.LessonId;
import com.hydroyura.eta.student.api.student.CefrLevel;
import com.hydroyura.eta.student.api.student.FindStudentProgress;
import com.hydroyura.eta.student.api.student.FindStudentProgressQuery;
import com.hydroyura.eta.student.api.student.LessonProgressDetails;
import com.hydroyura.eta.student.api.student.ProgressDynamics;
import com.hydroyura.eta.student.api.student.ProgressLessonSummary;
import com.hydroyura.eta.student.api.student.ProgressWord;
import com.hydroyura.eta.student.api.student.StudentDetails;
import com.hydroyura.eta.student.api.student.StudentProgressReport;
import com.hydroyura.eta.student.api.student.StudentQuery;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.IntStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.PROGRESS_PAGE;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.PROGRESS_PERIOD;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.SELECTED_STUDENT_ID;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.SELECTED_STUDENT_NAME;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class StudentProgressTransitionsTest {

    private static final Instant NOW = Instant.parse("2026-12-21T15:00:00Z");

    private static final Instant FROM_7D = Instant.parse("2026-12-15T00:00:00Z");

    private static final Instant FROM_30D = Instant.parse("2026-11-22T00:00:00Z");

    private static final UUID STUDENT_UUID = UUID.fromString("00000000-0000-0000-0000-000000000301");

    private FindStudentProgress findStudentProgress;

    private GenerateProgressPdf generateProgressPdf;

    private StudentQuery studentQuery;

    private StudentProgressSupport support;

    @BeforeEach
    void setUp() {
        findStudentProgress = mock(FindStudentProgress.class);
        generateProgressPdf = mock(GenerateProgressPdf.class);
        studentQuery = mock(StudentQuery.class);
        var progressPeriods = new ProgressPeriods(Clock.fixed(NOW, ZoneOffset.UTC), ZoneOffset.UTC);
        support = new StudentProgressSupport(findStudentProgress, new ChatbotPaginationProperties(),
                progressPeriods);
    }

    @Test
    void progressFromDetailsShouldUseDefaultThirtyDaysPresetAndZeroPage() {
        when(findStudentProgress.findReport(any())).thenReturn(Optional.of(
                report(Optional.of(FROM_30D), NOW, List.of(), List.of())));
        var chat = chat(ChatState.STUDENT_DETAILS, null, 0);

        var result = new ProgressCbStudentDetailsTransition(support).transit(chat,
                Action.callback("progress", 42));

        assertThat(chat.getState()).isEqualTo(ChatState.STUDENT_PROGRESS);
        assertThat(chat.get(PROGRESS_PERIOD, ProgressPeriod.class)).isEqualTo(ProgressPeriod.THIRTY_DAYS);
        assertThat(chat.get(PROGRESS_PAGE, Integer.class)).isZero();
        assertThat(chat.get(SELECTED_STUDENT_ID, String.class)).isEqualTo(STUDENT_UUID.toString());
        var captor = ArgumentCaptor.forClass(FindStudentProgressQuery.class);
        verify(findStudentProgress).findReport(captor.capture());
        assertThat(captor.getValue().studentId().value()).isEqualTo(STUDENT_UUID);
        assertThat(captor.getValue().from()).contains(FROM_30D);
        assertThat(captor.getValue().to()).isEqualTo(NOW);
        assertThat(result).isInstanceOfSatisfying(ActionResult.EditMessageText.class, edit -> {
            assertThat(edit.messageId()).isEqualTo(42);
            assertThat(edit.text()).contains(StudentProgressView.periodRange(Optional.of(FROM_30D), NOW));
            assertThat(labels(edit)).contains(Buttons.SELECTED_MARK + Buttons.PROGRESS_PERIOD_30_DAYS);
        });
    }

    @Test
    void progressFromDetailsShouldFailWithoutMutatingChatForMissingStudent() {
        when(findStudentProgress.findReport(any())).thenReturn(Optional.empty());
        var chat = chat(ChatState.STUDENT_DETAILS, null, 0);
        var stateBefore = chat.getState();
        var contextBefore = chat.contextView();

        assertThatThrownBy(() -> new ProgressCbStudentDetailsTransition(support).transit(chat,
                Action.callback("progress", 42)))
                .isInstanceOf(IllegalStateException.class);
        assertThat(chat.getState()).isEqualTo(stateBefore);
        assertThat(chat.contextView()).isEqualTo(contextBefore);
    }

    @Test
    void periodChangeShouldResetPageAndKeepState() {
        when(findStudentProgress.findReport(any())).thenReturn(Optional.of(
                report(Optional.of(FROM_7D), NOW, lessons(2), List.of())));
        var chat = chat(ChatState.STUDENT_PROGRESS, ProgressPeriod.THIRTY_DAYS, 2);

        var result = new PeriodCbStudentProgressTransition(support).transit(chat,
                Action.callback("prperiod:7d", 42));

        assertThat(chat.getState()).isEqualTo(ChatState.STUDENT_PROGRESS);
        assertThat(chat.get(PROGRESS_PERIOD, ProgressPeriod.class)).isEqualTo(ProgressPeriod.SEVEN_DAYS);
        assertThat(chat.get(PROGRESS_PAGE, Integer.class)).isZero();
        assertThat(result).isInstanceOfSatisfying(ActionResult.EditMessageText.class, edit -> {
            assertThat(edit.messageId()).isEqualTo(42);
            assertThat(labels(edit)).contains(Buttons.SELECTED_MARK + Buttons.PROGRESS_PERIOD_7_DAYS);
        });
        var captor = ArgumentCaptor.forClass(FindStudentProgressQuery.class);
        verify(findStudentProgress).findReport(captor.capture());
        assertThat(captor.getValue().from()).contains(FROM_7D);
    }

    @Test
    void allTimePresetShouldHaveNoLowerBoundAndShowAllTimeRange() {
        when(findStudentProgress.findReport(any())).thenReturn(Optional.of(
                report(Optional.empty(), NOW, List.of(), List.of())));
        var chat = chat(ChatState.STUDENT_PROGRESS, ProgressPeriod.THIRTY_DAYS, 1);

        var result = new PeriodCbStudentProgressTransition(support).transit(chat,
                Action.callback("prperiod:all", 42));

        assertThat(chat.get(PROGRESS_PERIOD, ProgressPeriod.class)).isEqualTo(ProgressPeriod.ALL_TIME);
        assertThat(chat.get(PROGRESS_PAGE, Integer.class)).isZero();
        var edit = (ActionResult.EditMessageText) result;
        assertThat(edit.text()).contains(Messages.PROGRESS_RANGE_ALL_TIME);
        assertThat(labels(edit)).contains(Buttons.SELECTED_MARK + Buttons.PROGRESS_PERIOD_ALL_TIME);
    }

    @Test
    void unknownPeriodPayloadShouldReturnUseButtonsBelowWithoutMutatingChat() {
        var chat = chat(ChatState.STUDENT_PROGRESS, ProgressPeriod.THIRTY_DAYS, 2);
        var contextBefore = chat.contextView();
        var transition = new PeriodCbStudentProgressTransition(support);

        for (var raw : List.of("prperiod:bogus", "prperiod:")) {
            var result = transition.transit(chat, Action.callback(raw, 42));
            assertThat(result).isEqualTo(new ActionResult.TextResponse(Messages.USE_BUTTONS_BELOW));
            assertThat(chat.getState()).isEqualTo(ChatState.STUDENT_PROGRESS);
            assertThat(chat.contextView()).isEqualTo(contextBefore);
        }
        verifyNoInteractions(findStudentProgress);
    }

    @Test
    void pageNextShouldIncrementAndPagePrevAtZeroShouldStayZero() {
        when(findStudentProgress.findReport(any())).thenReturn(Optional.of(
                report(Optional.of(FROM_30D), NOW, lessons(9), List.of())));
        var chat = chat(ChatState.STUDENT_PROGRESS, ProgressPeriod.THIRTY_DAYS, 0);
        var transition = new PageCbStudentProgressTransition(support);

        var next = transition.transit(chat, Action.callback("prpg:next", 42));

        assertThat(chat.get(PROGRESS_PAGE, Integer.class)).isEqualTo(1);
        assertThat(chat.getState()).isEqualTo(ChatState.STUDENT_PROGRESS);
        var nextCallbackData = callbacks((ActionResult.EditMessageText) next);
        assertThat(((ActionResult.EditMessageText) next).text()).contains("Страница 2/2");
        assertThat(nextCallbackData).contains("prpg:prev").doesNotContain("prpg:next");

        var prevChat = chat(ChatState.STUDENT_PROGRESS, ProgressPeriod.THIRTY_DAYS, 0);
        var prev = transition.transit(prevChat, Action.callback("prpg:prev", 42));
        assertThat(prevChat.get(PROGRESS_PAGE, Integer.class)).isZero();
        assertThat(((ActionResult.EditMessageText) prev).text()).contains("Страница 1/2");
    }

    @Test
    void pageNextAtLastPageAndOutOfRangePageShouldClamp() {
        when(findStudentProgress.findReport(any())).thenReturn(Optional.of(
                report(Optional.of(FROM_30D), NOW, lessons(9), List.of())));
        var transition = new PageCbStudentProgressTransition(support);

        var lastPageChat = chat(ChatState.STUDENT_PROGRESS, ProgressPeriod.THIRTY_DAYS, 1);
        var clamped = transition.transit(lastPageChat, Action.callback("prpg:next", 42));
        assertThat(lastPageChat.get(PROGRESS_PAGE, Integer.class)).isEqualTo(1);
        assertThat(((ActionResult.EditMessageText) clamped).text()).contains("Страница 2/2");

        when(findStudentProgress.findReport(any())).thenReturn(Optional.of(
                report(Optional.of(FROM_30D), NOW, lessons(1), List.of())));
        var outOfRange = chat(ChatState.STUDENT_PROGRESS, ProgressPeriod.THIRTY_DAYS, 5);
        var rendered = support.render(outOfRange, 42);
        assertThat(outOfRange.get(PROGRESS_PAGE, Integer.class)).isZero();
        assertThat(((ActionResult.EditMessageText) rendered).text()).doesNotContain("Страница");
    }

    @Test
    void unknownPagePayloadShouldReturnUseButtonsBelowWithoutMutatingChat() {
        var chat = chat(ChatState.STUDENT_PROGRESS, ProgressPeriod.THIRTY_DAYS, 1);
        var contextBefore = chat.contextView();

        var result = new PageCbStudentProgressTransition(support).transit(chat,
                Action.callback("prpg:bogus", 42));

        assertThat(result).isEqualTo(new ActionResult.TextResponse(Messages.USE_BUTTONS_BELOW));
        assertThat(chat.contextView()).isEqualTo(contextBefore);
        verifyNoInteractions(findStudentProgress);
    }

    @Test
    void lessonCallbackShouldOpenDetailsAndKeepPeriodAndPage() {
        var lessonId = new LessonId(UUID.fromString("00000000-0000-0000-0000-000000000401"));
        when(findStudentProgress.findLesson(any(), any())).thenReturn(Optional.of(
                new LessonProgressDetails(lessonId, FROM_30D, FROM_30D.plusSeconds(1800), 30,
                        List.of(new ProgressWord("zebra", List.of("зебра"), PartOfSpeech.NOUN)))));
        var chat = chat(ChatState.STUDENT_PROGRESS, ProgressPeriod.SEVEN_DAYS, 1);

        var result = new LessonCbStudentProgressTransition(findStudentProgress).transit(chat,
                Action.callback("prlesson:" + lessonId.value(), 42));

        assertThat(chat.getState()).isEqualTo(ChatState.STUDENT_PROGRESS_LESSON);
        assertThat(chat.get(PROGRESS_PERIOD, ProgressPeriod.class)).isEqualTo(ProgressPeriod.SEVEN_DAYS);
        assertThat(chat.get(PROGRESS_PAGE, Integer.class)).isEqualTo(1);
        assertThat(result).isInstanceOfSatisfying(ActionResult.EditMessageText.class, edit -> {
            assertThat(edit.messageId()).isEqualTo(42);
            assertThat(edit.text()).contains("30 мин", "zebra: зебра (существительное)");
        });
    }

    @Test
    void unavailableOrMalformedLessonShouldReturnNotFoundWithoutStateChange() {
        when(findStudentProgress.findLesson(any(), any())).thenReturn(Optional.empty());
        var chat = chat(ChatState.STUDENT_PROGRESS, ProgressPeriod.THIRTY_DAYS, 0);
        var contextBefore = chat.contextView();
        var transition = new LessonCbStudentProgressTransition(findStudentProgress);

        for (var raw : List.of("prlesson:" + UUID.randomUUID(), "prlesson:not-a-uuid", "prlesson:")) {
            var result = transition.transit(chat, Action.callback(raw, 42));
            assertThat(result).isEqualTo(new ActionResult.TextResponse(Messages.PROGRESS_LESSON_NOT_FOUND));
            assertThat(chat.getState()).isEqualTo(ChatState.STUDENT_PROGRESS);
            assertThat(chat.contextView()).isEqualTo(contextBefore);
        }
    }

    @Test
    void backFromProgressShouldReturnToStudentDetailsAndClearProgressKeys() {
        var studentId = new com.hydroyura.eta.student.api.student.StudentId(STUDENT_UUID);
        when(studentQuery.findStudentDetails(studentId)).thenReturn(Optional.of(
                new StudentDetails("Анна", new DictionaryStats(1, 0, 0, 1), false, CefrLevel.B1)));
        var chat = chat(ChatState.STUDENT_PROGRESS, ProgressPeriod.THIRTY_DAYS, 2);

        var result = new BackCbStudentProgressTransition(studentQuery).transit(chat,
                Action.callback("prback", 42));

        assertThat(chat.getState()).isEqualTo(ChatState.STUDENT_DETAILS);
        assertThat(chat.contextView()).doesNotContainKeys(PROGRESS_PERIOD.getValue(), PROGRESS_PAGE.getValue());
        assertThat(chat.get(SELECTED_STUDENT_ID, String.class)).isEqualTo(STUDENT_UUID.toString());
        assertThat(chat.get(SELECTED_STUDENT_NAME, String.class)).isEqualTo("Анна");
        assertThat(result).isInstanceOfSatisfying(ActionResult.EditMessageText.class, edit -> {
            assertThat(edit.messageId()).isEqualTo(42);
            assertThat(edit.text()).contains("🧑‍🎓 Ученик: Анна");
            assertThat(edit.keyboard()).anySatisfy(row -> assertThat(row)
                    .anySatisfy(button -> assertThat(button.text()).isEqualTo(Buttons.PROGRESS)));
        });
    }

    @Test
    void backFromLessonDetailsShouldRenderProgressWithSamePeriodAndPage() {
        when(findStudentProgress.findReport(any())).thenReturn(Optional.of(
                report(Optional.of(FROM_7D), NOW, lessons(9), List.of())));
        var chat = chat(ChatState.STUDENT_PROGRESS_LESSON, ProgressPeriod.SEVEN_DAYS, 1);

        var result = new BackCbStudentProgressLessonTransition(support).transit(chat,
                Action.callback("prback", 42));

        assertThat(chat.getState()).isEqualTo(ChatState.STUDENT_PROGRESS);
        assertThat(chat.get(PROGRESS_PERIOD, ProgressPeriod.class)).isEqualTo(ProgressPeriod.SEVEN_DAYS);
        assertThat(chat.get(PROGRESS_PAGE, Integer.class)).isEqualTo(1);
        var edit = (ActionResult.EditMessageText) result;
        assertThat(edit.text()).contains("Страница 2/2").doesNotContain("Длительность");
        assertThat(labels(edit)).contains(Buttons.SELECTED_MARK + Buttons.PROGRESS_PERIOD_7_DAYS);
        var captor = ArgumentCaptor.forClass(FindStudentProgressQuery.class);
        verify(findStudentProgress).findReport(captor.capture());
        assertThat(captor.getValue().from()).contains(FROM_7D);
    }

    @Test
    void pdfShouldSendDocumentForContextPeriodRecalculatedAtClickTime() {
        when(findStudentProgress.findReport(any())).thenReturn(Optional.of(
                report(Optional.of(FROM_7D), NOW, List.of(lesson(1, 45)),
                        List.of(new ProgressWord("apple", List.of("яблоко"), PartOfSpeech.NOUN)))));
        when(generateProgressPdf.execute(any())).thenReturn(new PdfDocument(
                "progress_анна_7d_20261221-150000-000.pdf", "%PDF-1.4".getBytes(StandardCharsets.UTF_8)));
        var chat = chat(ChatState.STUDENT_PROGRESS, ProgressPeriod.SEVEN_DAYS, 0);
        var stateBefore = chat.getState();
        var contextBefore = chat.contextView();

        var result = new PdfCbStudentProgressTransition(findStudentProgress, generateProgressPdf,
                new ProgressPeriods(Clock.fixed(NOW, ZoneOffset.UTC), ZoneOffset.UTC))
                .transit(chat, Action.callback("prpdf", 42));

        assertThat(result).isInstanceOf(ActionResult.SendDocument.class);
        var document = (ActionResult.SendDocument) result;
        assertThat(document.fileName()).startsWith("progress_").contains("7d").endsWith(".pdf");
        assertThat(document.caption()).isEqualTo("📈 Прогресс: Анна");
        assertThat(chat.getState()).isEqualTo(stateBefore);
        assertThat(chat.contextView()).isEqualTo(contextBefore);

        var queryCaptor = ArgumentCaptor.forClass(FindStudentProgressQuery.class);
        verify(findStudentProgress).findReport(queryCaptor.capture());
        assertThat(queryCaptor.getValue().from()).contains(FROM_7D);
        assertThat(queryCaptor.getValue().to()).isEqualTo(NOW);

        var commandCaptor = ArgumentCaptor.forClass(GenerateProgressPdfCommand.class);
        verify(generateProgressPdf).execute(commandCaptor.capture());
        var command = commandCaptor.getValue();
        assertThat(command.periodToken()).isEqualTo("7d");
        assertThat(command.periodLabel()).isEqualTo(Buttons.PROGRESS_PERIOD_7_DAYS);
        assertThat(command.learnedWords()).hasSize(1);
        assertThat(command.lessons()).hasSize(1);
        assertThat(command.lessons().get(0).words()).hasSize(1);
        assertThat(command.periodRange()).isEqualTo(StudentProgressView.periodRange(Optional.of(FROM_7D), NOW));
    }

    @Test
    void pdfAllTimeShouldUseAllTokenAndHandleEmptyReport() {
        when(findStudentProgress.findReport(any())).thenReturn(Optional.of(
                report(Optional.empty(), NOW, List.of(), List.of())));
        when(generateProgressPdf.execute(any())).thenReturn(new PdfDocument(
                "progress_анна_all_20261221-150000-000.pdf", "%PDF-1.4".getBytes(StandardCharsets.UTF_8)));
        var chat = chat(ChatState.STUDENT_PROGRESS, ProgressPeriod.ALL_TIME, 0);

        var result = new PdfCbStudentProgressTransition(findStudentProgress, generateProgressPdf,
                new ProgressPeriods(Clock.fixed(NOW, ZoneOffset.UTC), ZoneOffset.UTC))
                .transit(chat, Action.callback("prpdf", 42));

        assertThat(result).isInstanceOf(ActionResult.SendDocument.class);
        var captor = ArgumentCaptor.forClass(GenerateProgressPdfCommand.class);
        verify(generateProgressPdf).execute(captor.capture());
        assertThat(captor.getValue().periodToken()).isEqualTo("all");
        assertThat(captor.getValue().learnedWords()).isEmpty();
        assertThat(captor.getValue().lessons()).isEmpty();
        assertThat(captor.getValue().periodRange()).isEqualTo(Messages.PROGRESS_RANGE_ALL_TIME);
    }

    @Test
    void pdfRenderFailureShouldReturnErrorWithoutStateChange() {
        when(findStudentProgress.findReport(any())).thenReturn(Optional.of(
                report(Optional.of(FROM_7D), NOW, List.of(), List.of())));
        when(generateProgressPdf.execute(any())).thenThrow(new PdfRenderException("boom"));
        var chat = chat(ChatState.STUDENT_PROGRESS, ProgressPeriod.SEVEN_DAYS, 0);
        var contextBefore = chat.contextView();

        var result = new PdfCbStudentProgressTransition(findStudentProgress, generateProgressPdf,
                new ProgressPeriods(Clock.fixed(NOW, ZoneOffset.UTC), ZoneOffset.UTC))
                .transit(chat, Action.callback("prpdf", 42));

        assertThat(result).isEqualTo(new ActionResult.TextResponse(Messages.PROGRESS_PDF_ERROR));
        assertThat(chat.getState()).isEqualTo(ChatState.STUDENT_PROGRESS);
        assertThat(chat.contextView()).isEqualTo(contextBefore);
    }

    @Test
    void pdfForMissingStudentShouldThrowWithoutDocumentOrStateChange() {
        when(findStudentProgress.findReport(any())).thenReturn(Optional.empty());
        var chat = chat(ChatState.STUDENT_PROGRESS, ProgressPeriod.SEVEN_DAYS, 0);
        var contextBefore = chat.contextView();

        assertThatThrownBy(() -> new PdfCbStudentProgressTransition(findStudentProgress, generateProgressPdf,
                new ProgressPeriods(Clock.fixed(NOW, ZoneOffset.UTC), ZoneOffset.UTC))
                .transit(chat, Action.callback("prpdf", 42)))
                .isInstanceOf(IllegalStateException.class);
        assertThat(chat.getState()).isEqualTo(ChatState.STUDENT_PROGRESS);
        assertThat(chat.contextView()).isEqualTo(contextBefore);
        verifyNoInteractions(generateProgressPdf);
    }

    @Test
    void renderShouldClampPageAndUseSingleRangeForQueryAndText() {
        when(findStudentProgress.findReport(any())).thenReturn(Optional.of(
                report(Optional.of(FROM_30D), NOW, lessons(3), List.of())));
        var chat = chat(ChatState.STUDENT_PROGRESS, ProgressPeriod.THIRTY_DAYS, 9);

        var result = (ActionResult.EditMessageText) support.render(chat, 42);

        assertThat(chat.get(PROGRESS_PAGE, Integer.class)).isZero();
        assertThat(result.text()).doesNotContain("Страница");
        var captor = ArgumentCaptor.forClass(FindStudentProgressQuery.class);
        verify(findStudentProgress).findReport(captor.capture());
        assertThat(captor.getValue().from()).contains(FROM_30D);
        assertThat(captor.getValue().to()).isEqualTo(NOW);
    }

    private static Chat chat(ChatState state, ProgressPeriod period, int page) {
        var chat = Chat.ofDefaults(new ChatId(1L));
        chat.updateState(state);
        chat.put(SELECTED_STUDENT_ID, STUDENT_UUID.toString());
        chat.put(SELECTED_STUDENT_NAME, "Анна");
        if (period != null) {
            chat.put(PROGRESS_PERIOD, period);
        }
        chat.put(PROGRESS_PAGE, page);
        return chat;
    }

    private static StudentProgressReport report(Optional<Instant> from, Instant to,
            List<ProgressLessonSummary> lessons, List<ProgressWord> learnedWords) {
        var dynamics = new ProgressDynamics(10, 3, learnedWords.size(),
                new DictionaryStats(10, 3, 4, 3), new DictionaryStats(7, 4, 2, 1));
        return new StudentProgressReport("Анна", CefrLevel.B1, from, to, dynamics, learnedWords, lessons);
    }

    private static List<ProgressLessonSummary> lessons(int count) {
        return IntStream.range(0, count)
                .mapToObj(StudentProgressTransitionsTest::lesson)
                .toList();
    }

    private static ProgressLessonSummary lesson(int index) {
        return lesson(index, 30);
    }

    private static ProgressLessonSummary lesson(int index, long duration) {
        var id = new LessonId(UUID.fromString(String.format("00000000-0000-0000-0000-%012d", index + 1)));
        var startedAt = FROM_7D.plusSeconds(60L * (index + 1));
        return new ProgressLessonSummary(id, startedAt, startedAt.plusSeconds(duration * 60), duration, 2,
                List.of(new ProgressWord("apple", List.of("яблоко"), PartOfSpeech.NOUN)));
    }

    private static List<String> labels(ActionResult.EditMessageText edit) {
        var result = new ArrayList<String>();
        for (var row : edit.keyboard()) {
            for (var button : row) {
                result.add(button.text());
            }
        }
        return result;
    }

    private static List<String> callbacks(ActionResult.EditMessageText edit) {
        var result = new ArrayList<String>();
        for (var row : edit.keyboard()) {
            for (var button : row) {
                result.add(button.callbackData());
            }
        }
        return result;
    }
}
