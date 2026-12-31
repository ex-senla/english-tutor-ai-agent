package com.hydroyura.eta.chatbot.view;

import com.hydroyura.eta.chatbot.domain.chat.ChatState;
import com.hydroyura.eta.chatbot.domain.chat.LessonStates;
import com.hydroyura.eta.chatbot.view.account.AccountView;
import com.hydroyura.eta.chatbot.view.admin.AdminView;
import com.hydroyura.eta.chatbot.view.exercise.ExerciseReviewView;
import com.hydroyura.eta.chatbot.view.exercise.ExerciseView;
import com.hydroyura.eta.chatbot.view.exercise.ExerciseWordSelectionView;
import com.hydroyura.eta.chatbot.view.exercise.TopicSelectionView;
import com.hydroyura.eta.chatbot.view.help.HelpView;
import com.hydroyura.eta.chatbot.view.lesson.LessonView;
import com.hydroyura.eta.chatbot.view.menu.MenuView;
import com.hydroyura.eta.chatbot.view.students.StudentDictionaryView;
import com.hydroyura.eta.chatbot.view.students.StudentProgressView;
import com.hydroyura.eta.chatbot.view.students.StudentReviewView;
import com.hydroyura.eta.chatbot.view.students.StudentView;
import com.hydroyura.eta.chatbot.view.support.SupportView;
import com.hydroyura.eta.chatbot.view.videos.VideoView;
import com.hydroyura.eta.chatbot.view.word.WordView;
import com.hydroyura.eta.student.api.student.CefrLevel;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;

/**
 * Каталог экранов view-слоя «экран → состояние(я)» для структурного гарда R10 (issue #151,
 * design D8).
 *
 * <p>Каждая публичная статическая фабрика view-слоя, возвращающая экран или клавиатуру, обязана
 * иметь запись в каталоге (либо явное исключение с обоснованием в {@link #EXCEPTIONS}). Для
 * экранов с условными кнопками фикстуры дают максимальный набор кнопок
 * ({@link ScreenFixtures}).</p>
 *
 * <p>Ограничения гарда:</p>
 * <ul>
 * <li><b>E1</b> — легаси reply-кнопки главного меню: ни один экран их не показывает, поэтому
 * проверяется только распознавание и регистрация хотя бы в одном состоянии; в чужих состояниях
 * они получают контекстный ответ (capability {@code contextual-buttons});</li>
 * <li><b>E2</b> — payload композитных переходов: проверяется только префикс callback data,
 * запасные ответы {@code CallbackDispatcher} не меняются;</li>
 * <li><b>E3</b> — устаревшие сообщения вне активного inline-меню (#131): это не экраны текущего
 * состояния, их закрывает контекстный ответ на неактуальную кнопку.</li>
 * </ul>
 *
 * <p>Статически не ловится случай «экран показан в состоянии, не указанном в каталоге» — его
 * закрывает runtime-проверка показанных кнопок в bot-e2e ({@code BotTester}, design D9).</p>
 */
final class ScreenCatalog {

    /**
     * Явные исключения из полноты каталога: ключ фабрики → непустое обоснование.
     * На текущем коде список пуст: аудит не нашёл фабрик, которые нельзя привязать.
     */
    static final Map<String, String> EXCEPTIONS = Map.of();

    static final Set<ChatState> ALL_NON_INITIAL = Set.copyOf(
            EnumSet.complementOf(EnumSet.of(ChatState.INITIAL)));

    static final Set<ChatState> ACTIVE = Set.of(ChatState.ACTIVE);

    static final Set<ChatState> STUDENTS_LIST = Set.of(ChatState.STUDENTS_LIST);

    static final Set<ChatState> STUDENT_SEARCH = Set.of(ChatState.STUDENT_SEARCH);

    static final Set<ChatState> STUDENT_OPTIONS = Set.of(ChatState.STUDENT_OPTIONS);

    static final Set<ChatState> STUDENT_DETAILS = Set.of(ChatState.STUDENT_DETAILS);

    static final Set<ChatState> AWAITING_STUDENT_DELETE = Set.of(ChatState.AWAITING_STUDENT_DELETE);

