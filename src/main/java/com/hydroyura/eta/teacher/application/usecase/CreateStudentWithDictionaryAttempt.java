package com.hydroyura.eta.teacher.application.usecase;

import com.hydroyura.eta.dictionary.api.dictionary.CreateDictionary;
import com.hydroyura.eta.dictionary.api.dictionary.CreateDictionaryCommand;
import com.hydroyura.eta.student.api.student.CreateStudent;
import com.hydroyura.eta.student.api.student.CreateStudentCommand;
import com.hydroyura.eta.student.api.student.StudentAlreadyExistsException;
import com.hydroyura.eta.student.api.student.StudentExistsByNameQuery;
import com.hydroyura.eta.student.api.student.StudentId;
import com.hydroyura.eta.student.api.student.StudentQuery;
import com.hydroyura.eta.teacher.api.teacher.CreateStudentWithDictionaryCommand;
import com.hydroyura.eta.teacher.api.teacher.TeacherNotFoundException;
import com.hydroyura.eta.teacher.domain.teacher.TeacherRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.transaction.annotation.Transactional;

/**
 * Одна транзакционная попытка создания студента со словарём. Переносит всё тело текущего
 * read-modify-write конвейера, чтобы конфликт по {@code teacher} откатывал и вложенные
 * INSERT'ы {@code dictionary}/{@code student} целиком.
 */
@RequiredArgsConstructor
@Transactional
public class CreateStudentWithDictionaryAttempt {

    private final TeacherRepository teacherRepository;

    private final StudentQuery studentQuery;

    private final CreateDictionary createDictionary;

    private final CreateStudent createStudent;

    public StudentId execute(CreateStudentWithDictionaryCommand cmd) {
        var teacher = teacherRepository.findById(cmd.teacherId())
                .orElseThrow(() -> new TeacherNotFoundException(cmd.teacherId()));

        if (studentQuery.existsByName(new StudentExistsByNameQuery(teacher.getStudentIds(), cmd.studentName()))) {
            throw new StudentAlreadyExistsException(cmd.studentName());
        }

        var dictId = createDictionary.execute(new CreateDictionaryCommand(cmd.dictionaryName()));
        var studentId = createStudent.execute(new CreateStudentCommand(cmd.studentName(), dictId, cmd.level()));

        teacher.addStudent(studentId);
        teacherRepository.save(teacher);

        return studentId;
    }
}
