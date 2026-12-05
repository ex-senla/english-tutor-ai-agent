package com.hydroyura.eta.support.infrastructure.persistence;

import com.hydroyura.eta.support.api.support.SupportAuthor;
import com.hydroyura.eta.support.api.support.SupportThreadId;
import com.hydroyura.eta.support.domain.thread.SupportMessage;
import com.hydroyura.eta.support.domain.thread.SupportMessageId;
import com.hydroyura.eta.support.domain.thread.SupportThread;
import com.hydroyura.eta.support.domain.thread.SupportThreadStatus;
import com.hydroyura.eta.teacher.api.teacher.TeacherId;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class SupportThreadJpaMapperTest {

    private static final Instant NOW = Instant.parse("2026-01-01T10:00:00Z");

    private final SupportThreadJpaMapper mapper = new SupportThreadJpaMapper();

    private SupportThread thread(List<SupportMessage> messages) {
        return SupportThread.reconstitute(
                SupportThreadId.generate(), TeacherId.generate(), SupportThreadStatus.OPEN, NOW, NOW, messages);
    }

    private SupportMessageJpa message(UUID id) {
        var jpa = new SupportMessageJpa();
        jpa.id = id;
        jpa.author = SupportAuthor.TEACHER;
        jpa.text = "hello";
        jpa.createdAt = NOW;
        return jpa;
    }

    @Test
    void syncShouldKeepMatchingInstancesAndAddOnlyNew() {
        var existingId = UUID.randomUUID();
        var existing = message(existingId);
        var entity = new SupportThreadJpa();
        entity.id = UUID.randomUUID();
        entity.getMessages().add(existing);

        var newId = new SupportMessageId(UUID.randomUUID());
        var domain = thread(List.of(
                new SupportMessage(new SupportMessageId(existingId), SupportAuthor.TEACHER, "hello", NOW),
                new SupportMessage(newId, SupportAuthor.ADMIN, "world", NOW)));

        mapper.sync(entity, domain);

        assertThat(entity.getMessages()).hasSize(2);
        assertThat(entity.getMessages()).contains(existing);
        assertThat(entity.getMessages()).extracting(m -> m.id)
                .contains(existingId, newId.value());
    }

    @Test
    void syncShouldNotAddOrRemoveWhenListUnchanged() {
        var id = UUID.randomUUID();
        var entity = new SupportThreadJpa();
        entity.id = UUID.randomUUID();
        entity.getMessages().add(message(id));

        var domain = thread(List.of(
                new SupportMessage(new SupportMessageId(id), SupportAuthor.TEACHER, "hello", NOW)));

        mapper.sync(entity, domain);

        assertThat(entity.getMessages()).hasSize(1);
        assertThat(entity.getMessages().get(0).id).isEqualTo(id);
    }

    @Test
    void syncShouldNotRemoveJpaRowMissingFromDomain() {
        var orphanId = UUID.randomUUID();
        var entity = new SupportThreadJpa();
        entity.id = UUID.randomUUID();
        entity.getMessages().add(message(orphanId));

        var newId = new SupportMessageId(UUID.randomUUID());
        var domain = thread(List.of(
                new SupportMessage(newId, SupportAuthor.ADMIN, "world", NOW)));

        mapper.sync(entity, domain);

        assertThat(entity.getMessages()).extracting(m -> m.id)
                .contains(orphanId, newId.value());
    }
}
