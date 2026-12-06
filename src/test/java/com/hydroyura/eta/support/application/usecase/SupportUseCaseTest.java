package com.hydroyura.eta.support.application.usecase;

import com.hydroyura.eta.support.api.support.FindSupportMessages;
import com.hydroyura.eta.support.api.support.SupportAuthor;
import com.hydroyura.eta.support.api.support.SupportMessageInfo;
import com.hydroyura.eta.support.api.support.SupportThreadHistory;
import com.hydroyura.eta.support.api.support.SupportThreadId;
import com.hydroyura.eta.support.api.support.SupportThreadInfo;
import com.hydroyura.eta.support.api.support.SupportThreadNotFoundException;
import com.hydroyura.eta.support.domain.thread.SupportThread;
import com.hydroyura.eta.support.domain.thread.SupportThreadRepository;
import com.hydroyura.eta.teacher.api.teacher.TeacherId;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SupportUseCaseTest {

    private final SupportThreadRepository repository = mock(SupportThreadRepository.class);

    @Test
    void openShouldReuseExistingThread() {
        var teacherId = TeacherId.generate();
        var existing = SupportThread.open(SupportThreadId.generate(), teacherId, Instant.now());
        when(repository.findOpenByTeacherId(teacherId)).thenReturn(Optional.of(existing));

        var useCase = new OpenSupportThreadUseCase(repository);

        assertThat(useCase.open(teacherId).id()).isEqualTo(existing.getId());
        verify(repository).findOpenByTeacherId(teacherId);
    }

    @Test
    void openShouldCreateWhenAbsent() {
        var teacherId = TeacherId.generate();
        when(repository.findOpenByTeacherId(teacherId)).thenReturn(Optional.empty());
        when(repository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        var useCase = new OpenSupportThreadUseCase(repository);

        var opened = useCase.open(teacherId);

        assertThat(opened.teacherId()).isEqualTo(teacherId);
        verify(repository).save(any());
    }

    @Test
    void findMessagesShouldReturnChronologicalMessages() {
        var threadId = SupportThreadId.generate();
        when(repository.existsById(threadId)).thenReturn(true);
        when(repository.findMessagesByThreadId(threadId, FindSupportMessages.MAX_HISTORY_SIZE)).thenReturn(
                new SupportThreadHistory(List.of(
                        new SupportMessageInfo(SupportAuthor.TEACHER, "first", Instant.parse("2026-01-01T10:00:00Z")),
                        new SupportMessageInfo(SupportAuthor.ADMIN, "second", Instant.parse("2026-01-01T11:00:00Z"))),
                        false));

        var history = new FindSupportMessagesUseCase(repository)
                .findByThreadId(threadId, FindSupportMessages.MAX_HISTORY_SIZE);

        assertThat(history.messages()).extracting(SupportMessageInfo::text).containsExactly("first", "second");
        verify(repository).existsById(threadId);
        verify(repository).findMessagesByThreadId(threadId, FindSupportMessages.MAX_HISTORY_SIZE);
        verify(repository, never()).findById(any());
    }

    @Test
    void findMessagesShouldThrowWhenThreadNotFound() {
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

    @Test
    void findMessagesShouldAllowReadingClosedThread() {
        var threadId = SupportThreadId.generate();
        when(repository.existsById(threadId)).thenReturn(true);
        when(repository.findMessagesByThreadId(threadId, FindSupportMessages.MAX_HISTORY_SIZE)).thenReturn(
                new SupportThreadHistory(List.of(
                        new SupportMessageInfo(SupportAuthor.TEACHER, "history", Instant.now())), false));

        var history = new FindSupportMessagesUseCase(repository)
                .findByThreadId(threadId, FindSupportMessages.MAX_HISTORY_SIZE);

        assertThat(history.messages()).extracting(SupportMessageInfo::text).containsExactly("history");
        verify(repository).findMessagesByThreadId(threadId, FindSupportMessages.MAX_HISTORY_SIZE);
        verify(repository, never()).findById(any());
    }

    @Test
    void findByIdShouldReturnThreadInfoWithTeacherId() {
        var teacherId = TeacherId.generate();
        var threadId = SupportThreadId.generate();
        var info = new SupportThreadInfo(threadId, teacherId, Instant.now(), Instant.now());
        when(repository.findSummaryById(threadId)).thenReturn(Optional.of(info));

        var result = new FindSupportThreadsUseCase(repository).findById(threadId).orElseThrow();

        assertThat(result.teacherId()).isEqualTo(teacherId);
        verify(repository).findSummaryById(threadId);
        verify(repository, never()).findById(any());
    }

    @Test
    void findAllShouldMapAllThreads() {
        when(repository.findAllSummaries()).thenReturn(List.of(
                new SupportThreadInfo(SupportThreadId.generate(), TeacherId.generate(), Instant.now(), Instant.now()),
                new SupportThreadInfo(SupportThreadId.generate(), TeacherId.generate(), Instant.now(), Instant.now())));

        var result = new FindSupportThreadsUseCase(repository).findAll();

        assertThat(result).hasSize(2);
        verify(repository).findAllSummaries();
        verify(repository, never()).findAll();
    }

    @Test
    void findAllOpenShouldMapOpenThreads() {
        when(repository.findAllOpenSummaries()).thenReturn(List.of(
                new SupportThreadInfo(SupportThreadId.generate(), TeacherId.generate(), Instant.now(), Instant.now())));

        var result = new FindSupportThreadsUseCase(repository).findAllOpen();

        assertThat(result).hasSize(1);
        verify(repository).findAllOpenSummaries();
        verify(repository, never()).findAll();
    }
}
