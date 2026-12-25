package com.hydroyura.eta.student.application.usecase;

import com.hydroyura.eta.dictionary.api.dictionary.FindWordProgress;
import com.hydroyura.eta.dictionary.api.dictionary.FindWords;
import com.hydroyura.eta.dictionary.api.dictionary.WordProgressQuery;
import com.hydroyura.eta.dictionary.api.word.WordInfoId;
import com.hydroyura.eta.dictionary.api.word.WordProjection;
import com.hydroyura.eta.student.api.lesson.LessonId;
import com.hydroyura.eta.student.api.student.FindStudentProgress;
import com.hydroyura.eta.student.api.student.FindStudentProgressQuery;
import com.hydroyura.eta.student.api.student.LessonProgressDetails;
import com.hydroyura.eta.student.api.student.ProgressDynamics;
import com.hydroyura.eta.student.api.student.ProgressLessonSummary;
import com.hydroyura.eta.student.api.student.ProgressWord;
import com.hydroyura.eta.student.api.student.StudentId;
import com.hydroyura.eta.student.api.student.StudentProgressReport;
import com.hydroyura.eta.student.domain.student.Lesson;
import com.hydroyura.eta.student.domain.student.LessonRepository;
import com.hydroyura.eta.student.domain.student.Student;
import com.hydroyura.eta.student.domain.student.StudentRepository;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.transaction.annotation.Transactional;

/**
 * Read-модель отчёта о прогрессе ученика и детализации завершённого урока. Число SQL-запросов
 * константно относительно числа уроков и слов (без N+1): уроки периода читаются одним запросом
 * со словами, срезы словаря — проекциями {@link FindWordProgress}.
 */
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class StudentProgressQueryService implements FindStudentProgress {

    private final StudentRepository studentRepository;

    private final LessonRepository lessonRepository;

    private final FindWordProgress findWordProgress;

    private final FindWords findWords;

    @Override
    public Optional<StudentProgressReport> findReport(FindStudentProgressQuery query) {
        Objects.requireNonNull(query, "query must not be null");
        return studentRepository.findById(query.studentId())
                .map(student -> buildReport(student, query));
    }

    @Override
    public Optional<LessonProgressDetails> findLesson(StudentId studentId, LessonId lessonId) {
        Objects.requireNonNull(studentId, "studentId must not be null");
        Objects.requireNonNull(lessonId, "lessonId must not be null");
        return studentRepository.findById(studentId)
                .flatMap(student -> lessonRepository.findEndedByIdAndStudentId(lessonId, studentId)
                        .map(lesson -> buildLessonDetails(student, lesson)));
    }

    private StudentProgressReport buildReport(Student student, FindStudentProgressQuery query) {
        var dictionaryId = student.getDictionaryId();
        var lessons = lessonRepository.findEndedByStudentId(student.getId(), query.from(), query.to());
        var summary = findWordProgress.findProgress(
                new WordProgressQuery(dictionaryId, query.from(), query.to()));
        var projections = findWords.findByDictionaryId(dictionaryId);
        var byId = projections.stream()
                .collect(Collectors.toMap(WordProjection::id, Function.identity()));

        var learnedWords = summary.learnedWords().stream()
                .map(item -> new ProgressWord(item.value(), item.translations(), item.partOfSpeech()))
                .toList();
        var lessonSummaries = lessons.stream()
                .map(lesson -> toLessonSummary(lesson, byId))
                .toList();
        var dynamics = new ProgressDynamics(
                summary.current().totalWords(),
                summary.addedInPeriod(),
                learnedWords.size(),
                summary.current(),
                summary.atStart());
        return new StudentProgressReport(student.getName(), student.getLevel(), query.from(), query.to(),
                dynamics, learnedWords, lessonSummaries);
    }

    private ProgressLessonSummary toLessonSummary(Lesson lesson, Map<WordInfoId, WordProjection> projectionsById) {
        var words = existingWords(lesson.getWordInfoIds(), projectionsById);
        return new ProgressLessonSummary(lesson.getId(), lesson.getStartedAt(), lesson.getEndedAt(),
                durationMinutes(lesson.getStartedAt(), lesson.getEndedAt()), words.size(), words);
    }

    private LessonProgressDetails buildLessonDetails(Student student, Lesson lesson) {
        var orderedIds = lesson.getWordInfoIds();
        var projections = findWords.findByDictionaryIdAndWordIds(student.getDictionaryId(),
                Set.copyOf(orderedIds));
        var byId = projections.stream()
                .collect(Collectors.toMap(WordProjection::id, Function.identity()));
        var words = existingWords(orderedIds, byId);
        return new LessonProgressDetails(lesson.getId(), lesson.getStartedAt(), lesson.getEndedAt(),
                durationMinutes(lesson.getStartedAt(), lesson.getEndedAt()), words);
    }

    private static List<ProgressWord> existingWords(List<WordInfoId> orderedIds,
            Map<WordInfoId, WordProjection> projectionsById) {
        return orderedIds.stream()
                .map(projectionsById::get)
                .filter(Objects::nonNull)
                .map(projection -> new ProgressWord(projection.value(), projection.translations(),
                        projection.partOfSpeech()))
                .toList();
    }

    private static long durationMinutes(Instant startedAt, Instant endedAt) {
        if (startedAt == null || endedAt == null) {
            return 0L;
        }
        return Math.max(0L, Duration.between(startedAt, endedAt).toMinutes());
    }
}
