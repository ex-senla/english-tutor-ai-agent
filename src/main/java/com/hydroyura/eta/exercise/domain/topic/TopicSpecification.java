package com.hydroyura.eta.exercise.domain.topic;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeMap;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;
import org.jmolecules.ddd.annotation.ValueObject;

/**
 * Методическая спецификация включённой (enabled) темы: что тема учит, правила, примеры, типичные
 * ошибки и ограничения генерации. Тема не знает о типе упражнения и формате ответа LLM.
 *
 * <p>Название, родитель, CEFR, tier и признаки публикации живут в {@link GrammarTopic} (одна
 * правда) и здесь не дублируются.</p>
 *
 * @param slug               идентификатор темы
 * @param description        1–2 предложения: что тема учит и когда применяется
 * @param learningObjectives наблюдаемые учебные цели (≥ {@value #MIN_OBJECTIVES})
 * @param grammarRules       формы, правила, орфография, употребление (≥ {@value #MIN_RULES})
 * @param examples           корректные примеры (≥ {@value #MIN_EXAMPLES})
 * @param commonErrors       типичные ошибки учащихся (≥ {@value #MIN_ERRORS}); основа дистракторов
 * @param constraints        допустимые/недопустимые конструкции и запрет формы ответа
 * @param levelScope         область применения по уровням CEFR (может быть пустой у одноуровневых тем)
 */
