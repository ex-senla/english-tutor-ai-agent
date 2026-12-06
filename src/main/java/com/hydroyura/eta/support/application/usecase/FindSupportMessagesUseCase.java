package com.hydroyura.eta.support.application.usecase;

import com.hydroyura.eta.support.api.support.FindSupportMessages;
import com.hydroyura.eta.support.api.support.SupportThreadHistory;
import com.hydroyura.eta.support.api.support.SupportThreadId;
import com.hydroyura.eta.support.api.support.SupportThreadNotFoundException;
import com.hydroyura.eta.support.domain.thread.SupportThreadRepository;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.springframework.transaction.annotation.Transactional;

@RequiredArgsConstructor
@Transactional(readOnly = true)
public class FindSupportMessagesUseCase implements FindSupportMessages {

    private final SupportThreadRepository supportThreadRepository;

    @Override
    public SupportThreadHistory findByThreadId(SupportThreadId threadId, int limit) {
        Objects.requireNonNull(threadId, "threadId must not be null");
        if (!supportThreadRepository.existsById(threadId)) {
            throw new SupportThreadNotFoundException(threadId);
        }
        var clampedLimit = Math.min(Math.max(limit, 1), MAX_HISTORY_SIZE);
        return supportThreadRepository.findMessagesByThreadId(threadId, clampedLimit);
    }
}
