package com.hydroyura.eta.exercise.application.type;

import com.hydroyura.eta.exercise.api.exercise.ExerciseType;
import com.hydroyura.eta.exercise.api.exercise.InsufficientMatchingPairsException;
import com.hydroyura.eta.exercise.application.port.WordData;
import com.hydroyura.eta.exercise.application.validation.AnswerNormalizer;
import com.hydroyura.eta.exercise.application.validation.Violation;
import com.hydroyura.eta.exercise.application.validation.ViolationCode;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.SplittableRandom;

/**
 * Matching: детерминированная сборка пар «слово — перевод» из словаря ученика (issue #103, design D7).
 * Без LLM, без грамматической темы и без файла правил; формат ответа — {@code SELECT_OPTION}.
 *
 * <p>Пункты: {@code sentence} — слово, {@code options} — общий неизменяемый пул первых переводов,
 * {@code correctAnswer} — первый перевод слова. Пул перемешивается детерминированно (seed от
 * стабильного хэша набора) и де-коллизируется так, чтобы верный перевод не стоял на позиции пункта.</p>
 */
public class MatchingContract implements ExerciseTypeContract {

    /** Минимум пар для генерации matching; жёсткого максимума нет. */
    public static final int MIN_PAIRS = 4;

    private static final long INITIAL_SEED = 17L;

    private static final long SEED_MULTIPLIER = 31L;

    @Override
    public ExerciseType type() {
        return ExerciseType.MATCHING;
    }

    @Override
    public boolean usesLlm() {
        return false;
    }

    @Override
    public boolean validatesSentenceShape() {
        return false;
    }

    @Override
    public boolean validatesCefrLength() {
        return false;
    }

    @Override
    public Optional<List<CandidateItem>> composeDeterministic(Set<WordData> words) {
        Objects.requireNonNull(words, "words must not be null");

        var raw = words.stream()
                .filter(Objects::nonNull)
                .filter(word -> word.value() != null && !word.value().isBlank())
                .filter(word -> word.translations() != null && !word.translations().isEmpty())
                .filter(word -> word.translations().getFirst() != null
                        && !word.translations().getFirst().isBlank())
                .map(word -> new Pair(word.value().strip(), word.translations().getFirst().strip()))
                .toList();

        // 1. Значение слова не должно дублироваться среди выбранных слов (нормализованное сравнение).
        var wordCounts = countBy(raw, pair -> AnswerNormalizer.normalize(pair.word()));
        var distinctWords = raw.stream()
                .filter(pair -> wordCounts.get(AnswerNormalizer.normalize(pair.word())) == 1)
                .toList();

        // 2. Первые переводы должны быть попарно неэквивалентны (с раскрытием стяжений).
        var translationCounts = countBy(distinctWords,
                pair -> AnswerNormalizer.equivalenceKey(pair.translation()));
        var pairs = distinctWords.stream()
                .filter(pair -> translationCounts.get(AnswerNormalizer.equivalenceKey(pair.translation())) == 1)
                .sorted(Comparator.comparing(Pair::word, String.CASE_INSENSITIVE_ORDER)
                        .thenComparing(Pair::word)
                        .thenComparing(Pair::translation))
                .toList();

        if (pairs.size() < MIN_PAIRS) {
            throw new InsufficientMatchingPairsException(pairs.size(), MIN_PAIRS);
        }

        var pool = new ArrayList<String>(pairs.size());
        for (var pair : pairs) {
            pool.add(pair.translation());
        }
        Collections.shuffle(pool, new SplittableRandom(seedOf(pairs)));
        decollide(pool, pairs);

        var options = List.copyOf(pool);
        var items = new ArrayList<CandidateItem>(pairs.size());
        for (var pair : pairs) {
            items.add(new CandidateItem(pair.word(), options, pair.translation()));
        }
        return Optional.of(List.copyOf(items));
    }

    @Override
    public List<Violation> validateItem(CandidateItem item, int itemIndex) {
        var violations = new ArrayList<Violation>();
        var label = ContractItemChecks.label(itemIndex);
        if (item.sentence().isBlank()) {
            violations.add(Violation.of(ViolationCode.MISSING_FIELD, itemIndex, label + "sentence is blank"));
        }
        if (item.answer().isBlank()) {
            violations.add(Violation.of(ViolationCode.MISSING_FIELD, itemIndex, label + "answer is blank"));
        }
        if (item.options().isEmpty()) {
            violations.add(Violation.of(ViolationCode.MISSING_FIELD, itemIndex, label + "options are missing"));
        }
        if (!item.answer().isBlank() && !item.options().isEmpty()) {
            var expected = AnswerNormalizer.normalize(item.answer());
            var matches = item.options().stream()
                    .filter(option -> AnswerNormalizer.normalize(option).equals(expected))
                    .count();
            if (matches != 1) {
                violations.add(Violation.of(ViolationCode.ANSWER_NOT_IN_OPTIONS, itemIndex,
                        label + "answer must appear in the options exactly once"));
            }
        }
        return violations;
    }

