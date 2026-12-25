package com.hydroyura.eta.chatbot.view;

import com.hydroyura.eta.chatbot.domain.action.Action;
import com.hydroyura.eta.chatbot.domain.chat.ProgressPeriod;
import com.hydroyura.eta.chatbot.view.admin.AdminView;
import com.hydroyura.eta.chatbot.view.students.ProgressScreenModel;
import com.hydroyura.eta.chatbot.view.exercise.TopicSelectionView;
import com.hydroyura.eta.chatbot.view.lesson.ActiveLessonEntry;
import com.hydroyura.eta.dictionary.api.dictionary.DictionaryStats;
import com.hydroyura.eta.dictionary.api.word.PartOfSpeech;
import com.hydroyura.eta.dictionary.api.word.ReviewWordProjection;
import com.hydroyura.eta.dictionary.api.word.WordInfoId;
import com.hydroyura.eta.dictionary.api.word.WordProjection;
import com.hydroyura.eta.dictionary.api.word.WordStatus;
import com.hydroyura.eta.exercise.api.exercise.CatalogTopic;
import com.hydroyura.eta.exercise.api.exercise.ExerciseDto;
import com.hydroyura.eta.exercise.api.exercise.ExerciseFeedbackOverview;
import com.hydroyura.eta.exercise.api.exercise.ExerciseId;
import com.hydroyura.eta.exercise.api.exercise.ExerciseItem;
import com.hydroyura.eta.exercise.api.exercise.ExerciseType;
import com.hydroyura.eta.exercise.api.exercise.FeedbackAggregateView;
import com.hydroyura.eta.exercise.api.exercise.FeedbackBadView;
import com.hydroyura.eta.exercise.api.exercise.AccessTier;
import com.hydroyura.eta.exercise.api.exercise.TopicView;
import com.hydroyura.eta.exercise.domain.exercise.ExerciseStatus;
import com.hydroyura.eta.student.api.lesson.LessonId;
import com.hydroyura.eta.student.api.student.CefrLevel;
import com.hydroyura.eta.student.api.student.LessonProgressDetails;
import com.hydroyura.eta.student.api.student.ProgressDynamics;
import com.hydroyura.eta.student.api.student.ProgressLessonSummary;
import com.hydroyura.eta.student.api.student.ProgressWord;
import com.hydroyura.eta.student.api.student.StudentDetails;
import com.hydroyura.eta.student.api.student.StudentId;
import com.hydroyura.eta.student.api.student.StudentInfo;
import com.hydroyura.eta.support.api.support.SupportAuthor;
import com.hydroyura.eta.support.api.support.SupportMessageInfo;
import com.hydroyura.eta.support.api.support.SupportThreadHistory;
import com.hydroyura.eta.support.api.support.SupportThreadId;
import com.hydroyura.eta.support.api.support.SupportThreadInfo;
import com.hydroyura.eta.teacher.api.teacher.TeacherId;
import com.hydroyura.eta.teacher.api.teacher.TeacherInfo;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Фикстуры аргументов фабрик view-слоя для структурного гарда R10 (issue #151, design D8).
 *
 * <p>Параметры подобраны так, чтобы экран показывал максимальный набор кнопок: пагинация в обе
 * стороны ({@code page = 1}, {@code totalPages = 3}), необязательные кнопки включены
 * ({@code hasMatched = true}, слово {@code LEARNED}, узлы с разными {@code leaf},
 * непустые списки). Это закрывает все условные ветви кнопок (G4 F7, TP-53).</p>
 */
final class ScreenFixtures {

    static final int PAGE = 1;

    static final int TOTAL_PAGES = 3;

    static final int PAGE_SIZE_LIMIT = 10;

    private ScreenFixtures() {
    }

    static List<StudentInfo> students() {
        return List.of(
                new StudentInfo(StudentId.generate(), "Анна"),
                new StudentInfo(StudentId.generate(), "Борис"));
    }

    static StudentDetails studentDetails() {
        return new StudentDetails("Анна", new DictionaryStats(10, 3, 4, 3), true, CefrLevel.B1);
    }

    static List<WordProjection> pageWords() {
        return List.of(
                new WordProjection(WordInfoId.generate(), "apple", List.of("яблоко"), PartOfSpeech.NOUN,
                        WordStatus.LEARNED),
                new WordProjection(WordInfoId.generate(), "run", List.of("бежать"), PartOfSpeech.VERB,
                        WordStatus.IN_PROGRESS));
    }

    static List<ReviewWordProjection> reviewWords() {
        return List.of(
                new ReviewWordProjection(WordInfoId.generate(), "apple", List.of("яблоко"), PartOfSpeech.NOUN,
                        WordStatus.IN_PROGRESS, LocalDate.of(2026, 3, 10)),
                new ReviewWordProjection(WordInfoId.generate(), "run", List.of("бежать"), PartOfSpeech.VERB,
                        WordStatus.NEW, LocalDate.of(2026, 3, 9)));
    }

    static Set<String> selectedIds() {
        return Set.of(pageWords().get(0).id().value().toString());
    }

    static List<TopicView> topicNodes() {
        return List.of(
                new TopicView("present", "Present", "Настоящее", false, null, List.of()),
                new TopicView("past-simple", "Past Simple", "Прошедшее", true, AccessTier.FREE,
                        List.of("A1", "A2", "B1")));
    }

    static List<TopicSelectionView.TopicButton> topicButtons() {
        return List.of(
                new TopicSelectionView.TopicButton("present-simple", "Present Simple", AccessTier.FREE),
                new TopicSelectionView.TopicButton("past-simple", "Past Simple", AccessTier.FREE));
    }

    static ExerciseDto exercise() {
        return new ExerciseDto(ExerciseId.generate(), ExerciseType.FILL_IN_THE_BLANK,
                new CatalogTopic("present-simple"), "Travel", "content", List.of("goes"),
                List.of(new ExerciseItem("She ___ to school.", List.of("goes", "go"), "goes")),
                ExerciseStatus.GENERATED);
    }

    static ExerciseFeedbackOverview feedbackOverview() {
        return new ExerciseFeedbackOverview(
                List.of(new FeedbackBadView(ExerciseId.generate(), "Tenses and Aspects › Present › Present Simple",
                        ExerciseType.FILL_IN_THE_BLANK, Instant.parse("2026-01-01T10:00:00Z"))),
                1L,
                List.of(new FeedbackAggregateView("Tenses and Aspects › Present › Present Simple",
                        ExerciseType.FILL_IN_THE_BLANK, 3L, 1L)));
    }

    static List<ActiveLessonEntry> activeLessons() {
        return List.of(
                new ActiveLessonEntry(lid(), "Анна"),
                new ActiveLessonEntry(lid(), "Борис"));
    }

    static TeacherInfo teacherInfo() {
        return new TeacherInfo(TeacherId.generate(), "Учитель", true);
    }

    static List<TeacherInfo> teachers() {
        return List.of(new TeacherInfo(TeacherId.generate(), "Анна", true),
                new TeacherInfo(TeacherId.generate(), "Борис", false));
    }

    static List<AdminView.ThreadRow> threadRows() {
        var now = Instant.now();
        return List.of(new AdminView.ThreadRow(
                new SupportThreadInfo(SupportThreadId.generate(), TeacherId.generate(), now, now), "Анна"));
    }

    static SupportThreadId threadId() {
        return SupportThreadId.generate();
    }

    static SupportThreadHistory history() {
        return new SupportThreadHistory(
                List.of(new SupportMessageInfo(SupportAuthor.TEACHER, "Привет", Instant.now())), false);
    }

    static Action.Callback callback() {
        return Action.callback("translation:0", 42);
    }

    static ProgressScreenModel progressScreenModel() {
        var words = List.of(new ProgressWord("apple", List.of("яблоко", "фрукт"), PartOfSpeech.NOUN));
        var lessons = List.of(
                new ProgressLessonSummary(LessonId.generate(), Instant.parse("2026-12-21T10:00:00Z"),
                        Instant.parse("2026-12-21T10:45:00Z"), 45, 3, words),
                new ProgressLessonSummary(LessonId.generate(), Instant.parse("2026-12-20T10:00:00Z"),
                        Instant.parse("2026-12-20T10:30:00Z"), 30, 2, words));
        var dynamics = new ProgressDynamics(10, 3, 2, new DictionaryStats(10, 3, 4, 3),
                new DictionaryStats(7, 4, 2, 1));
        return new ProgressScreenModel("Анна", CefrLevel.B1, ProgressPeriod.THIRTY_DAYS,
                Optional.of(Instant.parse("2026-11-22T00:00:00Z")), Instant.parse("2026-12-21T15:00:00Z"),
                dynamics, words, lessons, PAGE, TOTAL_PAGES);
    }

    static LessonProgressDetails lessonProgressDetails() {
        return new LessonProgressDetails(LessonId.generate(), Instant.parse("2026-12-21T10:00:00Z"),
                Instant.parse("2026-12-21T10:45:00Z"), 45,
                List.of(new ProgressWord("apple", List.of("яблоко"), PartOfSpeech.NOUN)));
    }

    static String lid() {
        return java.util.UUID.randomUUID().toString();
    }
}
