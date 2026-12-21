package com.hydroyura.eta.exercise.application.topic;

import com.hydroyura.eta.exercise.domain.topic.GrammarNode;
import com.hydroyura.eta.exercise.domain.topic.GrammarTopic;
import com.hydroyura.eta.exercise.domain.topic.TopicSpecification;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Тема не знает о типе упражнения и формате ответа (AC-C6, C-7): в текстах спецификаций и в
 * английских названиях индекса нет названий типов, плейсхолдеров промпта и инструкций формата;
 * английские поля не содержат кириллицы. Значения {@code answerMustNotMatch} (regex) не проверяются.
 */
class TopicSpecificationPurityTest {

    private static final GrammarTopicCatalog CATALOG = new GrammarTopicCatalog("/exercise/topics/grammar-topics.json");

    private static final Pattern FORBIDDEN = Pattern.compile(
            "\\b(?:fill-in|fill in|multiple[- ]choice|gap|gaps|options?|json)\\b|\\{(?:level|count|topicGuidance)\\}",
            Pattern.CASE_INSENSITIVE);

    private static final Pattern CYRILLIC = Pattern.compile("\\p{IsCyrillic}");

    /** Все английские тексты спецификации (без regex). */
    private static List<String> texts(TopicSpecification spec) {
        var texts = new ArrayList<String>();
        texts.add(spec.description());
        texts.addAll(spec.learningObjectives());
        texts.addAll(spec.grammarRules());
        spec.examples().forEach(example -> {
            texts.add(example.text());
            if (example.note() != null) {
                texts.add(example.note());
            }
        });
        spec.commonErrors().forEach(error -> {
            texts.add(error.incorrect());
            texts.add(error.correct());
            texts.add(error.explanation());
        });
        texts.addAll(spec.constraints().allowed());
        texts.addAll(spec.constraints().forbidden());
        texts.addAll(spec.levelScope().values());
        return texts;
    }

    @Test
    void specificationsShouldNotMentionExerciseTypePlaceholdersOrFormat() {
        var offenders = new ArrayList<String>();
        for (var topic : CATALOG.visibleLeaves()) {
            for (var text : texts(CATALOG.topicSpec(topic.slug()).orElseThrow())) {
                var matcher = FORBIDDEN.matcher(text);
                if (matcher.find()) {
                    offenders.add(topic.slug() + ": '" + matcher.group() + "' in \"" + text + "\"");
                }
            }
        }

        assertThat(offenders).isEmpty();
    }

    @Test
    void specificationsShouldBeWrittenInEnglish() {
        var offenders = new ArrayList<String>();
        for (var topic : CATALOG.visibleLeaves()) {
            for (var text : texts(CATALOG.topicSpec(topic.slug()).orElseThrow())) {
                if (CYRILLIC.matcher(text).find()) {
                    offenders.add(topic.slug() + ": \"" + text + "\"");
                }
            }
        }

        assertThat(offenders).isEmpty();
    }

    @Test
    void indexEnglishNamesShouldBeCleanAndRussianNamesNotEmpty() {
        var offenders = new ArrayList<String>();
        for (GrammarNode node : CATALOG.allNodes()) {
            if (FORBIDDEN.matcher(node.name()).find() || CYRILLIC.matcher(node.name()).find()) {
                offenders.add(node.slug() + ": " + node.name());
            }
        }

        assertThat(offenders).isEmpty();
        assertThat(CATALOG.allNodes().stream().filter(GrammarTopic.class::isInstance)).isNotEmpty();
    }

    @Test
    void checkerShouldDetectViolations() {
        assertThat(FORBIDDEN.matcher("Use a fill-in-the-blank exercise").find()).isTrue();
        assertThat(FORBIDDEN.matcher("Multiple choice with four options").find()).isTrue();
        assertThat(FORBIDDEN.matcher("Answer with JSON only").find()).isTrue();
        assertThat(FORBIDDEN.matcher("level {level} for {count} items").find()).isTrue();
        assertThat(FORBIDDEN.matcher("Mind the gap between").find()).isTrue();
        assertThat(FORBIDDEN.matcher("Optional adverbs and the gaping hole").find()).isFalse();
    }
}
