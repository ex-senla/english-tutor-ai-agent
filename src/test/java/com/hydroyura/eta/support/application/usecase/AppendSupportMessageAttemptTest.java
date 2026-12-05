package com.hydroyura.eta.support.application.usecase;

import com.hydroyura.eta.support.api.support.SupportAuthor;
import com.hydroyura.eta.support.api.support.SupportThreadId;
import com.hydroyura.eta.support.domain.thread.SupportThread;
import com.hydroyura.eta.support.domain.thread.SupportThreadRepository;
import com.hydroyura.eta.teacher.api.teacher.TeacherId;
import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AppendSupportMessageAttemptTest {

    private final SupportThreadRepository repository = mock(SupportThreadRepository.class);

    @Test
    void appendShouldAddMessageAndTouchLastMessageAt() {
        var thread = SupportThread.open(SupportThreadId.generate(), TeacherId.generate(), Instant.now());
        when(repository.findById(thread.getId())).thenReturn(Optional.of(thread));

        new AppendSupportMessageAttempt(repository).append(thread.getId(), SupportAuthor.TEACHER, "hello");

        assertThat(thread.getMessages()).hasSize(1);
        assertThat(thread.getMessages().get(0).author()).isEqualTo(SupportAuthor.TEACHER);
        assertThat(thread.getMessages().get(0).id()).isNotNull();
        assertThat(thread.getLastMessageAt()).isNotNull();
        verify(repository).save(thread);
    }
}
