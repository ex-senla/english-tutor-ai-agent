package com.hydroyura.eta.teacher.application.usecase;

import com.hydroyura.eta.teacher.api.teacher.FindSubscriptionPlan;
import com.hydroyura.eta.teacher.api.teacher.SubscriptionPlan;
import com.hydroyura.eta.teacher.api.teacher.TeacherId;
import com.hydroyura.eta.teacher.api.teacher.TeacherNotFoundException;
import com.hydroyura.eta.teacher.domain.teacher.TeacherRepository;
import com.hydroyura.eta.teacher.domain.teacher.TeacherSubscription;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.springframework.transaction.annotation.Transactional;

@RequiredArgsConstructor
@Transactional(readOnly = true)
public class FindSubscriptionPlanService implements FindSubscriptionPlan {

    private final TeacherRepository teacherRepository;

    @Override
    public SubscriptionPlan execute(TeacherId teacherId) {
        Objects.requireNonNull(teacherId, "teacherId must not be null");
        return teacherRepository.findSubscription(teacherId)
                .map(TeacherSubscription::effectivePlan)
                .orElseThrow(() -> new TeacherNotFoundException(teacherId));
    }
}
