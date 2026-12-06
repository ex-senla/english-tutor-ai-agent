package com.hydroyura.eta.support.domain.thread;

import com.hydroyura.eta.support.api.support.AppendSupportMessage;
import com.hydroyura.eta.support.api.support.SupportAuthor;
import com.hydroyura.eta.support.api.support.SupportMessageValidationException;
import com.hydroyura.eta.support.api.support.SupportThreadClosedException;
import com.hydroyura.eta.support.api.support.SupportThreadId;
import com.hydroyura.eta.teacher.api.teacher.TeacherId;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SupportThreadTest {

    private static final Instant NOW = Instant.parse("2026-01-01T10:00:00Z");

    @Test
    void appendMessageShouldAssignUniqueNonNullId() {
        var thread = SupportThread.open(SupportThreadId.generate(), TeacherId.generate(), NOW);

        thread.appendMessage(SupportAuthor.TEACHER, "first", NOW);
        thread.appendMessage(SupportAuthor.ADMIN, "second", NOW.plusSeconds(1));

        var messages = thread.getMessages();
        assertThat(messages).hasSize(2);
        assertThat(messages.get(0).id()).isNotNull();
        assertThat(messages.get(1).id()).isNotNull();
        assertThat(messages.get(0).id()).isNotEqualTo(messages.get(1).id());
    }

    @Test
    void appendMessageShouldNotChangeExistingMessageIds() {
        var thread = SupportThread.open(SupportThreadId.generate(), TeacherId.generate(), NOW);
        thread.appendMessage(SupportAuthor.TEACHER, "first", NOW);
        var existingId = thread.getMessages().get(0).id();

        thread.appendMessage(SupportAuthor.ADMIN, "second", NOW.plusSeconds(1));

        assertThat(thread.getMessages().get(0).id()).isEqualTo(existingId);
        assertThat(thread.getMessages()).hasSize(2);
    }

    @Test
    void reconstituteShouldPreserveGivenMessageIds() {
        var messageId = new SupportMessageId(UUID.randomUUID());
        var message = new SupportMessage(messageId, SupportAuthor.TEACHER, "hello", NOW);

        var thread = SupportThread.reconstitute(
                SupportThreadId.generate(), TeacherId.generate(), SupportThreadStatus.OPEN, NOW, NOW, List.of(message));

        assertThat(thread.getMessages()).hasSize(1);
        assertThat(thread.getMessages().get(0).id()).isEqualTo(messageId);
    }

    @Test
    void supportMessageIdShouldRejectNullAndGenerateUnique() {
        assertThatThrownBy(() -> new SupportMessageId(null))
                .isInstanceOf(NullPointerException.class);

        assertThat(SupportMessageId.generate().value()).isNotNull();
        assertThat(SupportMessageId.generate()).isNotEqualTo(SupportMessageId.generate());
    }

    @Test
    void appendMessageShouldRejectBlankTextAndKeepLastMessageAt() {
        var thread = SupportThread.open(SupportThreadId.generate(), TeacherId.generate(), NOW);

        assertThatThrownBy(() -> thread.appendMessage(SupportAuthor.TEACHER, "", NOW))
                .isInstanceOf(SupportMessageValidationException.class);

        assertThat(thread.getMessages()).isEmpty();
        assertThat(thread.getLastMessageAt()).isNull();
    }

    @Test
    void appendMessageShouldRejectWhitespaceOnlyText() {
        var thread = SupportThread.open(SupportThreadId.generate(), TeacherId.generate(), NOW);

        assertThatThrownBy(() -> thread.appendMessage(SupportAuthor.TEACHER, "   ", NOW))
                .isInstanceOf(SupportMessageValidationException.class);

        assertThat(thread.getMessages()).isEmpty();
    }

    @Test
    void appendMessageShouldRejectNullTextWithNpe() {
        var thread = SupportThread.open(SupportThreadId.generate(), TeacherId.generate(), NOW);

        assertThatThrownBy(() -> thread.appendMessage(SupportAuthor.TEACHER, null, NOW))
                .isInstanceOf(NullPointerException.class);
    }

    @Test
    void appendMessageShouldAcceptExactlyMaxLength() {
        var thread = SupportThread.open(SupportThreadId.generate(), TeacherId.generate(), NOW);
        var text = "a".repeat(AppendSupportMessage.MAX_MESSAGE_TEXT_LENGTH);

        thread.appendMessage(SupportAuthor.TEACHER, text, NOW);

        assertThat(thread.getMessages()).hasSize(1);
        assertThat(thread.getMessages().get(0).author()).isEqualTo(SupportAuthor.TEACHER);
        assertThat(thread.getMessages().get(0).createdAt()).isEqualTo(NOW);
        assertThat(thread.getLastMessageAt()).isEqualTo(NOW);
    }

    @Test
    void appendMessageShouldRejectTooLongTextWithoutLeakingIt() {
        var thread = SupportThread.open(SupportThreadId.generate(), TeacherId.generate(), NOW);
        var text = "a".repeat(AppendSupportMessage.MAX_MESSAGE_TEXT_LENGTH + 1);

        assertThatThrownBy(() -> thread.appendMessage(SupportAuthor.TEACHER, text, NOW))
                .isInstanceOf(SupportMessageValidationException.class)
                .hasMessageNotContaining(text);

        assertThat(thread.getMessages()).isEmpty();
        assertThat(thread.getLastMessageAt()).isNull();
    }

    @Test
    void appendMessageShouldRejectClosedThread() {
        var thread = SupportThread.reconstitute(
                SupportThreadId.generate(), TeacherId.generate(), SupportThreadStatus.CLOSED,
                NOW, NOW, List.of());

        assertThatThrownBy(() -> thread.appendMessage(SupportAuthor.TEACHER, "hello", NOW))
                .isInstanceOf(SupportThreadClosedException.class);

        assertThat(thread.getMessages()).isEmpty();
    }

    @Test
    void appendMessageShouldValidateTextBeforeStatus() {
        var thread = SupportThread.reconstitute(
                SupportThreadId.generate(), TeacherId.generate(), SupportThreadStatus.CLOSED,
                NOW, NOW, List.of());

        assertThatThrownBy(() -> thread.appendMessage(SupportAuthor.TEACHER, "   ", NOW))
                .isInstanceOf(SupportMessageValidationException.class);
    }

    @Test
    void closeShouldTransitionOpenToClosed() {
        var thread = SupportThread.open(SupportThreadId.generate(), TeacherId.generate(), NOW);
        thread.appendMessage(SupportAuthor.TEACHER, "hello", NOW.plusSeconds(1));

        thread.close();

        assertThat(thread.getStatus()).isEqualTo(SupportThreadStatus.CLOSED);
        assertThat(thread.getCreatedAt()).isEqualTo(NOW);
        assertThat(thread.getLastMessageAt()).isEqualTo(NOW.plusSeconds(1));
        assertThat(thread.getMessages()).hasSize(1);
    }

    @Test
    void closeShouldBeNoOpOnClosedThread() {
        var message = new SupportMessage(new SupportMessageId(UUID.randomUUID()), SupportAuthor.TEACHER, "hello",
                NOW);
        var thread = SupportThread.reconstitute(
                SupportThreadId.generate(), TeacherId.generate(), SupportThreadStatus.CLOSED,
                NOW, NOW, List.of(message));

        thread.close();

        assertThat(thread.getStatus()).isEqualTo(SupportThreadStatus.CLOSED);
        assertThat(thread.getCreatedAt()).isEqualTo(NOW);
        assertThat(thread.getLastMessageAt()).isEqualTo(NOW);
        assertThat(thread.getMessages()).containsExactly(message);
    }
}
