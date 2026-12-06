package com.hydroyura.eta.student.application.usecase;

import com.hydroyura.eta.student.api.lesson.EndLessonCommand;
import com.hydroyura.eta.student.api.lesson.EndLessonResult;
import com.hydroyura.eta.student.api.lesson.LessonNotFoundException;
import com.hydroyura.eta.student.domain.student.LessonRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.transaction.annotation.Transactional;

/**
 * Одна транзакционная попытка завершения урока; результат вычисляется в попытке.
 */
@RequiredArgsConstructor
@Transactional
public class EndLessonAttempt {

    private final LessonRepository lessonRepository;

    public EndLessonResult execute(EndLessonCommand cmd) {
        var lesson = lessonRepository.findById(cmd.lessonId())
                .orElseThrow(() -> new LessonNotFoundException(cmd.lessonId()));

        var startedAt = lesson.getStartedAt();
        var wordIds = lesson.getWordInfoIds();

        lesson.end();
        lessonRepository.save(lesson);

        return new EndLessonResult(startedAt, lesson.getEndedAt(), wordIds);
    }
}
