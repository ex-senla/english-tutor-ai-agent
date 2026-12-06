package com.hydroyura.eta.teacher.application.usecase;

import com.hydroyura.eta.PostgresIntegrationTestBase;
import com.hydroyura.eta.teacher.api.teacher.RegisterTeacher;
import com.hydroyura.eta.teacher.api.teacher.RegisterTeacherCommand;
import com.hydroyura.eta.teacher.api.teacher.TeacherAlreadyExistsException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TeacherRegistrationIntegrationTest extends PostgresIntegrationTestBase {

    @Autowired
    private RegisterTeacher registerTeacher;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void shouldRejectDuplicateRegistrationWithDomainException() {
        var first = registerTeacher.execute(new RegisterTeacherCommand(777L, "John"));

        assertThat(first).isNotNull();

        assertThatThrownBy(() -> registerTeacher.execute(new RegisterTeacherCommand(777L, "Jane")))
                .isInstanceOf(TeacherAlreadyExistsException.class)
                .isNotInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("777");

        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM teacher", Integer.class)).isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM teacher_identifier", Integer.class)).isEqualTo(1);
    }
}
