package com.hydroyura.eta.support.infrastructure.persistence;

import com.hydroyura.eta.PostgresIntegrationTestBase;
import com.hydroyura.eta.support.api.support.AppendSupportMessage;
import com.hydroyura.eta.support.api.support.AppendSupportMessageCommand;
import com.hydroyura.eta.support.api.support.OpenSupportThread;
import com.hydroyura.eta.support.api.support.SupportAuthor;
import com.hydroyura.eta.support.api.support.SupportThreadId;
import com.hydroyura.eta.support.api.support.SupportThreadInfo;
import com.hydroyura.eta.support.domain.thread.SupportThread;
import com.hydroyura.eta.support.domain.thread.SupportThreadRepository;
import com.hydroyura.eta.support.domain.thread.SupportThreadStatus;
import com.hydroyura.eta.teacher.api.teacher.TeacherId;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.DefaultTransactionDefinition;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SupportPersistenceIntegrationTest extends PostgresIntegrationTestBase {

    private static final Instant BASE = Instant.parse("2026-01-01T10:00:00Z");

    @Autowired
    private SupportThreadRepository repository;

    @Autowired
    private AppendSupportMessage appendSupportMessage;

    @Autowired
    private OpenSupportThread openSupportThread;

    @Test
    void shouldRoundTripThreadWithMessages() {
        var thread = SupportThread.open(SupportThreadId.generate(), TeacherId.generate(), Instant.now());
        thread.appendMessage(SupportAuthor.TEACHER, "hello", Instant.now());
        repository.save(thread);

        var loaded = repository.findById(thread.getId()).orElseThrow();

        assertThat(loaded.getTeacherId()).isEqualTo(thread.getTeacherId());
        assertThat(loaded.getMessages()).hasSize(1);
        assertThat(loaded.getMessages().get(0).text()).isEqualTo("hello");
        assertThat(loaded.getMessages().get(0).id()).isEqualTo(thread.getMessages().get(0).id());
    }

    @Test
    void shouldRejectSecondOpenThreadForSameTeacher() {
        var teacherId = TeacherId.generate();
        repository.save(SupportThread.open(SupportThreadId.generate(), teacherId, Instant.now()));

        assertThatThrownBy(() -> repository.save(
                SupportThread.open(SupportThreadId.generate(), teacherId, Instant.now())))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void shouldSortThreadsByCoalesceLastMessageAtAndCreatedAt() {
        var withMessage = SupportThread.open(SupportThreadId.generate(), TeacherId.generate(), BASE);
        withMessage.appendMessage(SupportAuthor.TEACHER, "old", BASE.plusSeconds(60));
        repository.save(withMessage);

        var noMessage = SupportThread.open(SupportThreadId.generate(), TeacherId.generate(), BASE.plusSeconds(120));
        repository.save(noMessage);

        var threads = repository.findAll();

        assertThat(threads).extracting(t -> t.getId().value())
                .containsSubsequence(noMessage.getId().value(), withMessage.getId().value());
    }

    @Test
    void appendShouldKeepExistingMessageIdsAndAddExactlyOneRow() {
        var thread = SupportThread.open(SupportThreadId.generate(), TeacherId.generate(), BASE);
        thread.appendMessage(SupportAuthor.TEACHER, "first", BASE.plusSeconds(1));
        thread.appendMessage(SupportAuthor.ADMIN, "second", BASE.plusSeconds(2));
        repository.save(thread);

        var idsBefore = jdbcTemplate.queryForList(
                "SELECT id FROM support_message WHERE thread_id = ? ORDER BY created_at",
                UUID.class, thread.getId().value());

        var loaded = repository.findById(thread.getId()).orElseThrow();
        loaded.appendMessage(SupportAuthor.TEACHER, "third", BASE.plusSeconds(3));
        repository.save(loaded);

        var idsAfter = jdbcTemplate.queryForList(
                "SELECT id FROM support_message WHERE thread_id = ? ORDER BY created_at",
                UUID.class, thread.getId().value());
        var count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM support_message WHERE thread_id = ?",
                Integer.class, thread.getId().value());

        assertThat(idsAfter).hasSize(idsBefore.size() + 1);
        assertThat(idsAfter).containsAll(idsBefore);
        assertThat(idsAfter).contains(loaded.getMessages().get(2).id().value());
        assertThat(count).isEqualTo(idsBefore.size() + 1);
    }

    @Test
    void saveWithoutChangesShouldNotAddOrRemoveMessages() {
        var thread = SupportThread.open(SupportThreadId.generate(), TeacherId.generate(), BASE);
        thread.appendMessage(SupportAuthor.TEACHER, "first", BASE.plusSeconds(1));
        repository.save(thread);

        var loaded = repository.findById(thread.getId()).orElseThrow();
        repository.save(loaded);

        var count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM support_message WHERE thread_id = ?",
                Integer.class, thread.getId().value());
        assertThat(count).isEqualTo(1);
    }

    @Test
    void appendShouldProduceOneInsertOneUpdateAndNoDelete() {
        var thread = SupportThread.open(SupportThreadId.generate(), TeacherId.generate(), BASE);
        repository.save(thread);

        clearStatistics();
        var loaded = repository.findById(thread.getId()).orElseThrow();
        loaded.appendMessage(SupportAuthor.TEACHER, "hello", BASE.plusSeconds(1));
        repository.save(loaded);

        var stats = statistics();
        assertThat(stats.getEntityInsertCount()).isEqualTo(1);
        assertThat(stats.getEntityDeleteCount()).isZero();
        assertThat(stats.getEntityUpdateCount()).isEqualTo(1);
    }

    @Test
    void appendShouldIncrementThreadVersionByOne() {
        var thread = SupportThread.open(SupportThreadId.generate(), TeacherId.generate(), BASE);
        repository.save(thread);

        var before = jdbcTemplate.queryForObject(
                "SELECT version FROM support_thread WHERE id = ?", Long.class, thread.getId().value());

        var loaded = repository.findById(thread.getId()).orElseThrow();
        loaded.appendMessage(SupportAuthor.TEACHER, "hello", BASE.plusSeconds(1));
        repository.save(loaded);

        var after = jdbcTemplate.queryForObject(
                "SELECT version FROM support_thread WHERE id = ?", Long.class, thread.getId().value());

        assertThat(after).isEqualTo(before + 1);
    }

    @Test
    void concurrentModificationShouldBeDetectedAsOptimisticLockingFailure() {
        var thread = SupportThread.open(SupportThreadId.generate(), TeacherId.generate(), BASE);
        repository.save(thread);

        var definition = new DefaultTransactionDefinition();
        definition.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);

        var statusA = transactionManager.getTransaction(definition);
        var snapshotA = repository.findById(thread.getId()).orElseThrow();
        snapshotA.appendMessage(SupportAuthor.TEACHER, "from-a", BASE.plusSeconds(1));
        repository.save(snapshotA);

        var statusB = transactionManager.getTransaction(definition);
        var snapshotB = repository.findById(thread.getId()).orElseThrow();
        snapshotB.appendMessage(SupportAuthor.ADMIN, "from-b", BASE.plusSeconds(2));
        repository.save(snapshotB);
        transactionManager.commit(statusB);

        assertThatThrownBy(() -> transactionManager.commit(statusA))
                .isInstanceOf(OptimisticLockingFailureException.class);
    }

    @Test
    void concurrentAppendsByTwoAuthorsShouldKeepAllMessages() throws Exception {
        var thread = SupportThread.open(SupportThreadId.generate(), TeacherId.generate(), BASE);
        thread.appendMessage(SupportAuthor.TEACHER, "existing", BASE.plusSeconds(1));
        repository.save(thread);

        var executor = Executors.newFixedThreadPool(2);
        try {
            var start = new CountDownLatch(1);

            Callable<Void> teacherAppend = () -> {
                start.await();
                appendSupportMessage.append(
                        new AppendSupportMessageCommand(thread.getId(), SupportAuthor.TEACHER, "teacher-msg", null));
                return null;
            };
            Callable<Void> adminAppend = () -> {
                start.await();
                appendSupportMessage.append(
                        new AppendSupportMessageCommand(thread.getId(), SupportAuthor.ADMIN, "admin-msg",
                                TeacherId.generate()));
                return null;
            };

            var teacherFuture = executor.submit(teacherAppend);
            var adminFuture = executor.submit(adminAppend);

            start.countDown();
            teacherFuture.get(20, TimeUnit.SECONDS);
            adminFuture.get(20, TimeUnit.SECONDS);
        } finally {
            executor.shutdownNow();
        }

        var texts = jdbcTemplate.queryForList(
                "SELECT text FROM support_message WHERE thread_id = ?", String.class, thread.getId().value());

        assertThat(texts).containsExactlyInAnyOrder("existing", "teacher-msg", "admin-msg");
    }

    @Test
    void findOpenByTeacherIdShouldReturnOpenAndEmptyAfterClose() {
        var teacherId = TeacherId.generate();
        var thread = SupportThread.open(SupportThreadId.generate(), teacherId, BASE);
        repository.save(thread);

        assertThat(repository.findOpenByTeacherId(teacherId)).isPresent();

        var loaded = repository.findById(thread.getId()).orElseThrow();
        loaded.close();
        repository.save(loaded);

        assertThat(repository.findOpenByTeacherId(teacherId)).isEmpty();
    }

    @Test
    void findAllOpenSummariesShouldExcludeClosedAndKeepCoalesceSorting() {
        var withMessage = SupportThread.open(SupportThreadId.generate(), TeacherId.generate(), BASE);
        withMessage.appendMessage(SupportAuthor.TEACHER, "old", BASE.plusSeconds(60));
        repository.save(withMessage);

        var noMessage = SupportThread.open(SupportThreadId.generate(), TeacherId.generate(), BASE.plusSeconds(120));
        repository.save(noMessage);

        var closed = SupportThread.open(SupportThreadId.generate(), TeacherId.generate(), BASE.plusSeconds(300));
        closed.appendMessage(SupportAuthor.TEACHER, "closed", BASE.plusSeconds(360));
        repository.save(closed);
        var closedLoaded = repository.findById(closed.getId()).orElseThrow();
        closedLoaded.close();
        repository.save(closedLoaded);

        var openSummaries = repository.findAllOpenSummaries();

        assertThat(openSummaries).extracting(SupportThreadInfo::id)
                .containsExactly(noMessage.getId(), withMessage.getId());
        assertThat(openSummaries).extracting(SupportThreadInfo::id)
                .doesNotContain(closed.getId());
    }

    @Test
    void concurrentOpenAfterCloseShouldKeepAtMostOneOpenThread() throws Exception {
        var teacherId = TeacherId.generate();
        var original = SupportThread.open(SupportThreadId.generate(), teacherId, BASE);
        repository.save(original);

        var loaded = repository.findById(original.getId()).orElseThrow();
        loaded.close();
        repository.save(loaded);

        var result = runConcurrent(() -> openSupportThread.open(teacherId));

        var openCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM support_thread WHERE teacher_id = ? AND status = 'OPEN'",
                Integer.class, teacherId.value());
        var originalStatus = jdbcTemplate.queryForObject(
                "SELECT status FROM support_thread WHERE id = ?", String.class, original.getId().value());

        assertThat(openCount).isEqualTo(1);
        assertThat(originalStatus).isEqualTo(SupportThreadStatus.CLOSED.name());
        assertThat(result.successes).isNotEmpty();
        assertThat(result.successes.stream().map(SupportThreadInfo::id).collect(Collectors.toSet())).hasSize(1);
        result.failures.forEach(failure -> assertThat(failure)
                .isInstanceOf(DataIntegrityViolationException.class));
    }

    private ConcurrentResult runConcurrent(Callable<SupportThreadInfo> task) throws InterruptedException,
            TimeoutException {
        var executor = Executors.newFixedThreadPool(2);
        try {
            var start = new CountDownLatch(1);
            List<Future<SupportThreadInfo>> futures = new ArrayList<>();
            futures.add(executor.submit(task));
            futures.add(executor.submit(task));

            start.countDown();

            var result = new ConcurrentResult();
            for (var future : futures) {
                try {
                    result.successes.add(future.get(20, TimeUnit.SECONDS));
                } catch (ExecutionException e) {
                    result.failures.add(e.getCause());
                }
            }
            return result;
        } finally {
            executor.shutdownNow();
        }
    }

    private static final class ConcurrentResult {

        private final List<SupportThreadInfo> successes = new ArrayList<>();

        private final List<Throwable> failures = new ArrayList<>();
    }
}
