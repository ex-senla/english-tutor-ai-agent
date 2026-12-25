package com.hydroyura.eta.chatbot.infrastructure.bot.e2e;

import com.hydroyura.eta.chatbot.domain.chat.ProgressPeriod;
import com.hydroyura.eta.chatbot.view.Buttons;
import com.hydroyura.eta.chatbot.view.Callbacks;
import com.hydroyura.eta.chatbot.view.Messages;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verifyNoInteractions;

/**
 * Bot-E2E сценарии экрана прогресса ученика (issue #104, spec e2e-bot-testing / test-plan §3.13).
 */
class StudentProgressE2ETest extends BotE2eTestBase {

    private static final String АННА = "Анна";

    private static final String ПУСТАЯ = "Пустая";

    private static final String УЧИТЕЛЬ = "Иван";

    private static final ZoneId ZONE = ZoneId.systemDefault();

    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("dd.MM.yyyy");

    @Test
    void fullProgressFlowShouldWorkWithPresetsPaginationLessonPdfAndBack() {
        register();
        addStudent(АННА, "B1");
        var seeded = seedProgressData(АННА);

        openStudentDetails(АННА);
        var detailsMessageId = botTester.liveInlineMenuId();
        botTester.reset();

        botTester.callback(Callbacks.PROGRESS);

        assertThat(botTester.chatState()).isEqualTo("STUDENT_PROGRESS");
        assertThat(botTester.deletes()).isEmpty();
        assertThat(botTester.liveInlineMenuIds()).containsExactly(detailsMessageId);
        var progressEdit = lastEdit();
        assertThat(progressEdit.messageId()).isEqualTo(detailsMessageId);
        assertThat(progressEdit.text())
                .contains("📈 Прогресс:").contains("🧑‍🎓 Ученик: " + АННА)
                .contains("Уровень: B1")
                .contains("30 дней")
                .contains(expectedRange(29))
                .contains("Добавлено за период:")
                .contains("Выучено за период:")
                .contains("Было → стало")
                .contains("мин")
                .contains("слов");
        assertExactlyOneMarkedPreset(progressEdit.buttons(), Buttons.PROGRESS_PERIOD_30_DAYS);
        assertThat(callbacks(progressEdit.buttons()))
                .contains("prperiod:7d", "prperiod:30d", "prperiod:all",
                        "prlesson:" + seeded.latestLessonId(), "prpdf", "prback", "prpg:next")
                .doesNotContain("prpg:prev");
        assertThat(botTester.chatContextDecoded())
                .containsEntry("progressPeriod", ProgressPeriod.THIRTY_DAYS)
                .containsEntry("progressPage", 0);

        botTester.reset();
        botTester.callback("prpg:next");
        assertThat(botTester.chatState()).isEqualTo("STUDENT_PROGRESS");
        assertThat(botTester.chatContextDecoded()).containsEntry("progressPage", 1);
        assertThat(lastEdit().text()).contains("Страница 2/2");
        assertThat(callbacks(lastEdit().buttons())).contains("prpg:prev").doesNotContain("prpg:next");

        botTester.reset();
        botTester.callback("prpg:prev");
        assertThat(lastEdit().text()).contains("Страница 1/2");

        botTester.callback("prpg:next");
        botTester.reset();
        botTester.callback("prperiod:7d");
        assertThat(botTester.chatState()).isEqualTo("STUDENT_PROGRESS");
        assertThat(botTester.chatContextDecoded())
                .containsEntry("progressPeriod", ProgressPeriod.SEVEN_DAYS)
                .containsEntry("progressPage", 0);
        assertThat(lastEdit().text()).contains("7 дней").contains(expectedRange(6)).doesNotContain("Страница");
        assertExactlyOneMarkedPreset(lastEdit().buttons(), Buttons.PROGRESS_PERIOD_7_DAYS);

        botTester.reset();
        botTester.callback("prperiod:all");
        assertThat(lastEdit().text()).contains("Всё время").contains("за всё время");
        assertExactlyOneMarkedPreset(lastEdit().buttons(), Buttons.PROGRESS_PERIOD_ALL_TIME);

        botTester.callback("prperiod:30d");
        botTester.reset();
        botTester.callback("prlesson:" + seeded.latestLessonId());
        assertThat(botTester.chatState()).isEqualTo("STUDENT_PROGRESS_LESSON");
        assertThat(botTester.deletes()).isEmpty();
        var lessonEdit = lastEdit();
        assertThat(lessonEdit.messageId()).isEqualTo(detailsMessageId);
        assertThat(lessonEdit.text())
                .contains("45 мин")
                .contains("zebra: зебра (существительное)")
                .contains("apple: яблоко, фрукт (существительное)");
        assertThat(lessonEdit.text().indexOf("zebra")).isLessThan(lessonEdit.text().indexOf("apple"));
        assertThat(labels(lessonEdit.buttons())).containsExactly(Buttons.BACK_TO_STUDENT);
        assertThat(callbacks(lessonEdit.buttons())).containsExactly("prback");

        botTester.reset();
        botTester.callback("prback");
        assertThat(botTester.chatState()).isEqualTo("STUDENT_PROGRESS");
        assertThat(lastEdit().text()).contains("30 дней").contains("Страница 1/2");
        assertThat(botTester.chatContextDecoded())
                .containsEntry("progressPeriod", ProgressPeriod.THIRTY_DAYS)
                .containsEntry("progressPage", 0);
        assertThat(botTester.deletes()).isEmpty();

        botTester.callback("prperiod:7d");
        botTester.reset();
        botTester.callback("prpdf");
        assertThat(botTester.documents()).hasSize(1);
        var document = botTester.documents().get(0);
        assertThat(document.fileName()).startsWith("progress_").contains("анна").contains("7d").endsWith(".pdf");
        assertThat(document.caption()).isEqualTo("📈 Прогресс: " + АННА);
        assertThat(document.content()).isNotEmpty();
        assertThat(new String(document.content(), 0, 4, StandardCharsets.ISO_8859_1)).isEqualTo("%PDF");
        assertThat(botTester.chatState()).isEqualTo("STUDENT_PROGRESS");
        assertThat(botTester.liveInlineMenuId()).isEqualTo(detailsMessageId);
        assertThat(botTester.deletes()).isEmpty();
        assertThat(botTester.messages()).isEmpty();

        botTester.reset();
        botTester.callback("prpdf");
        botTester.callback("prback");
        assertThat(botTester.chatState()).isEqualTo("STUDENT_DETAILS");
        assertThat(lastEdit().messageId()).isEqualTo(detailsMessageId);
        assertThat(labels(lastEdit().buttons())).contains(Buttons.PROGRESS);
        assertThat(botTester.chatContextDecoded())
                .doesNotContainKeys("progressPeriod", "progressPage")
                .containsEntry("selectedStudentName", АННА);

        assertThat(botTester.liveInlineMenuIds()).hasSize(1);
        assertThat(botTester.replyKeyboardVisible()).isFalse();
        verifyNoInteractions(wordTranslator, exerciseLlmClient, customTopicValidator);
    }

