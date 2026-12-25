package com.hydroyura.eta.generator.api.document;

/**
 * Порт генерации PDF-отчёта о прогрессе ученика за период (named interface {@code document}).
 */
public interface GenerateProgressPdf {

    PdfDocument execute(GenerateProgressPdfCommand command);
}
