package com.hydroyura.eta.chatbot.infrastructure.bot.e2e;

import com.hydroyura.eta.chatbot.view.Buttons;
import com.hydroyura.eta.chatbot.view.Messages;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Сквозные сценарии динамической подписи кнопки запуска урока в меню ученика (issue #153, spec
 * student-options-lesson-button): подпись «▶ Продолжить урок» при активном уроке выбранного
 * ученика, «▶ Start Lesson» без него, неизменный callback {@code action:startlesson}, устаревшие
 * кнопки и экран итога урока.
 */
class DynamicLessonButtonE2ETest extends BotE2eTestBase {

    private static final String АННА = "Анна";

    private static final String БОРИС = "Борис";

    private static final String УЧИТЕЛЬ = "Иван";

    private static final String START_LESSON_CALLBACK = "action:startlesson";

    @Test
    void mainFlowShouldShowContinueLessonButtonAndResumeThenStartNewLessonAfterFinish() {
        register(УЧИТЕЛЬ);
        addStudent(АННА, "B1");
        startLessonFor(АННА);
        var firstLessonId = singleLessonId();

        openStudentMenu(АННА);

        assertThat(botTester.chatState()).isEqualTo("STUDENT_OPTIONS");
        var menu = lastScreen();
        // #102: новый ряд «🔔 К повторению сегодня (0)» перед «🎯 Exercise» → 6 рядов
        assertThat(menu.buttons()).hasSize(6);
        assertThat(menu.buttons().get(0)).hasSize(1);
        assertThat(firstButton(menu).label()).isEqualTo(Buttons.CONTINUE_LESSON);
        assertThat(firstButton(menu).callbackData()).isEqualTo(START_LESSON_CALLBACK);
        assertThat(labels(menu)).containsExactly(Buttons.CONTINUE_LESSON, Buttons.DETAILS, Buttons.DICTIONARY,
                Buttons.REVIEW_DUE.formatted(0), Buttons.EXERCISE, Buttons.BACK);
        assertThat(botTester.count("lesson")).isEqualTo(1);
        assertThat(lessonStatus(firstLessonId)).isEqualTo("ACTIVE");
        assertThat(botTester.chatContextDecoded().get("selectedStudentId")).isEqualTo(studentId(АННА));

        botTester.reset();
        botTester.callback(START_LESSON_CALLBACK);

        assertThat(botTester.chatState()).isEqualTo("IN_LESSON");
        var resumed = botTester.lastMessage();
        assertThat(resumed.keyboard()).isEqualTo(KeyboardKind.REPLY);
        assertThat(resumed.replyButtons()).contains(Buttons.FINISH_LESSON);
        assertThat(resumed.text()).contains("Урок продолжен для Анна");
        assertThat(botTester.chatContextDecoded().get("activeLessonId")).isEqualTo(firstLessonId);
        assertThat(botTester.count("lesson")).isEqualTo(1);

        botTester.reset();
        botTester.command("/finishlesson");

        assertThat(botTester.chatState()).isEqualTo("STUDENT_OPTIONS");
        assertThat(lessonStatus(firstLessonId)).isEqualTo("ENDED");
        var summary = lastScreen();
        assertThat(summary.text()).contains("🏁 Урок завершён!");
        assertThat(labels(summary)).containsExactly(Buttons.START_LESSON, Buttons.DETAILS, Buttons.EXERCISE,
                Buttons.BACK);
        assertThat(botTester.count("lesson")).isEqualTo(1);

        botTester.reset();
        botTester.callback(START_LESSON_CALLBACK);

        assertThat(botTester.chatState()).isEqualTo("IN_LESSON");
        assertThat(botTester.lastMessage().text()).contains("Урок начат для Анна");
        assertThat(botTester.count("lesson")).isEqualTo(2);
        assertThat(activeLessonCount()).isEqualTo(1);
        assertThat(lessonStatus(firstLessonId)).isEqualTo("ENDED");
    }

