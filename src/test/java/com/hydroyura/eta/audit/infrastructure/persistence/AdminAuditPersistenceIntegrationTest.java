package com.hydroyura.eta.audit.infrastructure.persistence;

import com.hydroyura.eta.PostgresIntegrationTestBase;
import com.hydroyura.eta.audit.api.audit.AdminAuditAction;
import com.hydroyura.eta.audit.api.audit.AdminAuditLogEntry;
import com.hydroyura.eta.audit.api.audit.AdminAuditLogId;
import com.hydroyura.eta.audit.api.audit.AdminAuditTargetType;
import com.hydroyura.eta.audit.api.audit.FindAdminAuditLog;
import com.hydroyura.eta.audit.api.audit.RecordAdminAudit;
import com.hydroyura.eta.audit.domain.AdminAuditLog;
import com.hydroyura.eta.audit.domain.AdminAuditLogRepository;
import com.hydroyura.eta.support.api.support.AppendSupportMessage;
import com.hydroyura.eta.support.api.support.AppendSupportMessageCommand;
import com.hydroyura.eta.support.api.support.CloseSupportThread;
import com.hydroyura.eta.support.api.support.SupportAuthor;
import com.hydroyura.eta.support.api.support.SupportThreadId;
import com.hydroyura.eta.support.application.usecase.AppendSupportMessageAttempt;
import com.hydroyura.eta.support.application.usecase.CloseSupportThreadUseCase;
import com.hydroyura.eta.support.domain.thread.SupportThread;
import com.hydroyura.eta.support.domain.thread.SupportThreadRepository;
import com.hydroyura.eta.support.domain.thread.SupportThreadStatus;
import com.hydroyura.eta.teacher.api.teacher.TeacherId;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.support.TransactionTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;

class AdminAuditPersistenceIntegrationTest extends PostgresIntegrationTestBase {

    private static final Instant BASE = Instant.parse("2026-01-01T10:00:00Z");

    @Autowired
    private AdminAuditLogRepository adminAuditLogRepository;

    @Autowired
    private FindAdminAuditLog findAdminAuditLog;

    @Autowired
    private SupportThreadRepository supportThreadRepository;

    @Autowired
    private CloseSupportThread closeSupportThread;

    @Autowired
    private AppendSupportMessage appendSupportMessage;

    @Test
    void shouldRoundTripAuditLogWithNullableMetadata() {
        var actor = TeacherId.generate();
        var targetId = UUID.randomUUID();
        adminAuditLogRepository.save(AdminAuditLog.record(
                AdminAuditLogId.generate(), actor, AdminAuditAction.SUPPORT_THREAD_REPLY,
                AdminAuditTargetType.SUPPORT_THREAD, targetId, BASE, null));

        var entries = findAdminAuditLog.findAll();

        assertThat(entries).hasSize(1);
        var entry = entries.get(0);
        assertThat(entry.actorTeacherId()).isEqualTo(actor);
        assertThat(entry.action()).isEqualTo(AdminAuditAction.SUPPORT_THREAD_REPLY);
        assertThat(entry.targetType()).isEqualTo(AdminAuditTargetType.SUPPORT_THREAD);
        assertThat(entry.targetId()).isEqualTo(targetId);
        assertThat(entry.createdAt()).isEqualTo(BASE);
        assertThat(entry.metadata()).isNull();
    }

    @Test
    void shouldMapNonNullMetadataJson() {
        var actor = TeacherId.generate();
        adminAuditLogRepository.save(AdminAuditLog.record(
                AdminAuditLogId.generate(), actor, AdminAuditAction.SUPPORT_THREAD_CLOSE,
                AdminAuditTargetType.SUPPORT_THREAD, UUID.randomUUID(), BASE, "{\"k\":\"v\"}"));

        var entry = findAdminAuditLog.findAll().get(0);

        assertThat(entry.metadata()).isNotNull().contains("k").contains("v");
    }

