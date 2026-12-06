package com.hydroyura.eta.support.application.usecase;

import com.hydroyura.eta.support.api.support.SupportAuthor;
import com.hydroyura.eta.support.api.support.SupportThreadClosedException;
import com.hydroyura.eta.support.api.support.SupportThreadId;
import com.hydroyura.eta.support.api.support.SupportThreadNotFoundException;
import com.hydroyura.eta.support.domain.thread.SupportThreadRepository;
import com.hydroyura.eta.support.domain.thread.SupportThreadStatus;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import org.springframework.transaction.annotation.Transactional;

/**
 * Одна транзакционная попытка добавления сообщения в тред.
 *
 * <p>Вынесена в отдельный Spring-бин намеренно: {@code @Transactional}-прокси не перехватывает
 * self-invocation, поэтому повторяемая единица read → append → save должна вызываться через
 * другой бин, чтобы оптимистический конфликт всплывал при коммите попытки и был пойман
 * оркестратором {@link AppendSupportMessageUseCase}.</p>
 */
@RequiredArgsConstructor
@Transactional
public class AppendSupportMessageAttempt {

    private final SupportThreadRepository supportThreadRepository;

    public void append(SupportThreadId threadId, SupportAuthor author, String text) {
        var thread = supportThreadRepository.findById(threadId)
                .orElseThrow(() -> new SupportThreadNotFoundException(threadId));

        if (thread.getStatus() != SupportThreadStatus.OPEN) {
            throw new SupportThreadClosedException(threadId);
        }

        thread.appendMessage(author, text, Instant.now());
        supportThreadRepository.save(thread);
    }
}
