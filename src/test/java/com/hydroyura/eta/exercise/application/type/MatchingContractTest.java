package com.hydroyura.eta.exercise.application.type;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.hydroyura.eta.exercise.api.exercise.ExerciseType;
import com.hydroyura.eta.exercise.api.exercise.InsufficientMatchingPairsException;
import com.hydroyura.eta.exercise.application.port.WordData;
import com.hydroyura.eta.exercise.application.validation.AnswerNormalizer;
import com.hydroyura.eta.exercise.application.validation.Violation;
import com.hydroyura.eta.exercise.application.validation.ViolationCode;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class MatchingContractTest {

    private final MatchingContract contract = new MatchingContract();

    private static WordData word(String value, String... translations) {
        return new WordData(value, List.of(translations), "NOUN");
    }

    private static Set<WordData> words(WordData... data) {
        return new LinkedHashSet<>(Arrays.asList(data));
    }

    private static Set<WordData> validWords(int count) {
        var words = new LinkedHashSet<WordData>();
        for (var i = 1; i <= count; i++) {
            words.add(word("word" + i, "translation" + i));
        }
        return words;
    }

    private List<CandidateItem> compose(Set<WordData> words) {
        return contract.composeDeterministic(words).orElseThrow();
    }

    @Test
    void shouldDeclareDeterministicTypeContract() {
        assertThat(contract.type()).isEqualTo(ExerciseType.MATCHING);
        assertThat(contract.usesLlm()).isFalse();
        assertThat(contract.promptResource()).isEmpty();
        assertThat(contract.validatesSentenceShape()).isFalse();
        assertThat(contract.validatesCefrLength()).isFalse();
        assertThat(MatchingContract.MIN_PAIRS).isEqualTo(4);
        assertThat(Arrays.stream(MatchingContract.class.getDeclaredFields()).map(java.lang.reflect.Field::getName))
                .doesNotContain("MAX_PAIRS");
    }

    @Test
    void shouldBuildFivePairsWithFirstTranslationAsAnswerAndSharedPool() {
        var input = words(word("apple", "яблоко", "плод"), word("cat", "кот"), word("dog", "собака"),
                word("book", "книга"), word("sun", "солнце"));

        var items = compose(input);

        assertThat(items).hasSize(5);
        for (var item : items) {
            assertThat(item.options()).hasSize(5).contains(item.answer());
            assertThat(item.answer()).isEqualTo(input.stream()
                    .filter(w -> w.value().equals(item.sentence())).findFirst().orElseThrow()
                    .translations().getFirst());
        }
        assertThat(items).allSatisfy(item -> assertThat(item.options()).isEqualTo(items.getFirst().options()));
    }

    @Test
    void shouldIgnoreSentenceCountAndKeepOneItemPerPair() {
        assertThat(compose(validWords(6))).hasSize(6);
        assertThat(compose(validWords(4))).hasSize(4);
    }

    @Test
    void shouldThrowInsufficientPairsForThreeValidWords() {
        assertThatThrownBy(() -> compose(validWords(3)))
                .isInstanceOf(InsufficientMatchingPairsException.class)
                .isInstanceOfSatisfying(InsufficientMatchingPairsException.class, e -> {
                    assertThat(e.availablePairs()).isEqualTo(3);
                    assertThat(e.requiredPairs()).isEqualTo(4);
                });
    }

    @Test
    void shouldThrowForEmptySet() {
        assertThatThrownBy(() -> compose(Set.of()))
                .isInstanceOfSatisfying(InsufficientMatchingPairsException.class, e -> {
                    assertThat(e.availablePairs()).isZero();
                    assertThat(e.requiredPairs()).isEqualTo(4);
                });
    }

    @Test
    void shouldExcludeWordsWithoutTranslationsOrWithBlankValues() {
        var input = words(word("apple", "яблоко"), word("cat", "кот"), word("dog", "собака"), word("book", "книга"),
                new WordData("empty", List.of(), "NOUN"), new WordData(" ", List.of("пусто"), "NOUN"),
                new WordData("blankFirst", List.of("  "), "NOUN"));

        var items = compose(input);

        assertThat(items).extracting(CandidateItem::sentence)
                .containsExactlyInAnyOrder("apple", "cat", "dog", "book");
    }

    @Test
    void shouldExcludeBothWordsWithSameTranslation() {
        var input = words(word("apple", "яблоко"), word("fruit", "яблоко"), word("cat", "кот"), word("dog", "собака"),
                word("book", "книга"), word("sun", "солнце"));

        var items = compose(input);

        assertThat(items).extracting(CandidateItem::sentence)
                .containsExactlyInAnyOrder("cat", "dog", "book", "sun")
                .doesNotContain("apple", "fruit");
    }

    @Test
    void shouldExcludeBothWordsWithEquivalentTranslations() {
        var input = words(word("a", "doesn't"), word("b", "does not"), word("cat", "кот"), word("dog", "собака"),
                word("book", "книга"), word("sun", "солнце"));

        var items = compose(input);

        assertThat(items).extracting(CandidateItem::sentence)
                .containsExactlyInAnyOrder("cat", "dog", "book", "sun")
                .doesNotContain("a", "b");
    }

    @Test
    void shouldExcludeDuplicatedWordValue() {
        var input = words(word("apple", "яблоко"), new WordData("apple", List.of("яблоко"), "VERB"),
                word("cat", "кот"), word("dog", "собака"), word("book", "книга"), word("sun", "солнце"));

        var items = compose(input);

        assertThat(items).extracting(CandidateItem::sentence)
                .containsExactlyInAnyOrder("cat", "dog", "book", "sun");
    }

    @Test
    void eachInvalidSourceLeavesOnlyTheUnambiguousPairs() {
        for (var rejected : List.of(List.of(word(" ", "value")), List.of(word("missing")),
                List.of(word("blank-first", " ", "usable-second")),
                List.of(word("Same", "valueA"), word("same", "valueB")),
                List.of(word("a", "don't"), word("b", "do not")))) {
            var input = validWords(3);
            input.addAll(rejected);
            assertThatThrownBy(() -> compose(input)).isInstanceOfSatisfying(InsufficientMatchingPairsException.class,
                    failure -> {
                        assertThat(failure.availablePairs()).isEqualTo(3);
                        assertThat(failure.requiredPairs()).isEqualTo(4);
                    });
            input.add(word("word4", "translation4"));
            assertThat(compose(input)).extracting(CandidateItem::sentence)
                    .containsExactlyInAnyOrder("word1", "word2", "word3", "word4");
        }
    }

    @Test
    void shouldBeReproducibleForSameSet() {
        var input = validWords(8);

        var first = compose(input);
        var second = compose(input);

        assertThat(first).isEqualTo(second);
    }

    @Test
    void shouldNotDependOnInputIterationOrder() {
        var first = new LinkedHashSet<WordData>();
        var second = new LinkedHashSet<WordData>();
        var pool = new ArrayList<>(validWords(6));
        first.addAll(pool);
        for (var i = pool.size() - 1; i >= 0; i--) {
            second.add(pool.get(i));
        }

        assertThat(compose(first)).isEqualTo(compose(second));
    }

    @Test
    void correctTranslationShouldNeverBeAtItsOwnPosition() {
        for (var size = 4; size <= 12; size++) {
            for (var variant = 0; variant < 5; variant++) {
                var words = new LinkedHashSet<WordData>();
                for (var i = 0; i < size; i++) {
                    words.add(word("word" + variant + "_" + i, "translation" + variant + "_" + i));
                }
                var items = compose(words);
                assertThat(items).hasSize(size);
                for (var i = 0; i < items.size(); i++) {
                    var position = items.get(i).options().indexOf(items.get(i).answer());
                    assertThat(position).as("size=%s variant=%s item=%s", size, variant, i).isNotEqualTo(i);
                }
            }
        }
    }

    @Test
    void shouldKeepPoolSizeDistinctAndImmutable() {
        var items = compose(validWords(7));
        var firstPool = items.getFirst().options();

        assertThat(firstPool).hasSize(7);
        assertThat(firstPool.stream().map(AnswerNormalizer::equivalenceKey).distinct().count()).isEqualTo(7);
        assertThatThrownBy(() -> firstPool.add("extra")).isInstanceOf(UnsupportedOperationException.class);
        assertThat(items).allSatisfy(item -> assertThat(item.options()).isEqualTo(firstPool));
    }

    @Test
    void parseShouldBeUnsupportedForDeterministicType() {
        assertThatThrownBy(() -> contract.parse("{\"items\":[]}"))
                .isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void shouldRenderContentWithLetteredOptions() {
        var items = List.of(
                new CandidateItem("apple", List.of("яблоко", "кот"), "яблоко"),
                new CandidateItem("cat", List.of("яблоко", "кот"), "кот"));

        assertThat(contract.renderContent(items)).isEqualTo("""
                1. apple
                A) яблоко
                B) кот
                2. cat
                A) яблоко
                B) кот""");
    }

    @Test
    void shouldBuildTwentyPairsWithoutUpperLimit() {
        var items = compose(validWords(20));

        assertThat(items).hasSize(20);
        assertThat(items.getFirst().options()).hasSize(20);
    }

    // ------------------------------------------------------------------ validation

    @Test
    void shouldAcceptValidItemsAndSet() {
        var items = compose(validWords(4));

        for (var i = 0; i < items.size(); i++) {
            assertThat(contract.validateItem(items.get(i), i)).isEmpty();
        }
        assertThat(contract.validateSet(items)).isEmpty();
    }

    @Test
    void shouldRejectMissingFieldsAndOptions() {
        var pool = List.of("кот", "собака");
        var blankSentence = new CandidateItem(" ", pool, "кот");
        var blankAnswer = new CandidateItem("cat", pool, " ");
        var noOptions = new CandidateItem("cat", List.of(), "кот");

        assertThat(contract.validateItem(blankSentence, 0)).extracting(Violation::code)
                .contains(ViolationCode.MISSING_FIELD);
        assertThat(contract.validateItem(blankAnswer, 1)).extracting(Violation::code)
                .contains(ViolationCode.MISSING_FIELD);
        assertThat(contract.validateItem(noOptions, 2)).extracting(Violation::code)
                .contains(ViolationCode.MISSING_FIELD);
    }

    @Test
    void shouldRejectAnswerAbsentFromOptions() {
        var item = new CandidateItem("cat", List.of("собака", "книга"), "кот");

        assertThat(contract.validateItem(item, 0)).extracting(Violation::code)
                .contains(ViolationCode.ANSWER_NOT_IN_OPTIONS);
    }

    @Test
    void shouldRejectAnswerAppearingTwiceInOptions() {
        var item = new CandidateItem("cat", List.of("кот", "КОТ", "собака"), "кот");

        assertThat(contract.validateItem(item, 0)).extracting(Violation::code)
                .contains(ViolationCode.ANSWER_NOT_IN_OPTIONS);
    }

    @Test
    void shouldRejectSetWithLessThanFourPairs() {
        var pool = List.of("кот", "собака", "яблоко");
        var items = List.of(new CandidateItem("cat", pool, "кот"), new CandidateItem("dog", pool, "собака"),
                new CandidateItem("apple", pool, "яблоко"));

        assertThat(contract.validateSet(items)).extracting(Violation::code).contains(ViolationCode.WRONG_COUNT);
    }

    @Test
    void shouldRejectDuplicateWordsInSet() {
        var pool = List.of("кот", "кошка", "собака", "яблоко");
        var items = List.of(new CandidateItem("cat", pool, "кот"), new CandidateItem("CAT", pool, "кошка"),
                new CandidateItem("dog", pool, "собака"), new CandidateItem("apple", pool, "яблоко"));

        assertThat(contract.validateSet(items)).extracting(Violation::code)
                .contains(ViolationCode.DUPLICATE_SENTENCE);
    }

    @Test
    void shouldRejectDuplicateTranslationsInSet() {
        var pool = List.of("doesn't", "does not", "собака", "яблоко");
        var items = List.of(new CandidateItem("a", pool, "doesn't"), new CandidateItem("b", pool, "does not"),
                new CandidateItem("dog", pool, "собака"), new CandidateItem("apple", pool, "яблоко"));

        var codes = contract.validateSet(items).stream().map(Violation::code).toList();

        assertThat(codes).contains(ViolationCode.DUPLICATE_ANSWER);
    }

    @Test
    void shouldRejectEquivalentOptionsInSet() {
        var pool = List.of("doesn't", "does not", "собака", "яблоко");
        var items = List.of(new CandidateItem("a", pool, "собака"), new CandidateItem("b", pool, "яблоко"),
                new CandidateItem("dog", pool, "собака"), new CandidateItem("apple", pool, "яблоко"));

        assertThat(contract.validateSet(items)).extracting(Violation::code)
                .contains(ViolationCode.AMBIGUOUS_OPTIONS);
    }
}
