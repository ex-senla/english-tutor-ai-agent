package com.hydroyura.eta.chatbot.infrastructure.bot.e2e;

import com.hydroyura.eta.chatbot.view.Buttons;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;

import static com.hydroyura.eta.chatbot.view.Messages.ADMIN_ACCESS_DENIED;
import static com.hydroyura.eta.chatbot.view.Messages.LESSON_NOT_AVAILABLE;
import static com.hydroyura.eta.chatbot.view.Messages.NOTHING_TO_CANCEL;
import static com.hydroyura.eta.chatbot.view.Messages.SUPPORT_ANSWER_PREFIX;
import static com.hydroyura.eta.chatbot.view.Messages.BUTTON_NOT_ACTIVE;
import static com.hydroyura.eta.chatbot.view.Messages.USE_BUTTONS_BELOW;
import static org.assertj.core.api.Assertions.assertThat;

class AdminSupportE2ETest extends BotE2eTestBase {

    private static final Long TEACHER_B_CHAT_ID = 888L;

    private static final String V11_SCRIPT = "db/migration/V11__remove_impersonation_context.sql";

    @Test
    void shouldDenyAdminForNonAdmin() {
        register(CHAT_ID, "Иван");

        botTester.command("/admin");

        assertThat(botTester.chatState()).isEqualTo("ACTIVE");
        assertThat(botTester.lastMessage().text()).isEqualTo(ADMIN_ACCESS_DENIED);
    }

    @Test
    void shouldOpenAccountAndNavigateBack() {
        register(CHAT_ID, "Анна");

        botTester.button(Buttons.ACCOUNT);

        assertThat(botTester.chatState()).isEqualTo("ACCOUNT");
        assertThat(botTester.lastMessage().text()).contains("Анна").contains("0");

        botTester.callback("account:back");

        assertThat(botTester.chatState()).isEqualTo("ACTIVE");
        assertThat(botTester.lastMessage().keyboard()).isEqualTo(KeyboardKind.INLINE);
        assertThat(botTester.liveInlineMenuId()).isEqualTo(botTester.lastMessageId());
    }

    @Test
    void shouldPersistSupportThreadAndPushAdminAnswer() {
        register(CHAT_ID, "Admin");
        register(TEACHER_B_CHAT_ID, "TeacherB");
        setAdmin(CHAT_ID, true);

        var teacherTester = tester(TEACHER_B_CHAT_ID);
        teacherTester.command("/support");
        assertThat(teacherTester.chatState()).isEqualTo("SUPPORT");

        teacherTester.text("Помогите, пожалуйста");
        assertThat(botTester.count("support_thread")).isEqualTo(1);
        assertThat(botTester.count("support_message")).isEqualTo(1);

        var threadId = botTester.rows("support_thread").get(0).get("id").toString();

        botTester.command("/admin");
        assertThat(botTester.chatState()).isEqualTo("ADMIN_MENU");

        botTester.callback("adm:threads");
        assertThat(botTester.chatState()).isEqualTo("ADMIN_THREADS");

        botTester.callback("adm:thread:" + threadId);
        assertThat(botTester.chatState()).isEqualTo("ADMIN_THREAD_VIEW");

        botTester.text("Ответим в ближайшее время");

        assertThat(botTester.count("support_message")).isEqualTo(2);
        assertThat(teacherTester.chatState()).isEqualTo("SUPPORT");
        assertThat(outgoingCallsRecorder.messages())
                .anyMatch(message -> message.chatId().equals(TEACHER_B_CHAT_ID)
                        && message.text().contains(SUPPORT_ANSWER_PREFIX.trim()));
    }

