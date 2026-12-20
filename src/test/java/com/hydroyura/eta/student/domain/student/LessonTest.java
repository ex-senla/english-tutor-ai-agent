package com.hydroyura.eta.student.domain.student;

import com.hydroyura.eta.dictionary.api.word.WordInfoId;
import com.hydroyura.eta.student.api.lesson.LessonId;
import com.hydroyura.eta.student.api.student.StudentId;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class LessonTest {

    @Test
    void shouldStartLesson() {
        var lesson = Lesson.start(LessonId.generate(), StudentId.generate(), "Lesson 1");

        assertThat(lesson.getStatus()).isEqualTo(LessonStatus.ACTIVE);
        assertThat(lesson.getStartedAt()).isNotNull();
        assertThat(lesson.getEndedAt()).isNull();
        assertThat(lesson.getWordInfoIds()).isEmpty();
    }

    @Test
    void shouldAddWordToActiveLesson() {
        var lesson = Lesson.start(LessonId.generate(), StudentId.generate(), "Lesson 1");
        var wordId = WordInfoId.generate();

        lesson.addWord(wordId);

        assertThat(lesson.getWordInfoIds()).contains(wordId);
    }

    @Test
    void shouldKeepAddedWordsInOrder() {
        var lesson = Lesson.start(LessonId.generate(), StudentId.generate(), "Lesson 1");
        var wordA = WordInfoId.generate();
        var wordB = WordInfoId.generate();
        var wordC = WordInfoId.generate();

        lesson.addWord(wordA);
        lesson.addWord(wordB);
        lesson.addWord(wordC);

        assertThat(lesson.getWordInfoIds()).containsExactly(wordA, wordB, wordC);
    }

    @Test
    void shouldIgnoreRepeatedAddOfExistingWord() {
        var lesson = Lesson.start(LessonId.generate(), StudentId.generate(), "Lesson 1");
        var wordA = WordInfoId.generate();
        var wordB = WordInfoId.generate();

        lesson.addWord(wordA);
        lesson.addWord(wordB);
        lesson.addWord(wordA);

        assertThat(lesson.getWordInfoIds()).containsExactly(wordA, wordB);
        assertThat(lesson.getWordInfoIds()).hasSize(2);
    }

    @Test
    void shouldReturnUnmodifiableSnapshotOfWords() {
        var lesson = Lesson.start(LessonId.generate(), StudentId.generate(), "Lesson 1");
        var wordA = WordInfoId.generate();
        var wordB = WordInfoId.generate();
        lesson.addWord(wordA);

        var snapshot = lesson.getWordInfoIds();
        assertThatThrownBy(() -> snapshot.add(wordB)).isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(snapshot::clear).isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> snapshot.set(0, wordB)).isInstanceOf(UnsupportedOperationException.class);

        lesson.addWord(wordB);
        assertThat(snapshot).containsExactly(wordA);
        assertThat(lesson.getWordInfoIds()).containsExactly(wordA, wordB);
    }

    @Test
    void shouldRestoreWordsWithGivenOrder() {
        var wordA = WordInfoId.generate();
        var wordB = WordInfoId.generate();
        var wordC = WordInfoId.generate();

        var lesson = Lesson.restore(LessonId.generate(), StudentId.generate(), "Lesson 1",
                List.of(wordB, wordA), LessonStatus.ACTIVE, null, null);
        lesson.addWord(wordC);

        assertThat(lesson.getWordInfoIds()).containsExactly(wordB, wordA, wordC);
    }

    @Test
    void shouldDeduplicateRestoredWordsKeepingFirstOccurrence() {
        var wordA = WordInfoId.generate();
        var wordB = WordInfoId.generate();

        var lesson = Lesson.restore(LessonId.generate(), StudentId.generate(), "Lesson 1",
                List.of(wordA, wordB, wordA), LessonStatus.ACTIVE, null, null);

        assertThat(lesson.getWordInfoIds()).containsExactly(wordA, wordB);
    }

    @Test
    void shouldRestoreEmptyWordListAndAllowAdding() {
        var wordA = WordInfoId.generate();
        var lesson = Lesson.restore(LessonId.generate(), StudentId.generate(), "Lesson 1",
                List.of(), LessonStatus.ACTIVE, null, null);

        assertThat(lesson.getWordInfoIds()).isEmpty();
        lesson.addWord(wordA);
        assertThat(lesson.getWordInfoIds()).containsExactly(wordA);
    }

    @Test
    void shouldRestoreLongNonAlphabeticalOrder() {
        var words = new ArrayList<WordInfoId>();
        for (int i = 0; i < 12; i++) {
            words.add(WordInfoId.generate());
        }
        var ordered = new ArrayList<>(words.subList(6, 12));
        ordered.addAll(words.subList(0, 6));

        var lesson = Lesson.restore(LessonId.generate(), StudentId.generate(), "Lesson 1",
                ordered, LessonStatus.ACTIVE, null, null);

        assertThat(lesson.getWordInfoIds()).containsExactlyElementsOf(ordered);
        assertThat(lesson.getWordInfoIds()).doesNotHaveDuplicates();
    }

    @Test
    void shouldNotShareMutableListWithRestoreArgument() {
        var wordA = WordInfoId.generate();
        var wordB = WordInfoId.generate();
        var wordC = WordInfoId.generate();
        var source = new ArrayList<>(List.of(wordA, wordB));

        var lesson = Lesson.restore(LessonId.generate(), StudentId.generate(), "Lesson 1",
                source, LessonStatus.ACTIVE, null, null);
        source.clear();
        source.add(wordC);

        assertThat(lesson.getWordInfoIds()).containsExactly(wordA, wordB);
    }

    @Test
    void shouldRejectNullWordsOnRestoreAndAdd() {
        assertThatThrownBy(() -> Lesson.restore(LessonId.generate(), StudentId.generate(), "Lesson 1",
                null, LessonStatus.ACTIVE, null, null))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> Lesson.restore(LessonId.generate(), StudentId.generate(), "Lesson 1",
                java.util.Arrays.asList(WordInfoId.generate(), null), LessonStatus.ACTIVE, null, null))
                .isInstanceOf(NullPointerException.class);

        var lesson = Lesson.start(LessonId.generate(), StudentId.generate(), "Lesson 1");
        assertThatThrownBy(() -> lesson.addWord(null)).isInstanceOf(NullPointerException.class);
        assertThat(lesson.getWordInfoIds()).isEmpty();
    }

    @Test
    void shouldNotAddWordToEndedLesson() {
        var lesson = Lesson.start(LessonId.generate(), StudentId.generate(), "Lesson 1");
        var wordA = WordInfoId.generate();
        lesson.addWord(wordA);
        lesson.end();

        assertThatThrownBy(() -> lesson.addWord(WordInfoId.generate()))
                .isInstanceOf(IllegalStateException.class);
        assertThat(lesson.getWordInfoIds()).containsExactly(wordA);
    }

    @Test
    void shouldEndLesson() {
        var lesson = Lesson.start(LessonId.generate(), StudentId.generate(), "Lesson 1");

        lesson.end();

        assertThat(lesson.getStatus()).isEqualTo(LessonStatus.ENDED);
        assertThat(lesson.getEndedAt()).isNotNull();
    }

    @Test
    void shouldNotEndAlreadyEndedLesson() {
        var lesson = Lesson.start(LessonId.generate(), StudentId.generate(), "Lesson 1");
        lesson.end();

        assertThatThrownBy(lesson::end)
                .isInstanceOf(IllegalStateException.class);
    }
}