    @Test
    void cancelFromProgressAndLessonDetailsShouldReturnToStudentDetails() {
        register();
        addStudent(АННА, "B1");
        var seeded = seedProgressData(АННА);

        openStudentDetails(АННА);
        botTester.callback(Callbacks.PROGRESS);
        assertThat(botTester.chatState()).isEqualTo("STUDENT_PROGRESS");
        botTester.command("/cancel");

        assertThat(botTester.chatState()).isEqualTo("STUDENT_DETAILS");
        assertThat(labelText()).contains(Messages.CANCELLED).contains("🧑‍🎓 Ученик: " + АННА);
        assertThat(botTester.chatContextDecoded())
                .doesNotContainKeys("progressPeriod", "progressPage")
                .containsEntry("selectedStudentName", АННА);

        botTester.reset();
        botTester.callback(Callbacks.PROGRESS);
        botTester.callback("prlesson:" + seeded.latestLessonId());
        assertThat(botTester.chatState()).isEqualTo("STUDENT_PROGRESS_LESSON");
        botTester.command("/cancel");

        assertThat(botTester.chatState()).isEqualTo("STUDENT_DETAILS");
        assertThat(labelText()).contains(Messages.CANCELLED).contains("🧑‍🎓 Ученик: " + АННА);
        assertThat(botTester.chatContextDecoded()).doesNotContainKeys("progressPeriod", "progressPage");
    }

