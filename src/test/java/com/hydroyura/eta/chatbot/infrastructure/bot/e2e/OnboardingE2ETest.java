package com.hydroyura.eta.chatbot.infrastructure.bot.e2e;

import com.hydroyura.eta.chatbot.view.Buttons;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

import static com.hydroyura.eta.chatbot.view.Messages.ONBOARDING_REVIEW;
import static com.hydroyura.eta.chatbot.view.Messages.USE_BUTTONS_BELOW;
import static org.assertj.core.api.Assertions.assertThat;

class OnboardingE2ETest extends BotE2eTestBase {

    private static final Long TEACHER_B_CHAT_ID = 888L;

    @Test
    void allFourEntryPointsExplainTheOptionalTopicWithoutListingFormats() {
        register("Иван");
        var registration = botTester.lastMessage().text();
        botTester.button(Buttons.ACCOUNT);
        botTester.callback("account:onboarding");
        var account = botTester.edits().getLast().text();
        botTester.command("/start");
        botTester.command("/help");
        var help = botTester.lastMessage().text();
        botTester.callback("videos:menu");
        botTester.callback("videos:back");
        var fromVideos = botTester.edits().getLast().text();
        assertThat(account).isEqualTo(help).isEqualTo(fromVideos);
        assertThat(registration).startsWith(help);
        assertThat(List.of(registration, account, help, fromVideos)).allSatisfy(text -> {
            assertThat(text).contains("Шаг темы зависит от формата: для Matching тема не нужна", "интерактивную ссылку",
                    "PDF для ученика и PDF с ответами")
                    .doesNotContain("Fill in the blank", "Multiple choice", "Open cloze", "Sentence transformation")
                    .hasSizeLessThanOrEqualTo(1200);
        });
        assertThat(botTester.count("exercise")).isZero();
    }

    @Test
    void shouldShowOnboardingReviewFromAccountWithoutChangingFlag() {
        register("Иван");

        botTester.button(Buttons.ACCOUNT);
        assertThat(botTester.chatState()).isEqualTo("ACCOUNT");

        var profileButtons = botTester.lastMessage().inlineButtons().stream()
                .flatMap(List::stream)
                .toList();
        assertThat(profileButtons)
                .anyMatch(button -> button.label().equals(Buttons.HELP)
                        && button.callbackData().equals("account:onboarding"));

        int accountId = botTester.lastMessageId();
        assertThat(botTester.rows("teacher").get(0).get("onboarding_completed")).isEqualTo(true);

        botTester.reset();
        botTester.callback("account:onboarding");

        assertThat(botTester.chatState()).isEqualTo("ACCOUNT");
        assertThat(botTester.messages()).isEmpty();
        assertReviewEditedWithVideosAndBackButton(accountId);
        assertThat(botTester.rows("teacher").get(0).get("onboarding_completed")).isEqualTo(true);

        botTester.reset();
        botTester.callback("account:profile");

        assertThat(botTester.chatState()).isEqualTo("ACCOUNT");
        assertThat(botTester.edits()).hasSize(1);
        assertThat(botTester.edits().get(0).text()).contains("Иван");
        assertThat(botTester.rows("teacher").get(0).get("onboarding_completed")).isEqualTo(true);
    }

    @Test
    void shouldShowReviewOnOwnAccountAfterViewingOtherTeacher() {
        register(CHAT_ID, "Admin");
        register(TEACHER_B_CHAT_ID, "TeacherB");
        setAdmin(CHAT_ID, true);

        botTester.command("/start");
        botTester.button(Buttons.ADMIN_PANEL);
        botTester.callback("adm:teachers");
        var teacherBId = teacherId(TEACHER_B_CHAT_ID);
        botTester.callback("adm:teacher:" + teacherBId);
        botTester.callback("adm:imp:" + teacherBId);

        assertThat(botTester.chatState()).isEqualTo("ADMIN_TEACHER_STUDENTS");
        assertThat(botTester.lastMessage().text()).isEqualTo(USE_BUTTONS_BELOW);
        var onboardingBefore = onboardingCompletedFor(teacherBId);

        botTester.command("/start");
        assertThat(botTester.chatState()).isEqualTo("ACTIVE");

        botTester.button(Buttons.ACCOUNT);
        assertThat(botTester.chatState()).isEqualTo("ACCOUNT");
        assertThat(botTester.lastMessage().text()).contains("Admin");

        int accountId = botTester.lastMessageId();

        botTester.reset();
        botTester.callback("account:onboarding");

        assertThat(botTester.chatState()).isEqualTo("ACCOUNT");
        assertThat(botTester.messages()).isEmpty();
        assertReviewEditedWithVideosAndBackButton(accountId);
        assertThat(onboardingCompletedFor(teacherBId)).isEqualTo(onboardingBefore);
        assertThat(onboardingCompletedFor(teacherId(CHAT_ID))).isEqualTo(true);
    }

    private void assertReviewEditedWithVideosAndBackButton(int accountId) {
        assertThat(botTester.edits()).hasSize(1);
        var edit = botTester.edits().get(0);
        assertThat(edit.messageId()).isEqualTo(accountId);
        assertThat(edit.text()).isEqualTo(ONBOARDING_REVIEW);
        assertThat(edit.buttons()).hasSize(2);
        assertThat(edit.buttons().get(0))
                .extracting(BotButton::label, BotButton::callbackData)
                .containsExactly(org.assertj.core.groups.Tuple.tuple(Buttons.LEARNING_VIDEOS, "videos:menu"));
        assertThat(edit.buttons().get(1))
                .extracting(BotButton::label, BotButton::callbackData)
                .containsExactly(org.assertj.core.groups.Tuple.tuple("🔙 Назад", "account:profile"));
    }

    private void register(String name) {
        botTester.command("/register");
        botTester.text(name);
    }

    private void register(Long chatId, String name) {
        var tester = tester(chatId);
        tester.command("/register");
        tester.text(name);
    }

    private void setAdmin(Long chatId, boolean admin) {
        jdbcTemplate.update("UPDATE teacher SET admin = ? WHERE id = ?", admin, UUID.fromString(teacherId(chatId)));
    }

    private String teacherId(Long chatId) {
        return jdbcTemplate.queryForObject("""
                SELECT t.id FROM teacher t
                JOIN teacher_identifier i ON i.teacher_id = t.id
                WHERE i.identifier_type = 'TELEGRAM' AND i.identifier_value = ?
                """, String.class, chatId.toString());
    }

    private Boolean onboardingCompletedFor(String teacherId) {
        return jdbcTemplate.queryForObject("SELECT onboarding_completed FROM teacher WHERE id = ?",
                Boolean.class, UUID.fromString(teacherId));
    }
}
