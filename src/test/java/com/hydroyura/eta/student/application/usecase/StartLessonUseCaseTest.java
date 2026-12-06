package com.hydroyura.eta.student.application.usecase;

import com.hydroyura.eta.dictionary.api.dictionary.DictionaryId;
import com.hydroyura.eta.student.api.lesson.ActiveLessonAlreadyExistsException;
import com.hydroyura.eta.student.api.lesson.LessonId;
import com.hydroyura.eta.student.api.lesson.StartLessonCommand;
import com.hydroyura.eta.student.api.student.CefrLevel;
import com.hydroyura.eta.student.api.student.StudentId;
import com.hydroyura.eta.student.api.student.StudentNotFoundException;
import com.hydroyura.eta.student.domain.student.Lesson;
import com.hydroyura.eta.student.domain.student.LessonRepository;
import com.hydroyura.eta.student.domain.student.Student;
import com.hydroyura.eta.student.domain.student.StudentRepository;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class StartLessonUseCaseTest {

    private StudentRepository studentRepository;

    private LessonRepository lessonRepository;

    private StartLessonUseCase useCase;

    @BeforeEach
    void setUp() {
        studentRepository = mock(StudentRepository.class);
        lessonRepository = mock(LessonRepository.class);
        useCase = new StartLessonUseCase(studentRepository, lessonRepository);
    }

    @Test
    void shouldStartLessonWhenNoActiveLesson() {
        var studentId = StudentId.generate();
        var student = Student.create(studentId, DictionaryId.generate(), "Иван", CefrLevel.A2);
        when(studentRepository.findById(studentId)).thenReturn(Optional.of(student));
        when(lessonRepository.findActiveByStudentId(studentId)).thenReturn(Optional.empty());
        when(lessonRepository.save(any(Lesson.class))).thenAnswer(inv -> inv.getArgument(0));

        var result = useCase.execute(new StartLessonCommand(studentId, "Lesson 1"));

        assertThat(result).isNotNull();
        verify(studentRepository).findById(studentId);
        verify(lessonRepository).findActiveByStudentId(studentId);
        verify(lessonRepository).save(any(Lesson.class));
    }

    @Test
    void shouldThrowStudentNotFoundWhenMissing() {
        var studentId = StudentId.generate();
        when(studentRepository.findById(studentId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> useCase.execute(new StartLessonCommand(studentId, "Lesson 1")))
                .isInstanceOf(StudentNotFoundException.class)
                .hasMessageContaining("Student not found");

        verify(lessonRepository, never()).findActiveByStudentId(any());
        verify(lessonRepository, never()).save(any());
    }

    @Test
    void shouldThrowStudentNotFoundWhenDeleted() {
        var studentId = StudentId.generate();
        when(studentRepository.findById(studentId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> useCase.execute(new StartLessonCommand(studentId, "Lesson 1")))
                .isInstanceOf(StudentNotFoundException.class)
                .hasMessageContaining("Student not found");

        verify(lessonRepository, never()).save(any());
    }

    @Test
    void shouldThrowActiveLessonAlreadyExistsWhenActiveLessonPresent() {
        var studentId = StudentId.generate();
        var student = Student.create(studentId, DictionaryId.generate(), "Иван", CefrLevel.A2);
        var activeLesson = Lesson.start(LessonId.generate(), studentId, "Current");
        when(studentRepository.findById(studentId)).thenReturn(Optional.of(student));
        when(lessonRepository.findActiveByStudentId(studentId)).thenReturn(Optional.of(activeLesson));

        assertThatThrownBy(() -> useCase.execute(new StartLessonCommand(studentId, "Lesson 1")))
                .isInstanceOf(ActiveLessonAlreadyExistsException.class);

        verify(lessonRepository, never()).save(any());
    }

    @Test
    void shouldRejectNullCommand() {
        assertThatThrownBy(() -> useCase.execute(null))
                .isInstanceOf(NullPointerException.class);
        verify(lessonRepository, never()).save(any());
    }

    @Test
    void shouldRejectNullStudentId() {
        assertThatThrownBy(() -> useCase.execute(new StartLessonCommand(null, "Lesson 1")))
                .isInstanceOf(StudentNotFoundException.class)
                .hasMessageContaining("Student not found");
        verify(lessonRepository, never()).save(any());
    }
}
