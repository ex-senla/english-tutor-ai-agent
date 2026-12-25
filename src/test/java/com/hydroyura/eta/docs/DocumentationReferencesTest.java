package com.hydroyura.eta.docs;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Автоматическая сверка ссылок документов (AC-D1, F13): каждый путь, имя файла
 * ({@code *.java/json/txt/md/sql/yaml/yml/xml/feature/properties}) и имя класса в обратных кавычках
 * документов из {@code docs-under-test.txt} существует в репозитории.
 *
 * <p>Правила разбора токена в обратных кавычках (блоки кода ограждения {@code ```} пропускаются;
 * токены с пробелами пропускаются):</p>
 * <ul>
 * <li>путь от корня ({@code src/…}, {@code docs/…}, {@code .github/…}) — существует;</li>
 * <li>имя файла или относительный путь с расширением — найден файл с таким суффиксом пути;</li>
 * <li>плейсхолдеры ({@code <slug>}, {@code *}, {@code {…}}) — проверяется префикс до плейсхолдера;</li>
 * <li>имя класса в {@code CamelCase} — существует {@code <Имя>.java} в {@code src/}.</li>
 * </ul>
 * Список документов расширяется в каждом следующем PR серии #166.
 */
class DocumentationReferencesTest {

    private static final Pattern BACKTICK_TOKEN = Pattern.compile("`([^`\\n]+)`");

    private static final Pattern FILE_NAME = Pattern.compile(
            "^[\\w.\\-/<>*{}…]*\\.(java|json|txt|md|sql|yaml|yml|xml|feature|properties)$", Pattern.CASE_INSENSITIVE);

    private static final Pattern ROOTED_PATH = Pattern.compile("^(src|docs|\\.github|\\.pi)/\\S*$");

    private static final Pattern CLASS_NAME = Pattern.compile("^[A-Z][a-z0-9]+(?:[A-Z][A-Za-z0-9]*)+$");

    private static final Pattern PLACEHOLDER = Pattern.compile("[<*{…]|\\.\\.\\.");

    private static final Pattern TYPE_DECLARATION = Pattern.compile(
            "\\b(?:record|class|interface|enum)\\s+([A-Z][A-Za-z0-9]*)");

    /** Имена внешних продуктов/библиотек в CamelCase, не являющиеся классами репозитория. */
    private static final Set<String> EXTERNAL_NAMES = Set.of(
            "PostgreSQL", "OpenAI", "GitHub", "SpringBoot", "JavaScript", "TelegramBots", "OpenHTMLtoPDF",
            // классы JDK и внешних библиотек
            "IllegalStateException", "LocalDate", "NullPointerException", "UnsupportedOperationException",
            "ChatClient", "ChatResponseMetadata", "EnumMap", "EnumSet", "ListAppender",
            "OptimisticLockingFailureException", "DataIntegrityViolationException",
            "DefaultChatClient", "SpringTemplateEngine", "ClassLoaderTemplateResolver", "PdfRendererBuilder",
            // классы TelegramBots API и стартера (внешняя библиотека)
            "TelegramApiException", "TelegramLongPollingBot", "TelegramBotsApi", "TelegramBotInitializer",
            "DefaultAbsSender", "BotCommandScopeChat", "SetMyCommands", "SendMessage", "ReplyKeyboardMarkup",
            "ReplyKeyboardRemove");

    private static final List<String> TREE_ROOTS = List.of("src", "docs", ".github");

    @Test
    void shouldListExistingDocuments() {
        var documents = DocsUnderTest.documents();

        assertThat(documents).isNotEmpty();
        assertThat(documents).allSatisfy(path -> assertThat(path).exists().isRegularFile());
        assertThat(documents).doesNotHaveDuplicates();
    }

    @Test
    void everyReferenceInDocumentsShouldExistInRepository() throws IOException {
        var repositoryPaths = repositoryPaths();
        var javaClasses = javaTypeNames(repositoryPaths);
        var problems = new ArrayList<String>();

        for (var document : DocsUnderTest.documents()) {
            for (var token : tokens(DocsUnderTest.read(document))) {
                var problem = check(token, repositoryPaths, javaClasses);
                if (problem != null) {
                    problems.add(document + ": `" + token + "` — " + problem);
                }
            }
        }

        assertThat(problems).as("references to non-existent files/classes").isEmpty();
    }

    @Test
    void referenceCheckShouldRejectMissingTargets() throws IOException {
        var repositoryPaths = repositoryPaths();
        var javaClasses = Set.of("GrammarTopicCatalog");

        assertThat(check("docs/no-such-document.md", repositoryPaths, javaClasses)).isNotNull();
        assertThat(check("NoSuchClassAnywhere", repositoryPaths, javaClasses)).isNotNull();
        assertThat(check("grammar-topics.json", repositoryPaths, javaClasses)).isNull();
        assertThat(check("specs/<slug>.json", repositoryPaths, javaClasses)).isNull();
        assertThat(check("GrammarTopicCatalog", repositoryPaths, javaClasses)).isNull();
        assertThat(check("nonexistent-dir/<slug>.json", repositoryPaths, javaClasses)).isNotNull();
    }

    private static String check(String token, Set<String> repositoryPaths, Set<String> javaClasses) {
        if (token.startsWith("openspec/")) {
            // openspec/ в .gitignore — в CI (чистый checkout) его нет, ссылки на него не проверяются
            return null;
        }
        if (ROOTED_PATH.matcher(token).matches()) {
            return prefixExists(token, repositoryPaths, true) ? null : "path does not exist";
        }
        if (FILE_NAME.matcher(token).matches()) {
            return prefixExists(token, repositoryPaths, false) ? null : "file does not exist";
        }
        if (CLASS_NAME.matcher(token).matches() && !EXTERNAL_NAMES.contains(token)) {
            return javaClasses.contains(token) ? null : "class does not exist";
        }
        return null;
    }

    private static boolean prefixExists(String token, Set<String> repositoryPaths, boolean rooted) {
        var placeholder = PLACEHOLDER.matcher(token);
        var target = token;
        if (placeholder.find()) {
            target = token.substring(0, placeholder.start());
            var slash = target.lastIndexOf('/');
            target = slash < 0 ? "" : target.substring(0, slash);
            if (target.isEmpty()) {
                return true;
            }
        }
        if (target.startsWith("/")) {
            target = target.substring(1);
        }
        var normalized = target.endsWith("/") ? target.substring(0, target.length() - 1) : target;
        if (rooted) {
            return repositoryPaths.contains(normalized);
        }
        return repositoryPaths.stream().anyMatch(path -> path.equals(normalized) || path.endsWith("/" + normalized));
    }

    private static List<String> tokens(String markdown) {
        var tokens = new ArrayList<String>();
        var inFence = false;
        for (var line : markdown.split("\n", -1)) {
            if (line.stripLeading().startsWith("```")) {
                inFence = !inFence;
                continue;
            }
            if (inFence) {
                continue;
            }
            var matcher = BACKTICK_TOKEN.matcher(line);
            while (matcher.find()) {
                var token = matcher.group(1).trim();
                if (!token.isEmpty() && token.chars().noneMatch(Character::isWhitespace)) {
                    tokens.add(token);
                }
            }
        }
        return tokens;
    }

    /** Имена файлов {@code *.java} и вложенных типов ({@code record/class/interface/enum}) из {@code src/}. */
    private static Set<String> javaTypeNames(Set<String> repositoryPaths) throws IOException {
        var names = new HashSet<String>();
        for (var path : repositoryPaths) {
            if (!path.endsWith(".java")) {
                continue;
            }
            names.add(path.substring(path.lastIndexOf('/') + 1, path.length() - ".java".length()));
            var matcher = TYPE_DECLARATION.matcher(Files.readString(Path.of(path)));
            while (matcher.find()) {
                names.add(matcher.group(1));
            }
        }
        return names;
    }

    private static Set<String> repositoryPaths() throws IOException {
        var result = new HashSet<String>();
        try (Stream<Path> rootFiles = Files.list(Path.of("."))) {
            rootFiles.filter(Files::isRegularFile)
                    .map(path -> path.getFileName().toString())
                    .forEach(result::add);
        }
        for (var root : TREE_ROOTS) {
            var rootPath = Path.of(root);
            if (!Files.exists(rootPath)) {
                continue;
            }
            try (Stream<Path> walk = Files.walk(rootPath)) {
                walk.map(path -> path.toString().replace('\\', '/')).forEach(result::add);
            }
        }
        return result;
    }
}
