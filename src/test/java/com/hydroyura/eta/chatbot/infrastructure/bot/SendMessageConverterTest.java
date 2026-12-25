package com.hydroyura.eta.chatbot.infrastructure.bot;

import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.telegram.telegrambots.meta.api.methods.send.SendDocument;
import org.telegram.telegrambots.meta.api.methods.send.SendMessage;
import org.telegram.telegrambots.meta.api.methods.send.SendVideo;
import org.telegram.telegrambots.meta.api.methods.updatingmessages.EditMessageText;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SendMessageConverterTest {

    private final SendMessageConverter converter = new SendMessageConverter();

    @Test
    void shouldConvertSingleSendDocument() {
        var result = new ActionResult.SendDocument("exercise.pdf", "data".getBytes(StandardCharsets.UTF_8), "cap");

        var doc = converter.convertDocument(result, 123L);

        assertThat(doc.getChatId()).isEqualTo("123");
        assertThat(doc.getCaption()).isEqualTo("cap");
        assertThat(doc.getDocument()).isNotNull();
    }

    @Test
    void shouldConvertSingleSendDocumentViaConvert() {
        var result = new ActionResult.SendDocument("exercise.pdf", "data".getBytes(StandardCharsets.UTF_8), "cap");

        var response = converter.convert(result, 123L);

        assertThat(response).isInstanceOf(SendDocument.class);
    }

    @Test
    void shouldConvertSendVideoByFileIdWithoutBytesOrParseMode() {
        var result = new ActionResult.SendVideo("file-id-123", "🎬 Урок и слова");

        var video = converter.convertVideo(result, 123L);

        assertThat(video.getChatId()).isEqualTo("123");
        assertThat(video.getCaption()).isEqualTo("🎬 Урок и слова");
        assertThat(video.getVideo().getAttachName()).isEqualTo("file-id-123");
        assertThat(video.getVideo().getNewMediaStream()).isNull();
        assertThat(video.getVideo().getNewMediaFile()).isNull();
        assertThat(video.getParseMode()).isNullOrEmpty();
    }

    @Test
    void shouldConvertSendVideoViaConvert() {
        var result = new ActionResult.SendVideo("file-id-123", "подпись");

        var response = converter.convert(result, 123L);

        assertThat(response).isInstanceOf(SendVideo.class);
        assertThat(((SendVideo) response).getVideo().getAttachName()).isEqualTo("file-id-123");
    }

    @Test
    void shouldRejectSendDocumentsInConvert() {
        var result = new ActionResult.SendDocuments(List.of(), "menu", List.of());

        assertThatThrownBy(() -> converter.convert(result, 1L))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void shouldTruncateTextResponseToTelegramLimit() {
        var text = "a".repeat(4097);

        var message = (SendMessage) converter.convert(new ActionResult.TextResponse(text), 1L);

        assertThat(message.getText()).hasSize(4096).isEqualTo("a".repeat(4096));
    }

    @Test
    void shouldTruncateLongTextToTelegramLimit() {
        var text = "b".repeat(10_000);

        var message = (SendMessage) converter.convert(new ActionResult.TextResponse(text), 1L);

        assertThat(message.getText()).hasSize(4096).isEqualTo("b".repeat(4096));
    }

    @Test
    void shouldKeepTextExactlyAtLimitUnchanged() {
        var text = "c".repeat(4096);

        var message = (SendMessage) converter.convert(new ActionResult.TextResponse(text), 1L);

        assertThat(message.getText()).isEqualTo(text);
    }

    @Test
    void shouldKeepShortTextUnchanged() {
        var text = "short";

        var message = (SendMessage) converter.convert(new ActionResult.TextResponse(text), 1L);

        assertThat(message.getText()).isEqualTo(text);
    }

    @Test
    void shouldNotLeaveDanglingSurrogateOnBoundary() {
        var text = "a".repeat(4095) + "😀";

        var message = (SendMessage) converter.convert(new ActionResult.TextResponse(text), 1L);

        var result = message.getText();
        assertThat(result).hasSize(4095);
        assertThat(Character.isHighSurrogate(result.charAt(result.length() - 1))).isFalse();
    }

    @Test
    void shouldTruncateAllTextOutputs() {
        var text = "x".repeat(5000);
        var inline = List.of(List.of(new ActionResult.InlineButton("btn", "data")));
        var reply = List.of(List.of("btn"));

        var plain = (SendMessage) converter.convert(new ActionResult.TextResponse(text), 1L);
        var inlineMessage = (SendMessage) converter.convert(new ActionResult.TextWithInlineKeyboard(text, inline), 1L);
        var replyMessage = (SendMessage) converter.convert(new ActionResult.TextWithReplyKeyboard(text, reply, null),
                1L);
        var edit = (EditMessageText) converter.convert(new ActionResult.EditMessageText(1, text, inline), 1L);

        assertThat(plain.getText()).hasSize(4096);
        assertThat(inlineMessage.getText()).hasSize(4096);
        assertThat(replyMessage.getText()).hasSize(4096);
        assertThat(edit.getText()).hasSize(4096);
    }
}
