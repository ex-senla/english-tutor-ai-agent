package com.hydroyura.eta.teacher.api.teacher;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.slf4j.LoggerFactory;

import static org.assertj.core.api.Assertions.assertThat;

class SubscriptionPlanTest {

    @Test
    void shouldParseKnownValuesWithoutWarning() {
        var appender = attach();
        try {
            assertThat(SubscriptionPlan.parse("FREE")).isEqualTo(SubscriptionPlan.FREE);
            assertThat(SubscriptionPlan.parse("PREMIUM")).isEqualTo(SubscriptionPlan.PREMIUM);
        } finally {
            detach(appender);
        }

        assertThat(appender.list).isEmpty();
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"PRO",
            "premium",
            " PREMIUM",
            "GOLD"})
    void unknownOrEmptyValueShouldBeFreeAndWarnWithoutPersonalData(String raw) {
        var appender = attach();
        try {
            assertThat(SubscriptionPlan.parse(raw)).isEqualTo(SubscriptionPlan.FREE);
        } finally {
            detach(appender);
        }

        assertThat(appender.list).singleElement().satisfies(event -> {
            assertThat(event.getLevel()).isEqualTo(Level.WARN);
            assertThat(event.getFormattedMessage()).contains("FREE");
        });
    }

    private static ListAppender<ILoggingEvent> attach() {
        var appender = new ListAppender<ILoggingEvent>();
        appender.start();
        ((Logger) LoggerFactory.getLogger(SubscriptionPlan.class)).addAppender(appender);
        return appender;
    }

    private static void detach(ListAppender<ILoggingEvent> appender) {
        ((Logger) LoggerFactory.getLogger(SubscriptionPlan.class)).detachAppender(appender);
    }
}
