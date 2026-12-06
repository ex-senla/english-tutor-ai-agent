package com.hydroyura.eta.generator.api.document;

public interface GenerateDictionaryPdf {

    PdfDocument execute(GenerateDictionaryPdfCommand command);
}
