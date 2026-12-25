package com.hydroyura.eta.chatbot.view;

import com.hydroyura.eta.chatbot.application.config.StateMachineTestHarness;
import com.hydroyura.eta.chatbot.application.statemachine.StateMachine;
import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.action.CallbackData;
import com.hydroyura.eta.chatbot.domain.chat.ChatState;
import java.io.File;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.ParameterizedType;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Структурный гард R10 «показанная кнопка ⇒ обработчик в состоянии» (issue #151, design D8).
 *
 * <p>Проверки (без Spring, на production-сборке стейт-машины):</p>
 * <ol>
 * <li><b>Полнота каталога по view-слою.</b> Обход {@code src/main/java/.../chatbot/view/**},
 * загрузка классов через {@code Class.forName} (скомпилированный {@code target/classes} на
 * test-classpath; рабочий каталог — корень проекта), рекурсивный обход вложенных классов.
 * Отбираются {@code public static} не-synthetic/non-bridge методы с generic-возвращаемым типом
 * {@code ActionResult} (или подтип), {@code List<List<InlineButton>>} или {@code List<List<String>>}.
 * Каждая такая фабрика обязана быть в {@link ScreenCatalog} либо в {@link ScreenCatalog#EXCEPTIONS}
 * с непустым обоснованием; устаревшие записи — нарушение.</li>
 * <li><b>Обработчики.</b> Для каждого варианта экрана и каждого его состояния inline-кнопка
 * обязана иметь callback-переход по префиксу, reply-кнопка — button-переход и входить в
 * {@link Buttons#REPLY_BUTTONS}. Извлечение кнопок — исчерпывающий {@code switch} по sealed
 * {@link ActionResult}.</li>
 * <li><b>Default-ответы.</b> Для всех 36 состояний кнопки {@code defaultResponses[state]}
 * обрабатываются в самом состоянии.</li>
 * <li><b>Reply-кнопки.</b> Каждый текст {@link Buttons#REPLY_BUTTONS} известен машине
 * ({@code isKnownButton}).</li>
 * <li><b>noButtons-варианты.</b> Подтверждение отсутствия кнопок.</li>
 * </ol>
 *
 * <p><b>Ограничения гарда</b> (не записи {@code EXCEPTIONS}, см. Javadoc {@link ScreenCatalog}):
 * E1 — легаси reply-кнопки главного меню (только распознавание/регистрация); E2 — payload
 * композитных переходов (проверяется только префикс, запасные ответы {@code CallbackDispatcher}
 * не меняются); E3 — устаревшие сообщения вне активного inline-меню (#131). Статически не
 * ловится случай «экран показан в состоянии, не указанном в каталоге» — его закрывает
 * runtime-проверка показанных кнопок в bot-e2e (design D9).</p>
 */
class ScreenButtonHandlerGuardTest {

    private static final Path VIEW_SOURCES = Path.of("src", "main", "java", "com", "hydroyura", "eta", "chatbot",
            "view");

    private static final String VIEW_PACKAGE = "com.hydroyura.eta.chatbot.view";

    private static final int GOLDEN_FACTORIES = 82;

    private final StateMachine stateMachine = new StateMachineTestHarness()
            .build(new DefaultResponsesConfig().defaultResponses());

    @Test
    void catalogShouldCoverEveryViewFactory() throws Exception {
        var classes = loadViewClasses();
        var catalogKeys = catalogKeys();

        var violations = completenessViolations(classes, catalogKeys, ScreenCatalog.EXCEPTIONS);

        assertThat(violations)
                .as("нарушения полноты каталога экранов:\n%s", String.join("\n", violations))
                .isEmpty();
        assertThat(factoryKeys(classes)).as("найдено фабрик view-слоя").hasSize(GOLDEN_FACTORIES);
        assertThat(catalogKeys).as("записей каталога").hasSize(GOLDEN_FACTORIES);
        assertThat(ScreenCatalog.cases().size()).isEqualTo(GOLDEN_FACTORIES);
        assertThat(ScreenCatalog.EXCEPTIONS).isEmpty();
    }

    @Test
    void everyButtonOnEveryScreenShouldHaveHandlerInItsState() {
        var violations = buttonViolations(ScreenCatalog.cases(), stateMachine);

        assertThat(violations)
                .as("кнопки без обработчика в состоянии:\n%s", String.join("\n", violations))
                .isEmpty();
    }

    @Test
    void defaultResponsesButtonsShouldBeHandledInTheirOwnState() {
        var defaults = new DefaultResponsesConfig().defaultResponses();
        var cases = defaults.entrySet().stream()
                .map(entry -> ScreenCatalog.screen("defaultResponses[" + entry.getKey() + "]",
                        Set.of(entry.getKey()), () -> entry.getValue()))
                .toList();

        var violations = buttonViolations(cases, stateMachine);

        assertThat(violations)
                .as("кнопки default-ответов без обработчика:\n%s", String.join("\n", violations))
                .isEmpty();
    }

    @Test
    void everyReplyButtonTextShouldBeRecognisedAndRegistered() {
        for (var text : Buttons.REPLY_BUTTONS) {
            assertThat(stateMachine.isKnownButton(text)).as("reply-кнопка '%s' известна машине", text).isTrue();
        }
        assertThat(Buttons.REPLY_BUTTONS).hasSize(6);
        assertThat(stateMachine.hasButton(ChatState.ACTIVE, Buttons.NEW_STUDENT)).isTrue();
        assertThat(stateMachine.hasButton(ChatState.STUDENTS_LIST, Buttons.NEW_STUDENT)).isTrue();
    }

    @Test
    void noButtonsScreensShouldReallyHaveNoButtons() {
        var noButtonsCases = ScreenCatalog.cases().stream()
                .filter(ScreenCatalog.ScreenCase::noButtons)
                .toList();

        assertThat(noButtonsCases).as("noButtons-вариантов").hasSizeGreaterThanOrEqualTo(4);
        var violations = buttonViolations(noButtonsCases, stateMachine);
        assertThat(violations)
                .as("noButtons-экраны с кнопками:\n%s", String.join("\n", violations))
                .isEmpty();
    }

    @Test
    void maximalFixturesShouldIncludeAllConditionalButtons() {
        var data = new ArrayList<String>();
        for (var key : List.of(
                "StudentDictionaryView#dictionary(int,List,int,int)",
                "StudentView#studentDetails(int,StudentDetails)",
                "StudentProgressView#progress(int,ProgressScreenModel)",
                "TopicSelectionView#tree(int,String,List,int,int,String,String,AccessMarks)",
                "TopicSelectionView#searchResults(int,List,int,int,String,AccessMarks)",
                "TopicSelectionView#confirm(String,boolean,String)",
                "ExerciseWordSelectionView#selection(int,List,int,int,Set,String)",
                "StudentView#searchResults(List,int)",
                "AdminView#teachers(List)",
                "AdminView#threads(List)",
                "MenuView#activeMenu(TeacherInfo,Integer,List)",
                "MenuView#activeMenuWithMessage(String,TeacherInfo,List,List)",
                "VideoView#menu(int)",
                "HelpView#reference()",
                "HelpView#reference(int)",
                "LessonView#finishChoice(List)")) {
            data.addAll(inlineCallbackData(caseByKey(key)));
        }

        assertThat(data).anyMatch(value -> value.startsWith("wdreset:"));
        assertThat(data).contains("wdpg:prev", "wdpg:next");
        assertThat(data).contains("topicsearch", "topicself");
        assertThat(data).anyMatch(value -> value.startsWith("topicnav:"));
        assertThat(data).anyMatch(value -> value.startsWith("topic:"));
        assertThat(data).anyMatch(value -> value.startsWith("topiccatalog:"));
        assertThat(data).contains("topicpg:prev", "topicpg:next");
        assertThat(data).anyMatch(value -> value.startsWith("exword:"));
        assertThat(data).anyMatch(value -> value.startsWith("exfilter:"));
        assertThat(data).contains("expg:prev", "expg:next", "exdone", "exselback");
        assertThat(data).anyMatch(value -> value.startsWith("lesson:resume:"));
        assertThat(data).anyMatch(value -> value.startsWith("lesson:finish:"));
        assertThat(data).contains("mainmenu:list", "mainmenu:new", "mainmenu:find", "mainmenu:account");
        assertThat(data).contains("videos:menu", "videos:back", "mainmenu:main");
        assertThat(data).contains("videos:registration", "videos:student", "videos:lesson", "videos:exercise",
                "videos:account", "videos:support");
        assertThat(data).contains("progress", "prpdf", "prback",
                "prperiod:7d", "prperiod:30d", "prperiod:all", "prpg:prev", "prpg:next");
        assertThat(data).anyMatch(value -> value.startsWith("prlesson:"));
    }

    @Test
    void reflectionShouldIgnoreNonScreenMethodsAndNestedClasses() throws Exception {
        var keys = factoryKeys(loadViewClasses());

        assertThat(keys).hasSize(GOLDEN_FACTORIES);
        assertThat(keys).doesNotContain(
                "ExerciseWordSelectionView#applyFilter(Set,String)",
                "ViewUtils#pageSlice(List,int,int)",
                "WordView#posLabel(PartOfSpeech)",
                "WordView#statusLabel(WordStatus)",
                "WordView#fromCallback(String)",
                "ExerciseWordSelectionView#filterFromPayload(String)",
                "Buttons#getReplyButtons()",
                "MenuCommands#contains(String)");
    }

    @Test
    void selfCheckShouldDetectButtonWithoutHandler() {
        var inlineResult = new ActionResult.TextWithInlineKeyboard("самопроверка", List.of(List.of(
                new ActionResult.InlineButton("self", "selfcheck:x"))));
        var replyResult = new ActionResult.TextWithReplyKeyboard("самопроверка", List.of(List.of("selfcheck")), null);
        var synthetic = ScreenCatalog.screen("SyntheticView#screen()", Set.of(ChatState.ACTIVE),
                () -> List.of(inlineResult, replyResult));

        var violations = buttonViolations(List.of(synthetic), stateMachine);

        assertThat(violations).hasSize(2);
        assertThat(violations).anySatisfy(violation -> assertThat(violation)
                .contains("SyntheticView#screen()").contains("ACTIVE").contains("selfcheck"));
    }

    @Test
    void selfCheckShouldDetectMissingCatalogEntry() throws Exception {
        var classes = new ArrayList<>(loadViewClasses());
        classes.add(SyntheticView.class);

        var violations = completenessViolations(classes, catalogKeys(), Map.of());

        assertThat(violations).hasSize(1);
        assertThat(violations.get(0)).contains("SyntheticView#unbound()");
    }

    @Test
    void selfCheckShouldDetectStaleCatalogAndExceptionEntries() throws Exception {
        var classes = loadViewClasses();

        var staleCatalog = completenessViolations(classes,
                union(catalogKeys(), Set.of("GhostView#missing()")), Map.of());
        assertThat(staleCatalog).hasSize(1);
        assertThat(staleCatalog.get(0)).contains("GhostView#missing()");

        var staleException = completenessViolations(classes, catalogKeys(),
                Map.of("GhostView#missing()", "причина"));
        assertThat(staleException).hasSize(1);
        assertThat(staleException.get(0)).contains("GhostView#missing()");

        var blankReason = completenessViolations(classes, catalogKeys(),
                Map.of("AccountView#subscriptionsStub(int)", "   "));
        assertThat(blankReason).hasSize(1);
        assertThat(blankReason.get(0)).contains("AccountView#subscriptionsStub(int)");
    }

    /**
     * Вложенный тестовый класс-«фабрика» для негативного self-check полноты каталога.
     */
    static class SyntheticView {

        public static ActionResult unbound() {
            return new ActionResult.TextResponse("unbound");
        }
    }

    private static Set<String> union(Set<String> first, Set<String> second) {
        var result = new HashSet<>(first);
        result.addAll(second);
        return result;
    }

    private static ScreenCatalog.ScreenCase caseByKey(String key) {
        return ScreenCatalog.cases().stream()
                .filter(screenCase -> screenCase.factory().equals(key))
                .findFirst()
                .orElseThrow(() -> new AssertionError("Нет записи каталога: " + key));
    }

    private static Set<String> catalogKeys() {
        return ScreenCatalog.cases().stream()
                .map(ScreenCatalog.ScreenCase::factory)
                .collect(Collectors.toCollection(TreeSet::new));
    }

    private static List<Class<?>> loadViewClasses() throws Exception {
        try (var paths = Files.walk(VIEW_SOURCES)) {
            var classes = new ArrayList<Class<?>>();
            for (var file : paths.filter(Files::isRegularFile)
                    .filter(path -> path.toString().endsWith(".java"))
                    .sorted()
                    .toList()) {
                var relative = VIEW_SOURCES.relativize(file).toString().replace(File.separatorChar, '.');
                var fqcn = VIEW_PACKAGE + "." + relative.substring(0, relative.length() - ".java".length());
                classes.add(Class.forName(fqcn));
            }
            return classes;
        }
    }

    private static Set<String> factoryKeys(List<Class<?>> classes) {
        var keys = new TreeSet<String>();
        for (var clazz : classes) {
            collectFactoryKeys(clazz, keys);
        }
        return keys;
    }

    private static void collectFactoryKeys(Class<?> clazz, Set<String> keys) {
        for (var method : clazz.getDeclaredMethods()) {
            if (!Modifier.isPublic(method.getModifiers()) || !Modifier.isStatic(method.getModifiers())) {
                continue;
            }
            if (method.isSynthetic() || method.isBridge()) {
                continue;
            }
            if (!isScreenReturnType(method)) {
                continue;
            }
            keys.add(keyOf(clazz, method));
        }
        for (var nested : clazz.getDeclaredClasses()) {
            collectFactoryKeys(nested, keys);
        }
    }

    private static boolean isScreenReturnType(Method method) {
        var type = method.getGenericReturnType();
        if (type instanceof Class<?> clazz) {
            return ActionResult.class.isAssignableFrom(clazz);
        }
        if (type instanceof ParameterizedType parameterized && parameterized.getRawType() == List.class) {
            var args = parameterized.getActualTypeArguments();
            if (args.length == 1 && args[0] instanceof ParameterizedType inner
                    && inner.getRawType() == List.class) {
                var innerArgs = inner.getActualTypeArguments();
                if (innerArgs.length == 1 && innerArgs[0] instanceof Class<?> element) {
                    return element == ActionResult.InlineButton.class || element == String.class;
                }
            }
        }
        return false;
    }

    private static String keyOf(Class<?> clazz, Method method) {
        var params = List.of(method.getParameterTypes()).stream()
                .map(Class::getSimpleName)
                .collect(Collectors.joining(","));
        return clazz.getSimpleName() + "#" + method.getName() + "(" + params + ")";
    }

    static List<String> completenessViolations(List<Class<?>> classes, Set<String> catalogKeys,
            Map<String, String> exceptions) {
        var found = factoryKeys(classes);
        var violations = new ArrayList<String>();
        var known = new HashSet<>(catalogKeys);
        known.addAll(exceptions.keySet());

        for (var key : found) {
            if (!known.contains(key)) {
                violations.add("фабрика не привязана к состоянию и не внесена в исключения: " + key);
            }
        }
        for (var key : catalogKeys) {
            if (!found.contains(key)) {
                violations.add("устаревшая запись каталога: " + key);
            }
        }
        for (var entry : exceptions.entrySet()) {
            if (!found.contains(entry.getKey())) {
                violations.add("устаревшая запись исключения: " + entry.getKey());
            }
            if (entry.getValue() == null || entry.getValue().isBlank()) {
                violations.add("исключение без обоснования: " + entry.getKey());
            }
        }
        return violations;
    }

    static List<String> buttonViolations(List<ScreenCatalog.ScreenCase> cases, StateMachine machine) {
        var violations = new ArrayList<String>();
        for (var screenCase : cases) {
            var buttons = extractButtons(screenCase.render().get());
            if (screenCase.noButtons()) {
                if (!buttons.inlinePrefixes().isEmpty() || !buttons.replyTexts().isEmpty()) {
                    violations.add(screenCase.factory() + ": помечена как noButtons, но содержит кнопки");
                }
                continue;
            }
            for (var state : screenCase.states()) {
                for (var prefix : buttons.inlinePrefixes()) {
                    if (!machine.hasCallback(state, prefix)) {
                        violations.add(screenCase.factory() + " в " + state + ": inline-префикс '" + prefix
                                + "' без callback-перехода");
                    }
                }
                for (var text : buttons.replyTexts()) {
                    if (!machine.hasButton(state, text) || !Buttons.REPLY_BUTTONS.contains(text)) {
                        violations.add(screenCase.factory() + " в " + state + ": reply-кнопка '" + text
                                + "' без button-перехода или не распознаётся UpdateParser");
                    }
                }
            }
        }
        return violations;
    }

    private static ExtractedButtons extractButtons(Object rendered) {
        if (rendered instanceof ActionResult result) {
            return extractFromResult(result);
        }
        if (rendered instanceof List<?> items) {
            if (items.isEmpty()) {
                return ExtractedButtons.EMPTY;
            }
            if (items.stream().allMatch(ActionResult.class::isInstance)) {
                var inlinePrefixes = new ArrayList<String>();
                var replyTexts = new ArrayList<String>();
                for (var item : items) {
                    var extracted = extractFromResult((ActionResult) item);
                    inlinePrefixes.addAll(extracted.inlinePrefixes());
                    replyTexts.addAll(extracted.replyTexts());
                }
                return new ExtractedButtons(inlinePrefixes, replyTexts);
            }
            if (items.stream().allMatch(List.class::isInstance)) {
                return extractRawKeyboard(items);
            }
        }
        return ExtractedButtons.EMPTY;
    }

    private static ExtractedButtons extractRawKeyboard(List<?> rows) {
        var inlinePrefixes = new ArrayList<String>();
        var replyTexts = new ArrayList<String>();
        for (var rowObject : rows) {
            for (var cell : (List<?>) rowObject) {
                if (cell instanceof ActionResult.InlineButton button) {
                    inlinePrefixes.add(CallbackData.parse(button.callbackData()).prefix());
                } else if (cell instanceof String text && !text.isBlank()) {
                    replyTexts.add(text);
                }
            }
        }
        return new ExtractedButtons(inlinePrefixes, replyTexts);
    }

    private static ExtractedButtons extractFromResult(ActionResult result) {
        return switch (result) {
            case ActionResult.TextResponse ignored -> ExtractedButtons.EMPTY;
            case ActionResult.TextWithInlineKeyboard(var text, var keyboard, var cleanup) -> inline(keyboard);
            case ActionResult.TextWithReplyKeyboard(var text, var keyboard, var cleanup) -> reply(keyboard);
            case ActionResult.EditMessageText(var messageId, var text, var keyboard) -> inline(keyboard);
            case ActionResult.DeleteMessage ignored -> ExtractedButtons.EMPTY;
            case ActionResult.SendDocument ignored -> ExtractedButtons.EMPTY;
            case ActionResult.SendDocuments(var documents, var text, var keyboard) -> inline(keyboard);
            case ActionResult.SendVideo ignored -> ExtractedButtons.EMPTY;
            case ActionResult.TextMessages(var messages) -> textMessages(messages);
        };
    }

    private static ExtractedButtons inline(List<List<ActionResult.InlineButton>> keyboard) {
        if (keyboard == null) {
            return ExtractedButtons.EMPTY;
        }
        var prefixes = new ArrayList<String>();
        for (var row : keyboard) {
            if (row == null) {
                continue;
            }
            for (var button : row) {
                prefixes.add(CallbackData.parse(button.callbackData()).prefix());
            }
        }
        return new ExtractedButtons(prefixes, List.of());
    }

    private static ExtractedButtons reply(List<List<String>> keyboard) {
        if (keyboard == null) {
            return ExtractedButtons.EMPTY;
        }
        var texts = new ArrayList<String>();
        for (var row : keyboard) {
            if (row == null) {
                continue;
            }
            for (var text : row) {
                texts.add(text);
            }
        }
        return new ExtractedButtons(List.of(), texts);
    }

    private static ExtractedButtons textMessages(List<ActionResult.TextMessage> messages) {
        if (messages == null) {
            return ExtractedButtons.EMPTY;
        }
        var prefixes = new ArrayList<String>();
        for (var message : messages) {
            prefixes.addAll(inline(message.keyboard()).inlinePrefixes());
        }
        return new ExtractedButtons(prefixes, List.of());
    }

    private static List<String> inlineCallbackData(ScreenCatalog.ScreenCase screenCase) {
        var rendered = screenCase.render().get();
        var data = new ArrayList<String>();
        if (rendered instanceof ActionResult result) {
            collectInlineData(result, data);
        } else if (rendered instanceof List<?> rows) {
            for (var rowObject : rows) {
                for (var cell : (List<?>) rowObject) {
                    if (cell instanceof ActionResult.InlineButton button) {
                        data.add(button.callbackData());
                    }
                }
            }
        }
        return data;
    }

    private static void collectInlineData(ActionResult result, List<String> data) {
        switch (result) {
            case ActionResult.TextResponse ignored -> {
            }
            case ActionResult.TextWithInlineKeyboard(var text, var keyboard, var cleanup) ->
                    collectKeyboardData(keyboard, data);
            case ActionResult.TextWithReplyKeyboard(var text, var keyboard, var cleanup) -> {
            }
            case ActionResult.EditMessageText(var messageId, var text, var keyboard) ->
                    collectKeyboardData(keyboard, data);
            case ActionResult.DeleteMessage ignored -> {
            }
            case ActionResult.SendDocument ignored -> {
            }
            case ActionResult.SendDocuments(var documents, var text, var keyboard) ->
                    collectKeyboardData(keyboard, data);
            case ActionResult.SendVideo ignored -> {
            }
            case ActionResult.TextMessages(var messages) -> {
                if (messages != null) {
                    for (var message : messages) {
                        collectKeyboardData(message.keyboard(), data);
                    }
                }
            }
        }
    }

    private static void collectKeyboardData(List<List<ActionResult.InlineButton>> keyboard, List<String> data) {
        if (keyboard == null) {
            return;
        }
        for (var row : keyboard) {
            if (row == null) {
                continue;
            }
            for (var button : row) {
                data.add(button.callbackData());
            }
        }
    }

    private record ExtractedButtons(List<String> inlinePrefixes, List<String> replyTexts) {

        static final ExtractedButtons EMPTY = new ExtractedButtons(List.of(), List.of());
    }
}
