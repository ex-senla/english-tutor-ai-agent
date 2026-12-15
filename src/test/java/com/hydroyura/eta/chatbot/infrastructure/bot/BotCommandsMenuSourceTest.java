package com.hydroyura.eta.chatbot.infrastructure.bot;

import com.hydroyura.eta.chatbot.view.MenuCommands;
import org.junit.jupiter.api.Test;
import org.telegram.telegrambots.meta.api.objects.commands.BotCommand;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

/**
 * Фиксирует единый источник набора команд нативного Telegram-меню (issue #129): порядок и
 * описания не меняются, а список {@code SetMyCommands} строится из {@link MenuCommands}.
 */
class BotCommandsMenuSourceTest {

    @Test
    void shouldKeepSameElevenCommandsAndDescriptionsInOrder() {
        var commands = BotCommands.list();

        assertThat(commands).hasSize(11);
        assertThat(commands)
                .extracting(BotCommand::getCommand, BotCommand::getDescription)
                .containsExactly(
                        tuple("/start", "Начать"),
                        tuple("/register", "Зарегистрироваться"),
                        tuple("/help", "Помощь"),
                        tuple("/new", "Новый ученик"),
                        tuple("/list", "Список учеников"),
                        tuple("/find", "Найти ученика"),
                        tuple("/account", "Личный кабинет"),
                        tuple("/cancel", "Отменить действие"),
                        tuple("/finishlesson", "Завершить урок"),
                        tuple("/support", "Поддержка"),
                        tuple("/admin", "Админ-панель"));
    }

    @Test
    void menuCommandsShouldBeSingleSourceForMenuList() {
        var menuCommands = MenuCommands.ALL.stream().map(MenuCommands.MenuCommand::command).toList();

        assertThat(BotCommands.list()).extracting(BotCommand::getCommand).containsExactlyElementsOf(menuCommands);
        for (var menuCommand : MenuCommands.ALL) {
            assertThat(MenuCommands.contains(menuCommand.command())).isTrue();
        }
        assertThat(MenuCommands.contains("/foo")).isFalse();
        assertThat(MenuCommands.contains(null)).isFalse();
    }
}
