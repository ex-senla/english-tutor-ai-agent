package com.hydroyura.eta.support.infrastructure.persistence;

import com.hydroyura.eta.support.api.support.SupportMessageInfo;
import com.hydroyura.eta.support.api.support.SupportThreadHistory;
import com.hydroyura.eta.support.api.support.SupportThreadId;
import com.hydroyura.eta.support.api.support.SupportThreadInfo;
import com.hydroyura.eta.support.domain.thread.SupportThread;
import com.hydroyura.eta.support.domain.thread.SupportThreadRepository;
import com.hydroyura.eta.teacher.api.teacher.TeacherId;
import jakarta.persistence.EntityManager;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class JpaSupportThreadRepository implements SupportThreadRepository {

    private final SupportDataRepository dataRepository;

    private final SupportThreadJpaMapper mapper = new SupportThreadJpaMapper();

    private final EntityManager entityManager;

    public JpaSupportThreadRepository(SupportDataRepository dataRepository, EntityManager entityManager) {
        this.dataRepository = dataRepository;
        this.entityManager = entityManager;
    }

    @Override
    @Transactional
    public SupportThread save(SupportThread thread) {
        var id = thread.getId().value();
        var existing = dataRepository.findWithMessagesById(id);
        if (existing.isEmpty()) {
            entityManager.persist(mapper.toEntity(thread));
        } else {
            mapper.sync(existing.get(), thread);
        }
        return thread;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<SupportThread> findById(SupportThreadId id) {
        return dataRepository.findWithMessagesById(id.value()).map(mapper::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<SupportThread> findOpenByTeacherId(TeacherId teacherId) {
        return dataRepository.findOpenByTeacherIdWithMessages(teacherId.value()).stream()
                .findFirst()
                .map(mapper::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public List<SupportThread> findAll() {
        return dataRepository.findAllWithMessages().stream()
                .map(mapper::toDomain)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<SupportThreadInfo> findAllSummaries() {
        return dataRepository.findAllSummaries().stream()
                .map(this::toInfo)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<SupportThreadInfo> findAllOpenSummaries() {
        return dataRepository.findAllOpenSummaries().stream()
                .map(this::toInfo)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<SupportThreadInfo> findSummaryById(SupportThreadId id) {
        return dataRepository.findSummaryById(id.value()).map(this::toInfo);
    }

    @Override
    @Transactional(readOnly = true)
    public boolean existsById(SupportThreadId id) {
        return dataRepository.existsById(id.value());
    }

    @Override
    @Transactional(readOnly = true)
    public SupportThreadHistory findMessagesByThreadId(SupportThreadId id, int limit) {
        var rows = dataRepository.findMessagesByThreadId(id.value(), Limit.of(limit + 1));
        var truncated = rows.size() > limit;
        var newest = truncated ? rows.subList(0, limit) : rows;

        var messages = new ArrayList<SupportMessageInfo>(newest.size());
        for (int i = newest.size() - 1; i >= 0; i--) {
            var row = newest.get(i);
            messages.add(new SupportMessageInfo(row.author(), row.text(), row.createdAt()));
        }
        return new SupportThreadHistory(messages, truncated);
    }

    @Override
    @Transactional(readOnly = true)
    public long countOpenAwaitingAdmin() {
        return dataRepository.countOpenAwaitingAdmin();
    }

    private SupportThreadInfo toInfo(SupportThreadRow row) {
        return new SupportThreadInfo(
                new SupportThreadId(row.id()),
                new TeacherId(row.teacherId()),
                row.createdAt(),
                row.lastMessageAt());
    }
}
