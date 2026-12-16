package com.hydroyura.eta.chatbot.application.statemachine.transition;

import com.hydroyura.eta.chatbot.application.statemachine.transition.lesson.ActiveLessonSupport;
import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.dictionary.api.dictionary.FindWords;
import com.hydroyura.eta.student.api.lesson.ActiveLessonSummary;
import com.hydroyura.eta.student.api.lesson.EndLesson;
import com.hydroyura.eta.student.api.lesson.FindActiveLesson;
import com.hydroyura.eta.student.api.lesson.LessonId;
import com.hydroyura.eta.student.api.student.StudentId;
import com.hydroyura.eta.student.api.student.StudentInfo;
import com.hydroyura.eta.student.api.student.StudentQuery;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Собирает реальные {@link ActiveLessonSupport} и {@link StudentOptionsSupport} поверх моков портов
 * активных уроков — для юнит-тестов точек рендера меню ученика (issue #153, design D10).
 */
public final class StudentOptionsTestFixture {

    private StudentOptionsTestFixture() {
    }

    public static Builder chat(long chatId) {
        return new Builder(chatId);
    }

    /**
     * Inline-клавиатура экрана меню ученика из любого варианта ответа ({@code options},
     * {@code optionsFresh}, {@code keyboard}).
     */
    public static List<List<ActionResult.InlineButton>> keyboardOf(ActionResult result) {
        return switch (result) {
            case ActionResult.EditMessageText edit -> edit.keyboard();
            case ActionResult.TextWithInlineKeyboard inline -> inline.keyboard();
            case ActionResult.SendDocuments documents -> documents.keyboard();
            default -> throw new IllegalArgumentException("Экран без inline-клавиатуры: " + result);
        };
    }

    /**
     * Подпись первой кнопки меню ученика (кнопка запуска/продолжения урока).
     */
    public static String lessonButtonLabel(ActionResult result) {
        return keyboardOf(result).get(0).get(0).text();
    }

    /**
     * Callback-данные первой кнопки меню ученика (кнопка запуска/продолжения урока).
     */
    public static String lessonButtonCallbackData(ActionResult result) {
        return keyboardOf(result).get(0).get(0).callbackData();
    }

    public static final class Builder {

        private final long chatId;

        private final Map<StudentId, String> teacherStudents = new LinkedHashMap<>();

        private final Map<StudentId, LessonId> activeLessons = new LinkedHashMap<>();

        private Builder(long chatId) {
            this.chatId = chatId;
        }

        /**
         * Ученик учителя текущего чата (его id возвращает {@code ChatTeacherResolver.studentIds},
         * имя — {@code StudentQuery.findStudentsByIds}).
         */
        public Builder student(StudentId studentId, String name) {
            teacherStudents.put(studentId, name);
            return this;
        }

        /**
         * Активный урок, который порт {@code FindActiveLesson} возвращает для ученика. Ученик может
         * быть не указан среди учеников чата — тогда это урок удалённого или чужого ученика.
         */
        public Builder activeLesson(StudentId studentId, LessonId lessonId) {
            activeLessons.put(studentId, lessonId);
            return this;
        }

        public StudentOptionsSupport build() {
            return new StudentOptionsSupport(activeLessonSupport());
        }

        public ActiveLessonSupport activeLessonSupport() {
            var resolver = mock(ChatTeacherResolver.class);
            var findActiveLesson = mock(FindActiveLesson.class);
            var studentQuery = mock(StudentQuery.class);
            when(resolver.studentIds(chatId)).thenReturn(Set.copyOf(teacherStudents.keySet()));
            when(findActiveLesson.findActiveByStudentIds(any())).thenReturn(activeLessons.entrySet().stream()
                    .map(entry -> new ActiveLessonSummary(entry.getValue(), entry.getKey(),
                            Instant.parse("2026-01-01T10:00:00Z")))
                    .toList());
            when(studentQuery.findStudentsByIds(any())).thenReturn(teacherStudents.entrySet().stream()
                    .map(entry -> new StudentInfo(entry.getKey(), entry.getValue()))
                    .toList());
            return new ActiveLessonSupport(resolver, findActiveLesson, mock(EndLesson.class), studentQuery,
                    mock(FindWords.class));
        }
    }
}
