package com.hydroyura.eta.teacher.application.usecase;

import com.hydroyura.eta.PostgresIntegrationTestBase;
import com.hydroyura.eta.student.api.student.CefrLevel;
import com.hydroyura.eta.student.api.student.StudentId;
import com.hydroyura.eta.teacher.api.teacher.CompleteOnboarding;
import com.hydroyura.eta.teacher.api.teacher.CreateStudentWithDictionary;
import com.hydroyura.eta.teacher.api.teacher.CreateStudentWithDictionaryCommand;
import com.hydroyura.eta.teacher.api.teacher.FindSubscriptionPlan;
import com.hydroyura.eta.teacher.api.teacher.RegisterTeacher;
import com.hydroyura.eta.teacher.api.teacher.RegisterTeacherCommand;
import com.hydroyura.eta.teacher.api.teacher.SubscriptionPlan;
import com.hydroyura.eta.teacher.api.teacher.TeacherId;
import com.hydroyura.eta.teacher.api.teacher.TeacherNotFoundException;
import com.hydroyura.eta.teacher.domain.teacher.TeacherRepository;
import com.hydroyura.eta.testsupport.SqlStatementRecorder;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Тарифный план в хранилище (#166 PR-2, design D1/F9): значение по умолчанию, чтение порта
 * {@link FindSubscriptionPlan}, устойчивость ручной выдачи PREMIUM к сохранению агрегата и fail-safe
 * для неизвестных значений.
 */
class TeacherSubscriptionPlanIntegrationTest extends PostgresIntegrationTestBase {

    @Autowired
    private RegisterTeacher registerTeacher;

    @Autowired
    private CompleteOnboarding completeOnboarding;

    @Autowired
    private CreateStudentWithDictionary createStudentWithDictionary;

    @Autowired
    private FindSubscriptionPlan findSubscriptionPlan;

    @Autowired
    private TeacherRepository teacherRepository;

    @Test
    void newTeacherShouldBeFree() {
        var teacherId = register(21_001L);

        assertThat(storedPlan(teacherId)).isEqualTo("FREE");
        assertThat(findSubscriptionPlan.execute(teacherId)).isEqualTo(SubscriptionPlan.FREE);
    }

    @Test
    void manualPremiumShouldTakeEffectWithoutRestartAndOnTheNextCall() {
        var teacherId = register(21_002L);
        assertThat(findSubscriptionPlan.execute(teacherId)).isEqualTo(SubscriptionPlan.FREE);

        setPlan(teacherId, "PREMIUM");

        assertThat(findSubscriptionPlan.execute(teacherId)).isEqualTo(SubscriptionPlan.PREMIUM);
    }

    @Test
    void adminWithFreeStoredPlanShouldBePremium() {
        var teacherId = register(21_003L);
        jdbcTemplate.update("UPDATE teacher SET admin = TRUE WHERE id = ?", teacherId.value());

        assertThat(storedPlan(teacherId)).isEqualTo("FREE");
        assertThat(findSubscriptionPlan.execute(teacherId)).isEqualTo(SubscriptionPlan.PREMIUM);
    }

    @Test
    void unknownStoredValueShouldMapToFreeAndKeepAggregateLoadableAndAdminIntact() {
        var teacherId = register(21_004L);
        setPlan(teacherId, "PRO");

        assertThat(findSubscriptionPlan.execute(teacherId)).isEqualTo(SubscriptionPlan.FREE);
        assertThat(teacherRepository.findById(teacherId)).isPresent();

        jdbcTemplate.update("UPDATE teacher SET admin = TRUE WHERE id = ?", teacherId.value());
        var loaded = teacherRepository.findById(teacherId).orElseThrow();
        assertThat(loaded.isAdmin()).isTrue();
        teacherRepository.save(loaded);
        assertThat(jdbcTemplate.queryForObject("SELECT admin FROM teacher WHERE id = ?", Boolean.class,
                teacherId.value())).isTrue();
        assertThat(storedPlan(teacherId)).isEqualTo("PRO");
        assertThat(findSubscriptionPlan.execute(teacherId)).isEqualTo(SubscriptionPlan.PREMIUM);
    }

    @Test
    void unknownTeacherShouldThrowNotFound() {
        assertThatThrownBy(() -> findSubscriptionPlan.execute(TeacherId.generate()))
                .isInstanceOf(TeacherNotFoundException.class);
    }

    @Test
    void manualPremiumShouldSurviveCompleteOnboardingAddStudentAndPlainSave() {
        var teacherId = register(21_005L);
        setPlan(teacherId, "PREMIUM");

        completeOnboarding.execute(teacherId);
        assertThat(storedPlan(teacherId)).isEqualTo("PREMIUM");

        createStudentWithDictionary.execute(new CreateStudentWithDictionaryCommand(
                teacherId, "Иван", "Словарь Ивана", CefrLevel.B1));
        assertThat(storedPlan(teacherId)).isEqualTo("PREMIUM");

        var loaded = teacherRepository.findById(teacherId).orElseThrow();
        loaded.addStudent(StudentId.generate());
        teacherRepository.save(loaded);
        assertThat(storedPlan(teacherId)).isEqualTo("PREMIUM");
        assertThat(findSubscriptionPlan.execute(teacherId)).isEqualTo(SubscriptionPlan.PREMIUM);
    }

    @Test
    void staleAggregateLoadedBeforeManualUpdateShouldNotRollBackPlan() {
        var teacherId = register(21_006L);
        var stale = teacherRepository.findById(teacherId).orElseThrow();

        setPlan(teacherId, "PREMIUM");
        stale.completeOnboarding();
        teacherRepository.save(stale);

        assertThat(storedPlan(teacherId)).isEqualTo("PREMIUM");
    }

    @Test
    void readShouldUseExactlyOneSqlStatementIndependentOfStudentCount() {
        var small = register(21_007L);
        var large = register(21_008L);
        for (int i = 0; i < 6; i++) {
            createStudentWithDictionary.execute(new CreateStudentWithDictionaryCommand(
                    large, "Ученик " + i, "Словарь " + i, CefrLevel.A2));
        }
        clearSession();

        SqlStatementRecorder.start();
        findSubscriptionPlan.execute(small);
        var smallStatements = SqlStatementRecorder.statements();
        SqlStatementRecorder.start();
        findSubscriptionPlan.execute(large);
        var largeStatements = SqlStatementRecorder.statements();
        SqlStatementRecorder.stop();

        assertThat(smallStatements).hasSize(1);
        assertThat(largeStatements).hasSize(1);
    }

    private TeacherId register(long chatId) {
        return registerTeacher.execute(new RegisterTeacherCommand(chatId, "Teacher" + chatId));
    }

    private void setPlan(TeacherId teacherId, String plan) {
        jdbcTemplate.update("UPDATE teacher SET subscription_plan = ? WHERE id = ?", plan, teacherId.value());
    }

    private String storedPlan(TeacherId teacherId) {
        return jdbcTemplate.queryForObject("SELECT subscription_plan FROM teacher WHERE id = ?", String.class,
                teacherId.value());
    }
}
