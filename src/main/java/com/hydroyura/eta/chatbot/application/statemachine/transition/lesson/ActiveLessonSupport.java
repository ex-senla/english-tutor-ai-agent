package com.hydroyura.eta.chatbot.application.statemachine.transition.lesson;

import com.hydroyura.eta.chatbot.application.statemachine.transition.ActingTeacherResolver;
import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.chat.Chat;
import com.hydroyura.eta.chatbot.domain.chat.ChatState;
import com.hydroyura.eta.chatbot.view.lesson.ActiveLessonEntry;
import com.hydroyura.eta.chatbot.view.lesson.LessonView;
import com.hydroyura.eta.dictionary.api.dictionary.FindWords;
import com.hydroyura.eta.dictionary.api.word.WordProjection;
import com.hydroyura.eta.shared.api.DomainException;
import com.hydroyura.eta.student.api.lesson.ActiveLessonSummary;
import com.hydroyura.eta.student.api.lesson.EndLesson;
import com.hydroyura.eta.student.api.lesson.EndLessonCommand;
import com.hydroyura.eta.student.api.lesson.FindActiveLesson;
import com.hydroyura.eta.student.api.student.StudentId;
import com.hydroyura.eta.student.api.student.StudentInfo;
import com.hydroyura.eta.student.api.student.StudentQuery;
import java.time.Duration;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.ACTIVE_LESSON_ID;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.ADMIN_SESSION_KEYS;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.SELECTED_STUDENT_ID;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.SELECTED_STUDENT_NAME;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.TEACHER_BOUND_KEYS;
import static com.hydroyura.eta.chatbot.view.Messages.LESSON_RESUMED;

/**
 * Единая логика активных уроков действующего учителя: выборка, возобновление и завершение
 * (design D8). Все потребители (главное меню, выбор цели завершения, callback {@code lesson:*},
 * кнопка {@code ▶ Start Lesson}) идут через этот помощник.
 */
@Slf4j
@Component
public class ActiveLessonSupport {

    private final ActingTeacherResolver resolver;

    private final FindActiveLesson findActiveLesson;

    private final EndLesson endLesson;

    private final StudentQuery studentQuery;

    private final FindWords findWords;

    public ActiveLessonSupport(ActingTeacherResolver resolver, FindActiveLesson findActiveLesson,
            EndLesson endLesson, StudentQuery studentQuery, FindWords findWords) {
        this.resolver = resolver;
        this.findActiveLesson = findActiveLesson;
        this.endLesson = endLesson;
        this.studentQuery = studentQuery;
        this.findWords = findWords;
    }

    /**
     * Активные уроки учеников действующего учителя, порядок — {@code startedAt ASC}.
     * Уроки без найденного имени (удалённый ученик) отбрасываются. Сбой резолвера
     * (повреждённый {@code actingTeacherId}) деградирует в пустой список без исключения.
     */
    public List<ActiveLesson> activeLessons(Chat chat) {
        Set<StudentId> studentIds;
        try {
            studentIds = resolver.actingStudentIds(chat, chat.getId().chatId());
        } catch (DomainException e) {
            log.warn("Cannot resolve acting teacher for chat {}: {}", chat.getId().chatId(), e.getMessage());
            return List.of();
        }
        if (studentIds == null || studentIds.isEmpty()) {
            return List.of();
        }

        var summaries = findActiveLesson.findActiveByStudentIds(studentIds);
        if (summaries.isEmpty()) {
            return List.of();
        }

        var namesById = studentQuery.findStudentsByIds(summaries.stream()
                .map(ActiveLessonSummary::studentId)
                .collect(Collectors.toSet()))
                .stream()
                .collect(Collectors.toMap(StudentInfo::id, StudentInfo::name));

        return summaries.stream()
                .filter(summary -> namesById.containsKey(summary.studentId()))
                .map(summary -> new ActiveLesson(summary.lessonId(), summary.studentId(),
                        namesById.get(summary.studentId())))
                .toList();
    }

    /**
     * Возвращает чат в {@code IN_LESSON} активного урока, очищая ключи прерванного флоу.
     */
    public ActionResult resume(Chat chat, ActiveLesson lesson, Integer cleanupMessageId) {
        clearTeacherFlowKeys(chat);
        chat.put(SELECTED_STUDENT_ID, lesson.studentId().value().toString());
        chat.put(SELECTED_STUDENT_NAME, lesson.studentName());
        chat.put(ACTIVE_LESSON_ID, lesson.lessonId().value().toString());
        chat.updateState(ChatState.IN_LESSON);
        log.info("Lesson {} resumed for student {}", lesson.lessonId(), lesson.studentId());
        return LessonView.lessonKeyboard(LESSON_RESUMED.formatted(lesson.studentName()), cleanupMessageId);
    }

    /**
     * Завершает урок, показывает сводку LES-06, переводит чат в {@code STUDENT_OPTIONS}
     * завершённого ученика и очищает ключи прерванного флоу.
     */
    public ActionResult finish(Chat chat, ActiveLesson lesson, Integer cleanupMessageId) {
        var result = endLesson.execute(new EndLessonCommand(lesson.lessonId()));
        log.info("Lesson {} ended for student {}", lesson.lessonId(), lesson.studentId());

        var dictionaryId = studentQuery.getDictionaryId(lesson.studentId())
                .orElseThrow(() -> new IllegalStateException("No dictionary for student " + lesson.studentId()));

        var wordValues = findWords.findByDictionaryId(dictionaryId).stream()
                .filter(word -> result.wordInfoIds().contains(word.id()))
                .map(WordProjection::value)
                .toList();

        var date = DateTimeFormatter.ofPattern("dd.MM.yyyy")
                .withZone(ZoneId.systemDefault())
                .format(result.startedAt());
        var duration = Duration.between(result.startedAt(), result.endedAt()).toMinutes();

        clearTeacherFlowKeys(chat);
        chat.put(SELECTED_STUDENT_ID, lesson.studentId().value().toString());
        chat.put(SELECTED_STUDENT_NAME, lesson.studentName());
        chat.updateState(ChatState.STUDENT_OPTIONS);
        return LessonView.finishMenuWithKeyBoard(date, duration, wordValues, lesson.studentName(), cleanupMessageId);
    }

    /**
     * Единая view-проекция активного урока для блока меню и экрана выбора цели завершения.
     */
    public static ActiveLessonEntry toEntry(ActiveLesson lesson) {
        return new ActiveLessonEntry(lesson.lessonId().value().toString(), lesson.studentName());
    }

    private static void clearTeacherFlowKeys(Chat chat) {
        chat.removeAll(TEACHER_BOUND_KEYS);
        chat.removeAll(ADMIN_SESSION_KEYS);
    }
}
