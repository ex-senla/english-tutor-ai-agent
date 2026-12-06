package com.hydroyura.eta.teacher.application.usecase;

import com.hydroyura.eta.teacher.api.teacher.TeacherId;
import com.hydroyura.eta.teacher.api.teacher.TeacherNotFoundException;
import com.hydroyura.eta.teacher.domain.teacher.TeacherRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.transaction.annotation.Transactional;

/**
 * Одна транзакционная попытка завершения онбординга преподавателя.
 */
@RequiredArgsConstructor
@Transactional
public class CompleteOnboardingAttempt {

    private final TeacherRepository teacherRepository;

    public void execute(TeacherId teacherId) {
        var teacher = teacherRepository.findById(teacherId)
                .orElseThrow(() -> new TeacherNotFoundException(teacherId));
        teacher.completeOnboarding();
        teacherRepository.save(teacher);
    }
}
