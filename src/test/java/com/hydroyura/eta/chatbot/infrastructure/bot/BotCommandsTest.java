package com.hydroyura.eta.chatbot.infrastructure.bot;

import com.hydroyura.eta.chatbot.view.Commands;
import org.junit.jupiter.api.Test;
import org.telegram.telegrambots.meta.api.objects.commands.BotCommand;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

class BotCommandsTest {

    @Test
    void shouldContainCancelAndFindButNotAddWordInDefaultList() {
        var commands = BotCommands.defaultList();

        assertThat(commands).extracting("command")
                .contains(Commands.CANCEL, Commands.FIND)
                .doesNotContain("/addword", Commands.ADMIN);
    }

    @Test
    void shouldContainTenBaseCommandsWithoutAdminInDefaultList() {
        var commands = BotCommands.defaultList();

        assertThat(commands).hasSize(10);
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
                        tuple("/support", "Поддержка"));
    }

    @Test
    void shouldContainElevenCommandsWithAdminLastInAdminList() {
        var commands = BotCommands.adminList();

        assertThat(commands).hasSize(11);
        assertThat(commands.subList(0, 10)).isEqualTo(BotCommands.defaultList());
        assertThat(commands.get(10).getCommand()).isEqualTo(Commands.ADMIN);
        assertThat(commands.get(10).getDescription()).isEqualTo("Админ-панель");
    }

    @Test
    void shouldSelectListByRole() {
        assertThat(BotCommands.forRole(true)).isEqualTo(BotCommands.adminList());
        assertThat(BotCommands.forRole(false)).isEqualTo(BotCommands.defaultList());
        assertThat(BotCommands.forRole(true)).isEqualTo(BotCommands.forRole(true));
        assertThat(BotCommands.forRole(false)).isEqualTo(BotCommands.forRole(false));
    }
}
