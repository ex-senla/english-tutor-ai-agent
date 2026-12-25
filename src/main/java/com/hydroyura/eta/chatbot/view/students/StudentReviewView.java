package com.hydroyura.eta.chatbot.view.students;

import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.view.Buttons;
import com.hydroyura.eta.chatbot.view.Callbacks;
import com.hydroyura.eta.chatbot.view.Messages;
import com.hydroyura.eta.chatbot.view.util.ViewUtils;
import com.hydroyura.eta.chatbot.view.word.WordView;
import com.hydroyura.eta.dictionary.api.word.ReviewWordProjection;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

import static com.hydroyura.eta.chatbot.view.util.ViewUtils.createCallbackData;

/**
 * Экран «к повторению сегодня» (issue #102, design D10): постраничный список слов с датой
 * повторения и кнопками «🎯 Повторить сейчас» / «🔙 Назад» либо пустое состояние с единственной
 * кнопкой «🔙 Назад». Обе формы — {@code EditMessageText} (одно активное inline-меню, #131).
 */
public final class StudentReviewView {

    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("dd.MM.yyyy");

    private StudentReviewView() {
    }

    public static ActionResult list(int messageId, List<ReviewWordProjection> pageWords, int page, int totalPages) {
        var indicator = ViewUtils.pageIndicator(page, totalPages);
        var lines = pageWords.stream()
                .map(StudentReviewView::formatWord)
                .collect(Collectors.joining("\n"));
        var text = indicator.isEmpty()
                ? Messages.REVIEW_HEADER + "\n" + lines
                : Messages.REVIEW_HEADER + "\n" + indicator + "\n" + lines;

        var keyboard = new ArrayList<List<ActionResult.InlineButton>>();
        ViewUtils.appendPaginationRow(keyboard, page, totalPages, Callbacks.REVIEW_PAGE);
        keyboard.add(List.of(new ActionResult.InlineButton(Buttons.REVIEW_START,
                createCallbackData(Callbacks.REVIEW, Callbacks.REVIEW_NOW))));
        keyboard.add(List.of(new ActionResult.InlineButton(Buttons.BACK_TO_STUDENT,
                createCallbackData(Callbacks.REVIEW, Callbacks.REVIEW_BACK))));
        return new ActionResult.EditMessageText(messageId, text, keyboard);
    }

    public static ActionResult empty(int messageId) {
        return new ActionResult.EditMessageText(messageId, Messages.REVIEW_EMPTY, List.of(
                List.of(new ActionResult.InlineButton(Buttons.BACK_TO_STUDENT,
                        createCallbackData(Callbacks.REVIEW, Callbacks.REVIEW_BACK)))));
    }

    private static String formatWord(ReviewWordProjection word) {
        return Messages.REVIEW_WORD_LINE.formatted(
                word.value(),
                String.join(", ", word.translations()),
                WordView.posLabel(word.partOfSpeech()),
                WordView.statusLabel(word.status()),
                word.nextReviewAt().format(DATE_FORMAT));
    }
}
