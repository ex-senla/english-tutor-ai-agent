package com.hydroyura.eta.chatbot.view.admin;

import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.view.Callbacks;
import com.hydroyura.eta.chatbot.view.Messages;
import com.hydroyura.eta.exercise.api.exercise.ExerciseFeedbackOverview;
import com.hydroyura.eta.exercise.api.exercise.ExerciseId;
import com.hydroyura.eta.exercise.api.exercise.ExerciseType;
import com.hydroyura.eta.exercise.api.exercise.FeedbackAggregateView;
import com.hydroyura.eta.exercise.api.exercise.FeedbackBadView;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class AdminFeedbackViewTest {

    private static final Instant T1 = Instant.parse("2026-01-01T10:00:00Z");

    private static final Instant T2 = Instant.parse("2026-01-02T11:30:00Z");

    @Test
    void menuShouldHaveFeedbackButtonBeforeBackAndExposeSameKeyboard() {
        var menu = AdminView.menu();
        var keyboard = ((ActionResult.TextWithInlineKeyboard) menu).keyboard();

        assertThat(keyboard).isEqualTo(AdminView.menuKeyboard());
        var buttons = keyboard.stream().flatMap(List::stream).toList();
        assertThat(buttons).extracting(ActionResult.InlineButton::text)
                .containsExactly("👥 Учителя", "📨 Обращения", "📊 Качество упражнений", "🔙 В меню");
        assertThat(buttons).extracting(ActionResult.InlineButton::callbackData)
                .containsExactly("adm:teachers", "adm:threads", "adm:feedback", "adm:back:main");
        assertThat(buttons).allSatisfy(button -> assertThat(
                button.callbackData().getBytes(StandardCharsets.UTF_8).length).isLessThanOrEqualTo(64));
    }

    @Test
    void feedbackShouldRenderRecentBadAndAggregateInPortOrder() {
        var id1 = new ExerciseId(java.util.UUID.fromString("11111111-1111-1111-1111-111111111111"));
        var id2 = new ExerciseId(java.util.UUID.fromString("22222222-2222-2222-2222-222222222222"));
        var overview = new ExerciseFeedbackOverview(
                List.of(
                        new FeedbackBadView(id1, "Present Simple", ExerciseType.FILL_IN_THE_BLANK, T1),
                        new FeedbackBadView(id2, "Travel", ExerciseType.MULTIPLE_CHOICE, T2)),
                2L,
                List.of(
                        new FeedbackAggregateView("Present Simple", ExerciseType.FILL_IN_THE_BLANK, 3L, 1L),
                        new FeedbackAggregateView("Travel", ExerciseType.MULTIPLE_CHOICE, 0L, 1L)));

        var result = AdminView.feedback(overview, DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm")
                .withZone(ZoneOffset.UTC));

        var expected = String.join("\n",
                "📊 Качество упражнений:",
                "",
                "👎 Последние (2 из 2):",
                "• Present Simple — Fill in the blank — 01.01.2026 10:00 — 11111111-1111-1111-1111-111111111111",
                "• Travel — Multiple choice — 02.01.2026 11:30 — 22222222-2222-2222-2222-222222222222",
                "",
                "📊 Агрегат по темам и типам (GOOD / BAD / доля 👎):",
                "• Present Simple — Fill in the blank: 👍 3 / 👎 1 — 25 %",
                "• Travel — Multiple choice: 👍 0 / 👎 1 — 100 %");
        assertThat(text(result)).isEqualTo(expected);
        assertThat(text(result)).doesNotContain(Messages.ADMIN_FEEDBACK_TRUNCATED);
        assertThat(keyboard(result)).hasSize(1);
        assertThat(keyboard(result).getFirst()).singleElement()
                .satisfies(button -> {
                    assertThat(button.text()).isEqualTo("🔙 Назад");
                    assertThat(button.callbackData()).isEqualTo("adm:back:menu");
                    assertThat(button.callbackData().getBytes(StandardCharsets.UTF_8).length)
                            .isLessThanOrEqualTo(64);
                });
    }

    @Test
    void feedbackShouldUseDefaultFormatterForDates() {
        var id = ExerciseId.generate();
        var overview = new ExerciseFeedbackOverview(
                List.of(new FeedbackBadView(id, "Travel", ExerciseType.FILL_IN_THE_BLANK, T1)), 1L,
                List.of(new FeedbackAggregateView("Travel", ExerciseType.FILL_IN_THE_BLANK, 0L, 1L)));

        var result = AdminView.feedback(overview);

        assertThat(text(result)).contains("• Travel — Fill in the blank — "
                + AdminView.RATED_AT_FORMATTER.format(T1) + " — " + id.value());
    }

    @Test
    void feedbackShouldShowEmptyStateWhenNoRatings() {
        var result = AdminView.feedback(new ExerciseFeedbackOverview(List.of(), 0L, List.of()));

        assertThat(text(result)).isEqualTo(Messages.ADMIN_FEEDBACK_EMPTY);
        assertThat(keyboard(result)).isEqualTo(List.of(List.of(
                new ActionResult.InlineButton("🔙 Назад", Callbacks.ADMIN + ":" + Callbacks.BACK + ":"
                        + Callbacks.MENU))));
    }

    @Test
    void feedbackShouldShowNoBadMessageWithAggregateWhenOnlyGoodRatingsExist() {
        var overview = new ExerciseFeedbackOverview(List.of(), 0L,
                List.of(new FeedbackAggregateView("Present Simple", ExerciseType.FILL_IN_THE_BLANK, 2L, 0L)));

        var result = AdminView.feedback(overview, DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm")
                .withZone(ZoneOffset.UTC));

        assertThat(text(result)).contains("👎 Последние (0 из 0):")
                .contains(Messages.ADMIN_FEEDBACK_NO_BAD)
                .contains("• Present Simple — Fill in the blank: 👍 2 / 👎 0 — 0 %")
                .doesNotContain(Messages.ADMIN_FEEDBACK_TRUNCATED);
    }

    @Test
    void feedbackShouldTruncateLongTopicDisplayTo80Characters() {
        var longTopic = "A".repeat(100);
        var overview = new ExerciseFeedbackOverview(
                List.of(new FeedbackBadView(ExerciseId.generate(), longTopic, ExerciseType.FILL_IN_THE_BLANK, T1)),
                1L,
                List.of(new FeedbackAggregateView(longTopic, ExerciseType.FILL_IN_THE_BLANK, 0L, 1L)));

        var result = AdminView.feedback(overview, DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm")
                .withZone(ZoneOffset.UTC));

        assertThat(text(result)).contains("• " + "A".repeat(79) + "… — Fill in the blank")
                .doesNotContain("A".repeat(81));
    }

    @Test
    void feedbackShouldRenderExplicitTopicDisplaysOfCustomDraftAndUnknownTopics() {
        var overview = new ExerciseFeedbackOverview(
                List.of(
                        new FeedbackBadView(ExerciseId.generate(), "Tenses and Aspects › Present › Present Simple",
                                ExerciseType.FILL_IN_THE_BLANK, T1),
                        new FeedbackBadView(ExerciseId.generate(), "Travel", ExerciseType.FILL_IN_THE_BLANK, T2),
                        new FeedbackBadView(ExerciseId.generate(), "legacy-v1-topic", ExerciseType.MULTIPLE_CHOICE,
                                T2)),
                3L,
                List.of(new FeedbackAggregateView("Sentence Structure › Questions › Wh-questions",
                        ExerciseType.FILL_IN_THE_BLANK, 1L, 2L)));

        var result = AdminView.feedback(overview, DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm")
                .withZone(ZoneOffset.UTC));

        assertThat(text(result))
                .contains("Tenses and Aspects › Present › Present Simple")
                .contains("• Travel — Fill in the blank")
                .contains("legacy-v1-topic")
                .contains("Sentence Structure › Questions › Wh-questions");
    }

    @Test
    void feedbackShouldNotShowTruncationMarkerAtExactlyTenRecentAndTenAggregates() {
        var recent = new ArrayList<FeedbackBadView>();
        var aggregates = new ArrayList<FeedbackAggregateView>();
        for (var i = 0; i < 10; i++) {
            recent.add(new FeedbackBadView(ExerciseId.generate(), "Topic " + i, ExerciseType.FILL_IN_THE_BLANK, T1));
            aggregates.add(new FeedbackAggregateView("Topic " + i, ExerciseType.FILL_IN_THE_BLANK, 1L, 1L));
        }

        var result = AdminView.feedback(new ExerciseFeedbackOverview(recent, 10L, aggregates),
                DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm").withZone(ZoneOffset.UTC));

        assertThat(text(result)).contains("👎 Последние (10 из 10):")
                .doesNotContain(Messages.ADMIN_FEEDBACK_TRUNCATED);
    }

    @Test
    void feedbackShouldShowMarkerAndOnlyTenAggregatesWhenThereAreEleven() {
        var aggregates = new ArrayList<FeedbackAggregateView>();
        for (var i = 0; i < 11; i++) {
            aggregates.add(new FeedbackAggregateView("Topic " + i, ExerciseType.FILL_IN_THE_BLANK, 1L, 1L));
        }
        var overview = new ExerciseFeedbackOverview(
                List.of(new FeedbackBadView(ExerciseId.generate(), "Topic 0", ExerciseType.FILL_IN_THE_BLANK, T1)),
                1L, aggregates);

        var result = AdminView.feedback(overview, DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm")
                .withZone(ZoneOffset.UTC));

        assertThat(text(result)).contains(Messages.ADMIN_FEEDBACK_TRUNCATED)
                .contains("• Topic 9 —")
                .doesNotContain("• Topic 10 —");
        assertThat(aggregateLines(text(result))).hasSize(10);
    }

    @Test
    void largeOverviewShouldFitTelegramLimitAndCarryTruncationMarker() {
        var recent = new ArrayList<FeedbackBadView>();
        var aggregates = new ArrayList<FeedbackAggregateView>();
        for (var i = 0; i < 10; i++) {
            recent.add(new FeedbackBadView(ExerciseId.generate(), "R".repeat(80) + i,
                    ExerciseType.FILL_IN_THE_BLANK, T1));
        }
        for (var i = 0; i < 20; i++) {
            aggregates.add(new FeedbackAggregateView("A".repeat(80) + i, ExerciseType.MULTIPLE_CHOICE,
                    100L, 25L));
        }
        var overview = new ExerciseFeedbackOverview(recent, 15L, aggregates);

        var result = AdminView.feedback(overview, AdminView.RATED_AT_FORMATTER);

        assertThat(text(result).length()).isLessThanOrEqualTo(4096);
        assertThat(text(result)).contains("👎 Последние (10 из 15):")
                .contains(Messages.ADMIN_FEEDBACK_TRUNCATED);
        assertThat(text(result).lines().filter(line -> line.startsWith("• ")).count()).isEqualTo(20);
        assertThat(aggregateLines(text(result))).hasSize(10);
    }

    private static List<String> aggregateLines(String text) {
        return text.lines().filter(line -> line.contains(": 👍 ")).toList();
    }

    private static String text(ActionResult result) {
        return ((ActionResult.TextWithInlineKeyboard) result).text();
    }

    private static List<List<ActionResult.InlineButton>> keyboard(ActionResult result) {
        return ((ActionResult.TextWithInlineKeyboard) result).keyboard();
    }
}
