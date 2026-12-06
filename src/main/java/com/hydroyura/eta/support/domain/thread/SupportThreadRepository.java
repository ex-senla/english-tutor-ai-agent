package com.hydroyura.eta.support.domain.thread;

import com.hydroyura.eta.support.api.support.SupportThreadHistory;
import com.hydroyura.eta.support.api.support.SupportThreadId;
import com.hydroyura.eta.support.api.support.SupportThreadInfo;
import com.hydroyura.eta.teacher.api.teacher.TeacherId;
import java.util.List;
import java.util.Optional;

public interface SupportThreadRepository {

    SupportThread save(SupportThread thread);

    Optional<SupportThread> findById(SupportThreadId id);

    Optional<SupportThread> findOpenByTeacherId(TeacherId teacherId);

    List<SupportThread> findAll();

    List<SupportThreadInfo> findAllSummaries();

    List<SupportThreadInfo> findAllOpenSummaries();

    Optional<SupportThreadInfo> findSummaryById(SupportThreadId id);

    boolean existsById(SupportThreadId id);

    SupportThreadHistory findMessagesByThreadId(SupportThreadId id, int limit);

    /**
     * @return число OPEN-тредов, у которых последнее сообщение написано TEACHER (ждут админа).
     */
    long countOpenAwaitingAdmin();
}
