package com.hydroyura.eta.exercise.application.type;

import com.hydroyura.eta.exercise.api.exercise.ExerciseType;
import com.hydroyura.eta.exercise.application.validation.AnswerNormalizer;
import com.hydroyura.eta.exercise.application.validation.Violation;
import com.hydroyura.eta.exercise.application.validation.ViolationCode;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Sentence Transformation: переписывание исходного предложения в заданную конструкцию (issue #103,
 * design D6). Конвенция пункта: {@code «задание: исходное предложение»}; ответ — полное
 * преобразованное предложение (не менее двух слов). Длина по CEFR считается по тексту после первого
 * {@code :}.
 */
public class SentenceTransformationContract implements ExerciseTypeContract {

    static final int MIN_ANSWER_WORDS = 2;

    @Override
    public ExerciseType type() {
        return ExerciseType.SENTENCE_TRANSFORMATION;
    }

    @Override
    public Optional<String> promptResource() {
        return Optional.of("/exercise/prompts/types/sentence-transformation.txt");
    }

    @Override
    public List<CandidateItem> parse(String completionText) {
        return CandidateItemParser.parse(completionText);
    }

    /**
     * Исходное предложение — текст после первого {@code :} (обрезка пробелов); если двоеточия нет —
     * предложение целиком.
     */
    @Override
    public String levelBasisSentence(String sentence) {
        if (sentence == null) {
            return "";
        }
        var colon = sentence.indexOf(':');
        return colon < 0 ? sentence : sentence.substring(colon + 1).strip();
    }

    @Override
    public List<Violation> validateItem(CandidateItem item, int itemIndex) {
        var violations = new ArrayList<Violation>();
        var label = ContractItemChecks.label(itemIndex);
        if (!item.options().isEmpty()) {
            violations.add(Violation.of(ViolationCode.TYPE_MISMATCH, itemIndex,
                    label + "sentence transformation items must not have options"));
        }
        if (item.sentence().contains("___")) {
            violations.add(Violation.of(ViolationCode.TYPE_MISMATCH, itemIndex,
                    label + "sentence transformation items must not contain a blank"));
        }
        var answer = item.answer();
        if (!answer.isBlank() && AnswerNormalizer.wordCount(answer) < MIN_ANSWER_WORDS) {
            violations.add(Violation.of(ViolationCode.ANSWER_INVALID, itemIndex,
                    label + "the answer must be at least " + MIN_ANSWER_WORDS + " words"));
        }
        violations.addAll(ContractItemChecks.answerShape(answer, Integer.MAX_VALUE, itemIndex));
        return violations;
    }

    @Override
    public List<Violation> validateSet(List<CandidateItem> items) {
        return List.of();
    }
}