    @Test
    void twoStudentsMenuLabelsShouldFollowSelectedStudent() {
        register(УЧИТЕЛЬ);
        addStudent(АННА, "B1");
        addStudent(БОРИС, "A2");
        startLessonFor(АННА);
        var annaLessonId = lessonIdOf(АННА);

        openStudentMenu(АННА);

        assertThat(firstButton(lastScreen()).label()).isEqualTo(Buttons.CONTINUE_LESSON);
        assertThat(botTester.count("lesson")).isEqualTo(1);
        assertThat(lessonStatus(annaLessonId)).isEqualTo("ACTIVE");

        botTester.reset();
        botTester.callback(START_LESSON_CALLBACK);
        assertThat(botTester.chatState()).isEqualTo("IN_LESSON");
        assertThat(botTester.lastMessage().text()).contains("Урок продолжен для Анна");
        assertThat(botTester.count("lesson")).isEqualTo(1);

        botTester.reset();
        openStudentMenu(БОРИС);

        assertThat(botTester.chatState()).isEqualTo("STUDENT_OPTIONS");
        assertThat(firstButton(lastScreen()).label()).isEqualTo(Buttons.START_LESSON);
        assertThat(firstButton(lastScreen()).callbackData()).isEqualTo(START_LESSON_CALLBACK);
        assertThat(botTester.count("lesson")).isEqualTo(1);
        assertThat(lessonStatus(annaLessonId)).isEqualTo("ACTIVE");

        botTester.reset();
        botTester.callback(START_LESSON_CALLBACK);

        assertThat(botTester.chatState()).isEqualTo("IN_LESSON");
        assertThat(botTester.lastMessage().text()).contains("Урок начат для Борис");
        assertThat(botTester.count("lesson")).isEqualTo(2);
        assertThat(lessonStatus(annaLessonId)).isEqualTo("ACTIVE");
    }

    @Test
    void findPathShouldShowDynamicLabel() {
        register(УЧИТЕЛЬ);
        addStudent(АННА, "B1");

        openStudentMenuViaFind(АННА);
        assertThat(botTester.chatState()).isEqualTo("STUDENT_OPTIONS");
        assertThat(firstButton(lastScreen()).label()).isEqualTo(Buttons.START_LESSON);

        startLessonFor(АННА);
        botTester.reset();

        openStudentMenuViaFind(АННА);

        assertThat(botTester.chatState()).isEqualTo("STUDENT_OPTIONS");
        assertThat(firstButton(lastScreen()).label()).isEqualTo(Buttons.CONTINUE_LESSON);
        assertThat(firstButton(lastScreen()).callbackData()).isEqualTo(START_LESSON_CALLBACK);
        assertThat(botTester.messages())
                .noneMatch(message -> Messages.UNEXPECTED_ERROR.equals(message.text()));
    }

