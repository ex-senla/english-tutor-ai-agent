package com.hydroyura.eta.student.application.usecase;

import com.hydroyura.eta.student.api.student.DeleteStudentCommand;
import com.hydroyura.eta.student.api.student.StudentNotFoundException;
import com.hydroyura.eta.student.domain.student.LessonRepository;
import com.hydroyura.eta.student.domain.student.StudentRepository;
import com.hydroyura.eta.student.domain.student.exception.StudentDeletionNotAllowedException;
import lombok.RequiredArgsConstructor;
import org.springframework.transaction.annotation.Transactional;

/**
 * Одна транзакционная попытка мягкого удаления студента. Сохраняет идемпотентность:
 * повторное удаление уже удалённого студента — no-op, активный урок не проверяется.
 */
@RequiredArgsConstructor
@Transactional
public class DeleteStudentAttempt {

    private final StudentRepository studentRepository;

    private final LessonRepository lessonRepository;

    public void execute(DeleteStudentCommand command) {
        var student = studentRepository.findByIdIncludingDeleted(command.studentId())
                .orElseThrow(() -> new StudentNotFoundException(command.studentId()));

        if (student.isDeleted()) {
            return;
        }

        if (lessonRepository.findActiveByStudentId(command.studentId()).isPresent()) {
            throw new StudentDeletionNotAllowedException(
                    "Student has an active lesson: " + command.studentId());
        }

        student.markDeleted();
        studentRepository.save(student);
    }
}
