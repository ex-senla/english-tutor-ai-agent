package com.hydroyura.eta.teacher.domain.teacher;

import com.hydroyura.eta.student.api.student.StudentId;
import com.hydroyura.eta.teacher.api.teacher.TeacherId;
import com.hydroyura.eta.teacher.api.teacher.IdentifierType;
import com.hydroyura.eta.teacher.api.teacher.TeacherInfo;
import com.hydroyura.eta.teacher.api.teacher.TeacherTelegramChat;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

public interface TeacherRepository {

    Teacher save(Teacher teacher);

    Optional<Teacher> findById(TeacherId id);

    Optional<Teacher> findByIdentifier(IdentifierType type, Object value);

    List<TeacherInfo> findAllInfos();

    Optional<TeacherInfo> findInfoById(TeacherId id);

    Map<TeacherId, TeacherInfo> findInfosByIds(Set<TeacherId> ids);

    Optional<TeacherId> findIdByIdentifier(IdentifierType type, Object value);

    Optional<Long> findTelegramChatId(TeacherId id);

    List<TeacherTelegramChat> findAllTelegramChats();

    Set<StudentId> findStudentIds(TeacherId id);

    /** Тарифное состояние одним лёгким запросом (без загрузки агрегата и студентов). */
    Optional<TeacherSubscription> findSubscription(TeacherId id);
}