    @Test
    void shouldShowTeacherStudentsReadOnlyAndKeepOwnTeacher() {
        register(CHAT_ID, "Admin");
        register(TEACHER_B_CHAT_ID, "TeacherB");
        setAdmin(CHAT_ID, true);

        botTester.command("/start");
        assertThat(botTester.lastMessage().keyboard()).isEqualTo(KeyboardKind.INLINE);
        assertThat(botTester.liveInlineMenuId()).isEqualTo(botTester.lastMessageId());

        botTester.button(Buttons.ADMIN_PANEL);
        assertThat(botTester.chatState()).isEqualTo("ADMIN_MENU");

        botTester.callback("adm:teachers");
        assertThat(botTester.chatState()).isEqualTo("ADMIN_TEACHERS");

        var teacherBId = teacherId(TEACHER_B_CHAT_ID);
        botTester.callback("adm:teacher:" + teacherBId);
        assertThat(botTester.chatState()).isEqualTo("ADMIN_TEACHER_STUDENTS");

        var teacherScreen = botTester.lastMessage();
        assertThat(teacherScreen.text()).contains("Учитель: TeacherB");
        var screenButtons = teacherScreen.inlineButtons().stream().flatMap(List::stream).toList();
        assertThat(screenButtons).extracting(BotButton::label).containsExactly("🔙 Назад");
        assertThat(screenButtons).extracting(BotButton::callbackData).containsExactly("adm:back:teachers");

        var auditBefore = botTester.count("audit_log");
        var stateBefore = botTester.chatState();
        var contextBefore = botTester.chatContext();

        botTester.callback("adm:imp:" + teacherBId);

        assertThat(botTester.lastMessage().text()).isEqualTo(USE_BUTTONS_BELOW);
        assertThat(botTester.chatState()).isEqualTo(stateBefore);
        assertThat(botTester.chatContext()).isEqualTo(contextBefore);
        assertThat(botTester.count("audit_log")).isEqualTo(auditBefore);

        botTester.callback("adm:back:teachers");
        assertThat(botTester.chatState()).isEqualTo("ADMIN_TEACHERS");
        botTester.callback("adm:back:menu");
        assertThat(botTester.chatState()).isEqualTo("ADMIN_MENU");
        botTester.callback("adm:back:main");
        assertThat(botTester.chatState()).isEqualTo("ACTIVE");
        assertThat(botTester.lastMessage().text()).doesNotContain("TeacherB", "от имени");
        assertThat(botTester.count("audit_log")).isEqualTo(auditBefore);

        botTester.button(Buttons.NEW_STUDENT);
        botTester.text("Пётр");
        botTester.callback("level:B1");

        assertThat(botTester.chatState()).isEqualTo("ACTIVE");
        var teacherStudentRows = botTester.rows("teacher_student");
        assertThat(teacherStudentRows).hasSize(1);
        assertThat(teacherStudentRows.get(0).get("teacher_id")).isEqualTo(UUID.fromString(teacherId(CHAT_ID)));
        assertThat(botTester.rows("student").get(0).get("name")).isEqualTo("Пётр");

        botTester.command("/cancel");

        assertThat(botTester.lastMessage().text()).isEqualTo(NOTHING_TO_CANCEL);
        assertThat(botTester.chatState()).isEqualTo("ACTIVE");
    }

    @Test
    void shouldIgnoreLegacyActingTeacherContext() {
        register(CHAT_ID, "Admin");
        register(TEACHER_B_CHAT_ID, "TeacherB");
        setAdmin(CHAT_ID, true);

        var teacherTester = tester(TEACHER_B_CHAT_ID);
        teacherTester.button(Buttons.NEW_STUDENT);
        teacherTester.text("Пётр");
        teacherTester.callback("level:B1");
        var petrId = teacherTester.rows("student").get(0).get("id").toString();
        teacherTester.command("/list");
        teacherTester.callback("student:" + petrId);
        teacherTester.callback("action:startlesson");
        assertThat(teacherTester.chatState()).isEqualTo("IN_LESSON");
        var lessonT = teacherTester.rows("lesson").get(0).get("id").toString();

        // legacy-чат не имеет в истории сообщения меню с inline-клавиатурой (до #128 меню было
        // текстовым): снимаем текущее меню, чтобы модель истории совпадала с legacy-состоянием
        botTester.command("/new");
        assertThat(botTester.chatState()).isEqualTo("AWAITING_STUDENT_NAME");

        var teacherBId = teacherId(TEACHER_B_CHAT_ID);
        var legacyContext = "{\"actingTeacherId\":{\"t\":\"string\",\"v\":\"" + teacherBId + "\"}}";
        jdbcTemplate.update("UPDATE chat SET state = 'ACTIVE', context = CAST(? AS jsonb) WHERE chat_id = ?",
                legacyContext, CHAT_ID);
        var auditBefore = botTester.count("audit_log");
        botTester.reset();

        botTester.command("/start");

        assertThat(botTester.chatState()).isEqualTo("ACTIVE");
        assertThat(botTester.lastMessage().text()).doesNotContain("Пётр", "Идёт урок");
        assertThat(botTester.lastMessage().keyboard()).isEqualTo(KeyboardKind.INLINE);
        assertThat(botTester.liveInlineMenuId()).isEqualTo(botTester.lastMessageId());
        assertThat(botTester.count("audit_log")).isEqualTo(auditBefore);

        botTester.callback("lesson:finish:" + lessonT);

        assertThat(botTester.lastMessage().text()).isEqualTo(LESSON_NOT_AVAILABLE);
        assertThat(botTester.rows("lesson")).filteredOn(row -> row.get("id").toString().equals(lessonT))
                .extracting(row -> row.get("status"))
                .containsExactly("ACTIVE");

        botTester.command("/cancel");

        assertThat(botTester.lastMessage().text()).isEqualTo(NOTHING_TO_CANCEL);
        assertThat(botTester.chatState()).isEqualTo("ACTIVE");
        assertThat(botTester.count("audit_log")).isEqualTo(auditBefore);
    }

