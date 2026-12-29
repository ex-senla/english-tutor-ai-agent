package com.hydroyura.eta.chatbot.view.exercise;

import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.exercise.api.exercise.CatalogTopic;
import com.hydroyura.eta.exercise.api.exercise.ExerciseDto;
import com.hydroyura.eta.exercise.api.exercise.ExerciseId;
import com.hydroyura.eta.exercise.api.exercise.ExerciseItem;
import com.hydroyura.eta.exercise.api.exercise.ExerciseType;
import com.hydroyura.eta.exercise.api.exercise.NoTopic;
import com.hydroyura.eta.exercise.api.exercise.ReviewTopic;
import com.hydroyura.eta.exercise.domain.exercise.ExerciseStatus;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ExerciseReviewViewTest {

    @Test
    void reviewShouldRenderItemsAndKeyboard() {
        var result = (ActionResult.TextMessages) ExerciseReviewView.review(exercise(2));

        assertThat(result.messages()).hasSize(1);
        var message = result.messages().get(0);
        assertThat(message.text()).contains("1. I ___ an apple").contains("✅ Ответ: eat");
        assertThat(message.keyboard()).hasSize(2);
        assertThat(message.keyboard().get(0)).extracting(ActionResult.InlineButton::callbackData)
                .containsExactly("exreview:approve", "exreview:remark");
        assertThat(message.keyboard().get(1)).extracting(ActionResult.InlineButton::callbackData)
                .containsExactly("exreview:good", "exreview:bad");
        assertThat(message.keyboard().get(1)).extracting(ActionResult.InlineButton::text)
                .containsExactly("👍 Хорошо", "👎 Плохо");
        assertThat(message.keyboard().stream().flatMap(List::stream).map(ActionResult.InlineButton::callbackData))
                .allSatisfy(payload -> {
                    assertThat(payload).startsWith("exreview:");
                    assertThat(payload.getBytes(StandardCharsets.UTF_8).length).isLessThanOrEqualTo(64);
                });
    }

    @Test
    void reviewShouldSplitLongTextAndPutKeyboardOnLastMessage() {
        var result = (ActionResult.TextMessages) ExerciseReviewView.review(exercise(400));

        assertThat(result.messages().size()).isGreaterThan(1);
        for (var i = 0; i < result.messages().size(); i++) {
            var message = result.messages().get(i);
            assertThat(message.text().length()).isLessThanOrEqualTo(4096);
            if (i < result.messages().size() - 1) {
                assertThat(message.keyboard()).isEmpty();
            } else {
                assertThat(message.keyboard()).isNotEmpty();
            }
        }
        var lastKeyboard = result.messages().get(result.messages().size() - 1).keyboard();
        assertThat(lastKeyboard).hasSize(2);
        assertThat(lastKeyboard.get(0).get(0).callbackData()).isEqualTo("exreview:approve");
        assertThat(lastKeyboard.get(1)).extracting(ActionResult.InlineButton::callbackData)
                .containsExactly("exreview:good", "exreview:bad");
    }

    @Test
    void reviewWithMessageShouldAlsoCarryBothKeyboardRows() {
        var result = (ActionResult.TextMessages) ExerciseReviewView.reviewWithMessage(exercise(1), "Готово");

        var keyboard = result.messages().getLast().keyboard();
        assertThat(keyboard).hasSize(2);
        assertThat(keyboard.get(0)).extracting(ActionResult.InlineButton::callbackData)
                .containsExactly("exreview:approve", "exreview:remark");
        assertThat(keyboard.get(1)).extracting(ActionResult.InlineButton::callbackData)
                .containsExactly("exreview:good", "exreview:bad");
    }

    @Test
    void reviewShouldShowTopicLabelOnlyForReviewExercise() {
        var review = new ExerciseDto(ExerciseId.generate(), ExerciseType.FILL_IN_THE_BLANK, ReviewTopic.INSTANCE,
                null, "content", List.of("eat"),
                List.of(new ExerciseItem("I ___ an apple.", List.of(), "eat")), ExerciseStatus.GENERATED);

        var result = (ActionResult.TextMessages) ExerciseReviewView.review(review);

        assertThat(result.messages().getFirst().text())
                .contains("Тема: Повторение слов")
                .doesNotContain("present-simple");
    }

    @Test
    void reviewShouldNotContainTopicLineForRegularExercise() {
        var result = (ActionResult.TextMessages) ExerciseReviewView.review(exercise(2));

        assertThat(result.messages().getFirst().text())
                .doesNotContain("Тема:")
                .doesNotContain(ReviewTopic.LABEL);
    }

    @Test
    void remarkPromptShouldBeTextResponse() {
        var result = ExerciseReviewView.remarkPrompt();

        assertThat(result).isInstanceOf(ActionResult.TextResponse.class);
        assertThat(((ActionResult.TextResponse) result).text()).contains("замечание");
    }

    @Test
    void reviewShouldRenderCorrectTypeLabelForAllFiveTypes() {
        for (var entry : List.of(
                java.util.Map.entry(ExerciseType.FILL_IN_THE_BLANK, "✏️ Fill in the blank"),
                java.util.Map.entry(ExerciseType.MULTIPLE_CHOICE, "🔤 Multiple choice"),
                java.util.Map.entry(ExerciseType.OPEN_CLOZE, "✏️ Open cloze"),
                java.util.Map.entry(ExerciseType.SENTENCE_TRANSFORMATION, "✏️ Sentence transformation"),
                java.util.Map.entry(ExerciseType.MATCHING, "🔗 Matching"))) {
            var dto = new ExerciseDto(ExerciseId.generate(), entry.getKey(), new CatalogTopic("present-simple"), null,
                    "content", List.of("eat"),
                    List.of(new ExerciseItem("I ___ an apple.", List.of(), "eat")), ExerciseStatus.GENERATED);

            var result = (ActionResult.TextMessages) ExerciseReviewView.review(dto);

            var text = result.messages().getFirst().text();
            assertThat(text).as("label of %s", entry.getKey()).contains(entry.getValue());
            for (var other : List.of("🔤 Multiple choice", "✏️ Fill in the blank", "✏️ Open cloze",
                    "✏️ Sentence transformation", "🔗 Matching")) {
                if (!other.equals(entry.getValue())) {
                    assertThat(text).as("label of %s must not contain %s", entry.getKey(), other)
                            .doesNotContain(other);
                }
            }
        }
    }

    @Test
    void matchingReviewShouldHideRemarkAndOptionsAndTopic() {
        var pool = List.of("яблоко", "кот");
        var matching = new ExerciseDto(ExerciseId.generate(), ExerciseType.MATCHING, NoTopic.INSTANCE, null,
                "content", List.of("яблоко", "кот"),
                List.of(new ExerciseItem("apple", pool, "яблоко"), new ExerciseItem("cat", pool, "кот")),
                ExerciseStatus.GENERATED);

        var result = (ActionResult.TextMessages) ExerciseReviewView.review(matching);

        var message = result.messages().getFirst();
        assertThat(message.text()).contains("🔗 Matching")
                .contains("1. apple").contains("✅ Ответ: яблоко")
                .contains("2. cat").contains("✅ Ответ: кот")
                .doesNotContain("Варианты:")
                .doesNotContain("Замечание")
                .doesNotContain("Тема:");
        assertThat(message.keyboard()).hasSize(2);
        assertThat(message.keyboard().get(0)).extracting(ActionResult.InlineButton::callbackData)
                .containsExactly("exreview:approve");
        assertThat(message.keyboard().get(1)).extracting(ActionResult.InlineButton::callbackData)
                .containsExactly("exreview:good", "exreview:bad");
    }

    @Test
    void matchingReviewWithMessageShouldAlsoHideRemark() {
        var matching = new ExerciseDto(ExerciseId.generate(), ExerciseType.MATCHING, NoTopic.INSTANCE, null,
                "content", List.of("яблоко"),
                List.of(new ExerciseItem("apple", List.of("яблоко", "кот"), "яблоко")), ExerciseStatus.GENERATED);

        var result = (ActionResult.TextMessages) ExerciseReviewView.reviewWithMessage(matching, "Готово");

        var keyboard = result.messages().getLast().keyboard();
        assertThat(keyboard.get(0)).extracting(ActionResult.InlineButton::callbackData)
                .containsExactly("exreview:approve");
        assertThat(result.messages().getFirst().text()).contains("Готово").doesNotContain("Замечание");
    }

    @Test
    void llmTypesShouldKeepOptionsButOnlyActiveTypesOfferRemark() {
        for (var type : List.of(ExerciseType.FILL_IN_THE_BLANK, ExerciseType.MULTIPLE_CHOICE,
                ExerciseType.OPEN_CLOZE, ExerciseType.SENTENCE_TRANSFORMATION)) {
            var items = java.util.stream.IntStream.rangeClosed(1, 100)
                    .mapToObj(index -> new ExerciseItem("Prompt " + index + ": She ___ to school.",
                            List.of("goes " + index, "go"), "goes " + index)).toList();
            var dto = new ExerciseDto(ExerciseId.generate(), type, new CatalogTopic("present-simple"), null,
                    "content", items.stream().map(ExerciseItem::correctAnswer).toList(), items,
                    ExerciseStatus.GENERATED);
            for (var result : List.of(ExerciseReviewView.review(dto), ExerciseReviewView.reviewWithMessage(dto,
                    "Готово"))) {
                var messages = ((ActionResult.TextMessages) result).messages();
                assertThat(messages).hasSizeGreaterThan(1);
                var text = String.join("\n", messages.stream().map(ActionResult.TextMessage::text).toList());
                assertThat(text).containsSubsequence(items.stream().flatMap(item -> java.util.stream.Stream.of(
                        item.sentence(), "Варианты: " + item.correctAnswer() + ", go", "Ответ: " + item
                                .correctAnswer()))
                        .toArray(String[]::new));
                var buttons = assertThat(messages.getLast().keyboard().get(0))
                        .extracting(ActionResult.InlineButton::callbackData);
                if (type == ExerciseType.FILL_IN_THE_BLANK || type == ExerciseType.MULTIPLE_CHOICE) {
                    buttons.containsExactly("exreview:approve", "exreview:remark");
                } else {
                    buttons.containsExactly("exreview:approve");
                    assertThat(messages).allSatisfy(message -> {
                        assertThat(message.text()).doesNotContain("Замечание");
                        assertThat(message.keyboard().stream().flatMap(List::stream))
                                .extracting(ActionResult.InlineButton::callbackData).doesNotContain("exreview:remark");
                    });
                    assertThat(messages.subList(0, messages.size() - 1)).extracting(ActionResult.TextMessage::keyboard)
                            .allSatisfy(keyboard -> assertThat(keyboard).isEmpty());
                }
                assertThat(messages.getLast().keyboard().get(1)).extracting(ActionResult.InlineButton::callbackData)
                        .containsExactly("exreview:good", "exreview:bad");
            }
        }
    }

    private ExerciseDto exercise(int itemCount) {
        var items = new ArrayList<ExerciseItem>();
        for (var i = 0; i < itemCount; i++) {
            items.add(new ExerciseItem("I ___ an apple every morning and it is a very useful habit to keep.",
                    List.of(), "eat"));
        }
        return new ExerciseDto(ExerciseId.generate(), ExerciseType.FILL_IN_THE_BLANK, new CatalogTopic(
                "present-simple"),
                null, "content", List.of("eat"), items, ExerciseStatus.GENERATED);
    }
}
