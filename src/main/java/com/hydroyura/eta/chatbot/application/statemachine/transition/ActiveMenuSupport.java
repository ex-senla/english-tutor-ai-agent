package com.hydroyura.eta.chatbot.application.statemachine.transition;

import com.hydroyura.eta.chatbot.application.statemachine.transition.lesson.ActiveLessonSupport;
import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.chat.Chat;
import com.hydroyura.eta.chatbot.view.lesson.ActiveLessonEntry;
import com.hydroyura.eta.chatbot.view.menu.MenuView;
import com.hydroyura.eta.teacher.api.teacher.FindTeacher;
import com.hydroyura.eta.teacher.api.teacher.TeacherDirectory;
import com.hydroyura.eta.teacher.api.teacher.TeacherInfo;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * Единый шов рендера главного меню: свежая роль из БД и блок активных уроков учителя
 * текущего Telegram-чата (design D5).
 */
@Component
public final class ActiveMenuSupport {

    private final FindTeacher findTeacher;

    private final TeacherDirectory teacherDirectory;

    private final ActiveLessonSupport activeLessonSupport;

    public ActiveMenuSupport(FindTeacher findTeacher, TeacherDirectory teacherDirectory,
            ActiveLessonSupport activeLessonSupport) {
        this.findTeacher = findTeacher;
        this.teacherDirectory = teacherDirectory;
        this.activeLessonSupport = activeLessonSupport;
    }

    public ActionResult render(Chat chat) {
        return render(chat, null);
    }

    public ActionResult render(Chat chat, Integer cleanupMessageId) {
        return MenuView.activeMenu(teacherInfo(chat), cleanupMessageId, activeLessonEntries(chat));
    }

    public ActionResult renderWithMessage(Chat chat, String message) {
        return renderWithMessage(chat, message, List.of());
    }

    /**
     * Главное меню с сообщением и дополнительными рядами inline-кнопок в конце клавиатуры
     * (issue #113: онбординг-сообщение после регистрации получает ряд «🎬 Обучающие ролики»).
     */
    public ActionResult renderWithMessage(Chat chat, String message,
            List<List<ActionResult.InlineButton>> extraRows) {
        return MenuView.activeMenuWithMessage(message, teacherInfo(chat), activeLessonEntries(chat), extraRows);
    }

    private List<ActiveLessonEntry> activeLessonEntries(Chat chat) {
        return activeLessonSupport.activeLessons(chat).stream()
                .map(ActiveLessonSupport::toEntry)
                .toList();
    }

    private TeacherInfo teacherInfo(Chat chat) {
        var chatId = chat.getId().chatId();
        return findTeacher.findByTelegramChatId(chatId)
                .flatMap(teacherDirectory::findById)
                .orElse(null);
    }
}
