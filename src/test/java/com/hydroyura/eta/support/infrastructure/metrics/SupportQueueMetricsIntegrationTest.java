package com.hydroyura.eta.support.infrastructure.metrics;

import com.hydroyura.eta.PostgresIntegrationTestBase;
import com.hydroyura.eta.support.api.support.SupportAuthor;
import com.hydroyura.eta.support.api.support.SupportThreadId;
import com.hydroyura.eta.support.domain.thread.SupportMessage;
import com.hydroyura.eta.support.domain.thread.SupportMessageId;
import com.hydroyura.eta.support.domain.thread.SupportThread;
import com.hydroyura.eta.support.domain.thread.SupportThreadRepository;
import com.hydroyura.eta.support.domain.thread.SupportThreadStatus;
import com.hydroyura.eta.teacher.api.teacher.TeacherId;
import io.micrometer.core.instrument.MeterRegistry;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import static org.assertj.core.api.Assertions.assertThat;

class SupportQueueMetricsIntegrationTest extends PostgresIntegrationTestBase {

    private static final Instant BASE = Instant.parse("2026-01-01T10:00:00Z");

    @Autowired
    private SupportThreadRepository repository;

    @Autowired
    private MeterRegistry meterRegistry;

    @Test
    void shouldCountOnlyOpenThreadsWhoseLastMessageIsFromTeacher() {
        saveOpenThreadWithMessages(SupportAuthor.TEACHER);
        saveOpenThreadWithMessages(SupportAuthor.ADMIN);
        saveOpenThreadWithNoMessages();
        saveClosedThreadWithTeacherMessage();

        assertThat(repository.countOpenAwaitingAdmin()).isEqualTo(1);
    }

    @Test
    void shouldExposeAwaitingAdminGaugeEqualToRepositoryCount() {
        saveOpenThreadWithMessages(SupportAuthor.TEACHER);
        saveOpenThreadWithMessages(SupportAuthor.TEACHER);

        var gauge = meterRegistry.get("eta.support.queue.awaiting.admin").gauge();

        assertThat(gauge).isNotNull();
        assertThat(gauge.value()).isEqualTo(2);
    }

    private void saveOpenThreadWithMessages(SupportAuthor lastAuthor) {
        var thread = SupportThread.open(SupportThreadId.generate(), TeacherId.generate(), BASE);
        thread.appendMessage(SupportAuthor.TEACHER, "first", BASE.plusSeconds(1));
        if (lastAuthor == SupportAuthor.ADMIN) {
            thread.appendMessage(SupportAuthor.ADMIN, "second", BASE.plusSeconds(2));
        }
        repository.save(thread);
    }

    private void saveOpenThreadWithNoMessages() {
        repository.save(SupportThread.open(SupportThreadId.generate(), TeacherId.generate(), BASE));
    }

    private void saveClosedThreadWithTeacherMessage() {
        var thread = SupportThread.reconstitute(
                SupportThreadId.generate(),
                TeacherId.generate(),
                SupportThreadStatus.CLOSED,
                BASE,
                BASE.plusSeconds(1),
                List.of(new SupportMessage(SupportMessageId.generate(), SupportAuthor.TEACHER, "hi", BASE.plusSeconds(
                        1))));
        repository.save(thread);
    }
}
