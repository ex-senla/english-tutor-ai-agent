package com.hydroyura.eta.chatbot.application.statemachine.transition;

import com.hydroyura.eta.chatbot.application.statemachine.transition.lesson.ActiveLessonSupport;
import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.chat.Chat;
import com.hydroyura.eta.chatbot.view.students.StudentView;
import com.hydroyura.eta.dictionary.api.dictionary.FindDueWords;
import com.hydroyura.eta.shared.api.DomainException;
import com.hydroyura.eta.student.api.student.StudentQuery;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * Единый шов рендера меню ученика ({@code STUDENT_OPTIONS}): передаёт в фабрики {@link StudentView}
 * подпись кнопки запуска урока по общему с обработчиком критерию
 * {@link ActiveLessonSupport#hasActiveLesson(Chat)} (design D4) и число слов к повторению
 * сегодня ({@code N}) по UTC-дате из {@link Clock} (issue #102, design D10).
 */
@Slf4j
@Component
public final class StudentOptionsSupport {

    private final ActiveLessonSupport activeLessonSupport;

    private final StudentQuery studentQuery;

    private final FindDueWords findDueWords;

    private final Clock clock;

    public StudentOptionsSupport(ActiveLessonSupport activeLessonSupport, StudentQuery studentQuery,
            FindDueWords findDueWords, Clock clock) {
        this.activeLessonSupport = activeLessonSupport;
        this.studentQuery = studentQuery;
        this.findDueWords = findDueWords;
        this.clock = clock;
    }

    public ActionResult options(Chat chat, int messageId, String name) {
        return StudentView.options(messageId, name, activeLessonSupport.hasActiveLesson(chat), dueCount(chat));
    }

    public ActionResult optionsFresh(Chat chat, String name) {
        return StudentView.optionsFresh(name, activeLessonSupport.hasActiveLesson(chat), dueCount(chat));
    }

    public List<List<ActionResult.InlineButton>> keyboard(Chat chat) {
        return StudentView.optionsKeyboard(activeLessonSupport.hasActiveLesson(chat), dueCount(chat));
    }

    /**
     * Число слов к повторению на сегодня для выбранного ученика (UTC-дата из {@link Clock}).
     * Нет выбранного ученика или словаря → {@code 0}; при отсутствии выбранного ученика ни
     * {@code getDictionaryId}, ни {@link FindDueWords} не вызываются (issue #102, finding F7).
     */
    private LocalDate today() {
        return LocalDate.ofInstant(clock.instant(), ZoneOffset.UTC);
    }

    public int dueCount(Chat chat) {
        var studentId = StudentSupport.selectedStudentIdTolerant(chat);
        if (studentId.isEmpty()) {
            return 0;
        }
        try {
            var dictionaryId = studentQuery.getDictionaryId(studentId.get());
            if (dictionaryId.isEmpty()) {
                return 0;
            }
            return findDueWords.execute(dictionaryId.get(), today()).total();
        } catch (DomainException e) {
            log.warn("Due words lookup failed for chat {}: {}", chat.getId().chatId(), e.getMessage());
            return 0;
        }
    }
}
