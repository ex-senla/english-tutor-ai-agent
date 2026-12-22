package com.hydroyura.eta.teacher.infrastructure.persistence;

import com.hydroyura.eta.student.api.student.StudentId;
import com.hydroyura.eta.teacher.api.teacher.IdentifierType;
import com.hydroyura.eta.teacher.api.teacher.SubscriptionPlan;
import com.hydroyura.eta.teacher.api.teacher.TeacherId;
import com.hydroyura.eta.teacher.api.teacher.TeacherInfo;
import com.hydroyura.eta.teacher.api.teacher.TeacherTelegramChat;
import com.hydroyura.eta.teacher.domain.teacher.Teacher;
import com.hydroyura.eta.teacher.domain.teacher.TeacherRepository;
import com.hydroyura.eta.teacher.domain.teacher.TeacherSubscription;
import jakarta.persistence.EntityManager;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Repository
public class JpaTeacherRepository implements TeacherRepository {

    private final TeacherDataRepository dataRepository;

    private final TeacherJpaMapper mapper = new TeacherJpaMapper();

    private final EntityManager entityManager;

    public JpaTeacherRepository(TeacherDataRepository dataRepository, EntityManager entityManager) {
        this.dataRepository = dataRepository;
        this.entityManager = entityManager;
    }

    @Override
    @Transactional
    public Teacher save(Teacher teacher) {
        var id = teacher.getId().value();
        var existing = dataRepository.findWithChildren(id);
        if (existing.isEmpty()) {
            entityManager.persist(mapper.toEntity(teacher));
        } else {
            mapper.sync(existing.get(), teacher);
        }
        return teacher;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Teacher> findById(TeacherId id) {
        return dataRepository.findWithChildren(id.value()).map(mapper::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Teacher> findByIdentifier(IdentifierType type, Object value) {
        var raw = TeacherJpaMapper.valueToString(type, value);
        return dataRepository.findByIdentifier(type, raw).map(mapper::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public List<TeacherInfo> findAllInfos() {
        return dataRepository.findAllInfos().stream()
                .map(row -> new TeacherInfo(new TeacherId(row.id()), row.name(), row.admin()))
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<TeacherInfo> findInfoById(TeacherId id) {
        return dataRepository.findInfoById(id.value())
                .map(row -> new TeacherInfo(new TeacherId(row.id()), row.name(), row.admin()));
    }

    @Override
    @Transactional(readOnly = true)
    public Map<TeacherId, TeacherInfo> findInfosByIds(Set<TeacherId> ids) {
        var rawIds = ids.stream().map(TeacherId::value).toList();
        if (rawIds.isEmpty()) {
            return Map.of();
        }
        return dataRepository.findInfosByIds(rawIds).stream()
                .collect(Collectors.toMap(
                        row -> new TeacherId(row.id()),
                        row -> new TeacherInfo(new TeacherId(row.id()), row.name(), row.admin())));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<TeacherId> findIdByIdentifier(IdentifierType type, Object value) {
        var raw = TeacherJpaMapper.valueToString(type, value);
        return dataRepository.findIdByIdentifier(type, raw).map(TeacherId::new);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Long> findTelegramChatId(TeacherId id) {
        return dataRepository.findIdentifierValue(id.value(), IdentifierType.TELEGRAM)
                .map(TeacherJpaMapper::parseLong);
    }

    /**
     * Читает привязанные Telegram-чаты учителей. Строки с некорректным (нечисловым) значением
     * идентификатора пропускаются с WARN (только {@code teacherId}), остальные возвращаются —
     * одна повреждённая строка не отменяет старт-сверку меню остальных чатов (design D6, #148).
     */
    @Override
    @Transactional(readOnly = true)
    public List<TeacherTelegramChat> findAllTelegramChats() {
        var chats = new ArrayList<TeacherTelegramChat>();
        for (var row : dataRepository.findAllTelegramChats(IdentifierType.TELEGRAM)) {
            try {
                chats.add(new TeacherTelegramChat(new TeacherId(row.teacherId()), Long.parseLong(row.chatId()),
                        row.admin()));
            } catch (NumberFormatException e) {
                log.warn("Skipping teacher {} with non-numeric TELEGRAM identifier", row.teacherId());
            }
        }
        return chats;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<TeacherSubscription> findSubscription(TeacherId id) {
        return dataRepository.findPlanById(id.value())
                .map(row -> new TeacherSubscription(row.admin(), SubscriptionPlan.parse(row.subscriptionPlan())));
    }

    @Override
    @Transactional(readOnly = true)
    public Set<StudentId> findStudentIds(TeacherId id) {
        return dataRepository.findStudentIds(id.value()).stream()
                .map(StudentId::new)
                .collect(java.util.stream.Collectors.toSet());
    }
}
