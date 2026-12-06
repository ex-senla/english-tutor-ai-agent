package com.hydroyura.eta.chatbot.domain.chat;

/**
 * Флоу чата — чистая метаданная состояния {@link ChatState}.
 *
 * <p>Флоу группирует состояния по сценариям бота и не участвует в маршрутизации,
 * рендере, регистрации {@code /start}/{@code /cancel} или переходах: единственный
 * потребитель — доменное назначение {@link ChatState#getFlow()}.</p>
 */
public enum ChatFlow {

    REGISTRATION,
    MAIN,
    LESSON,
    EXERCISE;
}