    @Override
    public List<Violation> validateSet(List<CandidateItem> items) {
        var violations = new ArrayList<Violation>();
        if (items.size() < MIN_PAIRS) {
            violations.add(Violation.set(ViolationCode.WRONG_COUNT,
                    "matching requires at least " + MIN_PAIRS + " pairs but found " + items.size()));
        }
        violations.addAll(checkDuplicateSentences(items));
        violations.addAll(checkDuplicateAnswers(items));
        violations.addAll(checkAmbiguousOptions(items));
        return violations;
    }

    private static List<Violation> checkDuplicateSentences(List<CandidateItem> items) {
        var violations = new ArrayList<Violation>();
        var seen = new LinkedHashMap<String, Integer>();
        for (var i = 0; i < items.size(); i++) {
            var key = AnswerNormalizer.normalize(items.get(i).sentence());
            if (seen.putIfAbsent(key, i) != null) {
                violations.add(Violation.set(ViolationCode.DUPLICATE_SENTENCE,
                        "duplicate matching word \"" + items.get(i).sentence() + "\""));
            }
        }
        return violations;
    }

    private static List<Violation> checkDuplicateAnswers(List<CandidateItem> items) {
        var violations = new ArrayList<Violation>();
        var seen = new LinkedHashMap<String, Integer>();
        for (var i = 0; i < items.size(); i++) {
            var key = AnswerNormalizer.equivalenceKey(items.get(i).answer());
            if (seen.putIfAbsent(key, i) != null) {
                violations.add(Violation.set(ViolationCode.DUPLICATE_ANSWER,
                        "duplicate matching translation \"" + items.get(i).answer() + "\""));
            }
        }
        return violations;
    }

    private static List<Violation> checkAmbiguousOptions(List<CandidateItem> items) {
        var violations = new ArrayList<Violation>();
        var reported = new LinkedHashSet<String>();
        for (var i = 0; i < items.size(); i++) {
            var options = items.get(i).options();
            for (var a = 0; a < options.size(); a++) {
                for (var b = a + 1; b < options.size(); b++) {
                    if (AnswerNormalizer.equivalent(options.get(a), options.get(b))) {
                        var pairKey = AnswerNormalizer.equivalenceKey(options.get(a));
                        if (reported.add(pairKey)) {
                            violations.add(Violation.of(ViolationCode.AMBIGUOUS_OPTIONS, i,
                                    ContractItemChecks.label(i) + "options \"" + options.get(a) + "\" and \""
                                            + options.get(b) + "\" are equivalent"));
                        }
                    }
                }
            }
        }
        return violations;
    }

    /**
     * Де-коллизия: если верный перевод пункта i оказался на позиции i, меняем его с позицией
     * {@code (i+1) % n}. Корректно при попарной неэквивалентности правильных ответов (обеспечена
     * {@link #composeDeterministic(Set)}): обмен не трогает уже зафиксированные позиции, а на последнем
     * пункте {@code pool[0]} не может быть равен правильному ответу последнего.
     */
    private static void decollide(List<String> pool, List<Pair> pairs) {
        var size = pool.size();
        for (var i = 0; i < size; i++) {
            if (AnswerNormalizer.equivalent(pool.get(i), pairs.get(i).translation())) {
                Collections.swap(pool, i, (i + 1) % size);
            }
        }
    }

    /** Стабильный хэш набора (не {@code Object.hashCode}): не зависит от порядка итерации входа. */
    private static long seedOf(List<Pair> pairs) {
        var seed = INITIAL_SEED;
        for (var pair : pairs) {
            seed = SEED_MULTIPLIER * seed + pair.word().hashCode();
            seed = SEED_MULTIPLIER * seed + pair.translation().hashCode();
        }
        return seed;
    }

    private static Map<String, Integer> countBy(List<Pair> pairs, java.util.function.Function<Pair, String> key) {
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (var pair : pairs) {
            counts.merge(key.apply(pair), 1, Integer::sum);
        }
        return counts;
    }

    private record Pair(String word, String translation) {
    }
}
