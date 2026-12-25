package com.hydroyura.eta.exercise.api.exercise;

/**
 * Типизированное «без темы»: тема детерминированного типа упражнения ({@code MATCHING}), которому
 * грамматическая тема и тематика не нужны (issue #103, design D4). Хранится как
 * {@code topic_kind='none'} и пустая строка {@code topic}.
 */
public record NoTopic() implements ExerciseTopic {

    /** Единый экземпляр «без темы». */
    public static final NoTopic INSTANCE = new NoTopic();
}
