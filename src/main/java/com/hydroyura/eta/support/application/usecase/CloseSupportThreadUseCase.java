package com.hydroyura.eta.support.application.usecase;

import com.hydroyura.eta.support.api.support.CloseSupportThread;
import com.hydroyura.eta.support.api.support.SupportThreadId;
import com.hydroyura.eta.support.api.support.SupportThreadInfo;
import com.hydroyura.eta.support.api.support.SupportThreadNotFoundException;
import com.hydroyura.eta.support.domain.thread.SupportThreadRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.transaction.annotation.Transactional;

@RequiredArgsConstructor
@Slf4j
@Transactional
public class CloseSupportThreadUseCase implements CloseSupportThread {

    private final SupportThreadRepository supportThreadRepository;

    @Override
    public SupportThreadInfo close(SupportThreadId threadId) {
        var thread = supportThreadRepository.findById(threadId)
                .orElseThrow(() -> new SupportThreadNotFoundException(threadId));

        thread.close();
        supportThreadRepository.save(thread);
        log.info("Support thread {} closed", threadId.value());
        return OpenSupportThreadUseCase.toInfo(thread);
    }
}
