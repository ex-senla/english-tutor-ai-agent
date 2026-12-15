package com.hydroyura.eta.chatbot.view;

import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Единый источник набора команд нативного Telegram-меню (issue #129): из него строится и список
 * {@code SetMyCommands} ({@code BotCommands}), и правило контекстного ответа
 * ({@code ContextualCommandResponder}).
 */
public final class MenuCommands {

    /**
     * Команда меню: строка команды и её описание в нативном меню.
     */
    public record MenuCommand(String command, String description) {

        public MenuCommand {
            Objects.requireNonNull(command, "command must not be null");
            Objects.requireNonNull(description, "description must not be null");
        }
    }

    /**
     * 11 команд нативного меню в порядке отображения (порядок не менять — #144/#148).
     */
    public static final List<MenuCommand> ALL = List.of(
            new MenuCommand(Commands.START, "Начать"),
            new MenuCommand(Commands.REGISTER, "Зарегистрироваться"),
            new MenuCommand(Commands.HELP, "Помощь"),
            new MenuCommand(Commands.NEW, "Новый ученик"),
            new MenuCommand(Commands.LIST, "Список учеников"),
            new MenuCommand(Commands.FIND, "Найти ученика"),
            new MenuCommand(Commands.ACCOUNT, "Личный кабинет"),
            new MenuCommand(Commands.CANCEL, "Отменить действие"),
            new MenuCommand(Commands.FINISH_LESSON, "Завершить урок"),
            new MenuCommand(Commands.SUPPORT, "Поддержка"),
            new MenuCommand(Commands.ADMIN, "Админ-панель"));

    private static final Set<String> COMMAND_NAMES = ALL.stream()
            .map(MenuCommand::command)
            .collect(Collectors.toUnmodifiableSet());

    private MenuCommands() {
    }

    /**
     * Входит ли команда в набор нативного меню; {@code null} и прочие строки — {@code false}.
     */
    public static boolean contains(String command) {
        return Objects.nonNull(command) && COMMAND_NAMES.contains(command);
    }
}