    static final Set<ChatState> AWAITING_STUDENT_LEVEL = Set.of(ChatState.AWAITING_STUDENT_LEVEL);

    static final Set<ChatState> AWAITING_STUDENT_LEVEL_CHANGE = Set.of(ChatState.AWAITING_STUDENT_LEVEL_CHANGE);

    static final Set<ChatState> LESSON_STATES = Set.copyOf(LessonStates.ALL);

    static final Set<ChatState> AWAITING_POS = Set.of(ChatState.AWAITING_POS);

    static final Set<ChatState> AWAITING_TRANSLATION_CHOICE = Set.of(ChatState.AWAITING_TRANSLATION_CHOICE);

    static final Set<ChatState> AWAITING_DEDUP = Set.of(ChatState.AWAITING_DEDUP);

    static final Set<ChatState> AWAITING_EXERCISE_TYPE = Set.of(ChatState.AWAITING_EXERCISE_TYPE);

    static final Set<ChatState> AWAITING_EXERCISE_TOPIC = Set.of(ChatState.AWAITING_EXERCISE_TOPIC);

    static final Set<ChatState> AWAITING_CUSTOM_TOPIC = Set.of(ChatState.AWAITING_CUSTOM_TOPIC);

    static final Set<ChatState> AWAITING_EXERCISE_TOPIC_CONFIRM = Set.of(ChatState.AWAITING_EXERCISE_TOPIC_CONFIRM);

    static final Set<ChatState> AWAITING_EXERCISE_THEMATIC_TOPIC = Set.of(ChatState.AWAITING_EXERCISE_THEMATIC_TOPIC);

    static final Set<ChatState> AWAITING_EXERCISE_WORD_SELECTION = Set.of(ChatState.AWAITING_EXERCISE_WORD_SELECTION);

    static final Set<ChatState> EXERCISE_REVIEW = Set.of(ChatState.EXERCISE_REVIEW);

    static final Set<ChatState> STUDENT_DICTIONARY = Set.of(ChatState.STUDENT_DICTIONARY);

    static final Set<ChatState> STUDENT_REVIEW = Set.of(ChatState.STUDENT_REVIEW);

    static final Set<ChatState> STUDENT_PROGRESS = Set.of(ChatState.STUDENT_PROGRESS);

    static final Set<ChatState> STUDENT_PROGRESS_LESSON = Set.of(ChatState.STUDENT_PROGRESS_LESSON);

    static final Set<ChatState> ACCOUNT = Set.of(ChatState.ACCOUNT);

    static final Set<ChatState> SUPPORT = Set.of(ChatState.SUPPORT);

    static final Set<ChatState> ADMIN_MENU = Set.of(ChatState.ADMIN_MENU);

    static final Set<ChatState> ADMIN_TEACHERS = Set.of(ChatState.ADMIN_TEACHERS);

    static final Set<ChatState> ADMIN_TEACHER_STUDENTS = Set.of(ChatState.ADMIN_TEACHER_STUDENTS);

    static final Set<ChatState> ADMIN_THREADS = Set.of(ChatState.ADMIN_THREADS);

    static final Set<ChatState> ADMIN_THREAD_VIEW = Set.of(ChatState.ADMIN_THREAD_VIEW);

    static final Set<ChatState> ADMIN_FEEDBACK = Set.of(ChatState.ADMIN_FEEDBACK);

    private ScreenCatalog() {
    }

