package com.hydroyura.eta.chatbot.view.students;

import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.view.Buttons;
import com.hydroyura.eta.chatbot.view.Messages;
import com.hydroyura.eta.dictionary.api.word.PartOfSpeech;
import com.hydroyura.eta.dictionary.api.word.ReviewWordProjection;
import com.hydroyura.eta.dictionary.api.word.WordInfoId;
import com.hydroyura.eta.dictionary.api.word.WordStatus;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class StudentReviewViewTest {

    @Test
    void emptyShouldShowMessageAndOnlyBackButton() {
        var result = (ActionResult.EditMessageText) StudentReviewView.empty(7);

        assertThat(result.messageId()).isEqualTo(7);
        assertThat(result.text()).isEqualTo(Messages.REVIEW_EMPTY);
        assertThat(result.keyboard()).containsExactly(
                List.of(new ActionResult.InlineButton(Buttons.BACK_TO_STUDENT, "review:back")));
    }

    @Test
    void singlePageShouldShowWordsWithDatesAndNoPagination() {
        var result = (ActionResult.EditMessageText) StudentReviewView.list(5, List.of(
                word("travel", "путешествие", WordStatus.IN_PROGRESS, LocalDate.of(2026, 3, 9)),
                word("apple", "яблоко", WordStatus.NEW, LocalDate.of(2026, 3, 10))), 0, 1);

        assertThat(result.messageId()).isEqualTo(5);
        assertThat(result.text())
                .contains("travel: путешествие (🏃 Глагол, 🔄 В процессе), повтор: 09.03.2026")
                .contains("apple: яблоко (📛 Существительное, 🆕 Новое), повтор: 10.03.2026")
                .doesNotContain("Страница");
        assertThat(result.keyboard()).containsExactly(
                List.of(new ActionResult.InlineButton(Buttons.REVIEW_START, "review:now")),
                List.of(new ActionResult.InlineButton(Buttons.BACK_TO_STUDENT, "review:back")));
        assertCallbacksWithinLimit(result.keyboard());
    }

    @Test
    void multiplePagesShouldShowIndicatorAndPrevNextRow() {
        var words = List.of(word("a", "а", WordStatus.NEW, LocalDate.of(2026, 3, 10)));

        var first = (ActionResult.EditMessageText) StudentReviewView.list(5, words, 0, 2);
        var second = (ActionResult.EditMessageText) StudentReviewView.list(5, words, 1, 2);

        assertThat(first.text()).contains("Страница 1/2");
        assertThat(first.keyboard().get(0))
                .extracting(ActionResult.InlineButton::callbackData)
                .containsExactly("review:page:next");
        assertThat(second.text()).contains("Страница 2/2");
        assertThat(second.keyboard().get(0))
                .extracting(ActionResult.InlineButton::callbackData)
                .containsExactly("review:page:prev");
        assertThat(first.keyboard().get(1).get(0).callbackData()).isEqualTo("review:now");
        assertThat(first.keyboard().get(2).get(0).callbackData()).isEqualTo("review:back");
        assertCallbacksWithinLimit(first.keyboard());
        assertCallbacksWithinLimit(second.keyboard());
    }

    @Test
    void pageCallbacksShouldUseReviewPagePrefix() {
        var result = (ActionResult.EditMessageText) StudentReviewView.list(5,
                List.of(word("a", "а", WordStatus.NEW, LocalDate.of(2026, 3, 10))), 1, 3);

        var callbacks = result.keyboard().stream().flatMap(List::stream)
                .map(ActionResult.InlineButton::callbackData).toList();
        assertThat(callbacks).contains("review:page:prev", "review:page:next");
    }

    private static void assertCallbacksWithinLimit(List<List<ActionResult.InlineButton>> keyboard) {
        keyboard.stream().flatMap(List::stream).map(ActionResult.InlineButton::callbackData)
                .forEach(data -> assertThat(data.getBytes(StandardCharsets.UTF_8).length).isLessThanOrEqualTo(64));
    }

    private static ReviewWordProjection word(String value, String translation, WordStatus status, LocalDate date) {
        var pos = "travel".equals(value) ? PartOfSpeech.VERB : PartOfSpeech.NOUN;
        return new ReviewWordProjection(WordInfoId.generate(), value, List.of(translation), pos, status, date);
    }
}
