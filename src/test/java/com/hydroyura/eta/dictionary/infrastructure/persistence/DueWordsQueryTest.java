package com.hydroyura.eta.dictionary.infrastructure.persistence;

import com.hydroyura.eta.PostgresIntegrationTestBase;
import com.hydroyura.eta.dictionary.api.dictionary.DictionaryId;
import com.hydroyura.eta.dictionary.api.dictionary.FindDueWords;
import com.hydroyura.eta.dictionary.api.word.PartOfSpeech;
import com.hydroyura.eta.dictionary.api.word.WordInfoId;
import com.hydroyura.eta.dictionary.domain.dictionary.Dictionary;
import com.hydroyura.eta.dictionary.domain.dictionary.DictionaryRepository;
import com.hydroyura.eta.dictionary.domain.dictionary.exception.DictionaryNotFoundException;
import com.hydroyura.eta.dictionary.domain.word.Word;
import com.hydroyura.eta.dictionary.domain.word.WordInfo;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Интеграционные проверки read-порта due-слов (issue #102, design D4): один SQL с
 * {@code LEFT JOIN FETCH} переводов без дублей, фильтр {@code <=}, порядок и проекция.
 */
class DueWordsQueryTest extends PostgresIntegrationTestBase {

    private static final LocalDate TODAY = LocalDate.of(2026, 3, 10);

    @Autowired
    private DictionaryRepository dictionaryRepository;

    @Autowired
    private FindDueWords findDueWords;

    @Test
    void shouldUseSingleQueryWithoutDuplicatesForWordsWithManyTranslations() {
        var dictionaryId = DictionaryId.generate();
        var dictionary = new Dictionary(dictionaryId, new HashSet<>(), "Dict");
        var multi = WordInfo.restore(WordInfoId.generate(), new Word("travel"), List.of("путешествие", "поездка",
                "путь"),
                PartOfSpeech.NOUN, 10, 0, 0, TODAY.minusDays(1));
        dictionary.addWord(multi);
        dictionary.addWord(WordInfo.restore(WordInfoId.generate(), new Word("apple"), List.of("яблоко"),
                PartOfSpeech.NOUN, 10, 0, 0, TODAY));
        dictionary.addWord(WordInfo.restore(WordInfoId.generate(), new Word("Boat"), List.of("лодка"),
                PartOfSpeech.NOUN, 10, 0, 0, TODAY));
        dictionary.addWord(WordInfo.restore(WordInfoId.generate(), new Word("future"), List.of("будущее"),
                PartOfSpeech.NOUN, 10, 0, 0, TODAY.plusDays(1)));
        dictionaryRepository.save(dictionary);

        clearSession();
        var window = measureWindow(() -> {
            var due = findDueWords.execute(dictionaryId, TODAY);
            assertThat(due.total()).isEqualTo(3);
            // порядок: дата ↑, значение без учёта регистра ↑ («apple» < «Boat» по регистронезависимому сравнению)
            assertThat(due.words()).extracting(w -> w.value())
                    .containsExactly("travel", "apple", "Boat");
            assertThat(due.words().getFirst().translations())
                    .containsExactly("путешествие", "поездка", "путь");
        });

        assertThat(window.prepare()).isEqualTo(1);
        assertThat(window.lazyFetches()).isZero();
    }

    @Test
    void shouldReturnEmptyForNoDueWordsAndThrowForUnknownDictionary() {
        var dictionaryId = DictionaryId.generate();
        dictionaryRepository.save(new Dictionary(dictionaryId, new HashSet<>(Set.of(
                WordInfo.restore(WordInfoId.generate(), new Word("future"), List.of("будущее"),
                        PartOfSpeech.NOUN, 10, 0, 0, TODAY.plusDays(1)))), "Dict"));

        clearSession();
        var due = findDueWords.execute(dictionaryId, TODAY);
        assertThat(due.words()).isEmpty();
        assertThat(due.total()).isZero();

        assertThatThrownBy(() -> findDueWords.execute(DictionaryId.generate(), TODAY))
                .isInstanceOf(DictionaryNotFoundException.class);
    }
}
