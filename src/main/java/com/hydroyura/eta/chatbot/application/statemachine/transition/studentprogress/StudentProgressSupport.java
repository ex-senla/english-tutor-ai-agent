package com.hydroyura.eta.chatbot.application.statemachine.transition.studentprogress;

import com.hydroyura.eta.chatbot.application.config.properties.ChatbotPaginationProperties;
import com.hydroyura.eta.chatbot.application.progress.ProgressPeriods;
import com.hydroyura.eta.chatbot.application.statemachine.transition.StudentSupport;
import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.chat.Chat;
import com.hydroyura.eta.chatbot.domain.chat.ProgressPeriod;
import com.hydroyura.eta.chatbot.view.students.ProgressScreenModel;
import com.hydroyura.eta.chatbot.view.students.StudentProgressView;
import com.hydroyura.eta.chatbot.view.util.ViewUtils;
import com.hydroyura.eta.student.api.student.FindStudentProgress;
import com.hydroyura.eta.student.api.student.FindStudentProgressQuery;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.PROGRESS_PAGE;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.PROGRESS_PERIOD;

/**
 * Шов рендера экрана прогресса ученика: период из контекста (дефолт — «30 дней»), один
 * {@code ProgressRange} на весь рендер, пагинация уроков и отчёт {@link FindStudentProgress}.
 */
@RequiredArgsConstructor
@Component
public final class StudentProgressSupport {

    public static final ProgressPeriod DEFAULT_PERIOD = ProgressPeriod.THIRTY_DAYS;

    private final FindStudentProgress findStudentProgress;

    private final ChatbotPaginationProperties paginationProperties;

    private final ProgressPeriods progressPeriods;

    public ActionResult render(Chat chat, int messageId) {
        return render(chat, currentPeriod(chat), currentPage(chat), messageId, true);
    }

    /**
     * Рендер с явными периодом и страницей без побочного изменения контекста: используется для
     * атомарного входа в экран (при ошибке загрузки отчёта чат не меняется).
     */
    public ActionResult renderFor(Chat chat, ProgressPeriod period, int page, int messageId) {
        return render(chat, period, page, messageId, false);
    }

    private ActionResult render(Chat chat, ProgressPeriod period, int currentPage, int messageId,
            boolean writeBackPage) {
        var range = progressPeriods.range(period);
        var studentId = StudentSupport.selectedStudentId(chat);
        var report = findStudentProgress
                .findReport(new FindStudentProgressQuery(studentId, range.from(), range.to()))
                .orElseThrow(() -> new IllegalStateException("No progress report for student " + studentId));

        var pageSize = paginationProperties.getPageSize();
        var totalPages = ViewUtils.pageCount(report.lessons().size(), pageSize);
        var page = clampPage(currentPage, totalPages);
        if (writeBackPage && page != currentPage) {
            chat.put(PROGRESS_PAGE, page);
        }
        var pageLessons = ViewUtils.pageSlice(report.lessons(), page, pageSize);

        var model = new ProgressScreenModel(
                report.studentName(),
                report.level(),
                period,
                report.from(),
                report.to(),
                report.dynamics(),
                report.learnedWords(),
                pageLessons,
                page,
                totalPages);
        return StudentProgressView.progress(messageId, model);
    }

    public ProgressPeriod currentPeriod(Chat chat) {
        return chat.getOrDefault(PROGRESS_PERIOD, ProgressPeriod.class, DEFAULT_PERIOD);
    }

    public int currentPage(Chat chat) {
        return chat.getOrDefault(PROGRESS_PAGE, Integer.class, 0);
    }

    private static int clampPage(int page, int totalPages) {
        return Math.min(Math.max(page, 0), Math.max(totalPages - 1, 0));
    }
}
