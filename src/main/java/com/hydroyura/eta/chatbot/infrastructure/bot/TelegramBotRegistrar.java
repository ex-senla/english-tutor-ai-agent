package com.hydroyura.eta.chatbot.infrastructure.bot;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.telegram.telegrambots.meta.TelegramBotsApi;
import org.telegram.telegrambots.meta.exceptions.TelegramApiException;
import org.telegram.telegrambots.meta.generics.BotSession;
import org.telegram.telegrambots.meta.generics.LongPollingBot;
import org.telegram.telegrambots.updatesreceivers.DefaultBotSession;

/**
 * Продакшн-адаптер {@link BotRegistrar}: прежняя регистрация
 * {@code new TelegramBotsApi(DefaultBotSession.class).registerBot(bot)}. {@link TelegramBotsApi}
 * создаётся лениво внутри {@link #register(LongPollingBot)} (не в конструкторе), поэтому бин
 * безопасен в контекстах, где регистрация не вызывается (bot-e2e с замоканным
 * {@link BotInitializer}, issue #148, design D8).
 */
@Component
@ConditionalOnProperty(name = "telegram.bot.enabled", havingValue = "true", matchIfMissing = true)
public class TelegramBotRegistrar implements BotRegistrar {

    @Override
    public BotSession register(LongPollingBot bot) throws TelegramApiException {
        return new TelegramBotsApi(DefaultBotSession.class).registerBot(bot);
    }
}
