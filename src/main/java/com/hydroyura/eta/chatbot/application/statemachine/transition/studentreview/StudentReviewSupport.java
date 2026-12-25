package com.hydroyura.eta.chatbot.application.statemachine.transition.studentreview;

import com.hydroyura.eta.chatbot.application.config.properties.ChatbotPaginationProperties;
import com.hydroyura.eta.chatbot.application.statemachine.transition.StudentSupport;
import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.chat.Chat;
import com.hydroyura.eta.chatbot.view.students.StudentReviewView;
import com.hydroyura.eta.chatbot.view.util.ViewUtils;
import com.hydroyura.eta.dictionary.api.dictionary.FindDueWords;
import com.hydroyura.eta.dictionary.api.word.DueWords;
import com.hydroyura.eta.student.api.student.CefrLevel;
import com.hydroyura.eta.student.api.student.StudentQuery;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneOffset;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.REVIEW_PAGE;

/**
 * Шов экрана «к повторению сегодня» (issue #102, design D10): свежее чтение due-слов на UTC-дату
 * из {@link Clock}, пагинация с клампингом страницы (как в словаре) и рендер {@link StudentReviewView}.
 */
@RequiredArgsConstructor
@Component
public final class StudentReviewSupport {

    private final StudentQuery studentQuery;

    private final FindDueWords findDueWords;

    private final ChatbotPaginationProperties paginationProperties;

    private final Clock clock;

    public ActionResult render(Chat chat, int messageId) {
        var due = dueWords(chat);
        if (due.words().isEmpty()) {
            return StudentReviewView.empty(messageId);
        }
        var pageSize = paginationProperties.getPageSize();
        var totalPages = ViewUtils.pageCount(due.words().size(), pageSize);
        var page = clampPage(currentPage(chat), totalPages);
        var pageWords = ViewUtils.pageSlice(due.words(), page, pageSize);
        return StudentReviewView.list(messageId, pageWords, page, totalPages);
    }

    public DueWords dueWords(Chat chat) {
        return findDueWords.execute(dictionaryId(chat), today());
    }

    public LocalDate today() {
        return LocalDate.ofInstant(clock.instant(), ZoneOffset.UTC);
    }

    public com.hydroyura.eta.dictionary.api.dictionary.DictionaryId dictionaryId(Chat chat) {
        var studentId = StudentSupport.selectedStudentId(chat);
        return studentQuery.getDictionaryId(studentId)
                .orElseThrow(() -> new IllegalStateException("No dictionary for student " + studentId));
    }

    public CefrLevel cefrLevel(Chat chat) {
        var studentId = StudentSupport.selectedStudentId(chat);
        return studentQuery.getCefrLevel(studentId)
                .orElseThrow(() -> new IllegalStateException("No level for student " + studentId));
    }

    public int currentPage(Chat chat) {
        return chat.getOrDefault(REVIEW_PAGE, Integer.class, 0);
    }

    private static int clampPage(int page, int totalPages) {
        return Math.min(Math.max(page, 0), Math.max(totalPages - 1, 0));
    }
}
