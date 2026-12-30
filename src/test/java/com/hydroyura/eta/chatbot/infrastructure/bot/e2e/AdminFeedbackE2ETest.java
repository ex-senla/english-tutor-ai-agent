package com.hydroyura.eta.chatbot.infrastructure.bot.e2e;

import com.hydroyura.eta.chatbot.view.Messages;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

import static com.hydroyura.eta.chatbot.view.Messages.ADMIN_ACCESS_DENIED;
import static com.hydroyura.eta.chatbot.view.Messages.ADMIN_FEEDBACK_EMPTY;
import static com.hydroyura.eta.chatbot.view.Messages.ADMIN_MENU;
import static com.hydroyura.eta.chatbot.view.Messages.CANCELLED;
import static org.assertj.core.api.Assertions.assertThat;

class AdminFeedbackE2ETest extends BotE2eTestBase {

    @Test
    void adminShouldOpenFeedbackSectionWithRecentBadAndAggregateAndKeepDataReadOnly() {
        registerAdmin();
        var oldestId = seedFeedback("FILL_IN_THE_BLANK", "present-simple", "catalog", "BAD",
                "2026-01-01T10:00:00Z");
        var newestId = seedFeedback("MULTIPLE_CHOICE", "Travel", "custom", "BAD", "2026-01-01T12:00:00Z");
        var middleId = seedFeedback("FILL_IN_THE_BLANK", "present-continuous", "catalog", "BAD",
                "2026-01-01T11:00:00Z");
        seedFeedback("FILL_IN_THE_BLANK", "present-simple", "catalog", "GOOD", "2026-01-01T09:00:00Z");
        var auditBefore = botTester.count("audit_log");
        var feedbackBefore = botTester.count("exercise_feedback");
        var exerciseBefore = botTester.count("exercise");

        botTester.command("/admin");
        assertThat(botTester.chatState()).isEqualTo("ADMIN_MENU");
        var menuButtons = botTester.lastMessage().inlineButtons().stream().flatMap(List::stream).toList();
        assertThat(menuButtons).extracting(BotButton::label).contains("📊 Качество упражнений");
        assertThat(menuButtons).extracting(BotButton::callbackData).contains("adm:feedback");

        botTester.reset();
        botTester.callback("adm:feedback");

        assertThat(botTester.chatState()).isEqualTo("ADMIN_FEEDBACK");
        var showcase = botTester.lastMessage();
        assertThat(showcase.keyboard()).isEqualTo(KeyboardKind.INLINE);
        var text = showcase.text();
        assertThat(text)
                .contains("📊 Качество упражнений")
                .contains("👎 Последние (3 из 3):")
                .contains("Tenses and Aspects › Present › Present Simple")
                .contains("Tenses and Aspects › Present › Present Continuous")
                .contains("Travel")
                .contains(newestId.toString())
                .contains(middleId.toString())
                .contains(oldestId.toString())
                .contains("Tenses and Aspects › Present › Present Simple — Fill in the blank: 👍 1 / 👎 1 — 50 %")
                .contains("Travel — Multiple choice: 👍 0 / 👎 1 — 100 %")
                .contains("Tenses and Aspects › Present › Present Continuous — Fill in the blank: 👍 0 / 👎 1 — 100 %")
                .doesNotContain("Admin")
                .doesNotContain(Messages.ADMIN_FEEDBACK_TRUNCATED);
        assertThat(text.indexOf(newestId.toString())).isLessThan(text.indexOf(middleId.toString()));
        assertThat(text.indexOf(middleId.toString())).isLessThan(text.indexOf(oldestId.toString()));
        assertThat(text.indexOf("Tenses and Aspects › Present › Present Continuous — Fill in the blank: 👍"))
                .isLessThan(text.indexOf("Travel — Multiple choice: 👍"));
        assertThat(text.indexOf("Travel — Multiple choice: 👍"))
                .isLessThan(text.indexOf("Tenses and Aspects › Present › Present Simple — Fill in the blank: 👍"));
        assertThat(showcase.inlineButtons().stream().flatMap(List::stream).map(BotButton::callbackData).toList())
                .containsExactly("adm:back:menu");
        assertThat(botTester.liveInlineMenuIds()).hasSize(1);
        assertThat(botTester.count("audit_log")).isEqualTo(auditBefore);
        assertThat(botTester.count("exercise_feedback")).isEqualTo(feedbackBefore);
        assertThat(botTester.count("exercise")).isEqualTo(exerciseBefore);
    }

    @Test
    void emptyFeedbackSectionShouldShowExplicitEmptyState() {
        registerAdmin();
        botTester.command("/admin");
        botTester.reset();

        botTester.callback("adm:feedback");

        assertThat(botTester.chatState()).isEqualTo("ADMIN_FEEDBACK");
        assertThat(botTester.lastMessage().text()).isEqualTo(ADMIN_FEEDBACK_EMPTY);
        assertThat(botTester.lastMessage().keyboard()).isEqualTo(KeyboardKind.INLINE);
        assertThat(botTester.liveInlineMenuIds()).hasSize(1);
    }

