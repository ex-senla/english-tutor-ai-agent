package com.hydroyura.eta.chatbot.infrastructure.bot;

import org.telegram.telegrambots.meta.exceptions.TelegramApiException;
import org.telegram.telegrambots.meta.generics.BotSession;
import org.telegram.telegrambots.meta.generics.LongPollingBot;

/**
 * Исходящий порт регистрации long-polling бота в Telegram ({@code TelegramBotsApi.registerBot}) —
 * тестируемый seam проводки старта {@link BotInitializer} (issue #148, design D8).
 */
public interface BotRegistrar {

    BotSession register(LongPollingBot bot) throws TelegramApiException;
}
