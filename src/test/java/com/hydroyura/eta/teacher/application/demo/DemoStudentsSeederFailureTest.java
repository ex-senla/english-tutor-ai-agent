package com.hydroyura.eta.teacher.application.demo;

import com.hydroyura.eta.SeededMocksIntegrationTestBase;
import com.hydroyura.eta.dictionary.api.word.WordInfoId;
import com.hydroyura.eta.teacher.api.teacher.RegisterTeacher;
import com.hydroyura.eta.teacher.api.teacher.RegisterTeacherCommand;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

class DemoStudentsSeederFailureTest extends SeededMocksIntegrationTestBase {

    @Autowired
    private RegisterTeacher registerTeacher;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void shouldRollbackRegistrationWhenSeedingFails() {
        when(addWordToDictionary.execute(any()))
                .thenReturn(WordInfoId.generate())
                .thenThrow(new RuntimeException("boom"));

        assertThatThrownBy(() -> registerTeacher.execute(new RegisterTeacherCommand(666L, "John")))
                .isInstanceOf(RuntimeException.class);

        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM teacher", Integer.class)).isZero();
        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM student", Integer.class)).isZero();
        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM dictionary", Integer.class)).isZero();
    }
}
