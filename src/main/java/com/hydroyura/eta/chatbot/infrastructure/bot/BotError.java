package com.hydroyura.eta.chatbot.infrastructure.bot;

/**
 * Категории ошибок конвейера обработки Telegram-апдейта: (a) доменная ошибка, (b) сбой
 * доставки Telegram, (c) непредвиденная ошибка.
 */
public enum BotError {
    DOMAIN,
    SEND,
    UNEXPECTED
}
