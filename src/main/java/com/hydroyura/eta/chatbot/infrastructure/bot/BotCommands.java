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

    public static List<BotCommand> list() {
        return MenuCommands.ALL.stream()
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
