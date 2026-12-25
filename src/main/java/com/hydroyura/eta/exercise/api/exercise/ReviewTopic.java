package com.hydroyura.eta.exercise.api.exercise;

/**
 * Тема режима «Повторение» (issue #102, design D6): отдельный вид темы без грамматической темы
 * каталога и без «своей темы»; отображается единой подписью {@link #LABEL}.
 */
public record ReviewTopic() implements ExerciseTopic {

    /** Единый экземпляр темы «Повторение». */
    public static final ReviewTopic INSTANCE = new ReviewTopic();

    /** Отображаемая подпись темы в ревью, PDF и имени файла. */
    public static final String LABEL = "Повторение слов";
}
