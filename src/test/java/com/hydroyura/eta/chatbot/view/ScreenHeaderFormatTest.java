package com.hydroyura.eta.chatbot.view;

import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.view.exercise.ExerciseWordSelectionView;
import com.hydroyura.eta.chatbot.view.exercise.TopicSelectionView;
import com.hydroyura.eta.chatbot.view.menu.MenuView;
import com.hydroyura.eta.chatbot.view.students.StudentView;
import com.hydroyura.eta.chatbot.view.word.WordView;
import com.hydroyura.eta.dictionary.api.word.WordStatus;
import com.hydroyura.eta.shared.api.Glyphs;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Структурный гард формата заголовков и текстов экранов (issue #108, design D3/D6/D8.3, R21–R27/R34).
 *
 * <p>Без Spring: классифицирует все фабрики {@link ScreenCatalog} (значение базы ветки) на
 * {@code CLASS_A}/{@code CLASS_B}/{@code CLASS_C}/{@code MIXED_EXCEPTIONS}/{@code KEYBOARD_ONLY},
 * проверяет формат первой строки, префиксные маркеры, отсутствие суффиксных маркеров, лимиты
 * Telegram, отсутствие запрещённых английских подписей, captions/уведомления и рефлексией —
 * все {@code String}-константы {@link Messages}.</p>
 */
class ScreenHeaderFormatTest {

    private static final Set<String> CATALOG_GLYPHS = catalogGlyphs();

    private static final Pattern ALLOWED_LESSON_BUTTON_WITH_SEPARATOR = Pattern.compile(
            "(?:" + Pattern.quote(Glyphs.PLAY) + " Продолжить|" + Pattern.quote(Glyphs.LESSON_FINISH)
                    + " Завершить) · .+"
                    + "|" + Pattern.quote(Glyphs.DATE) + " \\d{2}\\.\\d{2}\\.\\d{4} · \\d+ мин · \\d+ слов");

    private static final List<String> FORBIDDEN_ENGLISH = List.of(
            "Start Lesson", "Details", "Exercise", "Back", "Noun", "Verb", "Adjective", "In progress",
            "Learned", "New", "All");

    private static final Set<String> KEYBOARD_ONLY = Set.of(
            "StudentView#optionsKeyboard(boolean,int)",
            "StudentView#levelKeyboard()",
            "StudentView#levelKeyboardWithBack(Optional)",
            "AdminView#menuKeyboard()");

    private static final Map<String, String> MIXED_EXCEPTIONS = mixedExceptions();

    private static final Set<String> CLASS_A = Set.of(
            "MenuView#activeMenu()",
            "MenuView#activeMenu(Integer)",
            "MenuView#activeMenu(TeacherInfo,Integer)",
            "MenuView#activeMenu(TeacherInfo,Integer,List)",
            "StudentView#studentsListMenu(List)",
            "StudentView#listEdit(int,List)",
            "StudentView#searchResults(List,int)",
            "StudentView#options(int,String,boolean,int)",
            "StudentView#optionsFresh(String,boolean,int)",
            "StudentView#studentDetails(int,StudentDetails)",
            "StudentView#studentDetailsFresh(StudentDetails)",
            "StudentDictionaryView#dictionary(int,List,int,int)",
            "ExerciseWordSelectionView#selection(int,List,int,int,Set,String)",
            "ExerciseWordSelectionView#selectionFresh(List,int,int,Set,String)",
            "TopicSelectionView#searchResults(int,List,int,int,String,AccessMarks)",
            "TopicSelectionView#searchResultsFresh(List,int,int,String,AccessMarks)",
            "TopicSelectionView#confirm(String,boolean,String)",
            "WordView#posMenu(String)",
            "WordView#posMenuEdit(int,String)",
            "WordView#wordConfirmation(String,PartOfSpeech,List)",
            "WordView#translationChoice(Callback,String,PartOfSpeech,List)",
            "LessonView#finishChoice(List)",
            "AccountView#profile(String,int)",
            "AccountView#profile(int,String,int)",
            "AdminView#menu()",
            "AdminView#teachers(List)",
            "AdminView#teacher(String,List)",
            "AdminView#threads(List)",
            "AdminView#threadView(SupportThreadId,String,SupportThreadHistory)",
            "AdminView#feedback(ExerciseFeedbackOverview)",
            "StudentReviewView#list(int,List,int,int)",
            "StudentProgressView#progress(int,ProgressScreenModel)",
            "StudentProgressView#lessonDetail(int,LessonProgressDetails)");

    private static final Set<String> CARD_FACTORIES = Set.of(
            "StudentView#options(int,String,boolean,int)",
            "StudentView#optionsFresh(String,boolean,int)",
            "StudentView#studentDetails(int,StudentDetails)",
            "StudentView#studentDetailsFresh(StudentDetails)",
            "WordView#posMenu(String)",
            "WordView#posMenuEdit(int,String)",
            "WordView#wordConfirmation(String,PartOfSpeech,List)",
            "WordView#translationChoice(Callback,String,PartOfSpeech,List)",
            "TopicSelectionView#confirm(String,boolean,String)",
            "AdminView#teacher(String,List)",
            "AdminView#threadView(SupportThreadId,String,SupportThreadHistory)",
            "StudentProgressView#lessonDetail(int,LessonProgressDetails)");

    private static final Set<String> CLASS_B = Set.of(
            "StudentView#deleteConfirmation(int,String,String)",
            "StudentView#studentNotFoundOrDeleted(int,List)",
            "StudentView#deletedStudentsList(int,List)",
            "StudentView#searchNothingFound()",
            "TopicSelectionView#searchPrompt(int,String)",
            "TopicSelectionView#searchPromptFresh(String)",
            "TopicSelectionView#searchNothingFound(int,String)",
            "TopicSelectionView#searchNothingFoundFresh(String)",
            "TopicSelectionView#invalid(String)",
            "ExerciseReviewView#review(ExerciseDto)",
            "StudentDictionaryView#empty(int)",
            "WordView#dedupPrompt(String,PartOfSpeech,List)",
            "WordView#notValidWord()",
            "WordView#notValidTranslations()",
            "LessonView#finishMenuWithKeyBoard(String,long,List,String)",
            "LessonView#finishMenuWithKeyBoard(String,long,List,String,Integer)",
            "LessonView#rateLimitExceeded()",
            "AccountView#subscriptionsStub(int)",
            "AccountView#onboardingReview(int)",
            "HelpView#reference()",
            "HelpView#reference(int)",
            "VideoView#menu(int)",
            "SupportView#thread(SupportThreadHistory)",
            "SupportView#sent(SupportThreadHistory)",
            "ExerciseWordSelectionView#warning(int)",
            "StudentReviewView#empty(int)");

    private static final Set<String> CLASS_C = Set.of(
            "ExerciseView#exerciseTypeEdit(int)",
            "ExerciseView#exerciseTypeUnavailable()",
            "ExerciseReviewView#remarkPrompt()",
            "TopicSelectionView#selfInput(int)",
            "TopicSelectionView#selfInputFresh()",
            "TopicSelectionView#thematicPromptFresh()",
            "StudentView#searchPrompt()");

    private static final Set<String> MESSAGE_A = Set.of(
            "TOPIC_TREE_ROOT", "TOPIC_TREE_NODE", "SEARCH_RESULTS_TITLE", "TOPIC_SEARCH_RESULTS",
            "TOPIC_CONFIRM", "STUDENTS_LIST_TITLE", "STUDENT_CARD_TITLE", "DICTIONARY_TITLE",
            "CHOOSE_LESSON_TO_FINISH", "REVIEW_HEADER", "PROGRESS_SCREEN", "PROGRESS_LESSON_DETAIL",
            "WORD_SELECTION_PROMPT", "ACCOUNT_PROFILE", "ADMIN_MENU", "ADMIN_TEACHERS_TITLE",
            "ADMIN_THREADS_TITLE", "ADMIN_FEEDBACK_HEADER", "DICTIONARY_PDF_CAPTION", "PROGRESS_PDF_CAPTION");

    private static final Set<String> MESSAGE_B = Set.of(
            "TOPIC_SEARCH", "TOPIC_INVALID", "CHECKING_TOPIC", "CANCELLED", "SEARCH_NOTHING_FOUND",
            "TRANSLATION_SUGGESTIONS_FAILED", "WORD_NOT_FOUND", "EXERCISE_NOT_FOUND", "EXERCISE_GENERATED",
            "GENERATING_EXERCISE", "TRANSLATING_WORD", "EXERCISE_PDF_ERROR", "EXERCISE_REVIEW_HEADER",
            "EXERCISE_FEEDBACK_SAVED_GOOD", "EXERCISE_FEEDBACK_SAVED_BAD", "EXERCISE_PUBLISHED_TEMPLATE",
            "EXERCISE_PDF_CAPTION", "EXERCISE_ANSWERS_PDF_CAPTION", "EXERCISE_ALREADY_PUBLISHED",
            "EXERCISE_STARTED_NOTIFICATION", "EXERCISE_COMPLETED_NOTIFICATION", "LLM_RATE_LIMIT_EXCEEDED",
            "ENTER_ANOTHER_NAME", "INVALID_INPUT", "LESSON_STARTED", "LESSON_RESUMED", "ACTIVE_LESSON_LINE",
            "NO_ACTIVE_LESSON", "LESSON_NOT_AVAILABLE", "STUDENT_ADDED", "STUDENT_DELETE_CONFIRM",
            "STUDENT_DELETE_LESSON_ACTIVE", "STUDENT_NOT_FOUND_OR_DELETED", "STUDENT_DELETED", "BUTTON_NOT_ACTIVE",
            "UNEXPECTED_ERROR", "WORD_ALREADY_EXISTS", "WORD_DEDUP_PROMPT", "WORD_UPDATED", "DICTIONARY_EMPTY",
            "GENERATING_DICTIONARY_PDF",
            "DICTIONARY_PDF_ERROR", "REVIEW_EMPTY", "PROGRESS_LEARNED_HEADER", "PROGRESS_LESSONS_HEADER",
            "PROGRESS_LESSON_NOT_FOUND", "PROGRESS_PDF_ERROR", "WORD_SELECTION_EMPTY_WARNING",
            "MATCHING_NOT_ENOUGH_PAIRS", "MATCHING_WORDS_REQUIRED", "WORD_POS_TRANSLATIONS", "SUBSCRIPTIONS_STUB",
            "ONBOARDING_REVIEW",
            "SUPPORT_ENTER", "SUPPORT_SENT", "SUPPORT_HISTORY_TRUNCATED", "ADMIN_TEACHERS_EMPTY",
            "ADMIN_THREADS_EMPTY", "ADMIN_FEEDBACK_EMPTY", "ADMIN_FEEDBACK_NO_BAD", "ADMIN_ACCESS_DENIED",
            "SUPPORT_ANSWER_PREFIX", "VIDEOS_MENU", "VIDEO_UNAVAILABLE", "VIDEO_CAPTION_REGISTRATION",
            "VIDEO_CAPTION_STUDENT", "VIDEO_CAPTION_LESSON", "VIDEO_CAPTION_EXERCISE", "VIDEO_CAPTION_ACCOUNT",
            "VIDEO_CAPTION_SUPPORT");

    private static final Set<String> MESSAGE_C = Set.of(
            "EXERCISE_TYPE_UNAVAILABLE", "EXERCISE_REMARK_UNAVAILABLE",
            "CHOOSE_EXERCISE_TYPE", "CHOOSE_EXERCISE_TYPE_HINT", "TOPIC_SELECTION", "TOPIC_UNAVAILABLE",
            "TOPIC_EMPTY", "TOPIC_TOO_LONG", "THEMATIC_TOPIC_PROMPT", "THEMATIC_TOPIC_EMPTY",
            "THEMATIC_TOPIC_TOO_LONG", "CHOOSE_STUDENT", "NOTHING_TO_CANCEL", "SEARCH_PROMPT",
            "TRANSLATION_PROMPT", "CHOOSE_POS", "EXERCISE_ENTER_ANSWER", "EXERCISE_REVIEW_HINT",
            "EXERCISE_REVIEW_HINT_NO_REMARK", "EXERCISE_REMARK_PROMPT", "EXERCISE_PASSED_LABEL",
            "EXERCISE_FAILED_LABEL", "CHOOSE_LEVEL", "CHOOSE_NEW_LEVEL", "ENTER_STUDENT_NAME",
            "ENTER_NEW_STUDENT_NAME", "ENTER_YOUR_NAME", "ENTER_TRANSLATIONS", "ENTER_WORD_IN_ENGLISH",
            "ENTER_EXERCISE_TOPIC", "ENTER_EXERCISE_GRAMMAR", "LESSON", "LESSON_INSTRUCTION",
            "ACTIVE_LESSONS_MORE", "NO_STUDENTS", "UNKNOWN_COMMAND", "ALREADY_REGISTERED",
            "COMMAND_AVAILABLE_FROM_MAIN_MENU", "USE_BUTTONS_BELOW", "PLEASE_SEND_TEXT", "WELCOME",
            "REVIEW_WORD_LINE", "PROGRESS_RANGE", "PROGRESS_RANGE_ALL_TIME", "PROGRESS_LEARNED_EMPTY",
            "PROGRESS_LESSONS_EMPTY", "PROGRESS_WORD_LINE", "PROGRESS_LESSON_LINE",
            "PROGRESS_LESSON_DETAIL_EMPTY", "PAGE_INDICATOR", "ACCOUNT_HINT", "SUPPORT_HINT",
            "SUPPORT_MESSAGE_VALIDATION_FAILED", "ADMIN_MENU_HINT", "ADMIN_TEACHERS_HINT",
            "ADMIN_TEACHER_STUDENTS_HINT", "ADMIN_THREADS_HINT", "ADMIN_THREAD_VIEW_HINT",
            "ADMIN_FEEDBACK_HINT", "ADMIN_FEEDBACK_TRUNCATED", "ADMIN_THREAD_NOT_FOUND", "TOPIC_SELF_INPUT");

    private static final Map<String, String> MESSAGE_EXCEPTIONS = Map.of(
            "FILL_IN_THE_BLANK", "английская метка типа упражнения (R29: совпадает с ExerciseType.label())",
            "MULTIPLE_CHOICE", "английская метка типа упражнения (R29)",
            "OPEN_CLOZE", "английская метка типа упражнения (R29)",
            "SENTENCE_TRANSFORMATION", "английская метка типа упражнения (R29)",
            "MATCHING", "английская метка типа упражнения (R29)",
            "PREMIUM_REQUIRED", "отказ по тарифу: первая строка содержит предложение с точкой (design F4/Q10)");

    @Test
    void everyCatalogFactoryShouldBeClassifiedExactlyOnce() {
        var catalogKeys = ScreenCatalog.cases().stream().map(ScreenCatalog.ScreenCase::factory)
                .collect(java.util.stream.Collectors.toCollection(TreeSet::new));
        var classified = new ArrayList<String>();
        classified.addAll(KEYBOARD_ONLY);
        classified.addAll(MIXED_EXCEPTIONS.keySet());
        classified.addAll(CLASS_A);
        classified.addAll(CLASS_B);
        classified.addAll(CLASS_C);

        assertThat(classified).doesNotHaveDuplicates();
        assertThat(classified).containsExactlyInAnyOrderElementsOf(catalogKeys);
        assertThat(MIXED_EXCEPTIONS.values()).allSatisfy(reason -> assertThat(reason).isNotBlank());
        assertThat(KEYBOARD_ONLY).hasSize(4);
    }

    @Test
    void classAAndBAndCShouldFollowHeaderFormat() {
        var violations = new ArrayList<String>();
        for (var screenCase : ScreenCatalog.cases()) {
            var key = screenCase.factory();
            var rendered = screenCase.render().get();
            if (KEYBOARD_ONLY.contains(key)) {
                violations.addAll(keyboardOnlyViolations(key, rendered));
                continue;
            }
            if (MIXED_EXCEPTIONS.containsKey(key)) {
                violations.addAll(markerAndLimitViolations(key, rendered));
                continue;
            }
            var texts = textsOf(rendered);
            assertThat(texts).as("экран %s должен иметь текст", key).isNotEmpty();
            var firstLine = firstLineOf(texts.getFirst());
            if (CLASS_A.contains(key)) {
                violations.addAll(classAViolations(key, firstLine));
                if (CARD_FACTORIES.contains(key)) {
                    assertThat(isCard(firstLine)).as("карточка %s: '%s'", key, firstLine).isTrue();
                }
            } else if (CLASS_B.contains(key)) {
                violations.addAll(classBViolations(key, firstLine));
            } else if (CLASS_C.contains(key)) {
                if (startsWithCatalogGlyph(firstLine)) {
                    violations.add(key + ": класс C не должен начинаться с маркера: '" + firstLine + "'");
                }
            } else {
                violations.add(key + ": не классифицирован");
            }
            violations.addAll(markerAndLimitViolations(key, rendered));
        }
        assertThat(violations).as("нарушения формата экранов:\n%s", String.join("\n", violations)).isEmpty();
    }

    @Test
    void screensShouldNotContainForbiddenEnglishLabelsOrMarkup() {
        for (var screenCase : ScreenCatalog.cases()) {
            var rendered = screenCase.render().get();
            var all = new ArrayList<String>();
            all.addAll(textsOf(rendered));
            all.addAll(labelsOf(rendered));
            for (var value : all) {
                assertThat(englishViolations(value)).as("%s: запрещённые английские подписи в '%s'",
                        screenCase.factory(), value).isEmpty();
                assertThat(value).as("%s: HTML/Markdown разметка", screenCase.factory())
                        .doesNotContain("<b>", "<i>", "**");
            }
        }
    }

    @Test
    void forbiddenEnglishGuardShouldDetectTranslatedLabels() {
        for (var forbidden : FORBIDDEN_ENGLISH) {
            assertThat(englishViolations(Glyphs.SEARCH + " " + forbidden))
                    .as("гард должен ловить английскую подпись '%s'", forbidden).isNotEmpty();
        }
        assertThat(englishViolations(Buttons.DETAILS)).isEmpty();
        assertThat(englishViolations(Buttons.EXERCISE)).isEmpty();
        assertThat(englishViolations(WordView.statusLabel(WordStatus.IN_PROGRESS))).isEmpty();
        assertThat(englishViolations("Все")).isEmpty();
    }

    @Test
    void captionsAndNotificationsShouldUseHeaderFormat() {
        assertThat(Messages.EXERCISE_PDF_CAPTION).isEqualTo(Glyphs.EXERCISE + " Упражнение");
        assertThat(Messages.EXERCISE_ANSWERS_PDF_CAPTION)
                .isEqualTo(Glyphs.CONFIRM + " Ответы (для учителя)");
        assertThat(Messages.DICTIONARY_PDF_CAPTION.formatted("Анна"))
                .isEqualTo(Glyphs.DICTIONARY + " Словарь: Анна");

        for (var value : List.of(Messages.EXERCISE_PDF_CAPTION, Messages.EXERCISE_ANSWERS_PDF_CAPTION,
                Messages.DICTIONARY_PDF_CAPTION.formatted("Анна"), Messages.EXERCISE_STARTED_NOTIFICATION.formatted(
                        "Анна"), Messages.EXERCISE_COMPLETED_NOTIFICATION.formatted("Анна", 80, "зачтено"))) {
            assertThat(value.getBytes(StandardCharsets.UTF_8).length).isLessThanOrEqualTo(1024);
            var firstLine = firstLineOf(value);
            assertThat(startsWithCatalogGlyph(firstLine)).as("caption/уведомление: '%s'", firstLine).isTrue();
            assertThat(firstLine).doesNotEndWith("!").doesNotEndWith(".");
            assertThat(afterGlyph(firstLine)).matches("[А-ЯA-Z].*");
            assertThat(firstLine).doesNotContain("!").doesNotContain(".");
        }
    }

    @Test
    void messagesConstantsShouldAllBeClassified() {
        var constants = messageConstants();
        var classified = new HashSet<String>();
        classified.addAll(MESSAGE_A);
        classified.addAll(MESSAGE_B);
        classified.addAll(MESSAGE_C);
        classified.addAll(MESSAGE_EXCEPTIONS.keySet());

        assertThat(MESSAGE_A).doesNotContainAnyElementsOf(MESSAGE_B);
        assertThat(MESSAGE_A).doesNotContainAnyElementsOf(MESSAGE_C);
        assertThat(MESSAGE_B).doesNotContainAnyElementsOf(MESSAGE_C);
        assertThat(classified).containsExactlyInAnyOrderElementsOf(constants.keySet());
        for (var name : MESSAGE_EXCEPTIONS.keySet()) {
            assertThat(constants).as("исключение Messages.%s", name).containsKey(name);
            assertThat(MESSAGE_EXCEPTIONS.get(name)).isNotBlank();
        }

        var violations = new ArrayList<String>();
        for (var name : MESSAGE_A) {
            violations.addAll(classAViolations("Messages." + name, firstLineOf(normalize(constants.get(name)))));
        }
        for (var name : MESSAGE_B) {
            violations.addAll(classBViolations("Messages." + name, firstLineOf(normalize(constants.get(name)))));
        }
        for (var name : MESSAGE_C) {
            var firstLine = firstLineOf(normalize(constants.get(name)));
            if (startsWithCatalogGlyph(firstLine)) {
                violations.add("Messages." + name + ": класс C начинается с маркера: '" + firstLine + "'");
            }
        }
        assertThat(violations).as("нарушения формата констант Messages:\n%s", String.join("\n", violations))
                .isEmpty();
    }

    @Test
    void editAndNewScreensShouldHaveIdenticalTexts() {
        assertThat(textOf(MenuView.activeMenu())).isEqualTo(textOf(MenuView.activeMenuWithMessage(null)));
        assertThat(textOf(StudentView.options(1, "Анна", true, 3)))
                .isEqualTo(textOf(StudentView.optionsFresh("Анна", true, 3)));
        assertThat(textOf(StudentView.studentDetails(1, ScreenFixtures.studentDetails())))
                .isEqualTo(textOf(StudentView.studentDetailsFresh(ScreenFixtures.studentDetails())));
        assertThat(textOf(TopicSelectionView.searchResults(1, ScreenFixtures.topicButtons(),
                ScreenFixtures.PAGE, ScreenFixtures.TOTAL_PAGES, "present", TopicSelectionView.AccessMarks.NONE)))
                .isEqualTo(textOf(TopicSelectionView.searchResultsFresh(ScreenFixtures.topicButtons(),
                        ScreenFixtures.PAGE, ScreenFixtures.TOTAL_PAGES, "present",
                        TopicSelectionView.AccessMarks.NONE)));
        assertThat(textOf(TopicSelectionView.searchPrompt(1, "present")))
                .isEqualTo(textOf(TopicSelectionView.searchPromptFresh("present")));
    }

    @Test
    void lessonButtonTemplatesShouldKeepSeparator() {
        assertThat(Buttons.RESUME_LESSON_FOR).isEqualTo(Glyphs.PLAY + " Продолжить · %s");
        assertThat(Buttons.FINISH_LESSON_FOR).isEqualTo(Glyphs.LESSON_FINISH + " Завершить · %s");
    }

    @Test
    void premiumRequiredMessageShouldMatchMark() {
        assertThat(Messages.PREMIUM_REQUIRED).startsWith(Glyphs.PREMIUM + " ")
                .contains(Buttons.ACCOUNT, Buttons.SUBSCRIPTIONS);
    }

    @Test
    void matchingNotEnoughPairsNoticeShouldBeClassB() {
        var result = ExerciseWordSelectionView.selectionWithNotice(1,
                Messages.MATCHING_NOT_ENOUGH_PAIRS.formatted(3, 4), ScreenFixtures.pageWords(),
                ScreenFixtures.PAGE, ScreenFixtures.TOTAL_PAGES, ScreenFixtures.selectedIds(),
                ExerciseWordSelectionView.FILTER_ALL);
        var text = textOf(result);
        var firstLine = firstLineOf(text);

        assertThat(firstLine).isEqualTo(Glyphs.WARNING + " Для Matching нужно минимум 4 пары «слово — перевод»");
        assertThat(classBViolations("selectionWithNotice", firstLine)).isEmpty();
        assertThat(markerAndLimitViolations("selectionWithNotice", result)).isEmpty();
    }

    @Test
    void headerFormatGuardShouldDetectRegressions() {
        assertThat(classAViolations("synthetic", "Главное меню")).isNotEmpty();
        assertThat(classAViolations("synthetic", Glyphs.MAIN_MENU + " Главное меню")).isNotEmpty();
        assertThat(classAViolations("synthetic", Glyphs.MAIN_MENU + " Главное меню.")).isNotEmpty();
        assertThat(classAViolations("synthetic", Glyphs.MAIN_MENU + " Главное меню:")).isEmpty();

        assertThat(classBViolations("synthetic", Glyphs.CONFIRM + " Готово!")).isNotEmpty();
        assertThat(classBViolations("synthetic", Glyphs.CONFIRM + " Готово.")).isNotEmpty();
        assertThat(classBViolations("synthetic", Glyphs.CONFIRM + " Готово")).isEmpty();

        assertThat(markerViolations("synthetic", "Анна " + Glyphs.ADMIN)).isNotEmpty();
        assertThat(markerViolations("synthetic", Glyphs.ADMIN + "  Анна")).isNotEmpty();
        assertThat(markerViolations("synthetic", Glyphs.ADMIN + " Анна")).isEmpty();
    }

    private static List<String> englishViolations(String value) {
        var violations = new ArrayList<String>();
        for (var forbidden : FORBIDDEN_ENGLISH) {
            if (value.contains(forbidden)) {
                violations.add("запрещённая английская подпись '" + forbidden + "' в '" + value + "'");
            }
        }
        return violations;
    }

    private static List<String> classAViolations(String key, String firstLine) {
        var violations = new ArrayList<String>();
        if (!startsWithCatalogGlyph(firstLine)) {
            violations.add(key + ": класс A должен начинаться с глифа каталога: '" + firstLine + "'");
            return violations;
        }
        var rest = afterGlyph(firstLine);
        if (rest.isEmpty() || !Character.isUpperCase(rest.codePointAt(0))) {
            violations.add(key + ": класс A должен начинаться с заглавной буквы: '" + firstLine + "'");
        }
        var colon = rest.indexOf(':');
        if (colon < 0) {
            violations.add(key + ": класс A без ':' в заголовке: '" + firstLine + "'");
            return violations;
        }
        var title = rest.substring(0, colon);
        var value = rest.substring(colon + 1);
        if (title.isBlank() || title.contains(".") || title.contains("!") || title.endsWith(" ")) {
            violations.add(key + ": заголовок класса A некорректен: '" + firstLine + "'");
        }
        if (!value.isEmpty() && !value.startsWith(" ")) {
            violations.add(key + ": после ':' в карточке нужен пробел: '" + firstLine + "'");
        }
        if (value.endsWith(".") || value.endsWith("!")) {
            violations.add(key + ": завершающая пунктуация класса A: '" + firstLine + "'");
        }
        return violations;
    }

    private static List<String> classBViolations(String key, String firstLine) {
        var violations = new ArrayList<String>();
        if (!startsWithCatalogGlyph(firstLine)) {
            violations.add(key + ": класс B должен начинаться с глифа каталога: '" + firstLine + "'");
            return violations;
        }
        var rest = afterGlyph(firstLine);
        if (rest.isEmpty() || !Character.isUpperCase(rest.codePointAt(0))) {
            violations.add(key + ": класс B должен начинаться с заглавной буквы: '" + firstLine + "'");
        }
        if (firstLine.endsWith("!") || firstLine.endsWith(".")) {
            violations.add(key + ": класс B не должен завершаться '!' или '.': '" + firstLine + "'");
        }
        if (firstLine.contains("!") || firstLine.contains(".")) {
            violations.add(key + ": первая строка класса B содержит '!' или '.': '" + firstLine + "'");
        }
        return violations;
    }

    private static List<String> keyboardOnlyViolations(String key, Object rendered) {
        var violations = new ArrayList<String>();
        var labels = labelsOf(rendered);
        if (labels.isEmpty()) {
            violations.add(key + ": KEYBOARD_ONLY без кнопок");
        }
        for (var label : labels) {
            violations.addAll(markerViolations(key, label));
        }
        return violations;
    }

    private static List<String> markerAndLimitViolations(String key, Object rendered) {
        var violations = new ArrayList<String>();
        for (var label : labelsOf(rendered)) {
            violations.addAll(markerViolations(key, label));
            if (label.getBytes(StandardCharsets.UTF_8).length > 64) {
                violations.add(key + ": подпись кнопки длиннее 64 байт: '" + label + "'");
            }
            if (label.contains(" · ") && !ALLOWED_LESSON_BUTTON_WITH_SEPARATOR.matcher(label).matches()) {
                violations.add(key + ": '·' как разделитель в подписи кнопки: '" + label + "'");
            }
        }
        for (var text : textsOf(rendered)) {
            if (text.length() > 4096) {
                violations.add(key + ": текст экрана длиннее 4096 символов");
            }
            for (var line : text.split("\n", -1)) {
                violations.addAll(markerViolations(key, line));
                if (line.contains(" · ")) {
                    violations.add(key + ": '·' как разделитель в тексте экрана: '" + line + "'");
                }
            }
        }
        return violations;
    }

    private static List<String> markerViolations(String key, String line) {
        var violations = new ArrayList<String>();
        var trimmed = line.stripTrailing();
        if (!CATALOG_GLYPHS.contains(trimmed)) {
            for (var glyph : CATALOG_GLYPHS) {
                if (trimmed.endsWith(glyph)) {
                    violations.add(key + ": маркер в конце строки: '" + line + "'");
                    break;
                }
            }
        }
        if (startsWithCatalogGlyph(line)) {
            var glyph = longestGlyphPrefix(line);
            if (!line.equals(glyph)) {
                if (!line.startsWith(glyph + " ") || line.startsWith(glyph + "  ")) {
                    violations.add(key + ": после префиксного маркера должен быть ровно один пробел: '" + line + "'");
                }
            }
        } else if (!line.isEmpty() && startsWithAnyGlyphWithoutSpace(line)) {
            violations.add(key + ": после префиксного маркера нужен пробел: '" + line + "'");
        }
        if (line.startsWith("●")) {
            violations.add(key + ": устаревший маркер '●': '" + line + "'");
        }
        return violations;
    }

    private static boolean isCard(String firstLine) {
        if (!startsWithCatalogGlyph(firstLine)) {
            return false;
        }
        var rest = afterGlyph(firstLine);
        var colon = rest.indexOf(": ");
        return colon > 0 && !rest.substring(0, colon).contains(".")
                && colon + 2 < rest.length();
    }

    private static String afterGlyph(String line) {
        var glyph = longestGlyphPrefix(line);
        if (glyph == null) {
            return "";
        }
        return line.length() > glyph.length() + 1 ? line.substring(glyph.length() + 1) : "";
    }

    private static String longestGlyphPrefix(String line) {
        return CATALOG_GLYPHS.stream()
                .filter(glyph -> line.equals(glyph) || line.startsWith(glyph + " "))
                .max(java.util.Comparator.comparingInt(String::length))
                .orElse(null);
    }

    private static boolean startsWithCatalogGlyph(String line) {
        return longestGlyphPrefix(line) != null;
    }

    private static boolean startsWithAnyGlyphWithoutSpace(String line) {
        return CATALOG_GLYPHS.stream().anyMatch(line::startsWith);
    }

    private static String firstLineOf(String text) {
        return text.split("\n", -1)[0];
    }

    private static String normalize(String template) {
        return template.replace("%%", "%").replace("%s", "Текст").replace("%d", "1");
    }

    private static Map<String, String> mixedExceptions() {
        var map = new LinkedHashMap<String, String>();
        map.put("MenuView#activeMenuWithMessage(String)", "статус перед заголовком главного меню");
        map.put("MenuView#activeMenuWithMessage(String,TeacherInfo)",
                "статус перед заголовком главного меню");
        map.put("MenuView#activeMenuWithMessage(String,TeacherInfo,List)",
                "статус перед заголовком главного меню");
        map.put("MenuView#activeMenuWithMessage(String,TeacherInfo,List,List)",
                "статус перед заголовком главного меню");
        map.put("ExerciseReviewView#reviewWithMessage(ExerciseDto,String)",
                "статус перед экраном ревью");
        map.put("LessonView#lessonKeyboard(String)", "сообщение вызывающего перехода + reply-клавиатура");
        map.put("LessonView#lessonKeyboard(String,Integer)",
                "сообщение вызывающего перехода + reply-клавиатура");
        map.put("TopicSelectionView#customPrompt(String)", "сообщение перехода + клавиатура отмены");
        map.put("TopicSelectionView#thematicPrompt(String)", "сообщение перехода + клавиатура пропуска");
        map.put("TopicSelectionView#tree(int,String,List,int,int,String,String,AccessMarks)",
                "заголовок формирует TopicFlowSupport.renderTree");
        map.put("WordView#rateLimitExceededPos(int)", "предупреждение + POS-клавиатура");
        map.put("WordView#manualTranslationPrompt(Callback,String,PartOfSpeech)",
                "карточка + предупреждение + инструкция");
        map.put("ExerciseWordSelectionView#selectionWithNotice(int,String,List,int,int,Set,String)",
                "notice от перехода (класс B) + экран выбора слов (класс A)");
        return Map.copyOf(map);
    }

    private static Map<String, String> messageConstants() {
        var result = new TreeMap<String, String>();
        for (var field : Messages.class.getDeclaredFields()) {
            if (!Modifier.isStatic(field.getModifiers()) || field.getType() != String.class) {
                continue;
            }
            try {
                result.put(field.getName(), (String) field.get(null));
            } catch (IllegalAccessException exception) {
                throw new AssertionError(exception);
            }
        }
        return result;
    }

    private static Set<String> catalogGlyphs() {
        var glyphs = new HashSet<String>();
        for (var field : Glyphs.class.getDeclaredFields()) {
            if (!Modifier.isStatic(field.getModifiers()) || field.getType() != String.class) {
                continue;
            }
            try {
                glyphs.add((String) field.get(null));
            } catch (IllegalAccessException exception) {
                throw new AssertionError(exception);
            }
        }
        return glyphs;
    }

    private static List<String> textsOf(Object rendered) {
        var texts = new ArrayList<String>();
        if (rendered instanceof ActionResult result) {
            switch (result) {
                case ActionResult.TextResponse(var text, var cleanup) -> texts.add(text);
                case ActionResult.TextWithInlineKeyboard(var text, var keyboard, var cleanup) -> texts.add(text);
                case ActionResult.TextWithReplyKeyboard(var text, var keyboard, var cleanup) -> texts.add(text);
                case ActionResult.EditMessageText(var id, var text, var keyboard) -> texts.add(text);
                case ActionResult.DeleteMessage ignored -> {
                }
                case ActionResult.SendDocument ignored -> {
                }
                case ActionResult.SendDocuments(var documents, var text, var keyboard) -> texts.add(text);
                case ActionResult.SendVideo ignored -> {
                }
                case ActionResult.TextMessages(var messages) -> messages.forEach(message -> texts.add(message.text()));
            }
        }
        return texts;
    }

    private static List<String> labelsOf(Object rendered) {
        var labels = new ArrayList<String>();
        if (rendered instanceof ActionResult result) {
            switch (result) {
                case ActionResult.TextResponse ignored -> {
                }
                case ActionResult.TextWithInlineKeyboard(var text, var keyboard, var cleanup) ->
                        addInline(labels, keyboard);
                case ActionResult.TextWithReplyKeyboard(var text, var keyboard, var cleanup) ->
                        addReply(labels, keyboard);
                case ActionResult.EditMessageText(var id, var text, var keyboard) -> addInline(labels, keyboard);
                case ActionResult.DeleteMessage ignored -> {
                }
                case ActionResult.SendDocument ignored -> {
                }
                case ActionResult.SendDocuments(var documents, var text, var keyboard) -> addInline(labels, keyboard);
                case ActionResult.SendVideo ignored -> {
                }
                case ActionResult.TextMessages(var messages) -> messages.forEach(
                        message -> addInline(labels, message.keyboard()));
            }
        } else if (rendered instanceof List<?> rows) {
            for (var row : rows) {
                for (var cell : (List<?>) row) {
                    if (cell instanceof ActionResult.InlineButton button) {
                        labels.add(button.text());
                    } else if (cell instanceof String text) {
                        labels.add(text);
                    }
                }
            }
        }
        return labels;
    }

    private static void addInline(List<String> labels, List<List<ActionResult.InlineButton>> keyboard) {
        if (keyboard == null) {
            return;
        }
        keyboard.forEach(row -> row.forEach(button -> labels.add(button.text())));
    }

    private static void addReply(List<String> labels, List<List<String>> keyboard) {
        if (keyboard == null) {
            return;
        }
        keyboard.forEach(labels::addAll);
    }

    private static String textOf(ActionResult result) {
        return switch (result) {
            case ActionResult.TextResponse(var text, var cleanup) -> text;
            case ActionResult.TextWithInlineKeyboard(var text, var keyboard, var cleanup) -> text;
            case ActionResult.TextWithReplyKeyboard(var text, var keyboard, var cleanup) -> text;
            case ActionResult.EditMessageText(var id, var text, var keyboard) -> text;
            case ActionResult.DeleteMessage ignored -> "";
            case ActionResult.SendDocument ignored -> "";
            case ActionResult.SendDocuments(var documents, var text, var keyboard) -> text;
            case ActionResult.SendVideo ignored -> "";
            case ActionResult.TextMessages(var messages) -> messages.getFirst().text();
        };
    }
}
