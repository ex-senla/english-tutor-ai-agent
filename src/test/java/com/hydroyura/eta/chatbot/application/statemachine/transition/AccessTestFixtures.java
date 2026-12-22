package com.hydroyura.eta.chatbot.application.statemachine.transition;

import com.hydroyura.eta.exercise.application.access.TopicAccessPolicy;
import com.hydroyura.eta.exercise.application.topic.GrammarTopicCatalog;
import com.hydroyura.eta.exercise.api.exercise.AccessTier;
import com.hydroyura.eta.teacher.api.teacher.FindTeacher;
import com.hydroyura.eta.teacher.api.teacher.SubscriptionPlan;
import com.hydroyura.eta.teacher.api.teacher.TeacherId;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Фикстуры модели доступа для unit-тестов chatbot: настоящая {@link TopicAccessPolicy} (правило не
 * мокается) с заданным планом и резолвер учителя чата с фиксированным {@link #TEACHER_ID}.
 */
public final class AccessTestFixtures {

    public static final TeacherId TEACHER_ID = TeacherId.generate();

    private AccessTestFixtures() {
    }

    public static TopicAccessPolicy access(SubscriptionPlan plan, GrammarTopicCatalog catalog) {
        return new TopicAccessPolicy(teacherId -> plan, catalog, AccessTier.PREMIUM);
    }

    public static ChatTeacherResolver resolver() {
        var findTeacher = mock(FindTeacher.class);
        when(findTeacher.findByTelegramChatId(any())).thenReturn(Optional.of(TEACHER_ID));
        return new ChatTeacherResolver(findTeacher);
    }
}
