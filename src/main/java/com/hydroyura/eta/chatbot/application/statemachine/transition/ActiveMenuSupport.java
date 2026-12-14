package com.hydroyura.eta.chatbot.application.statemachine.transition;

import com.hydroyura.eta.chatbot.application.statemachine.transition.lesson.ActiveLessonSupport;
import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.chat.Chat;
import com.hydroyura.eta.chatbot.view.lesson.ActiveLessonEntry;
import com.hydroyura.eta.chatbot.view.menu.MenuView;
import com.hydroyura.eta.teacher.api.teacher.FindTeacher;
import com.hydroyura.eta.teacher.api.teacher.TeacherDirectory;
import com.hydroyura.eta.teacher.api.teacher.TeacherId;
import com.hydroyura.eta.teacher.api.teacher.TeacherInfo;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Component;

import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.ACTING_TEACHER_ID;

/**
 * Единый шов рендера главного меню: свежая роль из БД + индикатор имперсонации + блок
 * активных уроков действующего учителя (design D5).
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
        var menu = menu(chat);
        return MenuView.activeMenu(menu.teacherInfo(), menu.actingTeacherName(), cleanupMessageId,
                activeLessonEntries(chat));
    }

    public ActionResult renderWithMessage(Chat chat, String message) {
        var menu = menu(chat);
        return MenuView.activeMenuWithMessage(message, menu.teacherInfo(), menu.actingTeacherName(),
                activeLessonEntries(chat));
    }

    private List<ActiveLessonEntry> activeLessonEntries(Chat chat) {
        return activeLessonSupport.activeLessons(chat).stream()
                .map(ActiveLessonSupport::toEntry)
                .toList();
    }

    private Menu menu(Chat chat) {
        var chatId = chat.getId().chatId();
        var teacherId = findTeacher.findByTelegramChatId(chatId);
        TeacherInfo teacherInfo = teacherId.flatMap(teacherDirectory::findById).orElse(null);

        String actingTeacherName = null;
        var actingValue = chat.get(ACTING_TEACHER_ID, String.class);
        if (actingValue != null && !actingValue.isBlank()) {
            try {
                var actingTeacherId = new TeacherId(UUID.fromString(actingValue));
                actingTeacherName = teacherDirectory.findById(actingTeacherId)
                        .map(TeacherInfo::name)
                        .orElse(null);
            } catch (IllegalArgumentException e) {
                actingTeacherName = null;
            }
        }
        return new Menu(teacherInfo, actingTeacherName);
    }

    private record Menu(TeacherInfo teacherInfo, String actingTeacherName) {
    }
}
