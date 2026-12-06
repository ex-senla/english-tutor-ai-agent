package com.hydroyura.eta.support.application.usecase;

import com.hydroyura.eta.audit.api.audit.AdminAuditAction;
import com.hydroyura.eta.audit.api.audit.AdminAuditTargetType;
import com.hydroyura.eta.audit.api.audit.RecordAdminAudit;
import com.hydroyura.eta.audit.api.audit.RecordAdminAuditCommand;
import com.hydroyura.eta.support.api.support.SupportAuthor;
import com.hydroyura.eta.support.api.support.SupportThreadId;
import com.hydroyura.eta.support.api.support.SupportThreadNotFoundException;
import com.hydroyura.eta.support.domain.thread.SupportThreadRepository;
import com.hydroyura.eta.teacher.api.teacher.TeacherId;
import java.time.Instant;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.springframework.transaction.annotation.Transactional;

/**
 * Одна транзакционная попытка добавления сообщения в тред.
 *
 * <p>Вынесена в отдельный Spring-бин намеренно: {@code @Transactional}-прокси не перехватывает
 * self-invocation, поэтому повторяемая единица read → append → save должна вызываться через
 * другой бин, чтобы оптимистический конфликт всплывал при коммите попытки и был пойман
 * оркестратором {@link AppendSupportMessageUseCase}.</p>
 *
 * <p>Для {@link SupportAuthor#ADMIN} запись аудита выполняется в той же транзакции, что и
 * добавление сообщения; пустой актор отклоняется fail-loud до мутации треда.</p>
 */
@RequiredArgsConstructor
@Transactional
public class AppendSupportMessageAttempt {

    private final SupportThreadRepository supportThreadRepository;

    private final RecordAdminAudit recordAdminAudit;

    public void append(SupportThreadId threadId, SupportAuthor author, String text, TeacherId actorTeacherId) {
        if (author == SupportAuthor.ADMIN) {
            Objects.requireNonNull(actorTeacherId, "actorTeacherId must not be null for ADMIN reply");
        }
        var thread = supportThreadRepository.findById(threadId)
                .orElseThrow(() -> new SupportThreadNotFoundException(threadId));

        thread.appendMessage(author, text, Instant.now());
        supportThreadRepository.save(thread);

        if (author == SupportAuthor.ADMIN) {
            recordAdminAudit.record(new RecordAdminAuditCommand(
                    actorTeacherId,
                    AdminAuditAction.SUPPORT_THREAD_REPLY,
                    AdminAuditTargetType.SUPPORT_THREAD,
                    threadId.value(),
                    null));
        }
    }
}
