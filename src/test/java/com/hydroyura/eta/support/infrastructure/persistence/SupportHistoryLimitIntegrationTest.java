package com.hydroyura.eta.support.infrastructure.persistence;

import com.hydroyura.eta.PostgresIntegrationTestBase;
import com.hydroyura.eta.support.api.support.SupportAuthor;
import com.hydroyura.eta.support.api.support.SupportMessageInfo;
import com.hydroyura.eta.support.api.support.SupportThreadId;
import com.hydroyura.eta.support.domain.thread.SupportMessage;
import com.hydroyura.eta.support.domain.thread.SupportThread;
import com.hydroyura.eta.support.domain.thread.SupportThreadRepository;
import com.hydroyura.eta.teacher.api.teacher.TeacherId;
import java.time.Instant;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import static org.assertj.core.api.Assertions.assertThat;

class SupportHistoryLimitIntegrationTest extends PostgresIntegrationTestBase {

    private static final Instant BASE = Instant.parse("2026-01-01T10:00:00Z");

    @Autowired
    private SupportThreadRepository repository;

    @Test
    void shouldReturnTwentyNewestWithTruncationForLongHistory() {
        var thread = seedThread(57, false);

        var history = repository.findMessagesByThreadId(thread.getId(), 20);

        assertThat(history.truncated()).isTrue();
        assertThat(history.messages()).hasSize(20);
        assertThat(history.messages()).extracting(SupportMessageInfo::text)
                .containsExactlyElementsOf(IntStream.range(37, 57)
                        .mapToObj(i -> "message-" + i)
                        .toList());
    }

    @Test
    void shouldReturnFalseTruncationForExactlyLimit() {
        var thread = seedThread(20, false);

        var history = repository.findMessagesByThreadId(thread.getId(), 20);

        assertThat(history.truncated()).isFalse();
        assertThat(history.messages()).hasSize(20);
    }

    @Test
    void shouldBeDeterministicWhenCreatedAtTies() {
        var thread = seedThread(21, true);

        var idToText = thread.getMessages().stream()
                .collect(Collectors.toMap(m -> m.id().value(), SupportMessage::text));
        var orderedIds = jdbcTemplate.queryForList(
                "SELECT id FROM support_message WHERE thread_id = ? ORDER BY created_at DESC, id DESC",
                UUID.class, thread.getId().value());
        var expected = IntStream.range(0, 20)
                .mapToObj(i -> idToText.get(orderedIds.get(19 - i)))
                .toList();

        var first = repository.findMessagesByThreadId(thread.getId(), 20);
        var second = repository.findMessagesByThreadId(thread.getId(), 20);

        assertThat(first.truncated()).isTrue();
        assertThat(first.messages()).extracting(SupportMessageInfo::text)
                .containsExactlyElementsOf(expected);
        assertThat(second.messages()).isEqualTo(first.messages());
    }

    private SupportThread seedThread(int messageCount, boolean sameCreatedAt) {
        var thread = SupportThread.open(SupportThreadId.generate(), TeacherId.generate(), BASE);
        for (int i = 0; i < messageCount; i++) {
            var createdAt = sameCreatedAt ? BASE : BASE.plusSeconds(i);
            thread.appendMessage(SupportAuthor.TEACHER, "message-" + i, createdAt);
        }
        repository.save(thread);
        return thread;
    }
}
