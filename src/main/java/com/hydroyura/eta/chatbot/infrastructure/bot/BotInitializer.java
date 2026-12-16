package com.hydroyura.eta.chatbot.infrastructure.bot;

import jakarta.annotation.PostConstruct;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Регистрирует бота, отмечает старт сессии в метриках и запускает сверку нативного меню команд
 * (#148, design D8). Регистрация вынесена за seam {@link BotRegistrar}, чтобы проводка старта
 * проверялась unit-тестом без сети.
 */
@Component
@ConditionalOnProperty(name = "telegram.bot.enabled", havingValue = "true", matchIfMissing = true)
public class BotInitializer {

    private final EnglishTutorBot bot;

    private final BotRegistrar botRegistrar;

    private final BotHealthMetrics botHealthMetrics;

    private final CommandMenuSynchronizer commandMenuSynchronizer;

    public BotInitializer(EnglishTutorBot bot, BotRegistrar botRegistrar, BotHealthMetrics botHealthMetrics,
            CommandMenuSynchronizer commandMenuSynchronizer) {
        this.bot = bot;
        this.botRegistrar = botRegistrar;
        this.botHealthMetrics = botHealthMetrics;
        this.commandMenuSynchronizer = commandMenuSynchronizer;
    }

    @PostConstruct
    public void init() throws Exception {
        var session = botRegistrar.register(bot);
        botHealthMetrics.sessionStarted(session);
        commandMenuSynchronizer.syncOnStartup();
    }
}