    @Test
    void shouldOrderEntriesByCreatedAtDescThenId() {
        var actor = TeacherId.generate();
        var oldest = AdminAuditLog.record(new AdminAuditLogId(UUID.fromString("00000000-0000-0000-0000-000000000001")),
                actor, AdminAuditAction.IMPERSONATION_START, AdminAuditTargetType.TEACHER, UUID.randomUUID(),
                BASE.minusSeconds(60), null);
        var middle = AdminAuditLog.record(new AdminAuditLogId(UUID.fromString("00000000-0000-0000-0000-000000000003")),
                actor, AdminAuditAction.IMPERSONATION_END, AdminAuditTargetType.TEACHER, UUID.randomUUID(),
                BASE, null);
        var newest = AdminAuditLog.record(new AdminAuditLogId(UUID.fromString("00000000-0000-0000-0000-000000000002")),
                actor, AdminAuditAction.SUPPORT_THREAD_CLOSE, AdminAuditTargetType.SUPPORT_THREAD, UUID.randomUUID(),
                BASE.plusSeconds(60), null);

        adminAuditLogRepository.save(middle);
        adminAuditLogRepository.save(oldest);
        adminAuditLogRepository.save(newest);

        var entries = findAdminAuditLog.findAll();

        assertThat(entries).extracting(AdminAuditLogEntry::id)
                .extracting(id -> id.value())
                .containsExactly(newest.getId().value(), middle.getId().value(), oldest.getId().value());
    }

    @Test
    void shouldBreakCreatedAtTiesByIdAscending() {
        var actor = TeacherId.generate();
        var second = AdminAuditLog.record(new AdminAuditLogId(UUID.fromString("00000000-0000-0000-0000-000000000002")),
                actor, AdminAuditAction.IMPERSONATION_START, AdminAuditTargetType.TEACHER, UUID.randomUUID(),
                BASE, null);
        var first = AdminAuditLog.record(new AdminAuditLogId(UUID.fromString("00000000-0000-0000-0000-000000000001")),
                actor, AdminAuditAction.IMPERSONATION_END, AdminAuditTargetType.TEACHER, UUID.randomUUID(),
                BASE, null);

        adminAuditLogRepository.save(second);
        adminAuditLogRepository.save(first);

        var entries = findAdminAuditLog.findAll();

        assertThat(entries).extracting(AdminAuditLogEntry::id)
                .extracting(id -> id.value())
                .containsExactly(first.getId().value(), second.getId().value());
    }

    @Test
    void shouldReadHistoricalImpersonationRowInsertedByRawSql() {
        var actor = TeacherId.generate();
        var target = UUID.randomUUID();
        var historicalId = UUID.randomUUID();
        jdbcTemplate.update("""
                INSERT INTO audit_log (id, actor_teacher_id, action, target_type, target_id, created_at, metadata)
                VALUES (?, ?, 'IMPERSONATION_START', 'TEACHER', ?, ?, NULL)
                """, historicalId, actor.value(), target, Timestamp.from(BASE));

        var entries = findAdminAuditLog.findAll();

        assertThat(entries).hasSize(1);
        var entry = entries.get(0);
        assertThat(entry.id().value()).isEqualTo(historicalId);
        assertThat(entry.actorTeacherId()).isEqualTo(actor);
        assertThat(entry.action()).isEqualTo(AdminAuditAction.IMPERSONATION_START);
        assertThat(entry.targetType()).isEqualTo(AdminAuditTargetType.TEACHER);
        assertThat(entry.targetId()).isEqualTo(target);
        assertThat(entry.createdAt()).isEqualTo(BASE);
        assertThat(entry.metadata()).isNull();
    }

    @Test
    void shouldReadMixedLegacyAndSupportJournalInDeterministicOrder() {
        var actor = TeacherId.generate();
        var legacyId = UUID.fromString("00000000-0000-0000-0000-000000000001");
        var supportId = UUID.fromString("00000000-0000-0000-0000-000000000002");
        var legacyTarget = UUID.randomUUID();
        var supportTarget = UUID.randomUUID();
        jdbcTemplate.update("""
                INSERT INTO audit_log (id, actor_teacher_id, action, target_type, target_id, created_at, metadata)
                VALUES (?, ?, 'IMPERSONATION_START', 'TEACHER', ?, ?, NULL)
                """, legacyId, actor.value(), legacyTarget, Timestamp.from(BASE));
        jdbcTemplate.update("""
                INSERT INTO audit_log (id, actor_teacher_id, action, target_type, target_id, created_at, metadata)
                VALUES (?, ?, 'SUPPORT_THREAD_REPLY', 'SUPPORT_THREAD', ?, ?, NULL)
                """, supportId, actor.value(), supportTarget, Timestamp.from(BASE));

        var entries = findAdminAuditLog.findAll();

        assertThat(entries).hasSize(2);
        assertThat(entries).extracting(AdminAuditLogEntry::id)
                .extracting(AdminAuditLogId::value)
                .containsExactly(legacyId, supportId);
        assertThat(entries.get(0).action()).isEqualTo(AdminAuditAction.IMPERSONATION_START);
        assertThat(entries.get(0).targetType()).isEqualTo(AdminAuditTargetType.TEACHER);
        assertThat(entries.get(1).action()).isEqualTo(AdminAuditAction.SUPPORT_THREAD_REPLY);
        assertThat(entries.get(1).targetType()).isEqualTo(AdminAuditTargetType.SUPPORT_THREAD);
    }

