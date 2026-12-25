package com.hydroyura.eta.chatbot.view.util;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.view.Buttons;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

class ViewUtilsTest {

    private ListAppender<ILoggingEvent> appender;

    @BeforeEach
    void attachAppender() {
        appender = new ListAppender<>();
        appender.start();
        viewUtilsLogger().addAppender(appender);
    }

    @AfterEach
    void detachAppender() {
        viewUtilsLogger().detachAppender(appender);
    }

    private static Logger viewUtilsLogger() {
        return (Logger) LoggerFactory.getLogger(ViewUtils.class);
    }

    @Test
    void shouldReturnEmptyForNullLabel() {
        assertThat(ViewUtils.truncateButtonLabel(null)).isEmpty();
    }

    @Test
    void shouldKeepShortLabelUnchanged() {
        assertThat(ViewUtils.truncateButtonLabel("apple")).isEqualTo("apple");
    }

    @Test
    void shouldKeepExactly64ByteLabelUnchanged() {
        var label = "a".repeat(64);
        assertThat(ViewUtils.truncateButtonLabel(label)).isEqualTo(label);
    }

    @Test
    void shouldTruncateLongAsciiLabelWithEllipsis() {
        var label = "a".repeat(65);
        var result = ViewUtils.truncateButtonLabel(label);

        assertThat(result).isEqualTo("a".repeat(61) + "…");
        assertThat(result.getBytes(StandardCharsets.UTF_8).length).isLessThanOrEqualTo(64);
    }

    @Test
    void shouldNotSplitMultibyteCyrillicSymbols() {
        var label = "э".repeat(50);
        var result = ViewUtils.truncateButtonLabel(label);

        assertThat(result).isEqualTo("э".repeat(30) + "…");
        assertThat(result).doesNotContain("\uFFFD");
        assertThat(result.getBytes(StandardCharsets.UTF_8).length).isLessThanOrEqualTo(64);
    }

    @Test
    void shouldNotSplitEmojiAtBoundary() {
        var label = "a".repeat(61) + "😀";
        var result = ViewUtils.truncateButtonLabel(label);

        assertThat(result).isEqualTo("a".repeat(61) + "…");
        assertThat(result).doesNotContain("\uFFFD");
    }

    @Test
    void shouldTruncateToCustomByteBudgetWithoutSplittingMultibyteSymbols() {
        var result = ViewUtils.truncateToBytes("beautiful: красивый", 20);

        assertThat(result).isEqualTo("beautiful: кра…");
        assertThat(ViewUtils.utf8Length(result)).isLessThanOrEqualTo(20);
        assertThat(result).doesNotContain("\uFFFD");
    }

    @Test
    void shouldKeepValueWithinByteBudgetUnchanged() {
        assertThat(ViewUtils.truncateToBytes("apple", 64)).isEqualTo("apple");
        assertThat(ViewUtils.truncateToBytes(null, 64)).isEmpty();
        assertThat(ViewUtils.truncateToBytes("apple", 2)).isEmpty();
    }

    @Test
    void shouldCountUtf8Bytes() {
        assertThat(ViewUtils.utf8Length("apple")).isEqualTo(5);
        assertThat(ViewUtils.utf8Length("яблоко")).isEqualTo(12);
        assertThat(ViewUtils.utf8Length(null)).isZero();
        assertThat(ViewUtils.TELEGRAM_BUTTON_LABEL_MAX_BYTES).isEqualTo(64);
    }

    @Test
    void shouldComputePageCount() {
        assertThat(ViewUtils.pageCount(0, 8)).isZero();
        assertThat(ViewUtils.pageCount(8, 8)).isEqualTo(1);
        assertThat(ViewUtils.pageCount(9, 8)).isEqualTo(2);
        assertThat(ViewUtils.pageCount(20, 8)).isEqualTo(3);
        assertThat(ViewUtils.pageCount(9, 0)).isEqualTo(9);
    }

    @Test
    void shouldComputePaginationBoundaries() {
        assertThat(ViewUtils.hasPrev(0)).isFalse();
        assertThat(ViewUtils.hasPrev(1)).isTrue();
        assertThat(ViewUtils.hasNext(0, 1)).isFalse();
        assertThat(ViewUtils.hasNext(0, 2)).isTrue();
        assertThat(ViewUtils.hasNext(1, 2)).isFalse();
    }

    @Test
    void shouldSlicePages() {
        var items = IntStream.rangeClosed(1, 10).boxed().toList();

        assertThat(ViewUtils.pageSlice(items, 0, 8)).containsExactly(1, 2, 3, 4, 5, 6, 7, 8);
        assertThat(ViewUtils.pageSlice(items, 1, 8)).containsExactly(9, 10);
        assertThat(ViewUtils.pageSlice(items, 2, 8)).isEmpty();
        assertThat(ViewUtils.pageSlice(items, -1, 8)).containsExactly(1, 2, 3, 4, 5, 6, 7, 8);
    }

