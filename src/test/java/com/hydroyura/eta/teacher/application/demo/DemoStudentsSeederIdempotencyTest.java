package com.hydroyura.eta.teacher.application.demo;

import com.hydroyura.eta.PostgresIntegrationTestBase;
import com.hydroyura.eta.dictionary.api.dictionary.FindWords;
import com.hydroyura.eta.student.api.student.StudentQuery;
import com.hydroyura.eta.teacher.api.teacher.IdentifierType;
import com.hydroyura.eta.teacher.api.teacher.RegisterTeacher;
import com.hydroyura.eta.teacher.api.teacher.RegisterTeacherCommand;
import com.hydroyura.eta.teacher.application.config.properties.DemoStudentsSpringProperties;
import com.hydroyura.eta.teacher.domain.teacher.TeacherRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.support.TransactionTemplate;

import static org.assertj.core.api.Assertions.assertThat;

class DemoStudentsSeederIdempotencyTest extends PostgresIntegrationTestBase {

    @Autowired
    private RegisterTeacher registerTeacher;

    @Autowired
    private DemoStudentsSeeder seeder;

    @Autowired
    private TeacherRepository teacherRepository;

    @Autowired
    private StudentQuery studentQuery;

    @Autowired
    private FindWords findWords;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @Autowired
    private DemoStudentsSpringProperties demoProperties;

    @BeforeEach
    void enableDemoSeeding() {
        demoProperties.setEnabled(true);
    }

    @AfterEach
    void disableDemoSeeding() {
        demoProperties.setEnabled(false);
    }

    @Test
    void shouldRegisterAndSeedIdempotently() {
        var chatId = 555L;

        // (a) регистрация через use case: demo-сидирование выполняется post-commit (AFTER_COMMIT)
        registerTeacher.execute(new RegisterTeacherCommand(chatId, "John"));

        var teacher = teacherRepository.findByIdentifier(IdentifierType.TELEGRAM, chatId).orElseThrow();
        assertThat(teacher.getStudentIds()).hasSize(3);
        for (var studentId : teacher.getStudentIds()) {
            var dictionaryId = studentQuery.getDictionaryId(studentId).orElseThrow();
            assertThat(findWords.findByDictionaryId(dictionaryId)).isNotEmpty();
        }

        // (b) повторный запуск сидера поверх post-commit шага регистрации: дублей нет
        transactionTemplate.executeWithoutResult(status -> seeder.seed(teacher.getId()));

        var after = teacherRepository.findByIdentifier(IdentifierType.TELEGRAM, chatId).orElseThrow();
        assertThat(after.getStudentIds()).hasSize(3);
    }
}