    @Test
    void closeShouldCommitSupportActionAndAuditAtomically() {
        var actor = TeacherId.generate();
        var thread = SupportThread.open(SupportThreadId.generate(), TeacherId.generate(), Instant.now());
        supportThreadRepository.save(thread);

        closeSupportThread.close(thread.getId(), actor);

        var status = jdbcTemplate.queryForObject(
                "SELECT status FROM support_thread WHERE id = ?", String.class, thread.getId().value());
        assertThat(status).isEqualTo(SupportThreadStatus.CLOSED.name());

        var audit = findAdminAuditLog.findAll();
        assertThat(audit).hasSize(1);
        assertThat(audit.get(0).action()).isEqualTo(AdminAuditAction.SUPPORT_THREAD_CLOSE);
        assertThat(audit.get(0).targetId()).isEqualTo(thread.getId().value());
        assertThat(audit.get(0).actorTeacherId()).isEqualTo(actor);
    }

    @Test
    void adminReplyShouldCommitMessageAndAuditAtomically() {
        var actor = TeacherId.generate();
        var thread = SupportThread.open(SupportThreadId.generate(), TeacherId.generate(), Instant.now());
        supportThreadRepository.save(thread);

        appendSupportMessage.append(
                new AppendSupportMessageCommand(thread.getId(), SupportAuthor.ADMIN, "hello", actor));

        var count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM support_message WHERE thread_id = ?", Integer.class, thread.getId().value());
        assertThat(count).isEqualTo(1);

        var audit = findAdminAuditLog.findAll();
        assertThat(audit).hasSize(1);
        assertThat(audit.get(0).action()).isEqualTo(AdminAuditAction.SUPPORT_THREAD_REPLY);
        assertThat(audit.get(0).targetId()).isEqualTo(thread.getId().value());
        assertThat(audit.get(0).actorTeacherId()).isEqualTo(actor);
    }

    @Test
    void closeShouldRollbackWhenAuditFails() {
        var actor = TeacherId.generate();
        var thread = SupportThread.open(SupportThreadId.generate(), TeacherId.generate(), Instant.now());
        supportThreadRepository.save(thread);

        var throwingRecord = mock(RecordAdminAudit.class);
        doThrow(new RuntimeException("audit failure")).when(throwingRecord).record(any());
        var useCase = new CloseSupportThreadUseCase(supportThreadRepository, throwingRecord);

        assertThatThrownBy(() -> new TransactionTemplate(transactionManager)
                .executeWithoutResult(status -> useCase.close(thread.getId(), actor)))
                .isInstanceOf(RuntimeException.class)
                .hasMessageContaining("audit failure");

        var status = jdbcTemplate.queryForObject(
                "SELECT status FROM support_thread WHERE id = ?", String.class, thread.getId().value());
        assertThat(status).isEqualTo(SupportThreadStatus.OPEN.name());
        assertThat(auditCount()).isZero();
    }

    @Test
    void adminReplyShouldRollbackWhenAuditFails() {
        var actor = TeacherId.generate();
        var thread = SupportThread.open(SupportThreadId.generate(), TeacherId.generate(), Instant.now());
        supportThreadRepository.save(thread);

        var throwingRecord = mock(RecordAdminAudit.class);
        doThrow(new RuntimeException("audit failure")).when(throwingRecord).record(any());
        var attempt = new AppendSupportMessageAttempt(supportThreadRepository, throwingRecord);

        assertThatThrownBy(() -> new TransactionTemplate(transactionManager)
                .executeWithoutResult(status -> attempt.append(thread.getId(), SupportAuthor.ADMIN, "hello", actor)))
                .isInstanceOf(RuntimeException.class)
                .hasMessageContaining("audit failure");

        var count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM support_message WHERE thread_id = ?", Integer.class, thread.getId().value());
        assertThat(count).isZero();
        assertThat(auditCount()).isZero();
    }

    private int auditCount() {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM audit_log", Integer.class);
    }
}
