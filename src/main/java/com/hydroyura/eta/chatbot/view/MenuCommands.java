package com.hydroyura.eta.chatbot.view;

import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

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
     * 10 базовых команд нативного меню в порядке отображения (default-scope и меню обычного
     * учителя). {@code /cancel} намеренно вторая, сразу после {@code /start} (#144); порядок
     * команд меню задаётся только здесь.
     */
    public static final List<MenuCommand> BASE = List.of(
            new MenuCommand(Commands.START, "Начать"),
            new MenuCommand(Commands.CANCEL, "Отменить действие"),
            new MenuCommand(Commands.REGISTER, "Зарегистрироваться"),
            new MenuCommand(Commands.HELP, "Помощь"),
            new MenuCommand(Commands.NEW, "Новый ученик"),
            new MenuCommand(Commands.LIST, "Список учеников"),
            new MenuCommand(Commands.FIND, "Найти ученика"),
            new MenuCommand(Commands.ACCOUNT, "Личный кабинет"),
            new MenuCommand(Commands.FINISH_LESSON, "Завершить урок"),
            new MenuCommand(Commands.SUPPORT, "Поддержка"));

    /**
     * Пункт меню администратора: добавляется последним только в chat-scoped список админа (#148).
     */
    public static final MenuCommand ADMIN_ENTRY = new MenuCommand(Commands.ADMIN, "Админ-панель");

    /**
     * Все 11 команд нативного меню (базовые + {@code /admin} последней).
     */
    public static final List<MenuCommand> ALL = Stream.concat(BASE.stream(), Stream.of(ADMIN_ENTRY))
            .toList();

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
