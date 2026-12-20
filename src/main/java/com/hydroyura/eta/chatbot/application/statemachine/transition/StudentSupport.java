package com.hydroyura.eta.chatbot.application.statemachine.transition;

import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.chat.Chat;
import com.hydroyura.eta.chatbot.domain.chat.ChatState;
import com.hydroyura.eta.chatbot.view.students.StudentView;
import com.hydroyura.eta.student.api.student.CefrLevel;
import com.hydroyura.eta.student.api.student.StudentId;
import com.hydroyura.eta.student.api.student.StudentQuery;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import lombok.extern.slf4j.Slf4j;
import org.springframework.util.StringUtils;

import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.SELECTED_STUDENT_ID;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.SELECTED_STUDENT_NAME;

/**
 * Общие операции переходов, работающих с выбранным учеником.
 */
@Slf4j
public final class StudentSupport {

    private StudentSupport() {
    }

    public static StudentId selectedStudentId(Chat chat) {
        var id = Objects.requireNonNull(chat.get(SELECTED_STUDENT_ID, String.class),
                "selectedStudentId must be present in chat context");
        if (id.isBlank()) {
            throw new IllegalStateException("selectedStudentId must not be blank");
        }
        return new StudentId(UUID.fromString(id));
    }

    /**
     * Текущий уровень выбранного ученика для маркера на экране смены уровня (issue #130, design D5).
     * Только чтение: чат и контекст не меняются, на один вызов — один запрос к {@code studentQuery}.
     * Нечитаемый {@code SELECTED_STUDENT_ID} (нет в контексте, пустой, не-UUID или значение
     * неожиданного типа) трактуется как «уровень неизвестен» — {@code Optional.empty()} без исключения.
     */
    public static Optional<CefrLevel> currentLevel(StudentQuery studentQuery, Chat chat) {
        return selectedStudentIdTolerant(chat).flatMap(studentQuery::getCefrLevel);
    }

    private static Optional<StudentId> selectedStudentIdTolerant(Chat chat) {
        String raw;
        try {
            raw = chat.get(SELECTED_STUDENT_ID, String.class);
        } catch (IllegalStateException e) {
            log.warn("Chat context key {} has unexpected type, current level is unknown",
                    SELECTED_STUDENT_ID.getValue());
            return Optional.empty();
        }
        if (!StringUtils.hasText(raw)) {
            return Optional.empty();
        }
        try {
            return Optional.of(new StudentId(UUID.fromString(raw)));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }

    public static ActionResult studentDetails(StudentQuery studentQuery, Chat chat, int messageId) {
        var studentId = selectedStudentId(chat);
        var details = studentQuery.findStudentDetails(studentId)
                .orElseThrow(() -> new IllegalStateException("No details for student " + studentId));
        return StudentView.studentDetails(messageId, details);
    }

    public static ActionResult studentDetailsFresh(StudentQuery studentQuery, Chat chat) {
        var studentId = selectedStudentId(chat);
        var details = studentQuery.findStudentDetails(studentId)
                .orElseThrow(() -> new IllegalStateException("No details for student " + studentId));
        return StudentView.studentDetailsFresh(details);
    }

    /**
     * Обрабатывает выбор ученика из списка/поиска: если ученик не найден (удалён или не существует),
     * показывает «Ученик не найден или удалён» и актуальный список, не засоряя контекст.
     */
    public static ActionResult selectStudentOrNotFound(ChatTeacherResolver resolver, StudentQuery studentQuery,
            StudentOptionsSupport optionsSupport, Chat chat, String studentId, int messageId) {
        var studentIds = resolver.studentIds(chat.getId().chatId());
        var students = studentQuery.findStudentsByIds(studentIds);

        var selected = students.stream()
                .filter(s -> s.id().value().toString().equals(studentId))
                .findFirst();

        if (selected.isEmpty()) {
            chat.updateState(ChatState.STUDENTS_LIST);
            return StudentView.studentNotFoundOrDeleted(messageId, students);
        }

        chat.put(SELECTED_STUDENT_ID, studentId);
        chat.put(SELECTED_STUDENT_NAME, selected.get().name());
        chat.updateState(ChatState.STUDENT_OPTIONS);
        return optionsSupport.options(chat, messageId, selected.get().name());
    }
}
