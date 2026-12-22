package com.hydroyura.eta.exercise.application.prompt;

import com.hydroyura.eta.exercise.api.exercise.ExerciseType;
import com.hydroyura.eta.exercise.application.port.WordData;
import com.hydroyura.eta.exercise.domain.topic.CefrLevel;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Входные данные сборки запроса: что и для кого генерируем.
 *
 * @param type             тип упражнения (слой 2)
 * @param topic            грамматическая цель (слой 3 и секция {@code Grammar topic})
 * @param level            уровень ученика (языковая сложность; лимит слов)
 * @param sentenceCount    число пунктов
 * @param thematicTopic    общая тематика; {@code null}/blank — не задана
 * @param remark           замечание учителя при регенерации; {@code null}/blank — нет
 * @param words            слова словаря ученика (контекст, не ответ)
 * @param previousProblems нарушения отклонённой предыдущей попытки (пусто — первая попытка)
 */
public record PromptContext(
        ExerciseType type,
        PromptTopic topic,
        CefrLevel level,
        int sentenceCount,
        String thematicTopic,
        String remark,
        Set<WordData> words,
        List<String> previousProblems
) {

    public PromptContext {
        Objects.requireNonNull(type, "type must not be null");
        Objects.requireNonNull(topic, "topic must not be null");
        Objects.requireNonNull(level, "level must not be null");
        if (sentenceCount < 1) {
            throw new IllegalArgumentException("sentenceCount must be positive");
        }
        words = words == null ? Set.of() : Set.copyOf(words);
        previousProblems = previousProblems == null ? List.of() : List.copyOf(previousProblems);
    }

    public static Builder builder(ExerciseType type, PromptTopic topic, CefrLevel level) {
        return new Builder(type, topic, level);
    }

    /** Построитель: обязательные поля — в {@link #builder}, остальные необязательны. */
    public static final class Builder {

        private final ExerciseType type;

        private final PromptTopic topic;

        private final CefrLevel level;

        private int sentenceCount = 5;

        private String thematicTopic;

        private String remark;

        private Set<WordData> words = Set.of();

        private List<String> previousProblems = List.of();

        private Builder(ExerciseType type, PromptTopic topic, CefrLevel level) {
            this.type = type;
            this.topic = topic;
            this.level = level;
        }

        public Builder sentenceCount(int sentenceCount) {
            this.sentenceCount = sentenceCount;
            return this;
        }

        public Builder thematicTopic(String thematicTopic) {
            this.thematicTopic = thematicTopic;
            return this;
        }

        public Builder remark(String remark) {
            this.remark = remark;
            return this;
        }

        public Builder words(Set<WordData> words) {
            this.words = words;
            return this;
        }

        public Builder previousProblems(List<String> previousProblems) {
            this.previousProblems = previousProblems;
            return this;
        }

        public PromptContext build() {
            return new PromptContext(type, topic, level, sentenceCount, thematicTopic, remark, words,
                    previousProblems);
        }
    }
}
