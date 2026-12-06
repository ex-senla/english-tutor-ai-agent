package com.hydroyura.eta.support.application.usecase;

import com.hydroyura.eta.PostgresIntegrationTestBase;
import com.hydroyura.eta.support.api.support.FindSupportMessages;
import com.hydroyura.eta.support.api.support.FindSupportThreads;
import com.hydroyura.eta.support.api.support.SupportAuthor;
import com.hydroyura.eta.support.api.support.SupportThreadId;
import com.hydroyura.eta.support.api.support.SupportThreadInfo;
import com.hydroyura.eta.support.api.support.SupportThreadNotFoundException;
import com.hydroyura.eta.support.domain.thread.SupportThread;
import com.hydroyura.eta.support.domain.thread.SupportThreadRepository;
import com.hydroyura.eta.teacher.api.teacher.TeacherDirectory;
import com.hydroyura.eta.teacher.api.teacher.TeacherId;
import com.hydroyura.eta.teacher.api.teacher.TeacherInfo;
import com.hydroyura.eta.teacher.domain.teacher.Teacher;
import com.hydroyura.eta.teacher.domain.teacher.TeacherRepository;
import java.time.Instant;
import java.util.Map;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SupportQueryCountTest extends PostgresIntegrationTestBase {

    private static final Instant BASE = Instant.parse("2026-01-01T10:00:00Z");

    @Autowired
    private SupportThreadRepository supportThreadRepository;

    @Autowired
    private TeacherRepository teacherRepository;

    @Autowired
    private FindSupportThreads findSupportThreads;

    @Autowired
    private FindSupportMessages findSupportMessages;

    @Autowired
    private TeacherDirectory teacherDirectory;

    @Test
    void shouldUseTwoQueriesForThreadListWithTeacherNames() {
        seedThreads(3, 15);

        clearSession();
        var smallWindow = measureWindow(this::resolveTeacherNames);

        seedThreads(27, 15);

        clearSession();
        var largeWindow = measureWindow(this::resolveTeacherNames);

        assertThat(largeWindow.prepare()).isEqualTo(smallWindow.prepare());
        assertThat(largeWindow.queryExecution()).isEqualTo(smallWindow.queryExecution());
        assertThat(smallWindow.prepare()).isEqualTo(2);
        assertThat(smallWindow.lazyFetches()).isZero();
        assertThat(largeWindow.lazyFetches()).isZero();
    }

    @Test
    void shouldUseConstantQueriesForThreadMessages() {
        var smallId = seedThread(10);
        var largeId = seedThread(50);

        clearSession();
        var smallWindow = measureWindow(() -> findSupportMessages.findByThreadId(smallId,
                FindSupportMessages.MAX_HISTORY_SIZE));
        clearSession();
        var largeWindow = measureWindow(() -> findSupportMessages.findByThreadId(largeId,
                FindSupportMessages.MAX_HISTORY_SIZE));

        assertThat(largeWindow.prepare()).isEqualTo(smallWindow.prepare());
        assertThat(largeWindow.queryExecution()).isEqualTo(smallWindow.queryExecution());
        assertThat(smallWindow.prepare()).isLessThanOrEqualTo(2);
        assertThat(smallWindow.lazyFetches()).isZero();
        assertThat(largeWindow.lazyFetches()).isZero();

        var small = findSupportMessages.findByThreadId(smallId, FindSupportMessages.MAX_HISTORY_SIZE);
        assertThat(small.messages()).hasSize(10);
        assertThat(small.truncated()).isFalse();

        var large = findSupportMessages.findByThreadId(largeId, FindSupportMessages.MAX_HISTORY_SIZE);
        assertThat(large.messages()).hasSize(20);
        assertThat(large.truncated()).isTrue();
    }

    @Test
    void shouldThrowNotFoundForUnknownThreadWithoutLoadingAggregate() {
        assertThatThrownBy(() -> findSupportMessages.findByThreadId(SupportThreadId.generate(),
                FindSupportMessages.MAX_HISTORY_SIZE))
                .isInstanceOf(SupportThreadNotFoundException.class)
                .hasMessageContaining("Support thread not found");
    }

    private Map<TeacherId, TeacherInfo> resolveTeacherNames() {
        var threads = findSupportThreads.findAllOpen();
        var teacherIds = threads.stream()
                .map(SupportThreadInfo::teacherId)
                .collect(Collectors.toSet());
        return teacherDirectory.findByIds(teacherIds);
    }

    private void seedThreads(int count, int messagesPerThread) {
        for (int i = 0; i < count; i++) {
            seedThread(messagesPerThread);
        }
    }

    private SupportThreadId seedThread(int messageCount) {
        var teacher = Teacher.create(TeacherId.generate(), "Owner-" + System.nanoTime() + "-" + messageCount);
        teacherRepository.save(teacher);
        var thread = SupportThread.open(SupportThreadId.generate(), teacher.getId(), BASE);
        for (int i = 0; i < messageCount; i++) {
            thread.appendMessage(SupportAuthor.TEACHER, "message-" + i, BASE.plusSeconds(i));
        }
        supportThreadRepository.save(thread);
        return thread.getId();
    }
}