    @Test
    void emptyStudentShouldOpenProgressAndGeneratePdf() {
        register();
        addStudent(ПУСТАЯ, "A1");

        openStudentDetails(ПУСТАЯ);
        botTester.callback(Callbacks.PROGRESS);

        assertThat(botTester.chatState()).isEqualTo("STUDENT_PROGRESS");
        var edit = lastEdit();
        assertThat(edit.text()).contains("Выучено за период: 0").contains("За период уроков нет");
        assertThat(callbacks(edit.buttons()))
                .doesNotContain("prpg:prev", "prpg:next")
                .noneMatch(data -> data.startsWith("prlesson:"))
                .contains("prperiod:7d", "prperiod:30d", "prperiod:all", "prpdf", "prback");

        botTester.reset();
        botTester.callback("prpdf");
        assertThat(botTester.documents()).hasSize(1);
        assertThat(botTester.documents().get(0).fileName())
                .startsWith("progress_").contains("пустая").contains("30d").endsWith(".pdf");
        assertThat(botTester.chatState()).isEqualTo("STUDENT_PROGRESS");
    }

    @Test
    void staleProgressButtonsFromOtherStateShouldGetContextualAnswer() {
        register();
        addStudent(АННА, "B1");
        var seeded = seedProgressData(АННА);
        openStudentDetails(АННА);
        botTester.callback(Callbacks.PROGRESS);
        botTester.callback("prback");
        var contextBefore = botTester.chatContext();
        var stateBefore = botTester.chatState();

        botTester.reset();
        for (var callback : List.of("prperiod:7d", "prpg:next", "prpdf", "prlesson:" + seeded.latestLessonId())) {
            botTester.callback(callback);
            assertThat(botTester.chatState()).isEqualTo(stateBefore);
            assertThat(textOfLastReply()).isEqualTo(Messages.BUTTON_NOT_ACTIVE);
            assertThat(botTester.chatContext()).isEqualTo(contextBefore);
            assertThat(botTester.deletes()).isEmpty();
            assertThat(textOfLastReply()).isNotEqualTo(Messages.UNEXPECTED_ERROR);
        }
    }

    @Test
    void unavailableAndMalformedLessonShouldReportNotFoundWithoutStateChange() {
        register();
        addStudent(АННА, "B1");
        seedProgressData(АННА);
        var activeLessonId = jdbcTemplate.queryForObject(
                "SELECT id FROM lesson WHERE status = 'ACTIVE'", UUID.class);
        openStudentDetails(АННА);
        botTester.callback(Callbacks.PROGRESS);
        var contextBefore = botTester.chatContext();

        for (var callback : List.of("prlesson:" + activeLessonId, "prlesson:" + UUID.randomUUID(),
                "prlesson:not-a-uuid")) {
            botTester.callback(callback);
            assertThat(botTester.chatState()).isEqualTo("STUDENT_PROGRESS");
            assertThat(textOfLastReply()).isEqualTo(Messages.PROGRESS_LESSON_NOT_FOUND);
            assertThat(botTester.chatContext()).isEqualTo(contextBefore);
            assertThat(botTester.liveInlineMenuIds()).hasSize(1);
        }
    }

    @Test
    void deletedStudentShouldNotExposeProgressOrPdf() {
        register();
        addStudent(АННА, "B1");
        seedProgressData(АННА);
        var studentId = UUID.fromString(jdbcTemplate.queryForObject(
                "SELECT id FROM student WHERE name = ?", UUID.class, АННА).toString());
        openStudentDetails(АННА);

        botTester.reset();
        jdbcTemplate.update("UPDATE student SET deleted = true WHERE id = ?", studentId);
        botTester.callback(Callbacks.PROGRESS);
        assertThat(botTester.chatState()).isEqualTo("STUDENT_DETAILS");
        assertThat(textOfLastReply()).isEqualTo(Messages.UNEXPECTED_ERROR);
        assertThat(botTester.edits()).isEmpty();

        jdbcTemplate.update("UPDATE student SET deleted = false WHERE id = ?", studentId);
        botTester.reset();
        botTester.callback(Callbacks.PROGRESS);
        assertThat(botTester.chatState()).isEqualTo("STUDENT_PROGRESS");
        jdbcTemplate.update("UPDATE student SET deleted = true WHERE id = ?", studentId);
        botTester.reset();
        botTester.callback("prpdf");
        assertThat(botTester.chatState()).isEqualTo("STUDENT_PROGRESS");
        assertThat(botTester.documents()).isEmpty();
        assertThat(textOfLastReply()).isEqualTo(Messages.UNEXPECTED_ERROR);
    }

