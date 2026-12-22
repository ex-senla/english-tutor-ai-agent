package com.hydroyura.eta.exercise.application.type;

import java.util.Set;

/**
 * Закрытый список служебных слов для правила подсказки-леммы Gap Fill (design (е), признак
 * «знаменательный ответ»): если ответ целиком состоит из служебных слов — подсказка {@code ___ (go)}
 * не требуется; иначе ответ содержит знаменательную форму и подсказка обязательна ({@code HINT_MISSING}).
 *
 * <p>Состав: вспомогательные/модальные глаголы и be/have/do (включая стяжения отрицаний), артикли,
 * предлоги, местоимения, количественные, союзы, {@code not}/{@code n't}. Список закрыт намеренно —
 * новые служебные слова добавляются сюда и покрываются тестом.</p>
 */
public final class FunctionWords {

    private static final Set<String> WORDS = Set.of(
            // be / have / do и формы
            "am", "is", "are", "was", "were", "be", "been", "being",
            "have", "has", "had", "having", "do", "does", "did", "done",
            // модальные
            "will", "would", "shall", "should", "can", "could", "may", "might", "must", "ought",
            "need", "dare", "used",
            // отрицания и стяжения
            "not", "no", "n't", "yes",
            "don't", "doesn't", "didn't", "isn't", "aren't", "wasn't", "weren't",
            "haven't", "hasn't", "hadn't", "won't", "can't", "cannot", "couldn't", "shouldn't",
            "wouldn't", "mustn't", "shan't", "needn't", "mightn't", "oughtn't",
            "i'm", "you're", "we're", "they're", "he's", "she's", "it's",
            // артикли
            "a", "an", "the",
            // предлоги
            "in", "on", "at", "by", "for", "from", "to", "of", "with", "without", "about",
            "into", "onto", "over", "under", "after", "before", "between", "among", "during",
            "through", "up", "down", "off", "near", "beside", "behind", "since", "until", "till",
            "across", "along", "around", "against", "towards", "toward",
            // местоимения
            "i", "you", "he", "she", "it", "we", "they", "me", "him", "her", "us", "them",
            "my", "your", "his", "its", "our", "their", "mine", "yours", "hers", "ours", "theirs",
            "this", "that", "these", "those", "who", "whom", "whose", "which", "what",
            // количественные
            "some", "any", "much", "many", "few", "little", "all", "both", "each", "every",
            "either", "neither", "several", "enough", "more", "most", "less", "least", "fewer",
            // союзы
            "and", "but", "or", "so", "because", "although", "though", "if", "unless",
            "when", "while", "where", "whereas", "whether", "than", "as", "yet", "nor");

    private FunctionWords() {
    }

    /** {@code true}, если ответ целиком состоит из служебных слов (подсказка-лемма не требуется). */
    public static boolean isFunctionWordAnswer(String answer) {
        var normalized = com.hydroyura.eta.exercise.application.validation.AnswerNormalizer.normalize(answer);
        if (normalized.isEmpty()) {
            return true;
        }
        for (var token : normalized.split("\\s+")) {
            if (!WORDS.contains(token)) {
                return false;
            }
        }
        return true;
    }
}
