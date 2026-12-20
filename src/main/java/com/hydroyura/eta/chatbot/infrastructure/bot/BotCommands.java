package com.hydroyura.eta.chatbot.infrastructure.bot;

import com.hydroyura.eta.chatbot.view.MenuCommands;
import java.util.List;
import org.telegram.telegrambots.meta.api.objects.commands.BotCommand;

/**
 * Публичные команды бота для Telegram-меню ({@code SetMyCommands}). Набор и порядок берутся из
 * единого источника presentation-слоя {@link MenuCommands} (issue #129).
 */
public final class BotCommands {

    private BotCommands() {
    }

    /**
     * Default-scope список (10 команд без {@code /admin}, issue #148).
     */
    public static List<BotCommand> defaultList() {
        return toBotCommands(MenuCommands.BASE);
    }

    /**
     * Chat-scoped список администратора (11 команд: базовые + {@code /admin} последней, #148).
     */
    public static List<BotCommand> adminList() {
        return toBotCommands(MenuCommands.ALL);
    }

    /**
     * Список команд для роли учителя: {@code true} — админский (11), {@code false} — базовый (10).
     */
    public static List<BotCommand> forRole(boolean admin) {
        return admin ? adminList() : defaultList();
    }

    private static List<BotCommand> toBotCommands(List<MenuCommands.MenuCommand> commands) {
        return commands.stream()
                .map(menuCommand -> command(menuCommand.command(), menuCommand.description()))
                .toList();
    }

    private static BotCommand command(String command, String description) {
        var botCommand = new BotCommand();
        botCommand.setCommand(command);
        botCommand.setDescription(description);
        return botCommand;
    }
}
