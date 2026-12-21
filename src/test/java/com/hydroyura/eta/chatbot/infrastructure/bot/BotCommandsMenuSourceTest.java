package com.hydroyura.eta.chatbot.infrastructure.bot;

import com.hydroyura.eta.chatbot.view.MenuCommands;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.telegram.telegrambots.meta.api.objects.commands.BotCommand;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

/**
 * Фиксирует единый источник набора команд нативного Telegram-меню (issue #129) и разделение
 * списков для ролевой видимости {@code /admin} (issue #148): default-scope — 10 команд из
 * {@code MenuCommands.BASE}, chat-scoped админский — 11 команд из {@code MenuCommands.ALL}.
 */
class BotCommandsMenuSourceTest {

    @Test
    void shouldKeepSameTenCommandsAndDescriptionsInOrderInDefaultList() {
        var commands = BotCommands.defaultList();

        assertThat(commands).hasSize(10);
        assertThat(commands)
                .extracting(BotCommand::getCommand, BotCommand::getDescription)
                .containsExactly(
                        tuple("/start", "Начать"),
                        tuple("/cancel", "Отменить действие"),
                        tuple("/register", "Зарегистрироваться"),
                        tuple("/help", "Помощь"),
                        tuple("/new", "Новый ученик"),
                        tuple("/list", "Список учеников"),
                        tuple("/find", "Найти ученика"),
                        tuple("/account", "Личный кабинет"),
                        tuple("/finishlesson", "Завершить урок"),
                        tuple("/support", "Поддержка"));
        assertThat(commands).extracting(BotCommand::getCommand).doesNotContain("/admin");
    }

    @Test
    void shouldKeepSameElevenCommandsAndDescriptionsInOrderInAdminList() {
        var commands = BotCommands.adminList();

        assertThat(commands).hasSize(11);
        assertThat(commands)
                .extracting(BotCommand::getCommand, BotCommand::getDescription)
                .containsExactly(
                        tuple("/start", "Начать"),
                        tuple("/cancel", "Отменить действие"),
                        tuple("/register", "Зарегистрироваться"),
                        tuple("/help", "Помощь"),
                        tuple("/new", "Новый ученик"),
                        tuple("/list", "Список учеников"),
                        tuple("/find", "Найти ученика"),
                        tuple("/account", "Личный кабинет"),
                        tuple("/finishlesson", "Завершить урок"),
                        tuple("/support", "Поддержка"),
                        tuple("/admin", "Админ-панель"));
    }

    @Test
    void shouldPutStartFirstAndCancelSecondInEveryList() {
        assertThat(MenuCommands.BASE.get(0).command()).isEqualTo("/start");
        assertThat(MenuCommands.BASE.get(1).command()).isEqualTo("/cancel");
        assertThat(BotCommands.defaultList().get(0).getCommand()).isEqualTo("/start");
        assertThat(BotCommands.defaultList().get(1).getCommand()).isEqualTo("/cancel");
        assertThat(BotCommands.adminList().get(0).getCommand()).isEqualTo("/start");
        assertThat(BotCommands.adminList().get(1).getCommand()).isEqualTo("/cancel");
    }

    @Test
    void shouldContainCancelExactlyOnceAndKeepRelativeOrderOfOtherCommands() {
        var baseCommands = MenuCommands.BASE.stream().map(MenuCommands.MenuCommand::command).toList();
        var allCommands = MenuCommands.ALL.stream().map(MenuCommands.MenuCommand::command).toList();

        assertThat(baseCommands).doesNotHaveDuplicates().filteredOn("/cancel"::equals).hasSize(1);
        assertThat(allCommands).doesNotHaveDuplicates().filteredOn("/cancel"::equals).hasSize(1);
        assertThat(baseCommands.stream().filter(command -> !"/cancel".equals(command)).toList())
                .containsExactly("/start", "/register", "/help", "/new", "/list", "/find", "/account",
                        "/finishlesson", "/support");
    }

    @Test
    void menuCommandsShouldBeSingleSourceForBothLists() {
        var baseCommands = MenuCommands.BASE.stream().map(MenuCommands.MenuCommand::command).toList();
        var allCommands = MenuCommands.ALL.stream().map(MenuCommands.MenuCommand::command).toList();

        assertThat(MenuCommands.BASE).hasSize(10);
        assertThat(MenuCommands.ALL).hasSize(11);
        assertThat(MenuCommands.ADMIN_ENTRY).isEqualTo(new MenuCommands.MenuCommand("/admin", "Админ-панель"));
        assertThat(allCommands).startsWith(baseCommands.toArray(String[]::new));
        assertThat(allCommands.get(10)).isEqualTo("/admin");
        assertThat(MenuCommands.ALL).isEqualTo(Stream.concat(MenuCommands.BASE.stream(),
                Stream.of(MenuCommands.ADMIN_ENTRY)).toList());

        assertThat(BotCommands.defaultList()).isEqualTo(toBotCommands(MenuCommands.BASE));
        assertThat(BotCommands.adminList()).isEqualTo(toBotCommands(MenuCommands.ALL));

        for (var menuCommand : MenuCommands.ALL) {
            assertThat(MenuCommands.contains(menuCommand.command())).isTrue();
        }
        assertThat(MenuCommands.contains("/admin")).isTrue();
        assertThat(MenuCommands.contains("/foo")).isFalse();
        assertThat(MenuCommands.contains("/addword")).isFalse();
        assertThat(MenuCommands.contains(null)).isFalse();
    }

    private static List<BotCommand> toBotCommands(List<MenuCommands.MenuCommand> menuCommands) {
        return menuCommands.stream()
                .map(menuCommand -> new BotCommand(menuCommand.command(), menuCommand.description()))
                .toList();
    }
}