    @Test
    void detailsBackAndCancelPathsShouldShowDynamicLabel() {
        register(УЧИТЕЛЬ);
        addStudent(АННА, "B1");

        // Без активного урока: возврат из карточки и отмена флоу упражнения дают «▶ Start Lesson»
        openStudentMenu(АННА);
        botTester.callback("action:details");
        assertThat(botTester.chatState()).isEqualTo("STUDENT_DETAILS");
        botTester.callback("details:back");
        assertThat(botTester.chatState()).isEqualTo("STUDENT_OPTIONS");
        assertThat(firstButton(lastScreen()).label()).isEqualTo(Buttons.START_LESSON);

        botTester.callback("action:exercise");
        assertThat(botTester.chatState()).isEqualTo("AWAITING_EXERCISE_TYPE");
        botTester.command("/cancel");
        assertThat(botTester.chatState()).isEqualTo("STUDENT_OPTIONS");
        assertThat(lastScreen().text()).contains(Messages.CANCELLED);
        assertThat(firstButton(lastScreen()).label()).isEqualTo(Buttons.START_LESSON);

        // Активный урок: те же пути дают «▶ Продолжить урок» и не меняют уроки
        startLessonFor(АННА);
        var lessonId = singleLessonId();

        openStudentMenu(АННА);
        assertThat(firstButton(lastScreen()).label()).isEqualTo(Buttons.CONTINUE_LESSON);
        assertThat(botTester.count("lesson")).isEqualTo(1);
        assertThat(lessonStatus(lessonId)).isEqualTo("ACTIVE");

        botTester.callback("action:details");
        assertThat(botTester.chatState()).isEqualTo("STUDENT_DETAILS");
        botTester.callback("details:back");

        assertThat(botTester.chatState()).isEqualTo("STUDENT_OPTIONS");
        assertThat(firstButton(lastScreen()).label()).isEqualTo(Buttons.CONTINUE_LESSON);
        assertThat(firstButton(lastScreen()).callbackData()).isEqualTo(START_LESSON_CALLBACK);
        assertThat(botTester.chatContextDecoded().get("selectedStudentId")).isEqualTo(studentId(АННА));
        assertThat(botTester.count("lesson")).isEqualTo(1);
        assertThat(lessonStatus(lessonId)).isEqualTo("ACTIVE");

        botTester.callback("action:exercise");
        assertThat(botTester.chatState()).isEqualTo("AWAITING_EXERCISE_TYPE");
        botTester.command("/cancel");

        assertThat(botTester.chatState()).isEqualTo("STUDENT_OPTIONS");
        assertThat(lastScreen().text()).contains(Messages.CANCELLED);
        assertThat(firstButton(lastScreen()).label()).isEqualTo(Buttons.CONTINUE_LESSON);
        assertThat(botTester.chatContextDecoded().get("selectedStudentId")).isEqualTo(studentId(АННА));
        assertThat(botTester.count("lesson")).isEqualTo(1);
        assertThat(lessonStatus(lessonId)).isEqualTo("ACTIVE");
        assertThat(botTester.messages())
                .noneMatch(message -> Messages.UNEXPECTED_ERROR.equals(message.text()));
    }

    @Test
    void dictionaryBackShouldShowDynamicLabel() {
        register(УЧИТЕЛЬ);
        addStudent(АННА, "B1");

        openStudentMenu(АННА);
        botTester.callback("action:dictionary");
        assertThat(botTester.chatState()).isEqualTo("STUDENT_DICTIONARY");
        botTester.callback("wdback");
        assertThat(botTester.chatState()).isEqualTo("STUDENT_OPTIONS");
        assertThat(firstButton(lastScreen()).label()).isEqualTo(Buttons.START_LESSON);

        startLessonFor(АННА);
        var lessonId = singleLessonId();

        openStudentMenu(АННА);
        botTester.callback("action:dictionary");
        assertThat(botTester.chatState()).isEqualTo("STUDENT_DICTIONARY");
        botTester.callback("wdback");

        assertThat(botTester.chatState()).isEqualTo("STUDENT_OPTIONS");
        assertThat(firstButton(lastScreen()).label()).isEqualTo(Buttons.CONTINUE_LESSON);
        assertThat(firstButton(lastScreen()).callbackData()).isEqualTo(START_LESSON_CALLBACK);
        assertThat(botTester.chatContextDecoded().get("selectedStudentId")).isEqualTo(studentId(АННА));
        assertThat(botTester.count("lesson")).isEqualTo(1);
        assertThat(lessonStatus(lessonId)).isEqualTo("ACTIVE");
        assertThat(botTester.messages())
                .noneMatch(message -> Messages.UNEXPECTED_ERROR.equals(message.text()));
    }

    @Test
    void finishScreenShouldShowStartLessonEvenWhenAnotherStudentHasActiveLesson() {
        register(УЧИТЕЛЬ);
        addStudent(АННА, "B1");
        addStudent(БОРИС, "A2");
        startLessonFor(АННА);
        botTester.command("/start");
        startLessonFor(БОРИС);
        var annaLessonId = lessonIdOf(АННА);
        var borisLessonId = lessonIdOf(БОРИС);
        assertThat(botTester.count("lesson")).isEqualTo(2);
        jdbcTemplate.update("UPDATE lesson SET started_at = started_at - interval '1 hour' WHERE id = ?",
                UUID.fromString(annaLessonId));

        botTester.command("/start");
        botTester.command("/finishlesson");
        botTester.callback("lesson:finish:" + annaLessonId);

        assertThat(botTester.chatState()).isEqualTo("STUDENT_OPTIONS");
        assertThat(lessonStatus(annaLessonId)).isEqualTo("ENDED");
        assertThat(lessonStatus(borisLessonId)).isEqualTo("ACTIVE");
        var summary = lastScreen();
        assertThat(labels(summary)).containsExactly(Buttons.START_LESSON, Buttons.DETAILS, Buttons.EXERCISE,
                Buttons.BACK);
        assertThat(labels(summary)).doesNotContain(Buttons.CONTINUE_LESSON, Buttons.DICTIONARY);

        botTester.reset();
        botTester.callback(START_LESSON_CALLBACK);

        assertThat(botTester.chatState()).isEqualTo("IN_LESSON");
        assertThat(botTester.lastMessage().text()).contains("Урок начат для Анна");
        assertThat(botTester.count("lesson")).isEqualTo(3);
        assertThat(lessonStatus(borisLessonId)).isEqualTo("ACTIVE");
        assertThat(activeLessonCount()).isEqualTo(2);
    }

