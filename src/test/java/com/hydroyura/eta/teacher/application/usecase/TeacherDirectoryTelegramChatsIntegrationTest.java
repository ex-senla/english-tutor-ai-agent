package com.hydroyura.eta.teacher.application.usecase;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.hydroyura.eta.PostgresIntegrationTestBase;
import com.hydroyura.eta.teacher.api.teacher.IdentifierType;
import com.hydroyura.eta.teacher.api.teacher.TeacherDirectory;
import com.hydroyura.eta.teacher.api.teacher.TeacherId;
import com.hydroyura.eta.teacher.api.teacher.TeacherTelegramChat;
import com.hydroyura.eta.teacher.domain.teacher.Teacher;
import com.hydroyura.eta.teacher.domain.teacher.TeacherRepository;
import com.hydroyura.eta.teacher.infrastructure.persistence.JpaTeacherRepository;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Интеграционные проверки read-метода {@code TeacherDirectory.findAllTelegramChats()} (#148,
 * design D6): проекция роли admin, фильтр TELEGRAM, SQL-промоушен, граничные chatId и построчная
 * изоляция нечислового идентификатора.
 */
class TeacherDirectoryTelegramChatsIntegrationTest extends PostgresIntegrationTestBase {

    @Autowired
    private TeacherDirectory teacherDirectory;

    @Autowired
    private TeacherRepository teacherRepository;

    private ListAppender<ILoggingEvent> appender;

    @AfterEach
    void detachAppender() {
        if (appender != null) {
            jpaTeacherRepositoryLogger().detachAppender(appender);
        }
    }

    @Test
    void shouldReturnTelegramChatsWithAdminFlag() {
        var admin = seedTeacher(777L, "Admin");
        var regular = seedTeacher(888L, "Regular");
        setAdmin(admin.getId(), true);

        clearSession();
        var result = teacherDirectory.findAllTelegramChats();

        assertThat(result).hasSize(2);
        assertThat(result).extracting(TeacherTelegramChat::teacherId)
                .contains(admin.getId(), regular.getId());
        assertThat(result).filteredOn(chat -> chat.teacherId().equals(admin.getId()))
                .containsExactly(new TeacherTelegramChat(admin.getId(), 777L, true));
        assertThat(result).filteredOn(chat -> chat.teacherId().equals(regular.getId()))
                .containsExactly(new TeacherTelegramChat(regular.getId(), 888L, false));
    }

    @Test
    void shouldSeeSqlPromotionOnNextRead() {
        var teacher = seedTeacher(901L, "Teacher");
        assertThat(teacherDirectory.findAllTelegramChats())
                .containsExactly(new TeacherTelegramChat(teacher.getId(), 901L, false));

        setAdmin(teacher.getId(), true);
        clearSession();

        assertThat(teacherDirectory.findAllTelegramChats())
                .containsExactly(new TeacherTelegramChat(teacher.getId(), 901L, true));
    }

    @Test
    void shouldIgnoreTeachersWithoutTelegramIdentifier() {
        var telegramTeacher = seedTeacher(777L, "Telegram");
        teacherRepository.save(Teacher.create(TeacherId.generate(), "NoIdentifier"));
        insertRawTeacherWithEmailIdentifier("EmailOnly");

        clearSession();
        var result = teacherDirectory.findAllTelegramChats();

        assertThat(result).containsExactly(new TeacherTelegramChat(telegramTeacher.getId(), 777L, false));
    }

    @Test
    void shouldReturnEmptyListOnEmptyDatabase() {
        assertThat(teacherDirectory.findAllTelegramChats()).isEmpty();
    }

    @Test
    void shouldSkipNonNumericTelegramIdentifierAndReturnTheRest() {
        var valid = seedTeacher(777L, "Valid");
        var brokenId = insertRawTeacherWithTelegramIdentifier("Broken", "abc");
        appender = attachAppender();

        clearSession();
        var result = teacherDirectory.findAllTelegramChats();

        assertThat(result).containsExactly(new TeacherTelegramChat(valid.getId(), 777L, false));
        assertThat(appender.list)
                .filteredOn(event -> event.getLevel() == Level.WARN)
                .anySatisfy(event -> {
                    assertThat(event.getFormattedMessage()).contains(brokenId.toString());
                    assertThat(event.getFormattedMessage()).doesNotContain("abc");
                });
        assertThat(appender.list).noneMatch(event -> event.getLevel() == Level.ERROR);
    }

    @Test
    void shouldPreserveNegativeAndMaxLongChatIds() {
        var negative = seedTeacher(-1001234567890L, "Negative");
        var max = seedTeacher(Long.MAX_VALUE, "Max");

        clearSession();
        var result = teacherDirectory.findAllTelegramChats();

        assertThat(result).containsExactlyInAnyOrder(
                new TeacherTelegramChat(negative.getId(), -1001234567890L, false),
                new TeacherTelegramChat(max.getId(), Long.MAX_VALUE, false));
    }

    private Teacher seedTeacher(long chatId, String name) {
        var teacher = Teacher.create(TeacherId.generate(), name);
        teacher.getIdentifiers().put(IdentifierType.TELEGRAM, chatId);
        return teacherRepository.save(teacher);
    }

    private void setAdmin(TeacherId id, boolean admin) {
        jdbcTemplate.update("UPDATE teacher SET admin = ? WHERE id = ?", admin, id.value());
    }

    private UUID insertRawTeacherWithEmailIdentifier(String name) {
        var id = UUID.randomUUID();
        insertTeacherRow(id, name);
        jdbcTemplate.update("""
                INSERT INTO teacher_identifier (teacher_id, identifier_type, identifier_value)
                VALUES (?, 'EMAIL', ?)
                """, id, name.toLowerCase() + "@example.com");
        return id;
    }

    private UUID insertRawTeacherWithTelegramIdentifier(String name, String value) {
        var id = UUID.randomUUID();
        insertTeacherRow(id, name);
        jdbcTemplate.update("""
                INSERT INTO teacher_identifier (teacher_id, identifier_type, identifier_value)
                VALUES (?, 'TELEGRAM', ?)
                """, id, value);
        return id;
    }

    private void insertTeacherRow(UUID id, String name) {
        jdbcTemplate.update("""
                INSERT INTO teacher (id, name, admin, onboarding_completed, version)
                VALUES (?, ?, false, false, 0)
                """, id, name);
    }

    private static ListAppender<ILoggingEvent> attachAppender() {
        var appender = new ListAppender<ILoggingEvent>();
        appender.start();
        jpaTeacherRepositoryLogger().addAppender(appender);
        return appender;
    }

    private static Logger jpaTeacherRepositoryLogger() {
        return (Logger) LoggerFactory.getLogger(JpaTeacherRepository.class);
    }
}
