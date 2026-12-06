package com.hydroyura.eta.dictionary.infrastructure.ai;

import com.hydroyura.eta.dictionary.api.word.PartOfSpeech;
import com.hydroyura.eta.dictionary.api.word.WordTranslationCommand;
import com.hydroyura.eta.dictionary.application.config.properties.WordInfoSpecificationProperties;
import com.hydroyura.eta.dictionary.application.config.properties.WordTranslationProperties;
import com.hydroyura.eta.shared.api.LlmOperation;
import com.hydroyura.eta.shared.api.LlmUsage;
import com.hydroyura.eta.shared.infrastructure.metrics.LlmUsageRecorder;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.ResponseEntity;
import org.springframework.ai.chat.metadata.ChatResponseMetadata;
import org.springframework.ai.chat.metadata.Usage;
import org.springframework.ai.chat.model.ChatResponse;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SpringAiWordTranslatorTest {

    private ChatClient chatClient;

    private ChatClient.ChatClientRequestSpec requestSpec;

    private ChatClient.CallResponseSpec callResponseSpec;

    private WordTranslationProperties properties;

    private SpringAiWordTranslator translator;

    private MeterRegistry meterRegistry;

    private LlmUsageRecorder llmUsageRecorder;

    @BeforeEach
    void setUp() {
        chatClient = mock(ChatClient.class);
        requestSpec = mock(ChatClient.ChatClientRequestSpec.class);
        callResponseSpec = mock(ChatClient.CallResponseSpec.class);
        properties = new WordTranslationProperties();
        meterRegistry = new SimpleMeterRegistry();
        llmUsageRecorder = mock(LlmUsageRecorder.class);
        translator = new SpringAiWordTranslator(chatClient, properties, new WordInfoSpecificationProperties(),
                meterRegistry, llmUsageRecorder);
    }

    @Test
    void shouldReturnValidTranslations() {
        stubResponse(new AiTranslationsResponse(List.of("яблоко", "фрукт", "яблочко")));

        var result = translator.translate(new WordTranslationCommand("apple", PartOfSpeech.NOUN));

        assertThat(result).containsExactly("яблоко", "фрукт", "яблочко");
    }

    @Test
    void shouldDiscardInvalidTranslations() {
        stubResponse(new AiTranslationsResponse(List.of("яблоко", "apple", "", "  ")));

        var result = translator.translate(new WordTranslationCommand("apple", PartOfSpeech.NOUN));

        assertThat(result).containsExactly("яблоко");
    }

    @Test
    void shouldDeduplicateTranslations() {
        stubResponse(new AiTranslationsResponse(List.of("дом", "дом", "здание")));

        var result = translator.translate(new WordTranslationCommand("house", PartOfSpeech.NOUN));

        assertThat(result).containsExactly("дом", "здание");
    }

    @Test
    void shouldLimitTranslationsToVariantCount() {
        properties.setVariantCount(2);
        stubResponse(new AiTranslationsResponse(List.of("яблоко", "фрукт", "яблочко")));

        var result = translator.translate(new WordTranslationCommand("apple", PartOfSpeech.NOUN));

        assertThat(result).containsExactly("яблоко", "фрукт");
    }

    @Test
    void shouldReturnEmptyListWhenChatClientThrows() {
        when(chatClient.prompt()).thenThrow(new RuntimeException("AI down"));

        var result = translator.translate(new WordTranslationCommand("apple", PartOfSpeech.NOUN));

        assertThat(result).isEmpty();
    }

    @Test
    void shouldReturnEmptyListWhenResponseEmpty() {
        stubResponse(new AiTranslationsResponse(List.of()));

        var result = translator.translate(new WordTranslationCommand("apple", PartOfSpeech.NOUN));

        assertThat(result).isEmpty();
    }

    @Test
    void shouldSuggestNounForSingleWord() {
        stubPosResponse(new AiPosTranslationsResponse("noun", List.of("яблоко", "фрукт")));

        var result = translator.suggestPosAndTranslations("apple");

        assertThat(result.partOfSpeech()).isEqualTo(PartOfSpeech.NOUN);
        assertThat(result.translations()).containsExactly("яблоко", "фрукт");
    }

    @Test
    void shouldSuggestExpressionForMultiword() {
        stubPosResponse(new AiPosTranslationsResponse("expression", List.of("ждать с нетерпением")));

        var result = translator.suggestPosAndTranslations("look forward to");

        assertThat(result.partOfSpeech()).isEqualTo(PartOfSpeech.EXPRESSION);
    }

    @Test
    void shouldReturnNullPosForUnknownPartOfSpeech() {
        stubPosResponse(new AiPosTranslationsResponse("adverb", List.of("перевод")));

        var result = translator.suggestPosAndTranslations("quickly");

        assertThat(result.partOfSpeech()).isNull();
    }

    @Test
    void shouldReturnNullPosWhenNoValidTranslations() {
        stubPosResponse(new AiPosTranslationsResponse("noun", List.of("apple", "123", "")));

        var result = translator.suggestPosAndTranslations("apple");

        assertThat(result.partOfSpeech()).isNull();
    }

    @Test
    void shouldDeduplicateAndLimitOneShotTranslations() {
        properties.setVariantCount(2);
        stubPosResponse(new AiPosTranslationsResponse("noun", List.of("дом", "дом", "здание", "крыша")));

        var result = translator.suggestPosAndTranslations("house");

        assertThat(result.translations()).containsExactly("дом", "здание");
    }

    @Test
    void shouldReturnNullPosWhenOneShotChatClientThrows() {
        when(chatClient.prompt()).thenThrow(new RuntimeException("AI down"));

        var result = translator.suggestPosAndTranslations("apple");

        assertThat(result.partOfSpeech()).isNull();
    }

    @Test
    void shouldRecordTransportErrorForTranslate() {
        when(chatClient.prompt()).thenThrow(new RuntimeException("AI down"));

        translator.translate(new WordTranslationCommand("apple", PartOfSpeech.NOUN));

        var counter = meterRegistry.find("eta.llm.call.errors")
                .tag("operation", "translate_word").tag("reason", "transport").counter();
        assertThat(counter).isNotNull();
        assertThat(counter.count()).isEqualTo(1);
    }

    @Test
    void shouldRecordInvalidResponseForTranslate() {
        stubResponse(new AiTranslationsResponse(List.of()));

        translator.translate(new WordTranslationCommand("apple", PartOfSpeech.NOUN));

        var counter = meterRegistry.find("eta.llm.call.errors")
                .tag("operation", "translate_word").tag("reason", "invalid_response").counter();
        assertThat(counter).isNotNull();
        assertThat(counter.count()).isEqualTo(1);
    }

    @Test
    void shouldRecordTransportErrorForOneShot() {
        when(chatClient.prompt()).thenThrow(new RuntimeException("AI down"));

        translator.suggestPosAndTranslations("apple");

        var counter = meterRegistry.find("eta.llm.call.errors")
                .tag("operation", "suggest_pos_translations").tag("reason", "transport").counter();
        assertThat(counter).isNotNull();
        assertThat(counter.count()).isEqualTo(1);
    }

    @Test
    void shouldRecordInvalidResponseForUnknownOneShotPos() {
        stubPosResponse(new AiPosTranslationsResponse("adverb", List.of("перевод")));

        translator.suggestPosAndTranslations("quickly");

        var counter = meterRegistry.find("eta.llm.call.errors")
                .tag("operation", "suggest_pos_translations").tag("reason", "invalid_response").counter();
        assertThat(counter).isNotNull();
        assertThat(counter.count()).isEqualTo(1);
    }

    private void stubPosResponse(AiPosTranslationsResponse response) {
        when(chatClient.prompt()).thenReturn(requestSpec);
        when(requestSpec.system(anyString())).thenReturn(requestSpec);
        when(requestSpec.user(anyString())).thenReturn(requestSpec);
        when(requestSpec.call()).thenReturn(callResponseSpec);
        var entity = posResponseEntity(response);
        when(callResponseSpec.responseEntity(AiPosTranslationsResponse.class)).thenReturn(entity);
    }

    private void stubResponse(AiTranslationsResponse response) {
        when(chatClient.prompt()).thenReturn(requestSpec);
        when(requestSpec.system(anyString())).thenReturn(requestSpec);
        when(requestSpec.user(anyString())).thenReturn(requestSpec);
        when(requestSpec.call()).thenReturn(callResponseSpec);
        var entity = responseEntity(response);
        when(callResponseSpec.responseEntity(AiTranslationsResponse.class)).thenReturn(entity);
    }

    private ResponseEntity<ChatResponse, AiTranslationsResponse> responseEntity(AiTranslationsResponse response) {
        return new ResponseEntity<>(chatResponse(), response);
    }

    private ResponseEntity<ChatResponse, AiPosTranslationsResponse> posResponseEntity(
            AiPosTranslationsResponse response) {
        return new ResponseEntity<>(chatResponse(), response);
    }

    private ChatResponse chatResponse() {
        var chatResponse = mock(ChatResponse.class);
        var metadata = mock(ChatResponseMetadata.class);
        var usage = mock(Usage.class);
        when(usage.getPromptTokens()).thenReturn(1000);
        when(usage.getCompletionTokens()).thenReturn(250);
        when(metadata.getUsage()).thenReturn(usage);
        when(metadata.getModel()).thenReturn("deepseek-chat");
        when(chatResponse.getMetadata()).thenReturn(metadata);
        return chatResponse;
    }

    @Test
    void shouldRecordUsageForTranslate() {
        stubResponse(new AiTranslationsResponse(List.of("яблоко")));

        translator.translate(new WordTranslationCommand("apple", PartOfSpeech.NOUN));

        verify(llmUsageRecorder).record(LlmOperation.TRANSLATE_WORD, new LlmUsage(1000, 250, "deepseek-chat"));
    }

    @Test
    void shouldRecordUsageForSuggestPosAndTranslations() {
        stubPosResponse(new AiPosTranslationsResponse("noun", List.of("яблоко", "фрукт")));

        translator.suggestPosAndTranslations("apple");

        verify(llmUsageRecorder).record(LlmOperation.SUGGEST_POS_TRANSLATIONS,
                new LlmUsage(1000, 250, "deepseek-chat"));
    }
}
