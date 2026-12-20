package com.hydroyura.eta.chatbot.infrastructure.bot;

import org.telegram.telegrambots.meta.api.methods.commands.SetMyCommands;
import org.telegram.telegrambots.meta.exceptions.TelegramApiException;

/**
 * Исходящий порт регистрации команд нативного Telegram-меню ({@code SetMyCommands}) — вне порта
 * {@link ResponseSender} (issue #148).
 */
public interface CommandMenuSender {

    void setMyCommands(SetMyCommands command) throws TelegramApiException;
}
