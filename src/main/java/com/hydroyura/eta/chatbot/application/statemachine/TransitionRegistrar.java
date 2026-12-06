package com.hydroyura.eta.chatbot.application.statemachine;

/**
 * Шов регистрации переходов одного флоу стейт-машины.
 *
 * <p>Каждый конфигуратор регистрирует команды, кнопки, callback'и и input-переходы,
 * принадлежащие одному флоу (онбординг, главное меню, ученики, урок, флоу слова,
 * упражнения, личный кабинет, поддержка, админ-панель, cancel, start). Персистенция
 * {@code Chat} остаётся на вызывающей стороне — регистратор только наполняет таблицы
 * переходов {@link StateMachine}.</p>
 */
public interface TransitionRegistrar {

    void register(StateMachine stateMachine);
}
