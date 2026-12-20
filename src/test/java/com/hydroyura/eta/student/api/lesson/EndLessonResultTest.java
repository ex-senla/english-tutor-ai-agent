package com.hydroyura.eta.student.api.lesson;

import com.hydroyura.eta.dictionary.api.word.WordInfoId;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class EndLessonResultTest {

    private static final Instant STARTED_AT = Instant.parse("2026-12-14T10:00:00Z");

    private static final Instant ENDED_AT = Instant.parse("2026-12-14T10:30:00Z");

    @Test
    void shouldKeepWordOrderAndBeUnmodifiable() {
        var wordA = WordInfoId.generate();
        var wordB = WordInfoId.generate();
        var wordC = WordInfoId.generate();
        var source = new ArrayList<>(List.of(wordA, wordB, wordC));

        var result = new EndLessonResult(STARTED_AT, ENDED_AT, source);
        source.clear();

        assertThat(result.wordInfoIds()).containsExactly(wordA, wordB, wordC);
        assertThat(result.wordInfoIds()).isInstanceOf(List.class).isNotInstanceOf(Set.class);
        assertThatThrownBy(() -> result.wordInfoIds().add(wordA))
                .isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void shouldRejectNullListAndNullElements() {
        assertThatThrownBy(() -> new EndLessonResult(STARTED_AT, ENDED_AT, null))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new EndLessonResult(STARTED_AT, ENDED_AT,
                java.util.Arrays.asList(WordInfoId.generate(), null)))
                .isInstanceOf(NullPointerException.class);
    }
}
