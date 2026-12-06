package com.hydroyura.eta.chatbot.application.statemachine.transition.studentdictionary;

import com.hydroyura.eta.chatbot.application.statemachine.transition.StudentSupport;
import com.hydroyura.eta.chatbot.application.statemachine.transition.Transition;
import com.hydroyura.eta.chatbot.domain.action.Action;
import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.chat.Chat;
import com.hydroyura.eta.dictionary.api.dictionary.FindWords;
import com.hydroyura.eta.generator.api.document.GenerateDictionaryPdf;
import com.hydroyura.eta.generator.api.document.GenerateDictionaryPdfCommand;
import com.hydroyura.eta.generator.api.document.PdfRenderException;
import com.hydroyura.eta.student.api.student.CefrLevel;
import com.hydroyura.eta.student.api.student.StudentQuery;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.SELECTED_STUDENT_NAME;
import static com.hydroyura.eta.chatbot.view.Messages.DICTIONARY_PDF_CAPTION;
import static com.hydroyura.eta.chatbot.view.Messages.DICTIONARY_PDF_ERROR;

@RequiredArgsConstructor
@Slf4j
public class ExportCbStudentDictionaryTransition implements Transition<Action.Callback> {

    private final StudentQuery studentQuery;

    private final FindWords findWords;

    private final GenerateDictionaryPdf generateDictionaryPdf;

    @Override
    public ActionResult transit(Chat chat, Action.Callback callback) {
        var studentId = StudentSupport.selectedStudentId(chat);
        var dictionaryId = studentQuery.getDictionaryId(studentId)
                .orElseThrow(() -> new IllegalStateException("No dictionary for student " + studentId));
        var cefrLevel = studentQuery.getCefrLevel(studentId).map(CefrLevel::code).orElse("");
        var studentName = chat.getOrDefault(SELECTED_STUDENT_NAME, String.class, "");
        var words = List.copyOf(findWords.findByDictionaryId(dictionaryId));

        try {
            var document = generateDictionaryPdf.execute(
                    new GenerateDictionaryPdfCommand(studentName, cefrLevel, words));
            return new ActionResult.SendDocument(document.fileName(), document.content(),
                    DICTIONARY_PDF_CAPTION.formatted(studentName));
        } catch (PdfRenderException e) {
            log.warn("Dictionary PDF export failed for student {}: {}", studentId, e.getMessage());
            return new ActionResult.TextResponse(DICTIONARY_PDF_ERROR);
        }
    }
}
