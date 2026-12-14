package com.hydroyura.eta.chatbot.application.statemachine.transition;

import com.hydroyura.eta.shared.api.DomainException;
import com.hydroyura.eta.student.api.student.StudentId;
import com.hydroyura.eta.teacher.api.teacher.FindTeacher;
import com.hydroyura.eta.teacher.api.teacher.TeacherId;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ChatTeacherResolverTest {

    private final FindTeacher findTeacher = mock(FindTeacher.class);

    private final ChatTeacherResolver resolver = new ChatTeacherResolver(findTeacher);

    @Test
    void shouldResolveTeacherByChatId() {
        var teacherId = TeacherId.generate();
        when(findTeacher.findByTelegramChatId(1L)).thenReturn(Optional.of(teacherId));

        assertThat(resolver.teacherId(1L)).isEqualTo(teacherId);
        verify(findTeacher).findByTelegramChatId(1L);
    }

    @Test
    void shouldDelegateStudentIdsToFindTeacherByChatId() {
        var studentId = StudentId.generate();
        when(findTeacher.getStudentIds(1L)).thenReturn(Set.of(studentId));

        assertThat(resolver.studentIds(1L)).containsExactly(studentId);
    }

    @Test
    void shouldReturnEmptyStudentsForChatWithoutTeacher() {
        when(findTeacher.getStudentIds(1L)).thenReturn(Set.of());

        assertThat(resolver.studentIds(1L)).isEmpty();
    }

    @Test
    void shouldThrowForMissingTeacherWhenRequired() {
        when(findTeacher.findByTelegramChatId(1L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> resolver.teacherId(1L))
                .isInstanceOf(DomainException.class)
                .hasMessageContaining("Teacher not found for chatId=1");
    }

    @Test
    void shouldResolveOnlyByChatIdWithoutChatParameter() {
        var methods = java.util.Arrays.stream(ChatTeacherResolver.class.getDeclaredMethods())
                .filter(method -> !method.isSynthetic())
                .toList();

        assertThat(methods).extracting(java.lang.reflect.Method::getName)
                .containsExactlyInAnyOrder("teacherId", "studentIds");
        assertThat(methods).allSatisfy(method -> assertThat(method.getParameterTypes())
                .as("parameters of %s", method.getName())
                .containsExactly(Long.class));
    }
}
