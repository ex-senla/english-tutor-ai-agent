package com.hydroyura.eta.support.application.usecase;

import com.hydroyura.eta.audit.api.audit.AdminAuditAction;
import com.hydroyura.eta.audit.api.audit.AdminAuditTargetType;
import com.hydroyura.eta.audit.api.audit.RecordAdminAudit;
import com.hydroyura.eta.audit.api.audit.RecordAdminAuditCommand;
import com.hydroyura.eta.support.api.support.CloseSupportThread;
import com.hydroyura.eta.support.api.support.SupportThreadId;
import com.hydroyura.eta.support.api.support.SupportThreadInfo;
import com.hydroyura.eta.support.api.support.SupportThreadNotFoundException;
import com.hydroyura.eta.support.domain.thread.SupportThreadRepository;
import com.hydroyura.eta.teacher.api.teacher.TeacherId;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.transaction.annotation.Transactional;

@RequiredArgsConstructor
@Slf4j
@Transactional
public class CloseSupportThreadUseCase implements CloseSupportThread {

    private final SupportThreadRepository supportThreadRepository;

    private final RecordAdminAudit recordAdminAudit;

    @Override
    public SupportThreadInfo close(SupportThreadId threadId, TeacherId actor) {
        Objects.requireNonNull(actor, "actor must not be null");
        var thread = supportThreadRepository.findById(threadId)
                .orElseThrow(() -> new SupportThreadNotFoundException(threadId));

        thread.close();
        supportThreadRepository.save(thread);
        recordAdminAudit.record(new RecordAdminAuditCommand(
                actor,
                AdminAuditAction.SUPPORT_THREAD_CLOSE,
                AdminAuditTargetType.SUPPORT_THREAD,
                threadId.value(),
                null));
        log.info("Support thread {} closed", threadId.value());
        return OpenSupportThreadUseCase.toInfo(thread);
    }
}
