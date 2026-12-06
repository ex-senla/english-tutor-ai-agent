package com.hydroyura.eta.student.application.usecase;

import com.hydroyura.eta.student.api.lesson.AddWordToLessonCommand;
import com.hydroyura.eta.student.api.lesson.LessonNotFoundException;
import com.hydroyura.eta.student.domain.student.LessonRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.transaction.annotation.Transactional;

/**
 * Одна транзакционная попытка добавления слова в урок.
 */
@RequiredArgsConstructor
@Transactional
public class AddWordToLessonAttempt {

    private final LessonRepository lessonRepository;

    public void execute(AddWordToLessonCommand cmd) {
        var lesson = lessonRepository.findById(cmd.lessonId())
                .orElseThrow(() -> new LessonNotFoundException(cmd.lessonId()));

        lesson.addWord(cmd.wordInfoId());
        lessonRepository.save(lesson);
    }
}
