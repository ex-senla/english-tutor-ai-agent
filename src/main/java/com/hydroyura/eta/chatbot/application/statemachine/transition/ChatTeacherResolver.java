package com.hydroyura.eta.chatbot.application.statemachine.transition;

import com.hydroyura.eta.shared.api.DomainException;
import com.hydroyura.eta.student.api.student.StudentId;
import com.hydroyura.eta.teacher.api.teacher.FindTeacher;
import com.hydroyura.eta.teacher.api.teacher.TeacherId;
import java.util.Set;
import org.springframework.stereotype.Component;

/**
 * Единая точка резолвинга учителя текущего Telegram-чата и его учеников.
 *
 * <p>Учитель определяется только по {@code chatId}; контекст чата на выбор учителя не влияет.</p>
 */
@Component
public final class ChatTeacherResolver {

    private final FindTeacher findTeacher;

    public ChatTeacherResolver(FindTeacher findTeacher) {
        this.findTeacher = findTeacher;
    }

    public TeacherId teacherId(Long chatId) {
        return findTeacher.findByTelegramChatId(chatId)
                .orElseThrow(() -> new DomainException("Teacher not found for chatId=" + chatId) {
                });
    }

    public Set<StudentId> studentIds(Long chatId) {
        return findTeacher.getStudentIds(chatId);
    }
}
