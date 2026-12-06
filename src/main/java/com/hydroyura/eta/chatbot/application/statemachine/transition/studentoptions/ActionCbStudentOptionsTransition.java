package com.hydroyura.eta.chatbot.application.statemachine.transition.studentoptions;

import com.hydroyura.eta.chatbot.domain.action.Action;
import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.chat.Chat;
import com.hydroyura.eta.chatbot.domain.chat.ChatState;
import com.hydroyura.eta.chatbot.application.config.properties.ChatbotPaginationProperties;
import com.hydroyura.eta.chatbot.application.statemachine.transition.StudentSupport;
import com.hydroyura.eta.chatbot.application.statemachine.transition.ActingTeacherResolver;
import com.hydroyura.eta.chatbot.application.statemachine.transition.Transition;
import com.hydroyura.eta.chatbot.application.statemachine.transition.studentdictionary.StudentDictionarySupport;
import com.hydroyura.eta.chatbot.view.Callbacks;
import com.hydroyura.eta.chatbot.view.exercise.ExerciseView;
import com.hydroyura.eta.chatbot.view.lesson.LessonView;
import com.hydroyura.eta.chatbot.view.students.StudentView;
import com.hydroyura.eta.dictionary.api.dictionary.FindWords;
import com.hydroyura.eta.student.api.lesson.ActiveLessonAlreadyExistsException;
import com.hydroyura.eta.student.api.lesson.StartLesson;
import com.hydroyura.eta.student.api.lesson.StartLessonCommand;
import com.hydroyura.eta.student.api.student.StudentQuery;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import java.util.List;
import java.util.Map;
import java.util.function.BiFunction;

import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.ACTIVE_LESSON_ID;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.DICTIONARY_PAGE;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.SELECTED_STUDENT_NAME;
import static com.hydroyura.eta.chatbot.view.Messages.LESSON;
import static com.hydroyura.eta.chatbot.view.Messages.LESSON_ALREADY_ACTIVE;
import static com.hydroyura.eta.chatbot.view.Messages.LESSON_STARTED;
import static com.hydroyura.eta.chatbot.view.Messages.NO_STUDENTS;
import static com.hydroyura.eta.chatbot.view.Messages.USE_BUTTONS_BELOW;

/**
 * Обрабатывает все колбэки с префиксом «action» (payload: startlesson/details/exercise/back).
 */
@Slf4j
@RequiredArgsConstructor
public class ActionCbStudentOptionsTransition implements Transition<Action.Callback> {

    private final StartLesson startLesson;

    private final ActingTeacherResolver resolver;

    private final StudentQuery studentQuery;

    private final FindWords findWords;

    private final ChatbotPaginationProperties paginationProperties;

    private final Map<String, BiFunction<Chat, Integer, ActionResult>> methodStrategy = Map.of(
            Callbacks.START_LESSON, this::startLesson,
            Callbacks.DETAILS, this::getStudentDetails,
            Callbacks.DICTIONARY, this::openDictionary,
            Callbacks.EXERCISE, this::defineExerciseType,
            Callbacks.BACK, this::studentsListEdit
    );

    @Override
    public ActionResult transit(Chat chat, Action.Callback callback) {
        var method = methodStrategy.get(callback.payload());

        if (method == null) {
            return new ActionResult.TextResponse(USE_BUTTONS_BELOW);
        }

        return method.apply(chat, callback.messageId());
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
        chat.getContext().put(DICTIONARY_PAGE.getValue(), 0);
        return new StudentDictionarySupport(studentQuery, findWords, paginationProperties)
                .render(chat, messageId);
    }

    private ActionResult startLesson(Chat chat, int messageId) {
        var studentId = StudentSupport.selectedStudentId(chat);
        var name = (String) chat.getContext().getOrDefault(SELECTED_STUDENT_NAME.getValue(), "?");

        try {
            var lessonId = startLesson.execute(new StartLessonCommand(studentId, LESSON.formatted(name)));
            chat.getContext().put(ACTIVE_LESSON_ID.getValue(), lessonId.value().toString());
            chat.updateState(ChatState.IN_LESSON);
            log.info("Lesson {} started for student {}", lessonId, studentId);

            return LessonView.lessonKeyboard(LESSON_STARTED.formatted(name), messageId);
        } catch (ActiveLessonAlreadyExistsException e) {
            log.warn("Lesson start rejected, active lesson already exists for student {}: {}", studentId,
                    e.getMessage());
            return new ActionResult.TextResponse(LESSON_ALREADY_ACTIVE);
        }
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