    @Test
    void staleStartLessonButtonShouldResumeRunningLesson() {
        register(УЧИТЕЛЬ);
        addStudent(АННА, "B1");
        openStudentMenu(АННА);
        assertThat(firstButton(lastScreen()).label()).isEqualTo(Buttons.START_LESSON);
        int staleMessageId = botTester.lastMessageId();

        botTester.callback(START_LESSON_CALLBACK);
        assertThat(botTester.chatState()).isEqualTo("IN_LESSON");
        var lessonId = singleLessonId();
        assertThat(botTester.count("lesson")).isEqualTo(1);

        botTester.reset();
        openStudentMenu(АННА);
        assertThat(firstButton(lastScreen()).label()).isEqualTo(Buttons.CONTINUE_LESSON);

        botTester.reset();
        botTester.callback(staleMessageId, START_LESSON_CALLBACK);

        assertThat(botTester.chatState()).isEqualTo("IN_LESSON");
        assertThat(botTester.count("lesson")).isEqualTo(1);
        assertThat(lessonStatus(lessonId)).isEqualTo("ACTIVE");
        assertThat(botTester.chatContextDecoded().get("activeLessonId")).isEqualTo(lessonId);
        var resumed = botTester.lastMessage();
        assertThat(resumed.keyboard()).isEqualTo(KeyboardKind.REPLY);
        assertThat(resumed.text()).contains("Урок продолжен для Анна");
        assertThat(botTester.messages()).noneMatch(message -> message.text().contains("Урок уже идёт")
                || Messages.UNEXPECTED_ERROR.equals(message.text()));
    }

    @Test
    void staleContinueLessonButtonAfterFinishShouldStartNewLesson() {
        register(УЧИТЕЛЬ);
        addStudent(АННА, "B1");
        startLessonFor(АННА);
        var firstLessonId = singleLessonId();

        openStudentMenu(АННА);
        assertThat(firstButton(lastScreen()).label()).isEqualTo(Buttons.CONTINUE_LESSON);
        int staleMessageId = lastScreen().messageId();

        botTester.command("/finishlesson");
        assertThat(botTester.chatState()).isEqualTo("STUDENT_OPTIONS");
        assertThat(lessonStatus(firstLessonId)).isEqualTo("ENDED");
        assertThat(firstButton(lastScreen()).label()).isEqualTo(Buttons.START_LESSON);

        botTester.reset();
        botTester.callback(staleMessageId, START_LESSON_CALLBACK);

        assertThat(botTester.chatState()).isEqualTo("IN_LESSON");
        assertThat(botTester.lastMessage().text()).contains("Урок начат для Анна");
        assertThat(botTester.count("lesson")).isEqualTo(2);
        assertThat(lessonStatus(firstLessonId)).isEqualTo("ENDED");
        assertThat(activeLessonCount()).isEqualTo(1);
        assertThat(botTester.messages())
                .noneMatch(message -> Messages.UNEXPECTED_ERROR.equals(message.text()));
    }

