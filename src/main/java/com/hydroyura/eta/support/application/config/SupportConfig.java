package com.hydroyura.eta.support.application.config;

import com.hydroyura.eta.audit.api.audit.RecordAdminAudit;
import com.hydroyura.eta.support.api.support.AppendSupportMessage;
import com.hydroyura.eta.support.api.support.CloseSupportThread;
import com.hydroyura.eta.support.api.support.FindSupportMessages;
import com.hydroyura.eta.support.api.support.FindSupportThreads;
import com.hydroyura.eta.support.api.support.OpenSupportThread;
import com.hydroyura.eta.support.application.usecase.AppendSupportMessageAttempt;
import com.hydroyura.eta.support.application.usecase.AppendSupportMessageUseCase;
import com.hydroyura.eta.support.application.usecase.CloseSupportThreadUseCase;
import com.hydroyura.eta.support.application.usecase.FindSupportMessagesUseCase;
import com.hydroyura.eta.support.application.usecase.FindSupportThreadsUseCase;
import com.hydroyura.eta.support.application.usecase.OpenSupportThreadUseCase;
import com.hydroyura.eta.support.domain.thread.SupportThreadRepository;
import com.hydroyura.eta.support.infrastructure.metrics.SupportQueueMetrics;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class SupportConfig {

    @Bean
    OpenSupportThread openSupportThread(SupportThreadRepository repository) {
        return new OpenSupportThreadUseCase(repository);
    }

    @Bean
    AppendSupportMessageAttempt appendSupportMessageAttempt(SupportThreadRepository repository,
            RecordAdminAudit recordAdminAudit) {
        return new AppendSupportMessageAttempt(repository, recordAdminAudit);
    }

    @Bean
    AppendSupportMessage appendSupportMessage(AppendSupportMessageAttempt attempt) {
        return new AppendSupportMessageUseCase(attempt);
    }

    @Bean
    CloseSupportThread closeSupportThread(SupportThreadRepository repository, RecordAdminAudit recordAdminAudit) {
        return new CloseSupportThreadUseCase(repository, recordAdminAudit);
    }

    @Bean
    FindSupportThreads findSupportThreads(SupportThreadRepository repository) {
        return new FindSupportThreadsUseCase(repository);
    }

    @Bean
    FindSupportMessages findSupportMessages(SupportThreadRepository repository) {
        return new FindSupportMessagesUseCase(repository);
    }

    @Bean
    SupportQueueMetrics supportQueueMetrics(SupportThreadRepository repository) {
        return new SupportQueueMetrics(repository);
    }
}
