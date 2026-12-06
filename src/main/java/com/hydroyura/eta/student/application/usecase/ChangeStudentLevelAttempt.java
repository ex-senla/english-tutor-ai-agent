package com.hydroyura.eta.student.application.usecase;

import com.hydroyura.eta.student.api.student.ChangeStudentLevelCommand;
import com.hydroyura.eta.student.domain.student.StudentRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.transaction.annotation.Transactional;

/**
 * Одна транзакционная попытка смены уровня студента.
 */
@RequiredArgsConstructor
@Transactional
public class ChangeStudentLevelAttempt {

    private final StudentRepository studentRepository;

    public void execute(ChangeStudentLevelCommand command) {
        var student = studentRepository.findById(command.studentId())
                .orElseThrow(() -> new IllegalArgumentException("Student not found: " + command.studentId()));

        if (student.isDeleted()) {
            throw new IllegalArgumentException("Student not found: " + command.studentId());
        }

        student.changeLevel(command.level());
        studentRepository.save(student);
    }
}
