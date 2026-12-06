package com.hydroyura.eta.support.application.usecase;

import com.hydroyura.eta.audit.api.audit.AdminAuditAction;
import com.hydroyura.eta.audit.api.audit.AdminAuditTargetType;
import com.hydroyura.eta.audit.api.audit.RecordAdminAudit;
import com.hydroyura.eta.audit.api.audit.RecordAdminAuditCommand;
import com.hydroyura.eta.support.api.support.SupportAuthor;
import com.hydroyura.eta.support.api.support.SupportThreadClosedException;
import com.hydroyura.eta.support.api.support.SupportThreadId;
import com.hydroyura.eta.support.api.support.SupportThreadNotFoundException;
import com.hydroyura.eta.support.domain.thread.SupportThread;
import com.hydroyura.eta.support.domain.thread.SupportThreadRepository;
import com.hydroyura.eta.support.domain.thread.SupportThreadStatus;
import com.hydroyura.eta.teacher.api.teacher.TeacherId;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AppendSupportMessageAttemptTest {

    private final SupportThreadRepository repository = mock(SupportThreadRepository.class);

    private final RecordAdminAudit recordAdminAudit = mock(RecordAdminAudit.class);

    @Test
    void appendShouldAddMessageAndTouchLastMessageAt() {
        var thread = SupportThread.open(SupportThreadId.generate(), TeacherId.generate(), Instant.now());
        when(repository.findById(thread.getId())).thenReturn(Optional.of(thread));

        new AppendSupportMessageAttempt(repository, recordAdminAudit)
                .append(thread.getId(), SupportAuthor.TEACHER, "hello", null);

        assertThat(thread.getMessages()).hasSize(1);
        assertThat(thread.getMessages().get(0).author()).isEqualTo(SupportAuthor.TEACHER);
        assertThat(thread.getMessages().get(0).id()).isNotNull();
        assertThat(thread.getLastMessageAt()).isNotNull();
        verify(repository).save(thread);
        verify(recordAdminAudit, never()).record(any());
    }

    @Test
    void appendAdminShouldRecordAuditInSameTransaction() {
        var thread = SupportThread.open(SupportThreadId.generate(), TeacherId.generate(), Instant.now());
        when(repository.findById(thread.getId())).thenReturn(Optional.of(thread));
        var actor = TeacherId.generate();

        new AppendSupportMessageAttempt(repository, recordAdminAudit)
                .append(thread.getId(), SupportAuthor.ADMIN, "hello", actor);

        assertThat(thread.getMessages()).hasSize(1);
        verify(repository).save(thread);

        var audit = ArgumentCaptor.forClass(RecordAdminAuditCommand.class);
        verify(recordAdminAudit).record(audit.capture());
        assertThat(audit.getValue().actorTeacherId()).isEqualTo(actor);
        assertThat(audit.getValue().action()).isEqualTo(AdminAuditAction.SUPPORT_THREAD_REPLY);
        assertThat(audit.getValue().targetType()).isEqualTo(AdminAuditTargetType.SUPPORT_THREAD);
        assertThat(audit.getValue().targetId()).isEqualTo(thread.getId().value());
        assertThat(audit.getValue().metadata()).isNull();
    }

    @Test
    void appendAdminShouldFailLoudWithoutActor() {
        var thread = SupportThread.open(SupportThreadId.generate(), TeacherId.generate(), Instant.now());
        when(repository.findById(thread.getId())).thenReturn(Optional.of(thread));

        assertThatThrownBy(() -> new AppendSupportMessageAttempt(repository, recordAdminAudit)
                .append(thread.getId(), SupportAuthor.ADMIN, "hello", null))
                .isInstanceOf(NullPointerException.class)
                .hasMessageContaining("actorTeacherId");

        assertThat(thread.getMessages()).isEmpty();
        verify(repository, never()).save(any());
        verify(recordAdminAudit, never()).record(any());
    }

    @Test
    void appendShouldThrowWhenThreadNotFound() {
        var threadId = SupportThreadId.generate();
        when(repository.findById(threadId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> new AppendSupportMessageAttempt(repository, recordAdminAudit)
                .append(threadId, SupportAuthor.TEACHER, "hello", null))
                .isInstanceOf(SupportThreadNotFoundException.class)
                .hasMessageContaining("Support thread not found");

        verify(repository, never()).save(any());
        verify(recordAdminAudit, never()).record(any());
    }

    @Test
    void appendShouldThrowWhenThreadClosed() {
        var thread = SupportThread.reconstitute(
                SupportThreadId.generate(), TeacherId.generate(), SupportThreadStatus.CLOSED,
                Instant.now(), Instant.now(), List.of());
        when(repository.findById(thread.getId())).thenReturn(Optional.of(thread));

        assertThatThrownBy(() -> new AppendSupportMessageAttempt(repository, recordAdminAudit)
                .append(thread.getId(), SupportAuthor.TEACHER, "hello", null))
                .isInstanceOf(SupportThreadClosedException.class)
                .hasMessageContaining("Support thread is closed");

        assertThat(thread.getMessages()).isEmpty();
        verify(repository, never()).save(any());
        verify(recordAdminAudit, never()).record(any());
    }
}