    @Test
    void progressAndPdfShouldBeAvailableForBothFreeAndPremiumTeachers() {
        register();
        addStudent(АННА, "B1");
        seedProgressData(АННА);
        openStudentDetails(АННА);
        botTester.callback(Callbacks.PROGRESS);
        botTester.callback("prpdf");
        assertThat(botTester.documents()).hasSize(1);
        assertThat(botTester.chatState()).isEqualTo("STUDENT_PROGRESS");

        jdbcTemplate.update("UPDATE teacher SET subscription_plan = 'PREMIUM'");
        botTester.reset();
        botTester.callback("prpdf");
        assertThat(botTester.documents()).hasSize(1);
        assertThat(botTester.chatState()).isEqualTo("STUDENT_PROGRESS");
        verifyNoInteractions(wordTranslator, exerciseLlmClient, customTopicValidator);
    }

    private void register() {
        botTester.command("/register");
        botTester.text(УЧИТЕЛЬ);
    }

    private void addStudent(String name, String levelCode) {
        botTester.button(Buttons.NEW_STUDENT);
        botTester.text(name);
        botTester.callback("level:" + levelCode);
    }

    private void openStudentDetails(String name) {
        var studentId = jdbcTemplate.queryForObject("SELECT id FROM student WHERE name = ?", UUID.class, name);
        botTester.command("/list");
        botTester.callback("student:" + studentId);
        botTester.callback("action:details");
        assertThat(botTester.chatState()).isEqualTo("STUDENT_DETAILS");
    }

    private static String expectedRange(int daysBack) {
        var today = LocalDate.now(ZONE);
        var from = today.minusDays(daysBack).format(DATE_FORMAT);
        var to = today.format(DATE_FORMAT);
        return from + "–" + to;
    }

    private static void assertExactlyOneMarkedPreset(List<List<BotButton>> buttons, String expectedLabel) {
        var presetButtons = buttons.get(0);
        assertThat(presetButtons).hasSize(3);
        assertThat(presetButtons).filteredOn(button -> button.label().startsWith(Buttons.SELECTED_MARK))
                .singleElement()
                .satisfies(button -> assertThat(button.label())
                        .isEqualTo(Buttons.SELECTED_MARK + expectedLabel));
    }

    private BotCall.EditedMessage lastEdit() {
        var edits = botTester.edits();
        assertThat(edits).isNotEmpty();
        return edits.get(edits.size() - 1);
    }

    private String labelText() {
        var messages = botTester.messages();
        var edits = botTester.edits();
        if (!messages.isEmpty()) {
            return messages.get(messages.size() - 1).text();
        }
        return edits.get(edits.size() - 1).text();
    }

    private String textOfLastReply() {
        var calls = botTester.calls();
        for (int i = calls.size() - 1; i >= 0; i--) {
            var call = calls.get(i);
            if (call instanceof BotCall.SentMessage sent) {
                return sent.text();
            }
            if (call instanceof BotCall.EditedMessage edit) {
                return edit.text();
            }
        }
        return null;
    }

    private static List<String> labels(List<List<BotButton>> buttons) {
        return buttons.stream().flatMap(List::stream).map(BotButton::label).toList();
    }

    private static List<String> callbacks(List<List<BotButton>> buttons) {
        return buttons.stream().flatMap(List::stream).map(BotButton::callbackData).toList();
    }

