package com.hydroyura.eta.chatbot.application.statemachine.transition.exercisereview;

import com.hydroyura.eta.chatbot.application.statemachine.transition.StudentOptionsSupport;
import com.hydroyura.eta.chatbot.application.statemachine.transition.Transition;
import com.hydroyura.eta.chatbot.application.statemachine.transition.awaitingexercisewordselection.ExerciseWordSelectionSupport;
import com.hydroyura.eta.chatbot.domain.action.Action;
import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.chat.Chat;
import com.hydroyura.eta.chatbot.domain.chat.ChatState;
import com.hydroyura.eta.exercise.api.exercise.ExerciseId;
import com.hydroyura.eta.exercise.api.exercise.FindExercise;
import com.hydroyura.eta.exercise.api.interactive.PublishInteractiveExercise;
import com.hydroyura.eta.exercise.api.interactive.PublishInteractiveExerciseCommand;
import com.hydroyura.eta.generator.api.document.GenerateExercisePdf;
import com.hydroyura.eta.generator.api.document.GenerateExercisePdfCommand;
import com.hydroyura.eta.generator.api.document.PdfRenderException;
import java.util.List;
import lombok.extern.slf4j.Slf4j;

import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.EXERCISE_FLOW_KEYS;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.EXERCISE_ID;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.SELECTED_STUDENT_NAME;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.WORD_SELECTION_KEYS;
import static com.hydroyura.eta.chatbot.view.Messages.EXERCISE_ANSWERS_PDF_CAPTION;
import static com.hydroyura.eta.chatbot.view.Messages.EXERCISE_PDF_CAPTION;
import static com.hydroyura.eta.chatbot.view.Messages.EXERCISE_PUBLISHED_TEMPLATE;

/**
 * Кнопка «Одобрить» в ревью: публикует ссылку на одобренную версию, формирует PDF упражнения
 * (ученик + ответы для учителя) и отправляет их учителю вместе со ссылкой, возвращает чат к
 * опциям ученика и очищает контекст флоу упражнения.
 */
@Slf4j
public class ApproveCbExerciseReviewTransition implements Transition<Action.Callback> {

    private final PublishInteractiveExercise publishInteractiveExercise;

    private final ExerciseWordSelectionSupport support;

    private final FindExercise findExercise;

    private final GenerateExercisePdf generateExercisePdf;

    private final StudentOptionsSupport studentOptionsSupport;

    public ApproveCbExerciseReviewTransition(PublishInteractiveExercise publishInteractiveExercise,
            ExerciseWordSelectionSupport support, FindExercise findExercise, GenerateExercisePdf generateExercisePdf,
            StudentOptionsSupport studentOptionsSupport) {
        this.publishInteractiveExercise = publishInteractiveExercise;
        this.support = support;
        this.findExercise = findExercise;
        this.generateExercisePdf = generateExercisePdf;
        this.studentOptionsSupport = studentOptionsSupport;
    }

    @Override
    public ActionResult transit(Chat chat, Action.Callback callback) {
        var exerciseId = chat.get(EXERCISE_ID, ExerciseId.class);
        var dictionaryId = support.dictionaryId(chat);
        var teacherChatId = chat.getId().chatId();
        var studentName = chat.getOrDefault(SELECTED_STUDENT_NAME, String.class, "?");
        var cefrLevel = support.cefrLevel(chat).code();

        var published = publishInteractiveExercise.execute(
                new PublishInteractiveExerciseCommand(exerciseId, dictionaryId, teacherChatId, studentName));

        // Снимаем данные для PDF до очистки контекста (WORD_SELECTION).
        var exercise = findExercise.findById(exerciseId)
                .orElseThrow(() -> new IllegalStateException("Exercise not found: " + exerciseId));
        var vocabulary = List.copyOf(support.selectedWords(chat));

        reset(chat);

        var publishedText = EXERCISE_PUBLISHED_TEMPLATE.formatted(published.url());
        try {
            var bundle = generateExercisePdf.execute(
                    new GenerateExercisePdfCommand(exercise, vocabulary, studentName, cefrLevel));
            var documents = List.of(
                    new ActionResult.SendDocument(bundle.exercise().fileName(), bundle.exercise().content(),
                            EXERCISE_PDF_CAPTION),
                    new ActionResult.SendDocument(bundle.answers().fileName(), bundle.answers().content(),
                            EXERCISE_ANSWERS_PDF_CAPTION));
            return new ActionResult.SendDocuments(documents, publishedText, studentOptionsSupport.keyboard(chat));
        } catch (PdfRenderException e) {
            log.warn("Exercise PDF generation failed for exercise {}: {}", exerciseId, e.getMessage());
            return new ActionResult.TextWithInlineKeyboard(publishedText, studentOptionsSupport.keyboard(chat));
        }
    }

    private void reset(Chat chat) {
        chat.removeAll(EXERCISE_FLOW_KEYS);
        chat.removeAll(WORD_SELECTION_KEYS);
        chat.updateState(ChatState.STUDENT_OPTIONS);
    }
}
