package com.hydroyura.eta.chatbot.view.admin;

import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.view.Messages;
import com.hydroyura.eta.support.api.support.SupportAuthor;
import com.hydroyura.eta.support.api.support.SupportMessageInfo;
import com.hydroyura.eta.support.api.support.SupportThreadHistory;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class AdminViewTest {

    private static final Instant NOW = Instant.parse("2026-01-01T10:00:00Z");

    @Test
    void threadViewShouldShowAuthorsWithoutTruncationHeader() {
        var history = new SupportThreadHistory(List.of(
                new SupportMessageInfo(SupportAuthor.TEACHER, "first", NOW),
                new SupportMessageInfo(SupportAuthor.ADMIN, "second", NOW.plusSeconds(1))), false);

        var result = AdminView.threadView("Anna", history);

        var text = text(result);
        assertThat(text).contains("Диалог: Anna")
                .contains("👨‍🏫 Учитель: first")
                .contains("🛡 Админ: second")
                .contains(Messages.ADMIN_THREAD_VIEW_HINT)
                .doesNotContain("Показаны последние");
        assertThat(keyboard(result).get(0).get(0).text()).isEqualTo("🔙 К списку");
    }

    @Test
    void threadViewShouldShowTruncationHeaderWhenTruncated() {
        var history = new SupportThreadHistory(List.of(
                new SupportMessageInfo(SupportAuthor.TEACHER, "first", NOW),
                new SupportMessageInfo(SupportAuthor.ADMIN, "second", NOW.plusSeconds(1))), true);

        var result = AdminView.threadView("Anna", history);

        assertThat(text(result)).contains("Показаны последние 2 сообщений.")
                .contains("👨‍🏫 Учитель: first")
                .contains("🛡 Админ: second");
    }

    private String text(ActionResult result) {
        return ((ActionResult.TextWithInlineKeyboard) result).text();
    }

    private List<List<ActionResult.InlineButton>> keyboard(ActionResult result) {
        return ((ActionResult.TextWithInlineKeyboard) result).keyboard();
    }
}
