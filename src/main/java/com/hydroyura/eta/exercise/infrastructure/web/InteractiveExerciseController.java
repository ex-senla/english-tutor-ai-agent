package com.hydroyura.eta.exercise.infrastructure.web;

import com.hydroyura.eta.exercise.api.interactive.InteractivePageRenderer;
import com.hydroyura.eta.exercise.application.usecase.OpenInteractiveExercise;
import com.hydroyura.eta.exercise.application.usecase.SubmitInteractiveExercise;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * Inbound-адаптер интерактивного упражнения: страница решения и сабмит ответов по защищённой
 * ссылке. Stateless: состояние живёт в агрегате {@code InteractiveExercise}, без сессий/cookie.
 */
@Controller
public class InteractiveExerciseController {

    private static final MediaType HTML = new MediaType("text", "html", StandardCharsets.UTF_8);

    private final OpenInteractiveExercise openInteractiveExercise;

    private final SubmitInteractiveExercise submitInteractiveExercise;

    private final InteractivePageRenderer renderer;

    public InteractiveExerciseController(OpenInteractiveExercise openInteractiveExercise,
            SubmitInteractiveExercise submitInteractiveExercise, InteractivePageRenderer renderer) {
        this.openInteractiveExercise = openInteractiveExercise;
        this.submitInteractiveExercise = submitInteractiveExercise;
        this.renderer = renderer;
    }

    @GetMapping("/exercises/{token}")
    public ResponseEntity<String> open(@PathVariable String token) {
        var html = openInteractiveExercise.open(token)
                .map(renderer::renderSolve)
                .orElseGet(renderer::renderLinkInvalid);
        return html(html);
    }

    @PostMapping("/exercises/{token}/submit")
    public ResponseEntity<String> submit(@PathVariable String token, @RequestParam Map<String, String> form) {
        var result = submitInteractiveExercise.submit(token, form);
        var html = switch (result.outcome()) {
            case LINK_INVALID -> renderer.renderLinkInvalid();
            case TIME_EXPIRED -> renderer.renderTimeExpired();
            case RESULT -> renderer.renderResult(result.result());
        };
        return html(html);
    }

    private static ResponseEntity<String> html(String body) {
        return ResponseEntity.ok().contentType(HTML).body(body);
    }
}
