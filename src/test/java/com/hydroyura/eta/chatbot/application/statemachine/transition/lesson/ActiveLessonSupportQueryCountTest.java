package com.hydroyura.eta.chatbot.application.statemachine.transition.lesson;

import com.hydroyura.eta.PostgresIntegrationTestBase;
import com.hydroyura.eta.chatbot.application.statemachine.transition.StudentOptionsSupport;
import com.hydroyura.eta.chatbot.application.statemachine.transition.StudentOptionsTestFixture;
import com.hydroyura.eta.chatbot.domain.chat.Chat;
import com.hydroyura.eta.chatbot.domain.chat.ChatId;
import com.hydroyura.eta.chatbot.domain.chat.ChatState;
import com.hydroyura.eta.chatbot.view.Buttons;
import com.hydroyura.eta.dictionary.api.dictionary.DictionaryId;
import com.hydroyura.eta.student.api.lesson.LessonId;
import com.hydroyura.eta.student.api.student.CefrLevel;
import com.hydroyura.eta.student.api.student.StudentId;
import com.hydroyura.eta.student.domain.student.Lesson;
import com.hydroyura.eta.student.domain.student.LessonRepository;
import com.hydroyura.eta.student.domain.student.LessonStatus;
import com.hydroyura.eta.student.domain.student.Student;
import com.hydroyura.eta.student.domain.student.StudentRepository;
import com.hydroyura.eta.teacher.api.teacher.IdentifierType;
import com.hydroyura.eta.teacher.api.teacher.TeacherId;
import com.hydroyura.eta.teacher.domain.teacher.Teacher;
import com.hydroyura.eta.teacher.domain.teacher.TeacherRepository;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.SELECTED_STUDENT_ID;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.SELECTED_STUDENT_NAME;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Константность числа SQL-запросов определения динамической подписи кнопки меню ученика
 * (issue #153, design D8, spec n-plus-one-queries): и {@code hasActiveLesson}, и полный рендер
 * {@link StudentOptionsSupport} не зависят от числа учеников и активных уроков учителя.
 */
class ActiveLessonSupportQueryCountTest extends PostgresIntegrationTestBase {

    @Autowired
    private ActiveLessonSupport activeLessonSupport;

    @Autowired
    private StudentOptionsSupport studentOptionsSupport;

    @Autowired
    private TeacherRepository teacherRepository;

    @Autowired
    private StudentRepository studentRepository;

    @Autowired
    private LessonRepository lessonRepository;

    @Test
    void hasActiveLessonShouldUseConstantQueriesForDifferentStudentAndLessonCounts() {
        var smallStudents = seedTeacher(100L, 3, 1);
        var largeStudents = seedTeacher(200L, 10, 5);
        var smallChat = chat(100L, smallStudents.get(0));
        var largeChat = chat(200L, largeStudents.get(0));

        clearSession();
        var smallWindow = measureWindow(() -> assertThat(activeLessonSupport.hasActiveLesson(smallChat)).isTrue());
        clearSession();
        var largeWindow = measureWindow(() -> assertThat(activeLessonSupport.hasActiveLesson(largeChat)).isTrue());

        assertThat(largeWindow.prepare()).isEqualTo(smallWindow.prepare());
        assertThat(largeWindow.queryExecution()).isEqualTo(smallWindow.queryExecution());
        // 4 запроса: teacher id по chatId, id учеников учителя, активные уроки, имена учеников
        assertThat(smallWindow.prepare()).isEqualTo(4);
        assertThat(smallWindow.lazyFetches()).isZero();
        assertThat(largeWindow.lazyFetches()).isZero();
    }

    @Test
    void fullStudentOptionsRenderShouldUseConstantQueriesForDifferentStudentAndLessonCounts() {
        var smallStudents = seedTeacher(100L, 3, 1);
        var largeStudents = seedTeacher(200L, 10, 5);
        var smallChat = chat(100L, smallStudents.get(0));
        var largeChat = chat(200L, largeStudents.get(0));
        var smallContextBefore = smallChat.contextView();
        var largeContextBefore = largeChat.contextView();

        clearSession();
        var smallWindow = measureWindow(() -> assertThat(
                StudentOptionsTestFixture.lessonButtonLabel(studentOptionsSupport.optionsFresh(smallChat, "Student0")))
                .isEqualTo(Buttons.CONTINUE_LESSON));
        clearSession();
        var largeWindow = measureWindow(() -> assertThat(
                StudentOptionsTestFixture.lessonButtonLabel(studentOptionsSupport.optionsFresh(largeChat, "Student0")))
                .isEqualTo(Buttons.CONTINUE_LESSON));

        assertThat(largeWindow.prepare()).isEqualTo(smallWindow.prepare());
        assertThat(largeWindow.queryExecution()).isEqualTo(smallWindow.queryExecution());
        assertThat(smallWindow.prepare()).isEqualTo(4);
        assertThat(smallWindow.lazyFetches()).isZero();
        assertThat(largeWindow.lazyFetches()).isZero();
        assertThat(smallChat.contextView()).isEqualTo(smallContextBefore);
        assertThat(largeChat.contextView()).isEqualTo(largeContextBefore);
        assertThat(smallChat.getState()).isEqualTo(ChatState.STUDENT_OPTIONS);
        assertThat(largeChat.getState()).isEqualTo(ChatState.STUDENT_OPTIONS);
    }

    @Test
    void keyboardRenderShouldUseConstantQueriesAndNotMutateChat() {
        var smallStudents = seedTeacher(100L, 2, 1);
        var largeStudents = seedTeacher(200L, 10, 5);
        var smallChat = chat(100L, smallStudents.get(1));
        var largeChat = chat(200L, largeStudents.get(9));
        var smallContextBefore = smallChat.contextView();
        var largeContextBefore = largeChat.contextView();

        clearSession();
        var smallWindow = measureWindow(() -> assertThat(studentOptionsSupport.keyboard(smallChat).get(0).get(0).text())
                .isEqualTo(Buttons.START_LESSON));
        clearSession();
        var largeWindow = measureWindow(() -> assertThat(studentOptionsSupport.keyboard(largeChat).get(0).get(0).text())
                .isEqualTo(Buttons.START_LESSON));

        assertThat(largeWindow.prepare()).isEqualTo(smallWindow.prepare());
        assertThat(largeWindow.queryExecution()).isEqualTo(smallWindow.queryExecution());
        assertThat(smallWindow.lazyFetches()).isZero();
        assertThat(largeWindow.lazyFetches()).isZero();
        assertThat(smallChat.contextView()).isEqualTo(smallContextBefore);
        assertThat(largeChat.contextView()).isEqualTo(largeContextBefore);
    }

    @Test
    void edgeDatasetsShouldStayMinimalWithoutLazyFetches() {
        seedTeacher(300L, 0, 0);
        var singleStudent = seedTeacher(400L, 1, 0);
        var deleted = seedDeletedStudentWithActiveLesson(500L);

        for (var chat : List.of(chat(300L, StudentId.generate()), chat(400L, singleStudent.get(0)),
                chat(999L, StudentId.generate()), chat(500L, deleted))) {
            clearSession();
            var window = measureWindow(() -> assertThat(activeLessonSupport.hasActiveLesson(chat)).isFalse());

            assertThat(window.lazyFetches()).isZero();
            assertThat(window.prepare()).isLessThanOrEqualTo(4);
        }
    }

    private List<StudentId> seedTeacher(long chatId, int studentCount, int activeLessonCount) {
        var teacher = Teacher.create(TeacherId.generate(), "Teacher" + chatId);
        teacher.getIdentifiers().put(IdentifierType.TELEGRAM, chatId);
        var studentIds = new ArrayList<StudentId>();
        for (var i = 0; i < studentCount; i++) {
            var student = Student.create(StudentId.generate(), DictionaryId.generate(), "Student" + i, CefrLevel.A2);
            studentRepository.save(student);
            teacher.addStudent(student.getId());
            studentIds.add(student.getId());
        }
        teacherRepository.save(teacher);

        var base = Instant.parse("2026-01-01T10:00:00Z");
        for (var i = 0; i < Math.min(activeLessonCount, studentIds.size()); i++) {
            var lesson = Lesson.restore(LessonId.generate(), studentIds.get(i), "Lesson", Set.of(),
                    LessonStatus.ACTIVE, base.plusSeconds(i), null);
            lessonRepository.save(lesson);
        }
        return studentIds;
    }

    private StudentId seedDeletedStudentWithActiveLesson(long chatId) {
        var teacher = Teacher.create(TeacherId.generate(), "Teacher" + chatId);
        teacher.getIdentifiers().put(IdentifierType.TELEGRAM, chatId);
        var student = Student.create(StudentId.generate(), DictionaryId.generate(), "Deleted", CefrLevel.A2);
        studentRepository.save(student);
        teacher.addStudent(student.getId());
        teacherRepository.save(teacher);
        lessonRepository.save(Lesson.restore(LessonId.generate(), student.getId(), "Lesson", Set.of(),
                LessonStatus.ACTIVE, Instant.parse("2026-01-01T10:00:00Z"), null));
        student.markDeleted();
        studentRepository.save(student);
        return student.getId();
    }

    private Chat chat(long chatId, StudentId studentId) {
        var chat = Chat.ofDefaults(new ChatId(chatId));
        chat.updateState(ChatState.STUDENT_OPTIONS);
        chat.put(SELECTED_STUDENT_ID, studentId.value().toString());
        chat.put(SELECTED_STUDENT_NAME, "Student");
        return chat;
    }
}
