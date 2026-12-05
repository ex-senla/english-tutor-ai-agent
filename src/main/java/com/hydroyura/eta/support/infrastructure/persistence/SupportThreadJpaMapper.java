package com.hydroyura.eta.support.infrastructure.persistence;

import com.hydroyura.eta.support.api.support.SupportThreadId;
import com.hydroyura.eta.support.domain.thread.SupportMessage;
import com.hydroyura.eta.support.domain.thread.SupportMessageId;
import com.hydroyura.eta.support.domain.thread.SupportThread;
import com.hydroyura.eta.teacher.api.teacher.TeacherId;
import java.util.HashMap;
import java.util.UUID;

final class SupportThreadJpaMapper {

    SupportThreadJpa toEntity(SupportThread domain) {
        var entity = new SupportThreadJpa();
        entity.id = domain.getId().value();
        sync(entity, domain);
        return entity;
    }

    void sync(SupportThreadJpa entity, SupportThread domain) {
        entity.teacherId = domain.getTeacherId().value();
        entity.status = domain.getStatus();
        entity.createdAt = domain.getCreatedAt();
        entity.lastMessageAt = domain.getLastMessageAt();

        var existingById = new HashMap<UUID, SupportMessageJpa>();
        for (var message : entity.getMessages()) {
            existingById.put(message.getId(), message);
        }

        for (var message : domain.getMessages()) {
            if (existingById.containsKey(message.id().value())) {
                continue;
            }
            var jpa = new SupportMessageJpa();
            jpa.id = message.id().value();
            jpa.author = message.author();
            jpa.text = message.text();
            jpa.createdAt = message.createdAt();
            jpa.thread = entity;
            entity.getMessages().add(jpa);
        }
    }

    SupportThread toDomain(SupportThreadJpa entity) {
        var messages = entity.getMessages().stream()
                .map(m -> new SupportMessage(
                        new SupportMessageId(m.getId()), m.getAuthor(), m.getText(), m.getCreatedAt()))
                .toList();
        return SupportThread.reconstitute(
                new SupportThreadId(entity.getId()),
                new TeacherId(entity.getTeacherId()),
                entity.getStatus(),
                entity.getCreatedAt(),
                entity.getLastMessageAt(),
                messages);
    }
}