@ValueObject
public record TopicSpecification(
        String slug,
        String description,
        List<String> learningObjectives,
        List<String> grammarRules,
        List<Example> examples,
        List<CommonError> commonErrors,
        GenerationConstraints constraints,
        Map<CefrLevel, String> levelScope
) {

    public static final int MIN_OBJECTIVES = 2;

    public static final int MIN_RULES = 3;

    public static final int MIN_EXAMPLES = 4;

    public static final int MIN_ERRORS = 2;

    public TopicSpecification {
        GrammarNode.requireValidSlug(slug, "slug");
        requireText(description, "description");
        learningObjectives = requireTexts(learningObjectives, "learningObjectives", MIN_OBJECTIVES);
        grammarRules = requireTexts(grammarRules, "grammarRules", MIN_RULES);
        examples = requireSized(examples, "examples", MIN_EXAMPLES);
        commonErrors = requireSized(commonErrors, "commonErrors", MIN_ERRORS);
        Objects.requireNonNull(constraints, "generationConstraints must not be null");
        Objects.requireNonNull(levelScope, "levelScope must not be null");
        levelScope.forEach((level, text) -> requireText(text, "levelScope." + level));
        levelScope = Collections.unmodifiableMap(new TreeMap<>(levelScope));
    }

    /**
     * Область применения для уровня (D19): запись самого уровня, иначе ближайшего меньшего
     * определённого, иначе минимального определённого. Пусто, если {@code levelScope} не задан.
     */
    public Optional<String> scopeFor(CefrLevel level) {
        Objects.requireNonNull(level, "level must not be null");
        var sorted = new TreeMap<>(levelScope);
        if (sorted.isEmpty()) {
            return Optional.empty();
        }
        var floor = sorted.floorEntry(level);
        return Optional.of((floor == null ? sorted.firstEntry() : floor).getValue());
    }

    /** Корректный пример употребления. */
    @ValueObject
    public record Example(String text, String note) {

        public Example {
            requireText(text, "example.text");
        }
    }

    /** Типичная ошибка учащегося с исправлением. */
    @ValueObject
    public record CommonError(String incorrect, String correct, String explanation) {

        public CommonError {
            requireText(incorrect, "commonError.incorrect");
            requireText(correct, "commonError.correct");
            requireText(explanation, "commonError.explanation");
        }
    }

    /**
     * Ограничения генерации.
     *
     * @param allowed            допустимые конструкции/глаголы/контексты (≥ 1)
     * @param forbidden          недопустимые конструкции (≥ 1)
     * @param answerMustNotMatch якорные регулярные выражения, которым <b>не</b> должен
     *                           соответствовать правильный ответ (проверка «чужая форма ответа»)
     */
    @ValueObject
    public record GenerationConstraints(List<String> allowed, List<String> forbidden,
            List<Pattern> answerMustNotMatch) {

        public GenerationConstraints {
            allowed = requireTexts(allowed, "generationConstraints.allowed", 1);
            forbidden = requireTexts(forbidden, "generationConstraints.forbidden", 1);
            answerMustNotMatch = Objects.isNull(answerMustNotMatch) ? List.of() : List.copyOf(answerMustNotMatch);
        }

        /**
         * Компилирует шаблоны, требуя якорей {@code ^…$}: шаблон применяется к нормализованному
         * ответу целиком, а неякорный ловит подстроку внутри слова.
         *
         * @throws IllegalArgumentException для некомпилируемого или неякорного шаблона
         */
        public static List<Pattern> compileAnchored(List<String> regexes) {
            if (Objects.isNull(regexes)) {
                return List.of();
            }
            return regexes.stream().map(GenerationConstraints::compileAnchored).toList();
        }

        private static Pattern compileAnchored(String regex) {
            requireText(regex, "answerMustNotMatch pattern");
            if (!isAnchored(regex)) {
                throw new IllegalArgumentException(
                        "answerMustNotMatch pattern must start with ^ and end with $ and must not contain '|' "
                                + "outside parentheses (wrap alternatives as ^(?:a|b)$): " + regex);
            }
            try {
                return Pattern.compile(regex);
            } catch (PatternSyntaxException e) {
                throw new IllegalArgumentException(
                        "answerMustNotMatch pattern does not compile: " + regex + " (" + e.getDescription() + ")", e);
            }
        }

        /**
         * Шаблон начинается с {@code ^} (после inline-флагов {@code (?i)}), заканчивается {@code $} и
         * не содержит альтернации {@code |} на нулевой глубине скобок: {@code ^a|b$} якорит лишь
         * по одной ветке и при {@code find()} совпадает с подстрокой.
         */
        static boolean isAnchored(String regex) {
            var withoutFlags = regex.replaceFirst("^(?:\\(\\?[a-zA-Z]+\\))+", "");
            return withoutFlags.startsWith("^") && withoutFlags.endsWith("$") && !withoutFlags.endsWith("\\$")
                    && !hasTopLevelAlternation(withoutFlags);
        }

        private static boolean hasTopLevelAlternation(String regex) {
            var depth = 0;
            var inClass = false;
            for (var i = 0; i < regex.length(); i++) {
                var c = regex.charAt(i);
                if (c == '\\') {
                    i++;
                } else if (inClass) {
                    inClass = c != ']';
                } else if (c == '[') {
                    inClass = true;
                } else if (c == '(') {
                    depth++;
                } else if (c == ')') {
                    depth--;
                } else if (c == '|' && depth == 0) {
                    return true;
                }
            }
            return false;
        }

        /** Правильный ответ имеет запрещённую для темы форму (хотя бы один шаблон находит совпадение). */
        public boolean forbids(String normalizedAnswer) {
            Objects.requireNonNull(normalizedAnswer, "normalizedAnswer must not be null");
            return answerMustNotMatch.stream().anyMatch(pattern -> pattern.matcher(normalizedAnswer).find());
        }
    }

    private static void requireText(String value, String field) {
        Objects.requireNonNull(value, field + " must not be null");
        if (value.isBlank()) {
            throw new IllegalArgumentException(field + " must not be blank");
        }
    }

    private static List<String> requireTexts(List<String> values, String field, int min) {
        var copy = requireSized(values, field, min);
        copy.forEach(value -> requireText(value, field + " item"));
        return copy;
    }

    private static <T> List<T> requireSized(List<T> values, String field, int min) {
        Objects.requireNonNull(values, field + " must not be null");
        if (values.size() < min) {
            throw new IllegalArgumentException("%s must contain at least %d item(s), found %d"
                    .formatted(field, min, values.size()));
        }
        return List.copyOf(values);
    }
}
