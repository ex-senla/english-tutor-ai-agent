package com.hydroyura.eta.chatbot.infrastructure.bot;

import com.hydroyura.eta.dictionary.domain.word.exception.WordDomainException;
import com.hydroyura.eta.shared.api.DomainException;
import org.junit.jupiter.api.Test;
import org.springframework.dao.OptimisticLockingFailureException;
import org.telegram.telegrambots.meta.exceptions.TelegramApiException;

import static org.assertj.core.api.Assertions.assertThat;

class BotErrorMapperTest {

    private final BotErrorMapper mapper = new BotErrorMapper();

    @Test
    void shouldClassifyDomainExceptionAsDomain() {
        assertThat(mapper.map(new WordDomainException("boom"))).isEqualTo(BotError.DOMAIN);
    }

    @Test
    void shouldClassifyTelegramApiExceptionAsSend() {
        assertThat(mapper.map(new TelegramApiException("send failed"))).isEqualTo(BotError.SEND);
    }

    @Test
    void shouldClassifyUnexpectedExceptionsAsUnexpected() {
        assertThat(mapper.map(new NullPointerException())).isEqualTo(BotError.UNEXPECTED);
        assertThat(mapper.map(new IllegalStateException("x"))).isEqualTo(BotError.UNEXPECTED);
        assertThat(mapper.map(new OptimisticLockingFailureException("conflict"))).isEqualTo(BotError.UNEXPECTED);
    }

    @Test
    void shouldClassifyDomainExceptionWrappingCauseByOuterType() {
        var domain = new DomainException("outer", new TelegramApiException("inner")) {
        };
        assertThat(mapper.map(domain)).isEqualTo(BotError.DOMAIN);
    }
}
