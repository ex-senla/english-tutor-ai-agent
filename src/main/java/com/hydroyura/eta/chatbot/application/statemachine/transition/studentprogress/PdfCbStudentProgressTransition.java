package com.hydroyura.eta.chatbot.application.statemachine.transition.studentprogress;

import com.hydroyura.eta.chatbot.application.progress.ProgressPeriods;
import com.hydroyura.eta.chatbot.application.statemachine.transition.StudentSupport;
import com.hydroyura.eta.chatbot.application.statemachine.transition.Transition;
import com.hydroyura.eta.chatbot.domain.action.Action;
import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.chat.Chat;
import com.hydroyura.eta.chatbot.domain.chat.ProgressPeriod;
import com.hydroyura.eta.chatbot.view.Messages;
import com.hydroyura.eta.chatbot.view.students.StudentProgressView;
import com.hydroyura.eta.generator.api.document.GenerateProgressPdf;
import com.hydroyura.eta.generator.api.document.GenerateProgressPdfCommand;
import com.hydroyura.eta.generator.api.document.PdfRenderException;
import com.hydroyura.eta.generator.api.document.ProgressDynamicsData;
import com.hydroyura.eta.generator.api.document.ProgressLessonItem;
import com.hydroyura.eta.generator.api.document.ProgressWordItem;
import com.hydroyura.eta.student.api.student.FindStudentProgress;
import com.hydroyura.eta.student.api.student.FindStudentProgressQuery;
import com.hydroyura.eta.student.api.student.StudentProgressReport;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.PROGRESS_PERIOD;

/**
 * Отправка PDF-отчёта за выбранный в контексте период: отчёт пересчитывается на момент нажатия
 * ({@code to = now}, F10), состояние и экран прогресса не меняются ({@code InlineMenuPolicy → Keep}),
 * LLM/квоты не затрагиваются.
 */
@RequiredArgsConstructor
@Slf4j
public class PdfCbStudentProgressTransition implements Transition<Action.Callback> {

    private final FindStudentProgress findStudentProgress;

    private final GenerateProgressPdf generateProgressPdf;

    private final ProgressPeriods progressPeriods;

    @Override
    public ActionResult transit(Chat chat, Action.Callback callback) {
        var studentId = StudentSupport.selectedStudentId(chat);
        var period = chat.getOrDefault(PROGRESS_PERIOD, ProgressPeriod.class,
                StudentProgressSupport.DEFAULT_PERIOD);
        var range = progressPeriods.range(period);
        var report = findStudentProgress
                .findReport(new FindStudentProgressQuery(studentId, range.from(), range.to()))
                .orElseThrow(() -> new IllegalStateException("No progress report for student " + studentId));
        try {
            var document = generateProgressPdf.execute(toCommand(report, period));
            return new ActionResult.SendDocument(document.fileName(), document.content(),
                    Messages.PROGRESS_PDF_CAPTION.formatted(report.studentName()));
        } catch (PdfRenderException e) {
            log.warn("Progress PDF export failed for student {}: {}", studentId, e.getMessage());
            return new ActionResult.TextResponse(Messages.PROGRESS_PDF_ERROR);
        }
    }

    private static GenerateProgressPdfCommand toCommand(StudentProgressReport report, ProgressPeriod period) {
        var dynamics = report.dynamics();
        var current = dynamics.current();
        var atStart = dynamics.atStart();
        var data = new ProgressDynamicsData(
                dynamics.totalWords(),
                dynamics.addedInPeriod(),
                dynamics.learnedInPeriod(),
                current.totalWords(),
                current.newCount(),
                current.inProgressCount(),
                current.learnedCount(),
                atStart.totalWords(),
                atStart.newCount(),
                atStart.inProgressCount(),
                atStart.learnedCount());
        var learnedWords = report.learnedWords().stream()
                .map(word -> new ProgressWordItem(word.value(), word.translations(), word.partOfSpeech()))
                .toList();
        var lessons = report.lessons().stream()
                .map(lesson -> new ProgressLessonItem(
                        lesson.startedAt(),
                        lesson.durationMinutes(),
                        lesson.words().stream()
                                .map(word -> new ProgressWordItem(word.value(), word.translations(),
                                        word.partOfSpeech()))
                                .toList()))
                .toList();
        return new GenerateProgressPdfCommand(
                report.studentName(),
                report.level().code(),
                period.code(),
                StudentProgressView.periodLabel(period),
                StudentProgressView.periodRange(report.from(), report.to()),
                report.to(),
                data,
                learnedWords,
                lessons);
    }
}