    static List<ScreenCase> cases() {
        return List.of(
                // MenuView
                screen("MenuView#activeMenu()", ACTIVE, MenuView::activeMenu),
                screen("MenuView#activeMenu(Integer)", ACTIVE,
                        () -> MenuView.activeMenu(Integer.valueOf(1))),
                screen("MenuView#activeMenu(TeacherInfo,Integer)", ACTIVE,
                        () -> MenuView.activeMenu(ScreenFixtures.teacherInfo(), 1)),
                screen("MenuView#activeMenu(TeacherInfo,Integer,List)", ACTIVE,
                        () -> MenuView.activeMenu(ScreenFixtures.teacherInfo(), 1,
                                ScreenFixtures.activeLessons())),
                screen("MenuView#activeMenuWithMessage(String)", ACTIVE,
                        () -> MenuView.activeMenuWithMessage("Готово")),
                screen("MenuView#activeMenuWithMessage(String,TeacherInfo)", ACTIVE,
                        () -> MenuView.activeMenuWithMessage("Готово", ScreenFixtures.teacherInfo())),
                screen("MenuView#activeMenuWithMessage(String,TeacherInfo,List)", ACTIVE,
                        () -> MenuView.activeMenuWithMessage("Готово", ScreenFixtures.teacherInfo(),
                                ScreenFixtures.activeLessons())),
                screen("MenuView#activeMenuWithMessage(String,TeacherInfo,List,List)", ACTIVE,
                        () -> MenuView.activeMenuWithMessage("Готово", ScreenFixtures.teacherInfo(),
                                ScreenFixtures.activeLessons(), List.of(List.of(VideoView.entryButton())))),

                // StudentView
                screen("StudentView#studentsListMenu(List)", STUDENTS_LIST,
                        () -> StudentView.studentsListMenu(ScreenFixtures.students())),
                screen("StudentView#listEdit(int,List)", STUDENTS_LIST,
                        () -> StudentView.listEdit(1, ScreenFixtures.students())),
                screen("StudentView#deletedStudentsList(int,List)", STUDENTS_LIST,
                        () -> StudentView.deletedStudentsList(1, ScreenFixtures.students())),
                screen("StudentView#studentNotFoundOrDeleted(int,List)", STUDENTS_LIST,
                        () -> StudentView.studentNotFoundOrDeleted(1, ScreenFixtures.students())),
                screen("StudentView#searchPrompt()", STUDENT_SEARCH, StudentView::searchPrompt),
                screen("StudentView#searchResults(List,int)", STUDENT_SEARCH,
                        () -> StudentView.searchResults(ScreenFixtures.students(), ScreenFixtures.PAGE_SIZE_LIMIT)),
                screen("StudentView#searchNothingFound()", STUDENT_SEARCH, StudentView::searchNothingFound),
                screen("StudentView#optionsKeyboard(boolean,int)", STUDENT_OPTIONS,
                        () -> StudentView.optionsKeyboard(true, 3)),
                screen("StudentView#options(int,String,boolean,int)", STUDENT_OPTIONS,
                        () -> StudentView.options(1, "Анна", true, 3)),
                screen("StudentView#optionsFresh(String,boolean,int)", STUDENT_OPTIONS,
                        () -> StudentView.optionsFresh("Анна", true, 3)),
                screen("StudentView#studentDetails(int,StudentDetails)", STUDENT_DETAILS,
                        () -> StudentView.studentDetails(1, ScreenFixtures.studentDetails())),
                screen("StudentView#studentDetailsFresh(StudentDetails)", STUDENT_DETAILS,
                        () -> StudentView.studentDetailsFresh(ScreenFixtures.studentDetails())),
                screen("StudentView#deleteConfirmation(int,String,String)", AWAITING_STUDENT_DELETE,
                        () -> StudentView.deleteConfirmation(1, "Анна", "00000000-0000-4000-8000-000000000001")),
                screen("StudentView#levelKeyboard()", AWAITING_STUDENT_LEVEL, StudentView::levelKeyboard),
                screen("StudentView#levelKeyboardWithBack(Optional)", AWAITING_STUDENT_LEVEL_CHANGE,
                        () -> StudentView.levelKeyboardWithBack(Optional.of(CefrLevel.B1))),

                // LessonView
                screen("LessonView#lessonKeyboard(String)", LESSON_STATES,
                        () -> LessonView.lessonKeyboard("Урок")),
                screen("LessonView#lessonKeyboard(String,Integer)", LESSON_STATES,
                        () -> LessonView.lessonKeyboard("Урок", 1)),
                screen("LessonView#rateLimitExceeded()", LESSON_STATES, LessonView::rateLimitExceeded),
                screen("LessonView#finishMenuWithKeyBoard(String,long,List,String)", STUDENT_OPTIONS,
                        () -> LessonView.finishMenuWithKeyBoard("2026-01-01", 30, List.of("apple"), "Анна")),
                screen("LessonView#finishMenuWithKeyBoard(String,long,List,String,Integer)", STUDENT_OPTIONS,
                        () -> LessonView.finishMenuWithKeyBoard("2026-01-01", 30, List.of("apple"), "Анна", 1)),
                screen("LessonView#finishChoice(List)", ALL_NON_INITIAL,
                        () -> LessonView.finishChoice(ScreenFixtures.activeLessons())),

                // WordView
                screen("WordView#posMenu(String)", AWAITING_POS, () -> WordView.posMenu("apple")),
                screen("WordView#posMenuEdit(int,String)", AWAITING_POS, () -> WordView.posMenuEdit(1, "apple")),
                screen("WordView#rateLimitExceededPos(int)", AWAITING_POS,
                        () -> WordView.rateLimitExceededPos(1)),
                screen("WordView#wordConfirmation(String,PartOfSpeech,List)", AWAITING_TRANSLATION_CHOICE,
                        () -> WordView.wordConfirmation("apple",
                                com.hydroyura.eta.dictionary.api.word.PartOfSpeech.NOUN,
                                List.of("яблоко"))),
                screen("WordView#translationChoice(Callback,String,PartOfSpeech,List)",
                        AWAITING_TRANSLATION_CHOICE,
                        () -> WordView.translationChoice(ScreenFixtures.callback(), "apple",
                                com.hydroyura.eta.dictionary.api.word.PartOfSpeech.NOUN, List.of("яблоко"))),
                screen("WordView#dedupPrompt(String,PartOfSpeech,List)", AWAITING_DEDUP,
                        () -> WordView.dedupPrompt("apple",
                                com.hydroyura.eta.dictionary.api.word.PartOfSpeech.NOUN, List.of("яблоко"))),

                // ExerciseView
                screen("ExerciseView#exerciseTypeEdit(int)", AWAITING_EXERCISE_TYPE,
                        () -> ExerciseView.exerciseTypeEdit(1)),
                screen("ExerciseView#exerciseTypeUnavailable()", AWAITING_EXERCISE_TYPE,
                        ExerciseView::exerciseTypeUnavailable),

                // TopicSelectionView
                screen("TopicSelectionView#tree(int,String,List,int,int,String,String,AccessMarks)",
                        AWAITING_EXERCISE_TOPIC,
                        () -> TopicSelectionView.tree(1, "Темы", ScreenFixtures.topicNodes(),
                                ScreenFixtures.PAGE, ScreenFixtures.TOTAL_PAGES, "present", "root",
                                TopicSelectionView.AccessMarks.NONE)),
                screen("TopicSelectionView#searchResults(int,List,int,int,String,AccessMarks)", AWAITING_EXERCISE_TOPIC,
                        () -> TopicSelectionView.searchResults(1, ScreenFixtures.topicButtons(),
                                ScreenFixtures.PAGE, ScreenFixtures.TOTAL_PAGES, "present",
                                TopicSelectionView.AccessMarks.NONE)),
                screen("TopicSelectionView#searchResultsFresh(List,int,int,String,AccessMarks)",
                        AWAITING_EXERCISE_TOPIC,
                        () -> TopicSelectionView.searchResultsFresh(ScreenFixtures.topicButtons(),
                                ScreenFixtures.PAGE, ScreenFixtures.TOTAL_PAGES, "present",
                                TopicSelectionView.AccessMarks.NONE)),
                screen("TopicSelectionView#searchPrompt(int,String)", AWAITING_EXERCISE_TOPIC,
                        () -> TopicSelectionView.searchPrompt(1, "present")),
                screen("TopicSelectionView#searchPromptFresh(String)", AWAITING_EXERCISE_TOPIC,
                        () -> TopicSelectionView.searchPromptFresh("present")),
                screen("TopicSelectionView#searchNothingFound(int,String)", AWAITING_EXERCISE_TOPIC,
                        () -> TopicSelectionView.searchNothingFound(1, "present")),
                screen("TopicSelectionView#searchNothingFoundFresh(String)", AWAITING_EXERCISE_TOPIC,
                        () -> TopicSelectionView.searchNothingFoundFresh("present")),
                screen("TopicSelectionView#selfInput(int)", AWAITING_CUSTOM_TOPIC,
                        () -> TopicSelectionView.selfInput(1)),
                screen("TopicSelectionView#selfInputFresh()", AWAITING_CUSTOM_TOPIC,
                        TopicSelectionView::selfInputFresh),
                screen("TopicSelectionView#customPrompt(String)", AWAITING_CUSTOM_TOPIC,
                        () -> TopicSelectionView.customPrompt("Введите тему")),
                screen("TopicSelectionView#confirm(String,boolean,String)", AWAITING_EXERCISE_TOPIC_CONFIRM,
                        () -> TopicSelectionView.confirm("Present Simple", true, "present-simple")),
                screen("TopicSelectionView#invalid(String)", AWAITING_CUSTOM_TOPIC,
                        () -> TopicSelectionView.invalid("Ошибка")),
                screen("TopicSelectionView#thematicPromptFresh()", AWAITING_EXERCISE_THEMATIC_TOPIC,
                        TopicSelectionView::thematicPromptFresh),
                screen("TopicSelectionView#thematicPrompt(String)", AWAITING_EXERCISE_THEMATIC_TOPIC,
                        () -> TopicSelectionView.thematicPrompt("Введите тематику")),

                // ExerciseWordSelectionView
                screen("ExerciseWordSelectionView#selection(int,List,int,int,Set,String)",
                        AWAITING_EXERCISE_WORD_SELECTION,
                        () -> ExerciseWordSelectionView.selection(1, ScreenFixtures.pageWords(),
                                ScreenFixtures.PAGE, ScreenFixtures.TOTAL_PAGES, ScreenFixtures.selectedIds(),
                                ExerciseWordSelectionView.FILTER_ALL)),
                screen("ExerciseWordSelectionView#selectionFresh(List,int,int,Set,String)",
                        AWAITING_EXERCISE_WORD_SELECTION,
                        () -> ExerciseWordSelectionView.selectionFresh(ScreenFixtures.pageWords(),
                                ScreenFixtures.PAGE, ScreenFixtures.TOTAL_PAGES, ScreenFixtures.selectedIds(),
                                ExerciseWordSelectionView.FILTER_ALL)),
                screen("ExerciseWordSelectionView#warning(int)", AWAITING_EXERCISE_WORD_SELECTION,
                        () -> ExerciseWordSelectionView.warning(1)),
                screen("ExerciseWordSelectionView#selectionWithNotice(int,String,List,int,int,Set,String)",
                        AWAITING_EXERCISE_WORD_SELECTION,
                        () -> ExerciseWordSelectionView.selectionWithNotice(1, "notice", ScreenFixtures.pageWords(),
                                ScreenFixtures.PAGE, ScreenFixtures.TOTAL_PAGES, ScreenFixtures.selectedIds(),
                                ExerciseWordSelectionView.FILTER_ALL)),

                // ExerciseReviewView
                screen("ExerciseReviewView#review(ExerciseDto)", EXERCISE_REVIEW,
                        () -> ExerciseReviewView.review(ScreenFixtures.exercise())),
                screen("ExerciseReviewView#reviewWithMessage(ExerciseDto,String)", EXERCISE_REVIEW,
                        () -> ExerciseReviewView.reviewWithMessage(ScreenFixtures.exercise(), "Готово")),

                // StudentDictionaryView
                screen("StudentDictionaryView#dictionary(int,List,int,int)", STUDENT_DICTIONARY,
                        () -> StudentDictionaryView.dictionary(1, ScreenFixtures.pageWords(), ScreenFixtures.PAGE,
                                ScreenFixtures.TOTAL_PAGES)),
                screen("StudentDictionaryView#empty(int)", STUDENT_DICTIONARY,
                        () -> StudentDictionaryView.empty(1)),

                // StudentReviewView (#102)
                screen("StudentReviewView#list(int,List,int,int)", STUDENT_REVIEW,
                        () -> StudentReviewView.list(1, ScreenFixtures.reviewWords(), ScreenFixtures.PAGE,
                                ScreenFixtures.TOTAL_PAGES)),
                screen("StudentReviewView#empty(int)", STUDENT_REVIEW,
                        () -> StudentReviewView.empty(1)),

                // StudentProgressView
                screen("StudentProgressView#progress(int,ProgressScreenModel)", STUDENT_PROGRESS,
                        () -> StudentProgressView.progress(1, ScreenFixtures.progressScreenModel())),
                screen("StudentProgressView#lessonDetail(int,LessonProgressDetails)", STUDENT_PROGRESS_LESSON,
                        () -> StudentProgressView.lessonDetail(1, ScreenFixtures.lessonProgressDetails())),

                // HelpView / VideoView (#113)
                screen("HelpView#reference()", ACTIVE, HelpView::reference),
                screen("HelpView#reference(int)", ACTIVE, () -> HelpView.reference(1)),
                screen("VideoView#menu(int)", Set.of(ChatState.ACTIVE, ChatState.ACCOUNT),
                        () -> VideoView.menu(1)),

                // AccountView
                screen("AccountView#profile(String,int)", ACCOUNT, () -> AccountView.profile("Анна", 2)),
                screen("AccountView#profile(int,String,int)", ACCOUNT, () -> AccountView.profile(1, "Анна", 2)),
                screen("AccountView#subscriptionsStub(int)", ACCOUNT, () -> AccountView.subscriptionsStub(1)),
                screen("AccountView#onboardingReview(int)", ACCOUNT, () -> AccountView.onboardingReview(1)),

                // SupportView
                screen("SupportView#thread(SupportThreadHistory)", SUPPORT,
                        () -> SupportView.thread(ScreenFixtures.history())),
                screen("SupportView#sent(SupportThreadHistory)", SUPPORT,
                        () -> SupportView.sent(ScreenFixtures.history())),

                // AdminView
                screen("AdminView#menu()", ADMIN_MENU, AdminView::menu),
                screen("AdminView#menuKeyboard()", ADMIN_MENU, AdminView::menuKeyboard),
                screen("AdminView#teachers(List)", ADMIN_TEACHERS,
                        () -> AdminView.teachers(ScreenFixtures.teachers())),
                screen("AdminView#teacher(String,List)", ADMIN_TEACHER_STUDENTS,
                        () -> AdminView.teacher("Анна", ScreenFixtures.students())),
                screen("AdminView#threads(List)", ADMIN_THREADS,
                        () -> AdminView.threads(ScreenFixtures.threadRows())),
                screen("AdminView#threadView(SupportThreadId,String,SupportThreadHistory)", ADMIN_THREAD_VIEW,
                        () -> AdminView.threadView(ScreenFixtures.threadId(), "Анна", ScreenFixtures.history())),
                screen("AdminView#feedback(ExerciseFeedbackOverview)", ADMIN_FEEDBACK,
                        () -> AdminView.feedback(ScreenFixtures.feedbackOverview())),

                // фабрики без кнопок
                ScreenCase.noButtons("ExerciseReviewView#remarkPrompt()", ExerciseReviewView::remarkPrompt),
                ScreenCase.noButtons("WordView#manualTranslationPrompt(Callback,String,PartOfSpeech)",
                        () -> WordView.manualTranslationPrompt(ScreenFixtures.callback(), "apple",
                                com.hydroyura.eta.dictionary.api.word.PartOfSpeech.NOUN)),
                ScreenCase.noButtons("WordView#notValidWord()", WordView::notValidWord),
                ScreenCase.noButtons("WordView#notValidTranslations()", WordView::notValidTranslations)
        );
    }

    static ScreenCase screen(String factory, Set<ChatState> states, Supplier<Object> render) {
        return new ScreenCase(factory, states, render, false);
    }

    /**
     * Запись каталога: канонический ключ фабрики, состояния, в которых экран показывается, и
     * рендер с фикстурами максимального набора кнопок.
     */
    record ScreenCase(String factory, Set<ChatState> states, Supplier<Object> render, boolean noButtons) {

        ScreenCase {
            states = Set.copyOf(states);
        }

        static ScreenCase noButtons(String factory, Supplier<Object> render) {
            return new ScreenCase(factory, Set.of(), render, true);
        }
    }
}
