package com.hydroyura.eta.exercise.api.exercise;

/**
 * Тема недоступна для генерации ни одному плану: неизвестный slug, раздел вместо темы, черновик
 * ({@code published=false}) или отключённая тема ({@code enabled=false}).
 *
 * <p>Подкласс {@link ExerciseGenerationException}: существующие обработчики общей ошибки генерации
 * остаются корректными, а chatbot перехватывает подкласс раньше и показывает сообщение «тема
 * недоступна» вместо общего сообщения об ошибке (design D23).</p>
 */
public class TopicUnavailableException extends ExerciseGenerationException {

    private final String slug;

    public TopicUnavailableException(String slug) {
        super("Topic is not available for generation: " + slug);
        this.slug = slug;
    }

    public String slug() {
        return slug;
    }
}
