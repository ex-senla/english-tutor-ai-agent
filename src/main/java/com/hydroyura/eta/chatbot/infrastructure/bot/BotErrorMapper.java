package com.hydroyura.eta.chatbot.infrastructure.bot;

import com.hydroyura.eta.shared.api.DomainException;
import org.springframework.stereotype.Component;
import org.telegram.telegrambots.meta.exceptions.TelegramApiException;

/**
 * Единая точка классификации исключений конвейера обработки Telegram-апдейта.
 *
 * <p>Порядок проверок фиксирован: сначала {@link DomainException} (категория a), затем
 * {@link TelegramApiException} (категория b), затем всё остальное (категория c).</p>
 */
@Component
public class BotErrorMapper {

    public BotError map(Throwable cause) {
        if (cause instanceof DomainException) {
            return BotError.DOMAIN;
        }
        if (cause instanceof TelegramApiException) {
            return BotError.SEND;
        }
        return BotError.UNEXPECTED;
    }
}