    @Test
    void shouldWarnWhenCallbackDataExceeds64Bytes() {
        var payload = "a".repeat(70);

        var result = ViewUtils.createCallbackData("topic", payload);

        assertThat(result).isEqualTo("topic:" + payload);
        assertThat(appender.list).anyMatch(event -> event.getLevel() == Level.WARN
                && event.getFormattedMessage().contains("Callback payload too long"));
    }

    @Test
    void shouldNotWarnWhenCallbackDataWithinLimit() {
        assertThatCode(() -> ViewUtils.createCallbackData("a".repeat(64))).doesNotThrowAnyException();
        assertThatCode(() -> ViewUtils.createCallbackData("a".repeat(63))).doesNotThrowAnyException();

        assertThat(appender.list).noneMatch(event -> event.getLevel() == Level.WARN);
    }

    @Test
    void shouldMeasureCallbackDataLengthInUtf8Bytes() {
        var underLimit = ViewUtils.createCallbackData("э".repeat(32));
        var overLimit = ViewUtils.createCallbackData("э".repeat(33));

        assertThat(underLimit.getBytes(StandardCharsets.UTF_8).length).isEqualTo(64);
        assertThat(overLimit.getBytes(StandardCharsets.UTF_8).length).isEqualTo(66);
        assertThat(appender.list).anyMatch(event -> event.getLevel() == Level.WARN
                && event.getFormattedMessage().contains("Callback payload too long"));
    }

    @Test
    void shouldAppendOnlyNextOnFirstPage() {
        var keyboard = new ArrayList<List<ActionResult.InlineButton>>();

        ViewUtils.appendPaginationRow(keyboard, 0, 3, "expg");

        assertThat(keyboard).containsExactly(List.of(new ActionResult.InlineButton(Buttons.NEXT, "expg:next")));
    }

    @Test
    void shouldAppendPrevThenNextOnMiddlePage() {
        var keyboard = new ArrayList<List<ActionResult.InlineButton>>();

        ViewUtils.appendPaginationRow(keyboard, 1, 3, "wdpg");

        assertThat(keyboard).containsExactly(List.of(
                new ActionResult.InlineButton(Buttons.PREV, "wdpg:prev"),
                new ActionResult.InlineButton(Buttons.NEXT, "wdpg:next")));
    }

    @Test
    void shouldAppendOnlyPrevOnLastPage() {
        var keyboard = new ArrayList<List<ActionResult.InlineButton>>();

        ViewUtils.appendPaginationRow(keyboard, 2, 3, "topicpg");

        assertThat(keyboard).containsExactly(List.of(new ActionResult.InlineButton(Buttons.PREV, "topicpg:prev")));
    }

    @Test
    void shouldAppendPaginationRowLastKeepingExistingRows() {
        var existing = List.of(new ActionResult.InlineButton("x", "x:1"));
        var keyboard = new ArrayList<List<ActionResult.InlineButton>>();
        keyboard.add(existing);

        ViewUtils.appendPaginationRow(keyboard, 0, 2, "expg");

        assertThat(keyboard).hasSize(2);
        assertThat(keyboard.get(0)).isSameAs(existing);
        assertThat(keyboard.get(1)).containsExactly(new ActionResult.InlineButton(Buttons.NEXT, "expg:next"));
    }

    @Test
    void shouldNotAppendPaginationRowForZeroOrSinglePage() {
        var keyboard = new ArrayList<List<ActionResult.InlineButton>>();

        ViewUtils.appendPaginationRow(keyboard, 0, 1, "expg");
        ViewUtils.appendPaginationRow(keyboard, 0, 0, "expg");

        assertThat(keyboard).isEmpty();
        assertThat(appender.list).noneMatch(event -> event.getLevel() == Level.WARN);
    }

    @Test
    void shouldFollowHasPrevHasNextForOutOfRangePages() {
        var negative = new ArrayList<List<ActionResult.InlineButton>>();
        ViewUtils.appendPaginationRow(negative, -1, 3, "expg");
        assertThat(negative).isEmpty();

        var beyond = new ArrayList<List<ActionResult.InlineButton>>();
        ViewUtils.appendPaginationRow(beyond, 5, 3, "expg");
        assertThat(beyond).containsExactly(List.of(new ActionResult.InlineButton(Buttons.PREV, "expg:prev")));
    }

    @Test
    void shouldFormatPageIndicatorOneBased() {
        assertThat(ViewUtils.pageIndicator(0, 2)).isEqualTo("Страница 1/2");
        assertThat(ViewUtils.pageIndicator(1, 2)).isEqualTo("Страница 2/2");
        assertThat(ViewUtils.pageIndicator(2, 3)).isEqualTo("Страница 3/3");
    }

    @Test
    void shouldReturnEmptyIndicatorForZeroOrSinglePage() {
        assertThat(ViewUtils.pageIndicator(0, 1)).isEmpty();
        assertThat(ViewUtils.pageIndicator(0, 0)).isEmpty();
    }
}