    @Test
    void studentDetailsBackWithoutSelectedStudentShouldRenderStartLesson() {
        register(УЧИТЕЛЬ);
        addStudent(АННА, "B1");
        startLessonFor(АННА);
        var lessonId = singleLessonId();
        // /start скрывает reply-клавиатуру урока; дальше — повреждённый/пустой контекст в STUDENT_DETAILS
        botTester.command("/start");
        jdbcTemplate.update("UPDATE chat SET state = 'STUDENT_DETAILS', context = '{}'::jsonb WHERE chat_id = ?",
                CHAT_ID);

        botTester.reset();
        botTester.callback("details:back");

        assertThat(botTester.chatState()).isEqualTo("STUDENT_OPTIONS");
        var menu = lastScreen();
        assertThat(menu.text()).isEqualTo("Ученик: ?");
        assertThat(firstButton(menu).label()).isEqualTo(Buttons.START_LESSON);
        assertThat(botTester.messages())
                .noneMatch(message -> Messages.UNEXPECTED_ERROR.equals(message.text()));
        assertThat(botTester.count("lesson")).isEqualTo(1);
        assertThat(lessonStatus(lessonId)).isEqualTo("ACTIVE");
    }

    private void openStudentMenu(String name) {
        botTester.command("/start");
        botTester.command("/list");
        botTester.callback("student:" + studentId(name));
        assertThat(botTester.chatState()).isEqualTo("STUDENT_OPTIONS");
    }

    private void openStudentMenuViaFind(String name) {
        botTester.command("/start");
        botTester.command("/find");
        botTester.text(name);
        botTester.callback("student:" + studentId(name));
        assertThat(botTester.chatState()).isEqualTo("STUDENT_OPTIONS");
    }

    private void register(String name) {
        botTester.command("/register");
        botTester.text(name);
    }

    private void addStudent(String name, String levelCode) {
        botTester.button(Buttons.NEW_STUDENT);
        botTester.text(name);
        botTester.callback("level:" + levelCode);
    }

    private void startLessonFor(String name) {
        botTester.command("/start");
        botTester.command("/list");
        botTester.callback("student:" + studentId(name));
        botTester.callback(START_LESSON_CALLBACK);
        assertThat(botTester.chatState()).isEqualTo("IN_LESSON");
    }

    /**
     * Последний показанный экран с inline-кнопками: выбор ученика из списка/поиска и экран меню
     * ученика редактируют сообщение на месте, поэтому последний исходящий вызов может быть
     * {@code edit}, а не {@code send}.
     */
    private Screen lastScreen() {
        var calls = botTester.calls();
        for (var i = calls.size() - 1; i >= 0; i--) {
            var call = calls.get(i);
            if (call instanceof BotCall.SentMessage sent && !sent.inlineButtons().isEmpty()) {
                return new Screen(sent.messageId(), sent.text(), sent.inlineButtons());
            }
            if (call instanceof BotCall.EditedMessage edit && !edit.buttons().isEmpty()) {
                return new Screen(edit.messageId(), edit.text(), edit.buttons());
            }
        }
        throw new AssertionError("No inline screen in " + calls);
    }

    private static List<String> labels(Screen screen) {
        return screen.buttons().stream()
                .flatMap(List::stream)
                .map(BotButton::label)
                .toList();
    }

    private static BotButton firstButton(Screen screen) {
        return screen.buttons().get(0).get(0);
    }

    private String studentId(String name) {
        return jdbcTemplate.queryForObject("SELECT id FROM student WHERE name = ?", UUID.class, name).toString();
    }

    private String singleLessonId() {
        var rows = botTester.rows("lesson");
        assertThat(rows).hasSize(1);
        return rows.get(0).get("id").toString();
    }

    private String lessonIdOf(String studentName) {
        var sid = UUID.fromString(studentId(studentName));
        return jdbcTemplate.queryForObject("SELECT id FROM lesson WHERE student_id = ?", UUID.class, sid).toString();
    }

    private String lessonStatus(String lessonId) {
        return jdbcTemplate.queryForObject("SELECT status FROM lesson WHERE id = ?", String.class,
                UUID.fromString(lessonId));
    }

    private int activeLessonCount() {
        return jdbcTemplate.queryForObject("SELECT count(*) FROM lesson WHERE status = 'ACTIVE'", Integer.class);
    }

    private record Screen(int messageId, String text, List<List<BotButton>> buttons) {
    }
}
