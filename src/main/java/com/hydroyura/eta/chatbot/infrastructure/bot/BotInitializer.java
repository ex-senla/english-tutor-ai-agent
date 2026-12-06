package com.hydroyura.eta.chatbot.infrastructure.bot;

import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.telegram.telegrambots.meta.TelegramBotsApi;
import org.telegram.telegrambots.meta.api.methods.commands.SetMyCommands;
import org.telegram.telegrambots.updatesreceivers.DefaultBotSession;

@Slf4j
@Component
@ConditionalOnProperty(name = "telegram.bot.enabled", havingValue = "true", matchIfMissing = true)
public class BotInitializer {

    private final EnglishTutorBot bot;

    private final BotHealthMetrics botHealthMetrics;

    public BotInitializer(EnglishTutorBot bot, BotHealthMetrics botHealthMetrics) {
        this.bot = bot;
        this.botHealthMetrics = botHealthMetrics;
    }

    @PostConstruct
    public void init() throws Exception {
        var session = new TelegramBotsApi(DefaultBotSession.class).registerBot(bot);
        botHealthMetrics.sessionStarted(session);
        registerCommandMenu();
    }

    private void registerCommandMenu() {
        try {
            bot.execute(SetMyCommands.builder().commands(BotCommands.list()).build());
        } catch (Exception e) {
            log.warn("Failed to register bot command menu: {}", e.getMessage());
        }
    }
}
