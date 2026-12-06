package com.hydroyura.eta.support.application.usecase;

import com.hydroyura.eta.support.api.support.FindSupportMessages;
import com.hydroyura.eta.support.api.support.SupportAuthor;
import com.hydroyura.eta.support.api.support.SupportMessageInfo;
import com.hydroyura.eta.support.api.support.SupportThreadHistory;
import com.hydroyura.eta.support.api.support.SupportThreadId;
import com.hydroyura.eta.support.api.support.SupportThreadNotFoundException;
import com.hydroyura.eta.support.domain.thread.SupportThreadRepository;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class FindSupportMessagesUseCaseTest {

    private final SupportThreadRepository repository = mock(SupportThreadRepository.class);

    @Test
    void shouldDelegateHistoryWithClampedLimit() {
        var threadId = SupportThreadId.generate();
        var expected = new SupportThreadHistory(List.of(
                new SupportMessageInfo(SupportAuthor.TEACHER, "hello", Instant.now())), true);
        when(repository.existsById(threadId)).thenReturn(true);
        when(repository.findMessagesByThreadId(threadId, FindSupportMessages.MAX_HISTORY_SIZE)).thenReturn(expected);

        var result = new FindSupportMessagesUseCase(repository)
                .findByThreadId(threadId, FindSupportMessages.MAX_HISTORY_SIZE);

        assertThat(result).isSameAs(expected);
        verify(repository).findMessagesByThreadId(threadId, FindSupportMessages.MAX_HISTORY_SIZE);
    }

    @Test
    void shouldClampZeroAndNegativeLimitToOne() {
        var threadId = SupportThreadId.generate();
        when(repository.existsById(threadId)).thenReturn(true);
        when(repository.findMessagesByThreadId(threadId, 1)).thenReturn(empty());

        new FindSupportMessagesUseCase(repository).findByThreadId(threadId, 0);
        new FindSupportMessagesUseCase(repository).findByThreadId(threadId, -1);

        verify(repository, times(2)).findMessagesByThreadId(threadId, 1);
    }

    @Test
    void shouldClampHighLimitToMaxHistorySize() {
        var threadId = SupportThreadId.generate();
        when(repository.existsById(threadId)).thenReturn(true);
        when(repository.findMessagesByThreadId(threadId, FindSupportMessages.MAX_HISTORY_SIZE))
                .thenReturn(empty());

        new FindSupportMessagesUseCase(repository).findByThreadId(threadId, 50);
        new FindSupportMessagesUseCase(repository).findByThreadId(threadId, 100);

        verify(repository, times(2))
                .findMessagesByThreadId(threadId, FindSupportMessages.MAX_HISTORY_SIZE);
    }

    @Test
    void shouldThrowNotFoundWithoutLoadingAggregateOrMessages() {
        var threadId = SupportThreadId.generate();
        when(repository.existsById(threadId)).thenReturn(false);

        assertThatThrownBy(() -> new FindSupportMessagesUseCase(repository)
                .findByThreadId(threadId, FindSupportMessages.MAX_HISTORY_SIZE))
                .isInstanceOf(SupportThreadNotFoundException.class)
                .hasMessageContaining("Support thread not found");

        verify(repository).existsById(threadId);
        verify(repository, never()).findById(any());
        verify(repository, never()).findMessagesByThreadId(any(), anyInt());
    }

    private SupportThreadHistory empty() {
        return new SupportThreadHistory(List.of(), false);
    }
}
