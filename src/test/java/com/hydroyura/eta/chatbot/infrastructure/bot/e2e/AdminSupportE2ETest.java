package com.hydroyura.eta.chatbot.infrastructure.bot.e2e;

import com.hydroyura.eta.chatbot.view.Buttons;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;

import static com.hydroyura.eta.chatbot.view.Messages.ADMIN_ACCESS_DENIED;
import static com.hydroyura.eta.chatbot.view.Messages.ADMIN_MENU;
import static com.hydroyura.eta.chatbot.view.Messages.CANCELLED;
import static com.hydroyura.eta.chatbot.view.Messages.LESSON_NOT_AVAILABLE;
import static com.hydroyura.eta.chatbot.view.Messages.NOTHING_TO_CANCEL;
import static com.hydroyura.eta.chatbot.view.Messages.SUPPORT_ANSWER_PREFIX;
import static com.hydroyura.eta.chatbot.view.Messages.SUPPORT_ENTER;
import static com.hydroyura.eta.chatbot.view.Messages.SUPPORT_SENT;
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

        var first = "Помогите, пожалуйста";
        var second = "Дополнение из кабинета";
        var answer = "Ответим в ближайшее время";
        var next = "Новое обращение";
        var teacherTester = tester(TEACHER_B_CHAT_ID);
        teacherTester.command("/support");
        assertThat(teacherTester.chatState()).isEqualTo("SUPPORT");
        assertThat(teacherTester.lastMessage().text()).startsWith(SUPPORT_ENTER);

        teacherTester.text(first);
        assertThat(teacherTester.lastMessage().text()).startsWith(SUPPORT_SENT);
        assertThat(botTester.count("support_thread")).isEqualTo(1);
        assertThat(botTester.count("support_message")).isEqualTo(1);
        var threadId = (UUID) botTester.rows("support_thread").getFirst().get("id");
        teacherTester.command("/cancel");
        assertThat(teacherTester.chatState()).isEqualTo("ACTIVE");
        var menu = teacherTester.lastMessage();
        assertThat(menu.text()).startsWith(CANCELLED).contains("Главное меню:");
        assertThat(callbacks(menu)).containsExactly("mainmenu:list", "mainmenu:new", "mainmenu:find",
                "mainmenu:account");
        assertThat(teacherTester.liveInlineMenuIds()).containsExactly(menu.messageId());

        teacherTester.command("/account");
        teacherTester.callback("account:support");
        assertThat(teacherTester.chatState()).isEqualTo("SUPPORT");
        assertThat(teacherTester.lastMessage().text()).startsWith(SUPPORT_ENTER).contains(first);
        teacherTester.text(second);
        assertThat(teacherTester.lastMessage().text()).startsWith(SUPPORT_SENT);
        assertThat(botTester.rows("support_thread")).singleElement().satisfies(row -> assertThat(row).containsEntry(
                "id", threadId).containsEntry("status", "OPEN"));
        assertThat(threadTexts(threadId)).containsExactlyInAnyOrder(first, second);

        openAdminThread(threadId);
        assertThat(botTester.lastMessage().text()).contains(first, second);
        botTester.text(answer);

        assertThat(botTester.count("support_message")).isEqualTo(3);
        assertThat(teacherTester.chatState()).isEqualTo("SUPPORT");
        assertThat(botTester.lastMessage().chatId()).isEqualTo(CHAT_ID);
        assertThat(botTester.lastMessage().text()).contains("Диалог: TeacherB", "Админ: " + answer);
        assertThat(outgoingCallsRecorder.messages())
                .filteredOn(message -> message.text().startsWith(SUPPORT_ANSWER_PREFIX)).singleElement()
                .satisfies(message -> {
                    assertThat(message.chatId()).isEqualTo(TEACHER_B_CHAT_ID);
                    assertThat(message.text()).isEqualTo(SUPPORT_ANSWER_PREFIX + answer);
                });

        botTester.callback("adm:closethread:" + threadId);
        assertThat(botTester.chatState()).isEqualTo("ADMIN_THREADS");
        assertThat(callbacks(botTester.lastMessage())).doesNotContain("adm:thread:" + threadId);
        assertThat(botTester.rows("support_thread")).singleElement().satisfies(row -> assertThat(row).containsEntry(
                "id", threadId).containsEntry("status", "CLOSED"));
        teacherTester.command("/cancel");
        teacherTester.command("/support");
        assertThat(teacherTester.lastMessage().text()).contains("История пуста.").doesNotContain(first, second, answer);
        var newId = jdbcTemplate.queryForObject("SELECT id FROM support_thread WHERE status = 'OPEN'", UUID.class);
        assertThat(newId).isNotEqualTo(threadId);
        teacherTester.text(next);
        assertThat(teacherTester.lastMessage().text()).startsWith(SUPPORT_SENT).contains(next)
                .doesNotContain(first, second, answer);
        assertThat(threadTexts(newId)).containsExactly(next);
        assertThat(threadTexts(threadId)).containsExactlyInAnyOrder(first, second, answer);
    }

    @Test
    void shouldAcceptAndStoreExactly4096Characters() {
        register(TEACHER_B_CHAT_ID, "TeacherB");
        var teacher = tester(TEACHER_B_CHAT_ID);
        teacher.command("/support");
        var text = "BEGIN" + "x".repeat(4088) + "END";
        assertThat(text).hasSize(4096);

        teacher.text(text);

        assertThat(teacher.lastMessage().text()).startsWith(SUPPORT_SENT);
        var id = (UUID) botTester.rows("support_thread").getFirst().get("id");
        assertThat(threadTexts(id)).containsExactly(text);
    }

    @Test
    void shouldShowExactlyLastTwentyMessagesWhenTeacherReopensSupport() {
        register(TEACHER_B_CHAT_ID, "TeacherB");
        var teacher = tester(TEACHER_B_CHAT_ID);
        teacher.command("/support");
        var id = (UUID) botTester.rows("support_thread").getFirst().get("id");
        IntStream.rangeClosed(1, 20).forEach(n -> seedHistoryMessage(id, n));

        var fullHistory = reopenTeacherSupport(teacher, id);
        assertThat(fullHistory).doesNotContain("Показаны последние");
        assertThat(historyMarkers(fullHistory)).containsExactlyElementsOf(markers(1, 20));

        seedHistoryMessage(id, 21);
        var truncated = reopenTeacherSupport(teacher, id);
        assertThat(truncated).contains("Показаны последние 20 сообщений");
        assertThat(historyMarkers(truncated)).containsExactlyElementsOf(markers(2, 21));
        assertThat(truncated).doesNotContain(marker(1));
        assertThat(threadTexts(id)).containsExactlyInAnyOrderElementsOf(markers(1, 21));
    }

    private String reopenTeacherSupport(BotTester teacher, UUID id) {
        teacher.command("/cancel");
        assertThat(teacher.chatState()).isEqualTo("ACTIVE");
        teacher.command("/support");
        assertThat(teacher.chatState()).isEqualTo("SUPPORT");
        assertThat(teacher.chatContextDecoded()).containsEntry("supportThreadId", id.toString());
        var screen = teacher.lastMessage();
        assertThat(screen.chatId()).isEqualTo(TEACHER_B_CHAT_ID);
        assertThat(screen.text()).startsWith(SUPPORT_ENTER);
        return screen.text();
    }

    private void openAdminThread(UUID id) {
        botTester.command("/admin");
        assertThat(botTester.chatState()).isEqualTo("ADMIN_MENU");
        botTester.callback("adm:threads");
        assertThat(botTester.chatState()).isEqualTo("ADMIN_THREADS");
        botTester.callback("adm:thread:" + id);
        assertThat(botTester.chatState()).isEqualTo("ADMIN_THREAD_VIEW");
    }

    private void seedHistoryMessage(UUID threadId, int number) {
        jdbcTemplate.update("""
                INSERT INTO support_message (id, thread_id, author, text, created_at)
                VALUES (?, ?, 'TEACHER', ?, TIMESTAMPTZ '2026-01-01 10:00:00+00' + ? * INTERVAL '1 second')
                """, UUID.randomUUID(), threadId, marker(number), number);
    }

    private List<String> threadTexts(UUID id) {
        return jdbcTemplate.queryForList("SELECT text FROM support_message WHERE thread_id = ?", String.class, id);
    }

    private static List<String> historyMarkers(String history) {
        return history.lines().filter(line -> line.startsWith("👨‍🏫 Вы: "))
                .map(line -> line.substring("👨‍🏫 Вы: ".length())).toList();
    }

    private static List<String> markers(int start, int end) {
        return IntStream.rangeClosed(start, end).mapToObj(AdminSupportE2ETest::marker).toList();
    }

    private static String marker(int number) {
        return "маркер-%02d".formatted(number);
    }

    private static List<String> callbacks(BotCall.SentMessage message) {
        return message.inlineButtons().stream().flatMap(List::stream).map(BotButton::callbackData).toList();
    }

    @Test
    void shouldShowTeacherStudentsReadOnlyAndKeepOwnTeacher() {
        register(CHAT_ID, "Admin");
        register(TEACHER_B_CHAT_ID, "TeacherB");
        setAdmin(CHAT_ID, true);
        var teacher = tester(TEACHER_B_CHAT_ID);
        teacher.command("/new");
        teacher.text("Ученик B");
        teacher.callback("level:A2");
        var teacherBId = UUID.fromString(teacherId(TEACHER_B_CHAT_ID));
        var teacherBBefore = jdbcTemplate.queryForMap("SELECT * FROM teacher WHERE id = ?", teacherBId);
        var teacherBLinks = botTester.rows("teacher_student");
        var teacherBStudent = botTester.rows("student").getFirst();

        botTester.command("/start");
        assertThat(botTester.lastMessage().keyboard()).isEqualTo(KeyboardKind.INLINE);
        assertThat(botTester.liveInlineMenuId()).isEqualTo(botTester.lastMessageId());

        botTester.button(Buttons.ADMIN_PANEL);
        assertThat(botTester.chatState()).isEqualTo("ADMIN_MENU");

        botTester.callback("adm:teachers");
        assertThat(botTester.chatState()).isEqualTo("ADMIN_TEACHERS");

        botTester.callback("adm:teacher:" + teacherBId);
        assertThat(botTester.chatState()).isEqualTo("ADMIN_TEACHER_STUDENTS");

        var teacherScreen = botTester.lastMessage();
        assertThat(teacherScreen.text()).contains("Учитель: TeacherB", "Ученик B");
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
        var adminId = UUID.fromString(teacherId(CHAT_ID));
        assertThat(teacherStudentRows).hasSize(2).containsAll(teacherBLinks);
        assertThat(botTester.rows("student")).contains(teacherBStudent).filteredOn(row -> "Пётр".equals(row.get(
                "name")))
                .singleElement().satisfies(row -> assertThat(teacherStudentRows)
                        .anySatisfy(link -> assertThat(link).containsEntry("student_id", row.get("id"))
                                .containsEntry("teacher_id", adminId)));

        botTester.command("/cancel");

        assertThat(botTester.lastMessage().text()).isEqualTo(NOTHING_TO_CANCEL);
        assertThat(botTester.chatState()).isEqualTo("ACTIVE");
        botTester.command("/start");
        assertThat(botTester.chatState()).isEqualTo("ACTIVE");
        assertThat(botTester.lastMessage().text()).contains("Главное меню:").doesNotContain("TeacherB");
        botTester.command("/admin");
        assertThat(botTester.chatState()).isEqualTo("ADMIN_MENU");
        assertThat(botTester.lastMessage().text()).isEqualTo(ADMIN_MENU);
        var teacherBAfter = jdbcTemplate.queryForMap("SELECT * FROM teacher WHERE id = ?", teacherBId);
        assertThat(teacherBAfter).isEqualTo(teacherBBefore);
        assertThat(botTester.count("audit_log")).isEqualTo(auditBefore);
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
