package com.hydroyura.eta.teacher.application.usecase;

import com.hydroyura.eta.teacher.api.teacher.SubscriptionPlan;
import com.hydroyura.eta.teacher.api.teacher.TeacherId;
import com.hydroyura.eta.teacher.api.teacher.TeacherNotFoundException;
import com.hydroyura.eta.teacher.domain.teacher.TeacherRepository;
import com.hydroyura.eta.teacher.domain.teacher.TeacherSubscription;
import java.util.Optional;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class FindSubscriptionPlanServiceTest {

    private final TeacherRepository repository = mock(TeacherRepository.class);

    private final FindSubscriptionPlanService service = new FindSubscriptionPlanService(repository);

    private final TeacherId teacherId = TeacherId.generate();

    @Test
    void shouldReturnFreeForFreeTeacher() {
        when(repository.findSubscription(teacherId))
                .thenReturn(Optional.of(new TeacherSubscription(false, SubscriptionPlan.FREE)));

        assertThat(service.execute(teacherId)).isEqualTo(SubscriptionPlan.FREE);
    }

    @Test
    void shouldReturnPremiumForPremiumTeacher() {
        when(repository.findSubscription(teacherId))
                .thenReturn(Optional.of(new TeacherSubscription(false, SubscriptionPlan.PREMIUM)));

        assertThat(service.execute(teacherId)).isEqualTo(SubscriptionPlan.PREMIUM);
    }

    @Test
    void adminShouldBePremiumEvenWithFreeStoredPlan() {
        when(repository.findSubscription(teacherId))
                .thenReturn(Optional.of(new TeacherSubscription(true, SubscriptionPlan.FREE)));

        assertThat(service.execute(teacherId)).isEqualTo(SubscriptionPlan.PREMIUM);
    }

    @Test
    void shouldThrowTeacherNotFoundWhenNoRow() {
        when(repository.findSubscription(teacherId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.execute(teacherId)).isInstanceOf(TeacherNotFoundException.class);
    }
}