    @Test
    void shouldSanitizeLegacyImpersonationChatViaMigrationScript() {
        register(CHAT_ID, "Admin");
        register(TEACHER_B_CHAT_ID, "TeacherB");
        setAdmin(CHAT_ID, true);

        var teacherTester = tester(TEACHER_B_CHAT_ID);
        teacherTester.button(Buttons.NEW_STUDENT);
        teacherTester.text("Пётр");
        teacherTester.callback("level:B1");
        var petrId = teacherTester.rows("student").get(0).get("id").toString();
        var teacherBId = teacherId(TEACHER_B_CHAT_ID);

        // legacy-чат не имеет в истории сообщения меню с inline-клавиатурой (до #128 меню было
        // текстовым): снимаем текущее меню, чтобы модель истории совпадала с legacy-состоянием
        botTester.command("/new");
        assertThat(botTester.chatState()).isEqualTo("AWAITING_STUDENT_NAME");

        var legacyContext = "{\"actingTeacherId\":{\"t\":\"string\",\"v\":\"" + teacherBId
                + "\"},\"selectedStudentId\":{\"t\":\"string\",\"v\":\"" + petrId
                + "\"},\"selectedStudentName\":{\"t\":\"string\",\"v\":\"Пётр\"}}";
        jdbcTemplate.update("UPDATE chat SET state = 'STUDENT_OPTIONS', context = CAST(? AS jsonb) WHERE chat_id = ?",
                legacyContext, CHAT_ID);
        var versionBefore = jdbcTemplate.queryForObject("SELECT version FROM chat WHERE chat_id = ?", Long.class,
                CHAT_ID);

        new ResourceDatabasePopulator(new ClassPathResource(V11_SCRIPT)).execute(jdbcTemplate.getDataSource());

        assertThat(botTester.chatState()).isEqualTo("ACTIVE");
        assertThat(botTester.chatContextDecoded()).isEmpty();
        assertThat(jdbcTemplate.queryForObject("SELECT version FROM chat WHERE chat_id = ?", Long.class, CHAT_ID))
                .isEqualTo(versionBefore + 1);

        botTester.reset();
        botTester.callback("action:details");

        assertThat(botTester.chatState()).isEqualTo("ACTIVE");
        assertThat(botTester.lastMessage().text()).isEqualTo(BUTTON_NOT_ACTIVE).doesNotContain("Пётр");

        botTester.command("/start");

        assertThat(botTester.chatState()).isEqualTo("ACTIVE");
        assertThat(botTester.lastMessage().text()).doesNotContain("Пётр", "Идёт урок");
    }

    private void register(Long chatId, String name) {
        var tester = tester(chatId);
        tester.command("/register");
        tester.text(name);
    }

    private void setAdmin(Long chatId, boolean admin) {
        jdbcTemplate.update("UPDATE teacher SET admin = ? WHERE id = ?", admin, java.util.UUID.fromString(
                teacherId(chatId)));
    }

    private String teacherId(Long chatId) {
        return jdbcTemplate.queryForObject("""
                SELECT t.id FROM teacher t
                JOIN teacher_identifier i ON i.teacher_id = t.id
                WHERE i.identifier_type = 'TELEGRAM' AND i.identifier_value = ?
                """, String.class, chatId.toString());
    }
}
