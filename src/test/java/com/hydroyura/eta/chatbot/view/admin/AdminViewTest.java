package com.hydroyura.eta.chatbot.view.admin;

import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.view.Callbacks;
import com.hydroyura.eta.chatbot.view.Messages;
import com.hydroyura.eta.support.api.support.SupportAuthor;
import com.hydroyura.eta.support.api.support.SupportMessageInfo;
import com.hydroyura.eta.support.api.support.SupportThreadHistory;
import com.hydroyura.eta.support.api.support.SupportThreadId;
import java.nio.charset.StandardCharsets;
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

        var result = AdminView.threadView(SupportThreadId.generate(), "Anna", history);

        var text = text(result);
        assertThat(text).contains("Диалог: Anna")
                .contains("👨‍🏫 Учитель: first")
                .contains("🛡 Админ: second")
                .contains(Messages.ADMIN_THREAD_VIEW_HINT)
                .doesNotContain("Показаны последние");
        assertThat(keyboard(result).get(0).get(0).text()).isEqualTo("🔒 Закрыть обращение");
        assertThat(keyboard(result).get(0).get(1).text()).isEqualTo("🔙 К списку");
    }

    @Test
    void threadViewShouldShowTruncationHeaderWhenTruncated() {
        var history = new SupportThreadHistory(List.of(
                new SupportMessageInfo(SupportAuthor.TEACHER, "first", NOW),
                new SupportMessageInfo(SupportAuthor.ADMIN, "second", NOW.plusSeconds(1))), true);

        var result = AdminView.threadView(SupportThreadId.generate(), "Anna", history);

        assertThat(text(result)).contains("Показаны последние 2 сообщений.")
                .contains("👨‍🏫 Учитель: first")
                .contains("🛡 Админ: second");
    }

    @Test
    void threadViewShouldRenderCloseButtonWithBoundedPayload() {
        var threadId = SupportThreadId.generate();
        var history = new SupportThreadHistory(List.of(), false);

        var result = AdminView.threadView(threadId, "Anna", history);
        var buttons = keyboard(result).get(0);

        assertThat(buttons).extracting(ActionResult.InlineButton::text)
                .containsExactly("🔒 Закрыть обращение", "🔙 К списку");

        var closePayload = buttons.get(0).callbackData();
        assertThat(closePayload)
                .isEqualTo(Callbacks.ADMIN + ":" + Callbacks.CLOSE_THREAD + ":" + threadId.value());
        assertThat(closePayload.getBytes(StandardCharsets.UTF_8).length).isLessThanOrEqualTo(64);
    }

    private String text(ActionResult result) {
        return ((ActionResult.TextWithInlineKeyboard) result).text();
    }

    private List<List<ActionResult.InlineButton>> keyboard(ActionResult result) {
        return ((ActionResult.TextWithInlineKeyboard) result).keyboard();
    }
}