    private SeededData seedProgressData(String name) {
        var studentId = jdbcTemplate.queryForObject("SELECT id FROM student WHERE name = ?", UUID.class, name);
        var dictionaryId = jdbcTemplate.queryForObject(
                "SELECT dictionary_id FROM student WHERE id = ?", UUID.class, studentId);
        var now = Instant.now();

        var zebra = seedWord(dictionaryId, "zebra", 3, 0, now.minusSeconds(2L * 24 * 3600));
        seedTranslation(zebra, "зебра", 0);
        seedEvent(zebra, "NEW", now.minusSeconds(2L * 24 * 3600));
        seedEvent(zebra, "LEARNED", now.minusSeconds(24 * 3600));
        seedEvent(zebra, "NEW", now.minusSeconds(2 * 3600));

        var apple = seedWord(dictionaryId, "apple", 3, 3, now.minusSeconds(3L * 24 * 3600));
        seedTranslation(apple, "яблоко", 0);
        seedTranslation(apple, "фрукт", 1);
        seedEvent(apple, "NEW", now.minusSeconds(3L * 24 * 3600));
        seedEvent(apple, "LEARNED", now.minusSeconds(5 * 3600));

        var book = seedWord(dictionaryId, "book", 3, 3, now.minusSeconds(15L * 24 * 3600));
        seedTranslation(book, "книга", 0);
        seedEvent(book, "NEW", now.minusSeconds(15L * 24 * 3600));
        seedEvent(book, "LEARNED", now.minusSeconds(10L * 24 * 3600));

        for (int i = 0; i < 3; i++) {
            var extra = seedWord(dictionaryId, "extra" + i, 3, 0, now.minusSeconds(24 * 3600));
            seedTranslation(extra, "доп" + i, 0);
            seedEvent(extra, "NEW", now.minusSeconds(24 * 3600));
        }

        var latestLessonId = UUID.randomUUID();
        seedLesson(latestLessonId, studentId, "ENDED", now.minusSeconds(2 * 3600), now.minusSeconds(2 * 3600 - 45
                * 60));
        seedLessonWord(latestLessonId, zebra, 0);
        seedLessonWord(latestLessonId, apple, 1);
        seedLessonWord(latestLessonId, UUID.randomUUID(), 2);

        seedLesson(UUID.randomUUID(), studentId, "ENDED", now.minusSeconds(26 * 3600),
                now.minusSeconds(26 * 3600 - 45 * 60));
        seedLesson(UUID.randomUUID(), studentId, "ENDED", now.minusSeconds(50 * 3600),
                now.minusSeconds(50 * 3600 - 45 * 60));
        for (int i = 0; i < 6; i++) {
            var startedAt = now.minusSeconds((10L + i) * 24 * 3600);
            var lessonId = UUID.randomUUID();
            seedLesson(lessonId, studentId, "ENDED", startedAt, startedAt.plusSeconds(45 * 60));
            seedLessonWord(lessonId, apple, 0);
        }
        var activeLessonId = UUID.randomUUID();
        seedLesson(activeLessonId, studentId, "ACTIVE", now.minusSeconds(60), null);

        return new SeededData(latestLessonId, activeLessonId);
    }

    private UUID seedWord(UUID dictionaryId, String value, int target, int current, Instant createdAt) {
        var id = UUID.randomUUID();
        jdbcTemplate.update("""
                INSERT INTO word_info (id, dictionary_id, word_value, part_of_speech, target_repetitions,
                        current_repetitions, reset_count, created_at, next_review_at)
                VALUES (?, ?, ?, 'NOUN', ?, ?, 0, ?, (CURRENT_TIMESTAMP AT TIME ZONE 'UTC')::date)
                """, id, dictionaryId, value, target, current, timestamptz(createdAt));
        return id;
    }

    private void seedTranslation(UUID wordId, String translation, int position) {
        jdbcTemplate.update(
                "INSERT INTO word_info_translation (word_info_id, translation, position) VALUES (?, ?, ?)",
                wordId, translation, position);
    }

    private void seedEvent(UUID wordId, String status, Instant occurredAt) {
        jdbcTemplate.update(
                "INSERT INTO word_info_status_event (word_info_id, status, occurred_at) VALUES (?, ?, ?)",
                wordId, status, timestamptz(occurredAt));
    }

    private void seedLesson(UUID lessonId, UUID studentId, String status, Instant startedAt, Instant endedAt) {
        jdbcTemplate.update("""
                INSERT INTO lesson (id, student_id, name, status, started_at, ended_at, version)
                VALUES (?, ?, 'Lesson', ?, ?, ?, 0)
                """, lessonId, studentId, status, timestamptz(startedAt),
                endedAt == null ? null : timestamptz(endedAt));
    }

    private void seedLessonWord(UUID lessonId, UUID wordId, int position) {
        jdbcTemplate.update(
                "INSERT INTO lesson_word_info (lesson_id, word_info_id, position) VALUES (?, ?, ?)",
                lessonId, wordId, position);
    }

    private static OffsetDateTime timestamptz(Instant instant) {
        return OffsetDateTime.ofInstant(instant, ZoneOffset.UTC);
    }

    private record SeededData(UUID latestLessonId, UUID activeLessonId) {
    }
}
