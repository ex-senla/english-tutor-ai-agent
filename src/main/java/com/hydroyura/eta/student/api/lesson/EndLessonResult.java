package com.hydroyura.eta.student.api.lesson;

import com.hydroyura.eta.dictionary.api.word.WordInfoId;
import java.time.Instant;
import java.util.List;

public record EndLessonResult(
        Instant startedAt,
        Instant endedAt,
        List<WordInfoId> wordInfoIds
) {

    public EndLessonResult {
        wordInfoIds = List.copyOf(wordInfoIds);
    }
}
