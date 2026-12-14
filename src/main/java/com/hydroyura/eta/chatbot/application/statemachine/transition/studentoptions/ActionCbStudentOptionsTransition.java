package com.hydroyura.eta.chatbot.application.statemachine.transition.studentoptions;

import com.hydroyura.eta.chatbot.domain.action.Action;
import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.chat.Chat;
import com.hydroyura.eta.chatbot.domain.chat.ChatState;
import com.hydroyura.eta.chatbot.application.statemachine.transition.CallbackDispatcher;
import com.hydroyura.eta.chatbot.application.statemachine.transition.StudentSupport;
import com.hydroyura.eta.chatbot.application.statemachine.transition.ActingTeacherResolver;
import com.hydroyura.eta.chatbot.application.statemachine.transition.Transition;
import com.hydroyura.eta.chatbot.application.statemachine.transition.lesson.ActiveLesson;
import com.hydroyura.eta.chatbot.application.statemachine.transition.lesson.ActiveLessonSupport;
import com.hydroyura.eta.chatbot.application.statemachine.transition.studentdictionary.StudentDictionarySupport;
import com.hydroyura.eta.chatbot.view.Callbacks;
import com.hydroyura.eta.chatbot.view.exercise.ExerciseView;
import com.hydroyura.eta.chatbot.view.lesson.LessonView;
import com.hydroyura.eta.chatbot.view.students.StudentView;
import com.hydroyura.eta.student.api.lesson.ActiveLessonAlreadyExistsException;
import com.hydroyura.eta.student.api.lesson.StartLesson;
import com.hydroyura.eta.student.api.lesson.StartLessonCommand;
import com.hydroyura.eta.student.api.student.StudentId;
import com.hydroyura.eta.student.api.student.StudentQuery;
import java.util.List;
import java.util.Optional;
import lombok.extern.slf4j.Slf4j;

import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.ACTIVE_LESSON_ID;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.DICTIONARY_PAGE;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.SELECTED_STUDENT_NAME;
import static com.hydroyura.eta.chatbot.view.Messages.LESSON;
import static com.hydroyura.eta.chatbot.view.Messages.LESSON_NOT_AVAILABLE;
import static com.hydroyura.eta.chatbot.view.Messages.LESSON_STARTED;
import static com.hydroyura.eta.chatbot.view.Messages.NO_STUDENTS;

/**
 * Обрабатывает все колбэки с префиксом «action» (payload: startlesson/details/exercise/back).
 */
@Slf4j
public class ActionCbStudentOptionsTransition implements Transition<Action.Callback> {

    private final StartLesson startLesson;

    private final ActingTeacherResolver resolver;

    private final StudentQuery studentQuery;

    private final StudentDictionarySupport studentDictionarySupport;

    private final ActiveLessonSupport activeLessonSupport;

    private final CallbackDispatcher dispatcher;

    public ActionCbStudentOptionsTransition(StartLesson startLesson, ActingTeacherResolver resolver,
            StudentQuery studentQuery, StudentDictionarySupport studentDictionarySupport,
            ActiveLessonSupport activeLessonSupport) {
        this.startLesson = startLesson;
        this.resolver = resolver;
        this.studentQuery = studentQuery;
        this.studentDictionarySupport = studentDictionarySupport;
        this.activeLessonSupport = activeLessonSupport;
        this.dispatcher = CallbackDispatcher.builder()
                .exact(Callbacks.START_LESSON, (chat, callback) -> startLesson(chat, callback.messageId()))
                .exact(Callbacks.DETAILS, (chat, callback) -> getStudentDetails(chat, callback.messageId()))
                .exact(Callbacks.DICTIONARY, (chat, callback) -> openDictionary(chat, callback.messageId()))
                .exact(Callbacks.EXERCISE, (chat, callback) -> defineExerciseType(chat, callback.messageId()))
                .exact(Callbacks.BACK, (chat, callback) -> studentsListEdit(chat, callback.messageId()))
                .build();
    }

    @Override
    public ActionResult transit(Chat chat, Action.Callback callback) {
        return dispatcher.dispatch(chat, callback);
    }

    private ActionResult defineExerciseType(Chat chat, int messageId) {
        chat.updateState(ChatState.AWAITING_EXERCISE_TYPE);
        return ExerciseView.exerciseTypeEdit(messageId);
    }

    private ActionResult getStudentDetails(Chat chat, int messageId) {
        chat.updateState(ChatState.STUDENT_DETAILS);
        return StudentSupport.studentDetails(studentQuery, chat, messageId);
    }

    private ActionResult openDictionary(Chat chat, int messageId) {
        chat.updateState(ChatState.STUDENT_DICTIONARY);
        chat.put(DICTIONARY_PAGE, 0);
        return studentDictionarySupport.render(chat, messageId);
    }

    private ActionResult startLesson(Chat chat, int messageId) {
        var studentId = StudentSupport.selectedStudentId(chat);
        var name = chat.getOrDefault(SELECTED_STUDENT_NAME, String.class, "?");

        var activeLesson = activeLessonOf(chat, studentId);
        if (activeLesson.isPresent()) {
            log.info("Resuming active lesson {} for student {}", activeLesson.get().lessonId(), studentId);
            return activeLessonSupport.resume(chat, activeLesson.get(), messageId);
        }

        try {
            var lessonId = startLesson.execute(new StartLessonCommand(studentId, LESSON.formatted(name)));
            chat.put(ACTIVE_LESSON_ID, lessonId.value().toString());
            chat.updateState(ChatState.IN_LESSON);
            log.info("Lesson {} started for student {}", lessonId, studentId);

            return LessonView.lessonKeyboard(LESSON_STARTED.formatted(name), messageId);
        } catch (ActiveLessonAlreadyExistsException e) {
            log.warn("Lesson start rejected, active lesson already exists for student {}: {}", studentId,
                    e.getMessage());
            var resumed = activeLessonOf(chat, studentId);
            if (resumed.isPresent()) {
                return activeLessonSupport.resume(chat, resumed.get(), messageId);
            }
            return new ActionResult.TextResponse(LESSON_NOT_AVAILABLE);
        }
    }

    private Optional<ActiveLesson> activeLessonOf(Chat chat, StudentId studentId) {
        return activeLessonSupport.activeLessons(chat).stream()
                .filter(lesson -> lesson.studentId().equals(studentId))
                .findFirst();
    }

    private ActionResult studentsListEdit(Chat chat, int messageId) {
        chat.updateState(ChatState.STUDENTS_LIST);

        var studentIds = resolver.actingStudentIds(chat, chat.getId().chatId());

        if (studentIds.isEmpty()) {
            return new ActionResult.EditMessageText(messageId, NO_STUDENTS, List.of());
        }

        var students = studentQuery.findStudentsByIds(studentIds);
        return StudentView.listEdit(messageId, students);
    }

}
