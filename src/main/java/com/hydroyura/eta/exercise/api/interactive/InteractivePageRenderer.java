package com.hydroyura.eta.exercise.api.interactive;

/**
 * Порт рендера HTML-страниц интерактивного упражнения. Адаптер живёт в модуле {@code generator}.
 */
public interface InteractivePageRenderer {

    String renderSolve(ExerciseSolvePageModel model);

    String renderResult(ExerciseResultPageModel model);

    String renderLinkInvalid();

    String renderTimeExpired();
}
