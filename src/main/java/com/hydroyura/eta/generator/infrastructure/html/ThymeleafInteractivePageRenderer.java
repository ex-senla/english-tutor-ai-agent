package com.hydroyura.eta.generator.infrastructure.html;

import com.hydroyura.eta.exercise.api.exercise.AnswerFormat;
import com.hydroyura.eta.exercise.api.interactive.ExerciseResultPageModel;
import com.hydroyura.eta.exercise.api.interactive.ExerciseSolvePageModel;
import com.hydroyura.eta.exercise.api.interactive.InteractivePageRenderer;
import com.hydroyura.eta.shared.api.Glyphs;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import org.springframework.stereotype.Component;
import org.thymeleaf.context.Context;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.templatemode.TemplateMode;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;

/**
 * Thymeleaf-адаптер {@link InteractivePageRenderer}: рендерит HTML-страницы решения/результата
 * и служебные страницы («ссылка недействительна», «время истекло») на базе шаблонов
 * {@code generator/templates/interactive-*.html}.
 */
@Component
public class ThymeleafInteractivePageRenderer implements InteractivePageRenderer {

    private static final String TEMPLATE_PREFIX = "/generator/templates/";

    private static final String TEMPLATE_SUFFIX = ".html";

    private final SpringTemplateEngine templateEngine;

    public ThymeleafInteractivePageRenderer() {
        var resolver = new ClassLoaderTemplateResolver();
        resolver.setPrefix(TEMPLATE_PREFIX);
        resolver.setSuffix(TEMPLATE_SUFFIX);
        resolver.setTemplateMode(TemplateMode.HTML);
        resolver.setCharacterEncoding("UTF-8");

        this.templateEngine = new SpringTemplateEngine();
        this.templateEngine.setTemplateResolver(resolver);
    }

    @Override
    public String renderSolve(ExerciseSolvePageModel model) {
        Objects.requireNonNull(model, "model must not be null");

        var writeIn = model.exerciseType().answerFormat() == AnswerFormat.WRITE_IN;
        var items = new ArrayList<InteractiveItemView>();
        for (var item : model.items()) {
            items.add(new InteractiveItemView(item.index(), sentenceHtml(item.sentence(), item.index(), writeIn),
                    item.options(), !writeIn));
        }

        var context = new Context(Locale.ROOT);
        context.setVariable("token", model.token());
        context.setVariable("typeLabel", model.exerciseType().label());
        context.setVariable("studentDirections", model.exerciseType().studentDirections());
        context.setVariable("topic", model.topicLabel());
        context.setVariable("thematicTopic", model.thematicTopic());
        context.setVariable("items", items);
        context.setVariable("attemptsRemaining", model.attemptsRemaining());
        context.setVariable("timeLimitMinutes", model.timeLimitMinutes());
        return templateEngine.process("interactive-page", context);
    }

    @Override
    public String renderResult(ExerciseResultPageModel model) {
        Objects.requireNonNull(model, "model must not be null");

        var context = new Context(Locale.ROOT);
        context.setVariable("token", model.token());
        context.setVariable("itemResults", model.itemResults());
        context.setVariable("scorePercent", model.scorePercent());
        context.setVariable("passed", model.passed());
        context.setVariable("canRetry", model.canRetry());
        context.setVariable("attemptsUsed", model.attemptsUsed());
        context.setVariable("attemptsTotal", model.attemptsTotal());
        context.setVariable("verdictCorrect", Glyphs.VERDICT_CORRECT);
        context.setVariable("verdictWrong", Glyphs.VERDICT_WRONG);
        return templateEngine.process("interactive-result", context);
    }

    @Override
    public String renderLinkInvalid() {
        return templateEngine.process("link-invalid", new Context(Locale.ROOT));
    }

    @Override
    public String renderTimeExpired() {
        return templateEngine.process("time-expired", new Context(Locale.ROOT));
    }

    private String sentenceHtml(String sentence, int index, boolean writeIn) {
        var escaped = escapeHtml(sentence);
        if (!writeIn) {
            return escaped;
        }
        var input = "<input type=\"text\" name=\"answer" + index + "\">";
        if (escaped.contains("___")) {
            return escaped.replace("___", input);
        }
        // WRITE_IN без пропуска (sentence transformation): поле ввода добавляется после текста пункта.
        return escaped + " " + input;
    }

    private static String escapeHtml(String value) {
        if (value == null) {
            return "";
        }
        return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    record InteractiveItemView(int index, String sentenceHtml, List<String> options, boolean multipleChoice) {
    }
}
