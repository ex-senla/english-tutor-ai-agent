package com.hydroyura.eta.teacher.application.demo;

import com.hydroyura.eta.SeededMocksIntegrationTestBase;
import com.hydroyura.eta.dictionary.api.word.WordInfoId;
import com.hydroyura.eta.teacher.api.teacher.RegisterTeacher;
import com.hydroyura.eta.teacher.api.teacher.RegisterTeacherCommand;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(OutputCaptureExtension.class)
class DemoStudentsSeederFailureTest extends SeededMocksIntegrationTestBase {

    @Autowired
    private RegisterTeacher registerTeacher;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void shouldKeepRegistrationWhenSeedingFails(CapturedOutput output) {
        when(addWordToDictionary.execute(any()))
                .thenReturn(WordInfoId.generate())
                .thenReturn(WordInfoId.generate())
                .thenThrow(new RuntimeException("boom"));

        var teacherId = registerTeacher.execute(new RegisterTeacherCommand(666L, "John"));

        assertThat(teacherId).isNotNull();
        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM teacher", Integer.class)).isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM teacher_identifier", Integer.class)).isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM student", Integer.class)).isEqualTo(3);
        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM dictionary", Integer.class)).isEqualTo(3);

        verify(addWordToDictionary, times(3)).execute(any());
        assertThat(output.getAll()).contains("Demo students seeding failed for teacher " + teacherId.value());
    }
}
