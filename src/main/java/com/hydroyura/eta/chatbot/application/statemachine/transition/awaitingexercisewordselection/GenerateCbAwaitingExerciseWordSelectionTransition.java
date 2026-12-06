package com.hydroyura.eta.chatbot.application.statemachine.transition.awaitingexercisewordselection;

import com.hydroyura.eta.chatbot.application.config.properties.ChatbotExerciseGenerationProperties;
import com.hydroyura.eta.chatbot.application.ratelimit.LlmRateGroup;
import com.hydroyura.eta.chatbot.application.statemachine.transition.LlmRateLimitSupport;
import com.hydroyura.eta.chatbot.application.statemachine.transition.StudentSupport;
import com.hydroyura.eta.chatbot.application.statemachine.transition.Transition;
import com.hydroyura.eta.chatbot.domain.action.Action;
import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.chat.Chat;
import com.hydroyura.eta.chatbot.domain.chat.ChatState;
import com.hydroyura.eta.chatbot.view.exercise.ExerciseWordSelectionView;
import com.hydroyura.eta.chatbot.view.students.StudentView;
import com.hydroyura.eta.dictionary.api.word.WordInfoId;
import com.hydroyura.eta.dictionary.api.word.WordProjection;
import com.hydroyura.eta.exercise.api.exercise.ExerciseDto;
import com.hydroyura.eta.exercise.api.exercise.ExerciseGenerationException;
import com.hydroyura.eta.exercise.api.exercise.ExerciseTopic;
import com.hydroyura.eta.exercise.api.exercise.ExerciseType;
import com.hydroyura.eta.exercise.api.exercise.GenerateExercise;
import com.hydroyura.eta.exercise.api.exercise.GenerateExerciseCommand;
import com.hydroyura.eta.generator.api.document.GenerateExercisePdf;
import com.hydroyura.eta.generator.api.document.GenerateExercisePdfCommand;
import com.hydroyura.eta.generator.api.document.PdfRenderException;
import java.util.List;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.EXERCISE_FLOW_KEYS;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.EXERCISE_TOPIC;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.EXERCISE_THEMATIC_TOPIC;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.EXERCISE_TYPE;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.SELECTED_STUDENT_NAME;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.WORD_SELECTION_KEYS;
import static com.hydroyura.eta.chatbot.view.Messages.EXERCISE_PDF_ERROR;
import static com.hydroyura.eta.chatbot.view.Messages.LLM_RATE_LIMIT_EXCEEDED;

@RequiredArgsConstructor
@Slf4j
public class GenerateCbAwaitingExerciseWordSelectionTransition implements Transition<Action.Callback> {

    private final boolean withWords;

    private final ExerciseWordSelectionSupport support;

    private final GenerateExercise generateExercise;

    private final GenerateExercisePdf generateExercisePdf;

    private final ChatbotExerciseGenerationProperties properties;

    private final LlmRateLimitSupport rateLimitSupport;

    @Override
    public ActionResult transit(Chat chat, Action.Callback callback) {
        var selected = support.selectedWordIds(chat);
        if (withWords && selected.isEmpty()) {
            return ExerciseWordSelectionView.warning(callback.messageId());
        }

        return generate(chat, callback.messageId(), withWords ? selected : Set.of());
    }

    private ActionResult generate(Chat chat, int messageId, Set<WordInfoId> wordIds) {
        if (!rateLimitSupport.allowed(chat, chat.getId().chatId(), LlmRateGroup.GENERATE)) {
            reset(chat);
            return new ActionResult.TextWithInlineKeyboard(LLM_RATE_LIMIT_EXCEEDED, StudentView.optionsKeyboard());
        }

        var topic = chat.get(EXERCISE_TOPIC, ExerciseTopic.class);
        var thematicTopic = chat.get(EXERCISE_THEMATIC_TOPIC, String.class);
        var exerciseType = chat.get(EXERCISE_TYPE, ExerciseType.class);

        var studentId = StudentSupport.selectedStudentId(chat);
        var dictionaryId = support.dictionaryId(chat);
        var cefrLevel = support.cefrLevel(chat);

        ExerciseDto exercise = null;
        try {
            exercise = generateExercise.execute(new GenerateExerciseCommand(exerciseType, topic, thematicTopic,
                    dictionaryId, cefrLevel.code(), wordIds));

            var vocabulary = withWords ? support.selectedWords(chat) : List.<WordProjection>of();
            var studentName = chat.getOrDefault(SELECTED_STUDENT_NAME, String.class, "?");

            var bundle = generateExercisePdf.execute(new GenerateExercisePdfCommand(exercise, vocabulary, studentName,
                    cefrLevel.code()));
            log.info("Exercise {} rendered to PDF (exercise + answers)", exercise.id());
            reset(chat);
            return new ActionResult.SendDocuments(List.of(
                    new ActionResult.SendDocument(bundle.exercise().fileName(), bundle.exercise().content(),
                            "Упражнение"),
                    new ActionResult.SendDocument(bundle.answers().fileName(), bundle.answers().content(), "Ответы")
            ), "Ученик: " + studentName, StudentView.optionsKeyboard());
        } catch (ExerciseGenerationException e) {
            log.warn("Exercise generation failed: {}", e.getMessage());
            reset(chat);
            return new ActionResult.TextWithInlineKeyboard(properties.getErrorMessage(), StudentView.optionsKeyboard());
        } catch (PdfRenderException e) {
            log.warn("PDF render failed for exercise {}: {}", exercise.id(), e.getMessage());
            reset(chat);
            return new ActionResult.TextWithInlineKeyboard(EXERCISE_PDF_ERROR, StudentView.optionsKeyboard());
        }
    }

    private void reset(Chat chat) {
        chat.removeAll(EXERCISE_FLOW_KEYS);
        chat.removeAll(WORD_SELECTION_KEYS);
        chat.updateState(ChatState.STUDENT_OPTIONS);
    }
}
