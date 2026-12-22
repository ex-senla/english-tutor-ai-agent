package com.hydroyura.eta.exercise.application.prompt;

import com.hydroyura.eta.exercise.domain.topic.TopicSpecification;
import java.util.List;
import java.util.Objects;
import java.util.StringJoiner;

/**
 * Слой 3 промпта: единый шаблон рендера методической спецификации темы. Тема подключается только
 * данными спецификации — отдельного текстового промпта на тему нет. Регулярные выражения
 * {@code answerMustNotMatch} в запрос не попадают (это правило проверки результата, не инструкция).
 */
public final class TopicSpecRenderer {

    private TopicSpecRenderer() {
    }

    public static String render(TopicSpecification spec) {
        Objects.requireNonNull(spec, "spec must not be null");
        var text = new StringJoiner("\n");
        text.add(spec.description().strip());
        section(text, "Learning objectives:", spec.learningObjectives());
        section(text, "Grammar rules:", spec.grammarRules());
        section(text, "Correct examples:", spec.examples().stream().map(TopicSpecRenderer::example).toList());
        section(text, "Common learner errors (never use the incorrect forms as correct answers):",
                spec.commonErrors().stream().map(TopicSpecRenderer::error).toList());
        section(text, "Allowed:", spec.constraints().allowed());
        section(text, "Do not use:", spec.constraints().forbidden());
        return text.toString();
    }

    private static void section(StringJoiner text, String title, List<String> lines) {
        text.add(title);
        lines.forEach(line -> text.add("- " + line.strip()));
    }

    private static String example(TopicSpecification.Example example) {
        var note = example.note();
        return note == null || note.isBlank() ? example.text().strip()
                : example.text().strip() + " (" + note.strip() + ")";
    }

    private static String error(TopicSpecification.CommonError error) {
        return "\"" + error.incorrect().strip() + "\" -> \"" + error.correct().strip() + "\" ("
                + error.explanation().strip() + ")";
    }
}
