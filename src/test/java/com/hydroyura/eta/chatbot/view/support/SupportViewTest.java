package com.hydroyura.eta.chatbot.view.support;

import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.view.Messages;
import com.hydroyura.eta.support.api.support.SupportAuthor;
import com.hydroyura.eta.support.api.support.SupportMessageInfo;
import com.hydroyura.eta.support.api.support.SupportThreadHistory;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class SupportViewTest {

    private static final Instant NOW = Instant.parse("2026-01-01T10:00:00Z");

    @Test
    void threadShouldNotShowTruncationHeaderWhenNotTruncated() {
        var history = new SupportThreadHistory(List.of(
                new SupportMessageInfo(SupportAuthor.TEACHER, "first", NOW),
                new SupportMessageInfo(SupportAuthor.ADMIN, "second", NOW.plusSeconds(1))), false);

        var result = SupportView.thread(history);

        var expected = Messages.SUPPORT_ENTER
                + "\n\n👨‍🏫 Вы: first"
                + "\n\n🛡 Поддержка: second";
        assertThat(text(result)).isEqualTo(expected);
    }

    @Test
    void sentShouldShowTruncationHeaderOnlyWhenTruncated() {
        var history = new SupportThreadHistory(List.of(
                new SupportMessageInfo(SupportAuthor.TEACHER, "first", NOW),
                new SupportMessageInfo(SupportAuthor.ADMIN, "second", NOW.plusSeconds(1))), true);

        var result = SupportView.sent(history);

        assertThat(text(result)).contains(Messages.SUPPORT_SENT)
                .contains("Показаны последние 2 сообщений.")
                .contains("first")
                .contains("second");
    }

    @Test
    void emptyHistoryShouldNotShowTruncationHeader() {
        var result = SupportView.thread(new SupportThreadHistory(List.of(), false));

        assertThat(text(result)).contains("История пуста.")
                .doesNotContain("Показаны последние");
    }

    private String text(ActionResult result) {
        return ((ActionResult.TextWithInlineKeyboard) result).text();
    }
}