    @Test
    void demotedAdminShouldBeDeniedAndStayOnAdminMenu() {
        registerAdmin();
        refreshAdminFlag(false);
        botTester.command("/admin");
        assertThat(botTester.chatState()).isEqualTo("ACTIVE");
        assertThat(botTester.lastMessage().text()).isEqualTo(ADMIN_ACCESS_DENIED);

        // роль снята после открытия меню админки: устаревшая кнопка раздела не открывает его
        refreshAdminFlag(true);
        botTester.command("/admin");
        assertThat(botTester.chatState()).isEqualTo("ADMIN_MENU");
        refreshAdminFlag(false);
        clearSession();
        botTester.reset();

        botTester.callback("adm:feedback");

        assertThat(botTester.chatState()).isEqualTo("ADMIN_MENU");
        assertThat(botTester.lastMessage().text()).isEqualTo(ADMIN_ACCESS_DENIED);
        assertThat(botTester.rows("exercise_feedback")).isEmpty();
        assertThat(botTester.messages()).noneMatch(message -> Messages.UNEXPECTED_ERROR.equals(message.text()));
    }

    @Test
    void backShouldEditSameMessageIntoAdminMenuAndKeepSingleInlineMenu() {
        registerAdmin();
        seedFeedback("FILL_IN_THE_BLANK", "present-simple", "catalog", "BAD", "2026-01-01T10:00:00Z");
        botTester.command("/admin");
        botTester.callback("adm:feedback");
        int showcaseId = botTester.lastMessageId();
        assertThat(botTester.liveInlineMenuId()).isEqualTo(showcaseId);
        var audit = botTester.rows("audit_log");
        var feedback = botTester.rows("exercise_feedback");

        botTester.reset();
        botTester.callback("adm:back:menu");

        assertThat(botTester.chatState()).isEqualTo("ADMIN_MENU");
        var edits = botTester.edits();
        assertThat(edits).isNotEmpty();
        var lastEdit = edits.getLast();
        assertThat(lastEdit.messageId()).isEqualTo(showcaseId);
        assertThat(lastEdit.text()).isEqualTo(ADMIN_MENU);
        assertThat(lastEdit.buttons().stream().flatMap(List::stream).map(BotButton::label).toList())
                .containsExactly("👥 Учителя", "📨 Обращения", "📊 Качество упражнений", "🔙 В меню");
        assertThat(botTester.deletes()).isEmpty();
        assertThat(botTester.liveInlineMenuId()).isEqualTo(showcaseId);
        assertThat(botTester.liveInlineMenuIds()).containsExactly(showcaseId);
        assertThat(botTester.rows("audit_log")).isEqualTo(audit);
        assertThat(botTester.rows("exercise_feedback")).isEqualTo(feedback);
    }

    @Test
    void cancelShouldReturnToAdminMenuAndClearAdminSessionKeys() {
        registerAdmin();
        seedFeedback("FILL_IN_THE_BLANK", "present-simple", "catalog", "BAD", "2026-01-01T10:00:00Z");
        botTester.command("/admin");
        botTester.callback("adm:feedback");
        assertThat(botTester.chatState()).isEqualTo("ADMIN_FEEDBACK");
        jdbcTemplate.update("""
                UPDATE chat
                SET context = context || CAST(? AS jsonb)
                WHERE chat_id = ?
                """, """
                {"adminSelectedTeacherId":{"t":"string","v":"teacher-1"},
                 "adminSelectedTeacherName":{"t":"string","v":"Teacher"},
                 "supportThreadId":{"t":"string","v":"thread-1"}}
                """, CHAT_ID);
        clearSession();
        botTester.reset();
        var audit = botTester.rows("audit_log");
        var feedback = botTester.rows("exercise_feedback");

        botTester.command("/cancel");

        assertThat(botTester.chatState()).isEqualTo("ADMIN_MENU");
        assertThat(botTester.lastMessage().text()).startsWith(CANCELLED).contains(ADMIN_MENU);
        assertThat(botTester.lastMessage().inlineButtons().stream().flatMap(List::stream).map(BotButton::label)
                .toList()).containsExactly("👥 Учителя", "📨 Обращения", "📊 Качество упражнений", "🔙 В меню");
        assertThat(botTester.chatContextDecoded())
                .doesNotContainKeys("adminSelectedTeacherId", "adminSelectedTeacherName", "supportThreadId")
                .containsKey("activeInlineMenuId");
        assertThat(botTester.liveInlineMenuIds()).hasSize(1);
        assertThat(botTester.rows("audit_log")).isEqualTo(audit);
        assertThat(botTester.rows("exercise_feedback")).isEqualTo(feedback);
    }

    private void registerAdmin() {
        botTester.command("/register");
        botTester.text("Admin");
        refreshAdminFlag(true);
        botTester.reset();
    }

    private void refreshAdminFlag(boolean admin) {
        jdbcTemplate.update("UPDATE teacher SET admin = ? WHERE id = ?", admin, teacherId());
    }

    private UUID teacherId() {
        return jdbcTemplate.queryForObject("""
                SELECT t.id FROM teacher t
                JOIN teacher_identifier i ON i.teacher_id = t.id
                WHERE i.identifier_type = 'TELEGRAM' AND i.identifier_value = ?
                """, UUID.class, CHAT_ID.toString());
    }

    private UUID seedFeedback(String exerciseType, String topic, String topicKind, String rating,
            String ratedAt) {
        var exerciseId = UUID.randomUUID();
        jdbcTemplate.update("""
                INSERT INTO exercise (id, exercise_type, topic, topic_kind, status, content,
                        expected_answers, items, version)
                VALUES (?, ?, ?, ?, 'GENERATED', 'content', '["answer"]'::jsonb, '[]'::jsonb, 0)
                """, exerciseId, exerciseType, topic, topicKind);
        jdbcTemplate.update("""
                INSERT INTO exercise_feedback (exercise_id, teacher_id, rating, rated_at)
                VALUES (?, ?, ?, ?::timestamptz)
                """, exerciseId, teacherId(), rating, ratedAt);
        return exerciseId;
    }
}
