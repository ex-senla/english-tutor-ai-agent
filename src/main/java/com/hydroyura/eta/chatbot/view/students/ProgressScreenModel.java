package com.hydroyura.eta.chatbot.view.students;

import com.hydroyura.eta.chatbot.domain.chat.ProgressPeriod;
import com.hydroyura.eta.student.api.student.CefrLevel;
import com.hydroyura.eta.student.api.student.ProgressDynamics;
import com.hydroyura.eta.student.api.student.ProgressLessonSummary;
import com.hydroyura.eta.student.api.student.ProgressWord;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Модель экрана прогресса ученика для view-слоя: отчёт за период и текущая страница уроков.
 */
public record ProgressScreenModel(
        String studentName,
        CefrLevel level,
        ProgressPeriod period,
        Optional<Instant> from,
        Instant to,
        ProgressDynamics dynamics,
        List<ProgressWord> learnedWords,
        List<ProgressLessonSummary> pageLessons,
        int page,
        int totalPages
) {

    public ProgressScreenModel {
        Objects.requireNonNull(studentName, "studentName must not be null");
        Objects.requireNonNull(level, "level must not be null");
        Objects.requireNonNull(period, "period must not be null");
        Objects.requireNonNull(from, "from must not be null");
        Objects.requireNonNull(to, "to must not be null");
        Objects.requireNonNull(dynamics, "dynamics must not be null");
        learnedWords = List.copyOf(Objects.requireNonNull(learnedWords, "learnedWords must not be null"));
        pageLessons = List.copyOf(Objects.requireNonNull(pageLessons, "pageLessons must not be null"));
    }
}
