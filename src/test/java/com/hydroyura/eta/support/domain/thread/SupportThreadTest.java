package com.hydroyura.eta.support.domain.thread;

import com.hydroyura.eta.support.api.support.SupportAuthor;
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
    void supportMessageShouldRejectNullComponents() {
        var id = SupportMessageId.generate();

        assertThatThrownBy(() -> new SupportMessage(null, SupportAuthor.TEACHER, "text", NOW))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new SupportMessage(id, null, "text", NOW))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new SupportMessage(id, SupportAuthor.TEACHER, null, NOW))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new SupportMessage(id, SupportAuthor.TEACHER, "text", null))
                .isInstanceOf(NullPointerException.class);
    }
}
