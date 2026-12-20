package com.hydroyura.eta.chatbot.application.statemachine.transition.lesson;

import com.hydroyura.eta.chatbot.application.statemachine.transition.ChatTeacherResolver;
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
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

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

    private final ChatTeacherResolver resolver;

    private final FindActiveLesson findActiveLesson;

    private final EndLesson endLesson;

    private final StudentQuery studentQuery;

    private final FindWords findWords;

    public ActiveLessonSupport(ChatTeacherResolver resolver, FindActiveLesson findActiveLesson,
            EndLesson endLesson, StudentQuery studentQuery, FindWords findWords) {
        this.resolver = resolver;
        this.findActiveLesson = findActiveLesson;
        this.endLesson = endLesson;
        this.studentQuery = studentQuery;
        this.findWords = findWords;
    }

    /**
     * Активные уроки учеников учителя текущего Telegram-чата, порядок — {@code startedAt ASC}.
     * Уроки без найденного имени (удалённый ученик) отбрасываются.
     */
    public List<ActiveLesson> activeLessons(Chat chat) {
        Set<StudentId> studentIds = resolver.studentIds(chat.getId().chatId());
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
     * Активный урок конкретного ученика среди активных уроков учителя текущего Telegram-чата —
     * единый критерий «есть активный урок» для подписи кнопки меню ученика и решения «начать или
     * возобновить» в обработчике {@code action:startlesson} (design D2).
     */
    public Optional<ActiveLesson> activeLessonOf(Chat chat, StudentId studentId) {
        return activeLessons(chat).stream()
                .filter(lesson -> lesson.studentId().equals(studentId))
                .findFirst();
    }

    /**
     * Есть ли активный урок у выбранного в контексте ученика (design D2, D3). Только чтение: чат и
     * контекст не меняются, уроки не создаются и не завершаются. Нечитаемый {@code SELECTED_STUDENT_ID}
     * (нет в контексте, пустой, не-UUID или значение неожиданного типа) и {@link DomainException}
     * резолвера учителя трактуются как «активного урока нет».
     */
    public boolean hasActiveLesson(Chat chat) {
        var studentId = selectedStudentId(chat);
        if (studentId.isEmpty()) {
            return false;
        }
        try {
            return activeLessonOf(chat, studentId.get()).isPresent();
        } catch (DomainException e) {
            log.warn("Active lesson lookup failed for chat {}: {}", chat.getId().chatId(), e.getMessage());
            return false;
        }
    }

    private Optional<StudentId> selectedStudentId(Chat chat) {
        String raw;
        try {
            raw = chat.get(SELECTED_STUDENT_ID, String.class);
        } catch (IllegalStateException e) {
            log.warn("Chat context key {} has unexpected type, treating as no selected student",
                    SELECTED_STUDENT_ID.getValue());
            return Optional.empty();
        }
        if (!StringUtils.hasText(raw)) {
            return Optional.empty();
        }
        try {
            return Optional.of(new StudentId(UUID.fromString(raw)));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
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

        var valueById = findWords.findByDictionaryId(dictionaryId).stream()
                .collect(Collectors.toMap(WordProjection::id, WordProjection::value));
        var wordValues = result.wordInfoIds().stream()
                .map(valueById::get)
                .filter(Objects::nonNull)
                .distinct()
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
