package com.hydroyura.eta.chatbot.infrastructure.bot;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.telegram.telegrambots.meta.api.methods.commands.SetMyCommands;
import org.telegram.telegrambots.meta.exceptions.TelegramApiException;

/**
 * Продакшн-адаптер {@link CommandMenuSender}: тонкая делегация в {@code execute(...)}
 * {@code EnglishTutorBot} через {@link ObjectProvider} (как {@link TelegramResponseSender},
 * чтобы не создавать цикл бот → синхронайзер → порт → бот).
 */
@Component
@ConditionalOnProperty(name = "telegram.bot.enabled", havingValue = "true", matchIfMissing = true)
public class TelegramCommandMenuSender implements CommandMenuSender {

    private final ObjectProvider<EnglishTutorBot> botProvider;

    public TelegramCommandMenuSender(ObjectProvider<EnglishTutorBot> botProvider) {
        this.botProvider = botProvider;
    }

    @Override
    public void setMyCommands(SetMyCommands command) throws TelegramApiException {
        botProvider.getObject().execute(command);
    }
}
