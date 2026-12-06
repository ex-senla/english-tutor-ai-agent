package com.hydroyura.eta.support.application.usecase;

import com.hydroyura.eta.audit.api.audit.AdminAuditAction;
import com.hydroyura.eta.audit.api.audit.AdminAuditTargetType;
import com.hydroyura.eta.audit.api.audit.RecordAdminAudit;
import com.hydroyura.eta.audit.api.audit.RecordAdminAuditCommand;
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

class CloseSupportThreadUseCaseTest {

    private final SupportThreadRepository repository = mock(SupportThreadRepository.class);

    private final RecordAdminAudit recordAdminAudit = mock(RecordAdminAudit.class);

    private final TeacherId actor = TeacherId.generate();

    @Test
    void closeShouldCloseOpenThreadAndSave() {
        var thread = SupportThread.open(SupportThreadId.generate(), TeacherId.generate(), Instant.now());
        when(repository.findById(thread.getId())).thenReturn(Optional.of(thread));
        when(repository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        var info = new CloseSupportThreadUseCase(repository, recordAdminAudit).close(thread.getId(), actor);

        assertThat(thread.getStatus()).isEqualTo(SupportThreadStatus.CLOSED);
        var captor = ArgumentCaptor.forClass(SupportThread.class);
        verify(repository).save(captor.capture());
        assertThat(captor.getValue().getStatus()).isEqualTo(SupportThreadStatus.CLOSED);
        assertThat(info.id()).isEqualTo(thread.getId());

        var audit = ArgumentCaptor.forClass(RecordAdminAuditCommand.class);
        verify(recordAdminAudit).record(audit.capture());
        assertThat(audit.getValue().actorTeacherId()).isEqualTo(actor);
        assertThat(audit.getValue().action()).isEqualTo(AdminAuditAction.SUPPORT_THREAD_CLOSE);
        assertThat(audit.getValue().targetType()).isEqualTo(AdminAuditTargetType.SUPPORT_THREAD);
        assertThat(audit.getValue().targetId()).isEqualTo(thread.getId().value());
        assertThat(audit.getValue().metadata()).isNull();
    }

    @Test
    void closeShouldSucceedWithoutChangeOnClosedThread() {
        var thread = SupportThread.reconstitute(
                SupportThreadId.generate(), TeacherId.generate(), SupportThreadStatus.CLOSED,
                Instant.now(), Instant.now(), List.of());
        when(repository.findById(thread.getId())).thenReturn(Optional.of(thread));
        when(repository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        var info = new CloseSupportThreadUseCase(repository, recordAdminAudit).close(thread.getId(), actor);

        assertThat(thread.getStatus()).isEqualTo(SupportThreadStatus.CLOSED);
        verify(repository).save(thread);
        verify(recordAdminAudit).record(any());
        assertThat(info.id()).isEqualTo(thread.getId());
    }

    @Test
    void closeShouldThrowWhenNotFound() {
        var threadId = SupportThreadId.generate();
        when(repository.findById(threadId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> new CloseSupportThreadUseCase(repository, recordAdminAudit)
                .close(threadId, actor))
                .isInstanceOf(SupportThreadNotFoundException.class)
                .hasMessageContaining("Support thread not found");

        verify(repository, never()).save(any());
        verify(recordAdminAudit, never()).record(any());
    }
}
