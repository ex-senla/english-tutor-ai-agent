package com.hydroyura.eta.chatbot.infrastructure.bot;

import com.hydroyura.eta.teacher.api.teacher.FindTeacher;
import com.hydroyura.eta.teacher.api.teacher.TeacherDirectory;
import com.hydroyura.eta.teacher.api.teacher.TeacherInfo;
import com.hydroyura.eta.teacher.api.teacher.TeacherTelegramChat;
import java.util.List;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.telegram.telegrambots.meta.api.methods.commands.SetMyCommands;
import org.telegram.telegrambots.meta.api.objects.commands.scope.BotCommandScopeChat;
import org.telegram.telegrambots.meta.exceptions.TelegramApiException;

/**
 * Единая точка синхронизации нативного меню команд Telegram с ролью учителя (#148, design D5).
 *
 * <ul>
 * <li>{@link #syncDefault()} — default-scope список из 10 команд без {@code /admin} (scope не
 * задаётся);</li>
 * <li>{@link #syncAllTeacherChats()} — по одному chat-scoped вызову на каждого учителя с
 * привязанным Telegram-чатом (админам — 11 команд, остальным — 10);</li>
 * <li>{@link #syncOnStartup()} — {@code syncDefault()} затем {@code syncAllTeacherChats()};</li>
 * <li>{@link #syncChat(long)} — синхронизация чата после {@code /start}: для чата без учителя
 * вызова нет.</li>
 * </ul>
 *
 * <p>Fail-soft: любой сбой (Telegram API или чтение БД) логируется WARN и не выходит наружу;
 * сбой по одному чату на старте не отменяет синхронизацию остальных.</p>
 */
@Slf4j
@Component
@ConditionalOnProperty(name = "telegram.bot.enabled", havingValue = "true", matchIfMissing = true)
public class CommandMenuSynchronizer {

    private final CommandMenuSender commandMenuSender;

    private final FindTeacher findTeacher;

    private final TeacherDirectory teacherDirectory;

    public CommandMenuSynchronizer(CommandMenuSender commandMenuSender, FindTeacher findTeacher,
            TeacherDirectory teacherDirectory) {
        this.commandMenuSender = commandMenuSender;
        this.findTeacher = findTeacher;
        this.teacherDirectory = teacherDirectory;
    }

    /**
     * Регистрирует default-scope список из 10 команд без {@code /admin}; scope и languageCode не
     * задаются (Telegram трактует отсутствие scope как default — контракт D3/F4).
     */
    public void syncDefault() {
        try {
            commandMenuSender.setMyCommands(SetMyCommands.builder()
                    .commands(BotCommands.defaultList())
                    .build());
        } catch (Exception e) {
            log.warn("Failed to sync default command menu: {}", e.getMessage());
        }
    }

    /**
     * Синхронизирует меню каждого учителя с привязанным Telegram-чатом: не более одного вызова на
     * чат; сбой одного чата логируется WARN и не останавливает остальные.
     */
    public void syncAllTeacherChats() {
        var chats = loadTeacherChats();
        for (var chat : chats) {
            syncChatScope(chat.chatId(), chat.admin());
        }
    }

    /**
     * Сверка при старте: default-scope список, затем chat-scoped списки всех привязанных чатов.
     * Шаги независимы (fail-soft): сбой default-вызова не отменяет синхронизацию чатов.
     */
    public void syncOnStartup() {
        syncDefault();
        syncAllTeacherChats();
    }

    /**
     * Синхронизирует меню чата после {@code /start}: роль берётся у учителя этого чата; для чата
     * без учителя вызова нет (действует default-список).
     */
    public void syncChat(long chatId) {
        try {
            var teacherId = findTeacher.findByTelegramChatId(chatId);
            if (teacherId.isEmpty()) {
                return;
            }
            var admin = teacherDirectory.findById(teacherId.get())
                    .map(TeacherInfo::admin)
                    .orElse(false);
            sendChatScope(chatId, admin);
        } catch (Exception e) {
            log.warn("Failed to sync command menu for chatId={}: {}", chatId, e.getMessage());
        }
    }

    private List<TeacherTelegramChat> loadTeacherChats() {
        try {
            return teacherDirectory.findAllTelegramChats();
        } catch (Exception e) {
            log.warn("Failed to load teacher chats for command menu sync: {}", e.getMessage());
            return List.of();
        }
    }

    private void syncChatScope(long chatId, boolean admin) {
        try {
            sendChatScope(chatId, admin);
        } catch (Exception e) {
            log.warn("Failed to sync command menu for chatId={}: {}", chatId, e.getMessage());
        }
    }

    private void sendChatScope(long chatId, boolean admin) throws TelegramApiException {
        commandMenuSender.setMyCommands(SetMyCommands.builder()
                .commands(BotCommands.forRole(admin))
                .scope(BotCommandScopeChat.builder().chatId(String.valueOf(chatId)).build())
                .build());
    }
}
