package com.hydroyura.eta.generator.application.usecase;

import com.hydroyura.eta.dictionary.api.word.WordProjection;
import com.hydroyura.eta.exercise.api.exercise.AnswerFormat;
import com.hydroyura.eta.exercise.api.exercise.ExerciseDto;
import com.hydroyura.eta.exercise.api.exercise.ExerciseTopics;
import com.hydroyura.eta.generator.api.document.ExercisePdfBundle;
import com.hydroyura.eta.generator.api.document.ExercisePdfDocument;
import com.hydroyura.eta.generator.api.document.GenerateExercisePdf;
import com.hydroyura.eta.generator.api.document.GenerateExercisePdfCommand;
import com.hydroyura.eta.generator.application.view.AnswerItemView;
import com.hydroyura.eta.generator.application.view.ExerciseItemView;
import com.hydroyura.eta.generator.application.view.UsedWordView;
import com.hydroyura.eta.generator.domain.document.ExercisePdfRenderer;
import java.time.Clock;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

public class GenerateExercisePdfUseCase implements GenerateExercisePdf {

    private final ExercisePdfRenderer renderer;

    private final ExerciseTopics exerciseTopics;

    private final Clock clock;

    public GenerateExercisePdfUseCase(ExercisePdfRenderer renderer, ExerciseTopics exerciseTopics, Clock clock) {
        this.renderer = Objects.requireNonNull(renderer, "renderer must not be null");
        this.exerciseTopics = Objects.requireNonNull(exerciseTopics, "exerciseTopics must not be null");
        this.clock = Objects.requireNonNull(clock, "clock must not be null");
    }

    @Override
    public ExercisePdfBundle execute(GenerateExercisePdfCommand command) {
        var exercise = command.exercise();
        var vocabulary = command.vocabularyWords();

        var usedWords = determineUsedWords(exercise, vocabulary);

        var exerciseDoc = renderExercise(command, usedWords);
        var answersDoc = renderAnswers(command, usedWords);

        return new ExercisePdfBundle(exerciseDoc, answersDoc);
    }

    private List<WordProjection> determineUsedWords(ExerciseDto exercise, List<WordProjection> vocabulary) {
        var combined = new StringBuilder();
        for (var item : exercise.items()) {
            combined.append(item.sentence()).append(' ');
            item.options().forEach(option -> combined.append(option).append(' '));
        }

        return vocabulary.stream()
                .filter(word -> containsWord(combined.toString(), word.value()))
                .sorted(Comparator.comparing(word -> word.value().toLowerCase(Locale.ROOT)))
                .toList();
    }

    private ExercisePdfDocument renderExercise(GenerateExercisePdfCommand command, List<WordProjection> usedWords) {
        var exercise = command.exercise();
        var values = usedWords.stream().map(WordProjection::value).toList();

        var items = new ArrayList<ExerciseItemView>();
        for (var item : exercise.items()) {
            // Исключение из конвенции «сырые данные в модель + th:text»: предложение выводится
            // шаблоном через th:utext, потому что bold() добавляет HTML-разметку <b> вокруг слов
            // словаря. Порядок обязателен: сначала экранируем спецсимволы (& < >), затем оборачиваем
            // найденные слова в <b> — иначе сущности или разметка будут повреждены.
            var sentence = bold(escapeHtml(item.sentence()), values);

            var options = new ArrayList<String>();
            for (var j = 0; j < item.options().size(); j++) {
                var letter = (char) ('A' + j);
                options.add(letter + ") " + item.options().get(j));
            }

            items.add(new ExerciseItemView(sentence, options));
        }

        Map<String, Object> model = new HashMap<>();
        putTypeData(model, exercise);
        model.put("topic", exerciseTopics.displayTopic(exercise.topic()));
        model.put("items", items);
        putThematicTopic(model, exercise);

        var bytes = renderer.render("exercise", model);
        return new ExercisePdfDocument(fileName("exercise", command), bytes);
    }

    private ExercisePdfDocument renderAnswers(GenerateExercisePdfCommand command, List<WordProjection> usedWords) {
        var exercise = command.exercise();
        var answers = new ArrayList<AnswerItemView>();
        for (var i = 0; i < exercise.items().size(); i++) {
            var item = exercise.items().get(i);
            answers.add(new AnswerItemView(i + 1, item.correctAnswer()));
        }

        var used = usedWords.stream()
                .map(word -> new UsedWordView(word.value(),
                        String.join(", ", word.translations())))
                .toList();

        Map<String, Object> model = new HashMap<>();
        putTypeData(model, exercise);
        model.put("topic", exerciseTopics.displayTopic(exercise.topic()));
        model.put("answers", answers);
        model.put("usedWords", used);
        putThematicTopic(model, exercise);

        var bytes = renderer.render("answers", model);
        return new ExercisePdfDocument(fileName("answers", command), bytes);
    }

    /** Данные типа берутся из {@code ExerciseType}: шаблоны не сравнивают имена типов. */
    private static void putTypeData(Map<String, Object> model, ExerciseDto exercise) {
        var type = exercise.type();
        model.put("typeLabel", type.label());
        model.put("studentDirections", type.studentDirections());
        model.put("writeIn", type.answerFormat() == AnswerFormat.WRITE_IN);
    }

    private static void putThematicTopic(Map<String, Object> model, ExerciseDto exercise) {
        if (exercise.thematicTopic() != null && !exercise.thematicTopic().isBlank()) {
            // Raw value: the Thymeleaf template escapes it exactly once via th:text.
            model.put("thematicTopic", exercise.thematicTopic());
        }
    }

    private String fileName(String kind, GenerateExercisePdfCommand command) {
        var topic = truncateTopicPart(PdfFileNames.sanitize(exerciseTopics.displayTopic(command.exercise().topic())));
        var level = PdfFileNames.sanitize(command.cefrLevel());
        var student = PdfFileNames.sanitize(command.studentName());

        var parts = new ArrayList<String>();
        parts.add(kind);
        if (!topic.isBlank()) {
            parts.add(topic);
        }
        if (!level.isBlank()) {
            parts.add(level);
        }
        if (!student.isBlank()) {
            parts.add(student);
        }
        parts.add(PdfFileNames.timestamp(clock));

        return String.join("_", parts) + ".pdf";
    }

    private static String truncateTopicPart(String topic) {
        if (topic.length() <= 60) {
            return topic;
        }
        return topic.substring(0, 60);
    }

    private static boolean containsWord(String text, String word) {
        if (word == null || word.isBlank()) {
            return false;
        }
        var pattern = Pattern.compile("(?i)\\b" + Pattern.quote(word) + "\\b");
        return pattern.matcher(text).find();
    }

    private static String bold(String text, List<String> words) {
        if (text == null || words.isEmpty()) {
            return text;
        }
        var sorted = words.stream()
                .distinct()
                .sorted(Comparator.comparingInt(String::length).reversed())
                .toList();
        var alternation = sorted.stream().map(Pattern::quote).collect(Collectors.joining("|"));
        var pattern = Pattern.compile("(?i)\\b(?:" + alternation + ")\\b");
        return pattern.matcher(text).replaceAll("<b>$0</b>");
    }

    private static String escapeHtml(String value) {
        if (value == null) {
            return "";
        }
        return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }
}
