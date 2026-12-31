import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Pattern;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import org.w3c.dom.Element;
import org.xml.sax.SAXException;
import org.xml.sax.SAXParseException;
import org.xml.sax.helpers.DefaultHandler;

/** Builds a regression summary from the approved checklist and one preserved Verify run. */
public class RegressionCoverage {
    private static final Path DOCS = Path.of("docs");
    private static final String ORIGINAL = "[A-Z]{3}-[0-9]{2}";
    private static final String RUN = "RUN-[A-Z]+-?[0-9]{1,2}[a-z]?";
    private static final Pattern RUN_ROW = Pattern.compile("\\*\\*(" + RUN + ") · .+\\*\\*");
    private static final Pattern GROUP = Pattern.compile("([A-Z]{3})-(.+)");
    private static final Pattern SPAN = Pattern.compile("([0-9]{2})(?:[–-]([0-9]{2}))?");
    private static final String PART_LABEL = "[\\p{L}\\p{N}_-]+";
    private static final Pattern PART = Pattern.compile("(" + PART_LABEL + "):([^→]+) → (.+)");
    private static final Pattern METHOD = Pattern.compile("([A-Za-z_$][\\w$]*)(?:@([1-9][0-9]*))?");
    private static final Pattern TITLE = Pattern.compile("(?:Сценарий|Scenario|Пример|Example):\\s*(.+)");
    private static final Set<String> NON_AUTOMATIC = Set.of("MANUAL", "BLOCKED", "CONFLICT", "DEFERRED", "OPTIONAL");
    // Narrative arrows are allowed, but a second declaration must start a new part.
    private static final Pattern EMBEDDED_PART = Pattern.compile("(" + PART_LABEL + "):\\s*(?:"
            + String.join("|", NON_AUTOMATIC) + "|[\\w.$/-]+#[^→]+)\\s*→");

    private enum Status { PASS, FAIL, NOT_RUN, EXCLUDED }

    private record Selector(String reference, String className, String name, int count) {}
    private record Part(String key, String source, String observation, boolean optional, List<Selector> selectors) {}
    private record TestCase(String name, Status status) {}
    private record Result(Status status, boolean automatic, String reason) {}
    private record Verdict(Part part, Result result) {}

    public static void main(String[] args) {
        try {
            require(args.length == 2, "usage: java tools/RegressionCoverage.java TREE RUN_DIR");
            String tree = args[0];
            Path dir = Path.of(args[1]).toRealPath();
            checkCheckout(tree, dir);

            var rerun = Files.readAllLines(DOCS.resolve("manual-test-rerun-mvp.md"));
            var originalIds = originalIds();
            var decisions = expandDecisions(section(rerun, "## 6."));
            requireSameIds("rerun §6", originalIds, decisions);
            var extraIds = runIds(rerun);
            var map = Files.readAllLines(DOCS.resolve("regression-coverage.md"));
            var sources = new Sources();
            var original = readMap(section(map, "## Исходные ID"), originalIds, sources);
            var extra = readMap(section(map, "## RUN"), extraIds, sources);
            var manual = readManual(dir, tree, original, extra);
            var reports = readReports(dir);
            String summary = "tree=" + tree + " source=" + dir + "\n"
                    + "rerun decisions: KEEP=28 UPDATE=44 SPLIT=19 PREPARED=9 OPTIONAL=6\n"
                    + summarize("ORIGINAL", original, reports, manual)
                    + summarize("RUN", extra, reports, manual);
            checkCheckout(tree, dir);
            System.out.print(summary);
        } catch (Exception e) {
            System.err.println("Regression coverage input: " + e.getMessage());
            System.exit(2);
        }
    }

    private static void checkCheckout(String tree, Path dir) throws IOException, InterruptedException {
        var root = Path.of(git("rev-parse", "--show-toplevel")).toRealPath();
        require(Path.of("").toRealPath().equals(root), "run from repository root");
        require(Files.isDirectory(dir) && !dir.startsWith(root), "RUN_DIR must be outside the repository");
        require(git("status", "--porcelain", "--untracked-files=all").isEmpty(), "checkout is not clean");
        require(tree.equals(git("rev-parse", "HEAD^{tree}")), "TREE differs from checkout");
        Path marker = dir.resolve("tree");
        require(Files.isRegularFile(marker, LinkOption.NOFOLLOW_LINKS), "missing or non-regular run tree marker");
        require(tree.equals(Files.readString(marker).strip()), "TREE differs from run marker");
    }

    private static String git(String... args) throws IOException, InterruptedException {
        var command = new ArrayList<>(List.of("git"));
        command.addAll(List.of(args));
        var process = new ProcessBuilder(command).redirectErrorStream(true).start();
        var output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8).strip();
        require(process.waitFor() == 0, String.join(" ", command) + ": " + output);
        return output;
    }

    private static Set<String> originalIds() throws IOException {
        var ids = new TreeSet<String>();
        boolean casesTable = false;
        for (String line : Files.readAllLines(DOCS.resolve("manual-test-cases.md"))) {
            if (!line.strip().startsWith("|")) {
                casesTable = false;
                continue;
            }
            var cells = cells(line);
            if (cells.isEmpty()) {
                continue;
            }
            if (cells.getFirst().equals("ID")) {
                casesTable = cells.size() > 2 && cells.get(1).equals("Приоритет") && cells.get(2).equals("Шаги");
            } else if (casesTable || cells.getFirst().matches(ORIGINAL)) {
                require(cells.getFirst().matches(ORIGINAL), "original checklist: invalid ID " + cells.getFirst());
                addId(ids, cells.getFirst(), "original checklist");
            }
        }
        require(ids.size() == 106, "original checklist: expected 106 IDs, got " + ids.size());
        return ids;
    }

    private static Set<String> expandDecisions(List<String> lines) {
        var expected = Map.of("KEEP", 28, "UPDATE", 44, "SPLIT", 19, "Требуется", 9, "OPTIONAL", 6);
        var seen = new HashSet<String>();
        var ids = new TreeSet<String>();
        for (String line : lines) {
            var cells = cells(line);
            if (cells.isEmpty() || cells.getFirst().equals("Решение аудита")) {
                continue;
            }
            var label = cells.getFirst().split(" ", 2)[0];
            var context = "rerun §6 " + label;
            require(cells.size() == 3 && expected.containsKey(label) && seen.add(label), context + ": invalid row");
            int before = ids.size();
            for (String group : cells.get(2).split(";", -1)) {
                var parsed = GROUP.matcher(group.strip());
                require(parsed.matches(), context + ": invalid group " + group);
                for (String span : parsed.group(2).split(",", -1)) {
                    var range = SPAN.matcher(span.strip());
                    require(range.matches(), context + ": invalid number or range " + span);
                    int start = Integer.parseInt(range.group(1));
                    int end = range.group(2) == null ? start : Integer.parseInt(range.group(2));
                    require(start > 0 && start <= end, context + ": invalid range " + span);
                    for (int i = start; i <= end; i++) {
                        addId(ids, parsed.group(1) + "-" + (i < 10 ? "0" : "") + i, context);
                    }
                }
            }
            require(expected.get(label) == ids.size() - before && cells.get(1).equals(expected.get(label).toString()),
                    context + ": wrong count");
        }
        require(seen.equals(expected.keySet()), "rerun §6: missing decision groups");
        return ids;
    }

    private static Set<String> runIds(List<String> rerun) {
        var ids = new TreeSet<String>();
        for (String heading : List.of("## 2.", "## 3.")) {
            for (String line : section(rerun, heading)) {
                var cells = cells(line);
                if (!cells.isEmpty() && (cells.getFirst().startsWith("**RUN-") || cells.getFirst().startsWith("RUN-"))) {
                    var matcher = RUN_ROW.matcher(cells.getFirst());
                    require(matcher.matches(), "rerun " + heading + ": invalid RUN row " + cells.getFirst());
                    addId(ids, matcher.group(1), "rerun " + heading);
                }
            }
        }
        require(ids.size() == 9, "rerun §§2–3: expected 9 RUN IDs, got " + ids.size());
        return ids;
    }

    private static List<String> section(List<String> lines, String heading) {
        int start = -1;
        int end = lines.size();
        for (int i = 0; i < lines.size(); i++) {
            String line = lines.get(i);
            if (line.equals(heading) || line.startsWith(heading + " ")) {
                require(start < 0, "duplicate heading: " + heading);
                start = i;
            } else if (line.startsWith("## ") && start >= 0 && end == lines.size()) {
                end = i;
            }
        }
        require(start >= 0, "missing heading: " + heading);
        return lines.subList(start + 1, end);
    }

    private static List<String> cells(String line) {
        line = line.strip();
        if (!line.startsWith("|")) {
            return List.of();
        }
        require(line.endsWith("|") && line.length() > 1, "unclosed table row: " + line);
        var cells = List.of(line.substring(1, line.length() - 1).split("\\|", -1)).stream()
                .map(String::strip).toList();
        return cells.getFirst().matches(":?-+:?") ? List.of() : cells;
    }

    private static void addId(Set<String> ids, String id, String source) {
        require(ids.add(id), source + ": duplicate ID " + id);
    }

    private static void requireSameIds(String source, Set<String> expected, Set<String> actual) {
        var missing = new TreeSet<>(expected);
        missing.removeAll(actual);
        var unexpected = new TreeSet<>(actual);
        unexpected.removeAll(expected);
        require(missing.isEmpty() && unexpected.isEmpty(),
                source + ": missing IDs=" + missing + ", unexpected IDs=" + unexpected);
    }

    private static Map<String, List<Part>> readMap(List<String> lines, Set<String> ids, Sources sources)
            throws IOException {
        var rows = new TreeMap<String, List<Part>>();
        for (String line : lines) {
            var cells = cells(line);
            if (cells.isEmpty() || cells.equals(List.of("ID", "части"))) {
                continue;
            }
            String id = cells.getFirst();
            require(cells.size() == 2 && ids.contains(id), "map: invalid row or unexpected ID " + id);
            require(!rows.containsKey(id), "map: duplicate ID " + id);
            var parts = new TreeMap<String, Part>();
            for (String text : cells.get(1).split(";", -1)) {
                var parsed = PART.matcher(text.strip());
                require(parsed.matches() && !parsed.group(3).isBlank(), id + ": invalid part " + text);
                String key = id + "/" + parsed.group(1);
                String source = parsed.group(2).strip();
                String observation = parsed.group(3).strip();
                var embedded = EMBEDDED_PART.matcher(observation);
                if (embedded.find()) {
                    throw new IllegalArgumentException(key + ": missing ';' before part " + embedded.group(1));
                }
                boolean optional = source.equals("OPTIONAL") || source.startsWith("OPTIONAL/");
                var selectors = new ArrayList<Selector>();
                if (!NON_AUTOMATIC.contains(source)) {
                    String references = optional ? source.substring("OPTIONAL/".length()) : source;
                    for (String reference : references.split(" \\+ ", -1)) {
                        selectors.add(sources.resolve(reference));
                    }
                    require(new HashSet<>(selectors).size() == selectors.size(), key + ": duplicate test reference");
                }
                var part = new Part(key, source, observation, optional, List.copyOf(selectors));
                require(parts.putIfAbsent(key, part) == null, "map: duplicate part " + key);
            }
            rows.put(id, List.copyOf(parts.values()));
        }
        requireSameIds("map", ids, rows.keySet());
        return rows;
    }

    private static class Sources {
        private final Path javaRoot = Path.of("src/test/java");
        private final Path featureRoot = Path.of("src/test/resources/features");
        private final List<Path> javaFiles = files(javaRoot, ".java");
        private final Map<String, String> scenarioOwners = new HashMap<>();

        Sources() throws IOException {
            for (Path feature : files(featureRoot, ".feature")) {
                for (String line : Files.readAllLines(feature)) {
                    var title = TITLE.matcher(line.strip());
                    if (title.matches()) {
                        scenarioOwners.merge(title.group(1).strip(), featureRoot.relativize(feature).toString(),
                                (first, second) -> "");
                    }
                }
            }
        }

        Selector resolve(String reference) {
            var tokens = reference.split("#", -1);
            require(tokens.length == 2, "invalid test reference: " + reference);
            String location = tokens[0];
            if (location.endsWith(".feature")) {
                require(location.equals(scenarioOwners.get(tokens[1])),
                        "scenario is missing from feature or its title is ambiguous: " + reference);
                return new Selector(reference, "BotE2eCucumberTest", tokens[1], 0);
            }
            var method = METHOD.matcher(tokens[1]);
            require(method.matches(), "invalid JUnit method or @N: " + reference);
            var classes = javaFiles.stream()
                    .filter(path -> location.contains(".")
                            ? className(path).equals(location) : path.getFileName().toString().equals(location + ".java"))
                    .toList();
            require(classes.size() == 1, "JUnit class missing or ambiguous: " + reference);
            int count = method.group(2) == null ? 0 : Integer.parseInt(method.group(2));
            return new Selector(reference, className(classes.getFirst()), method.group(1), count);
        }

        private String className(Path path) {
            return javaRoot.relativize(path).toString().replace(java.io.File.separatorChar, '.').replaceFirst("\\.java$", "");
        }

        private static List<Path> files(Path root, String extension) throws IOException {
            try (var paths = Files.walk(root)) {
                return paths.filter(path -> Files.isRegularFile(path) && path.toString().endsWith(extension)).toList();
            }
        }
    }

    private static Map<String, Result> readManual(Path dir, String tree, Map<String, List<Part>> original,
            Map<String, List<Part>> extra) throws IOException {
        Path file = dir.resolve("manual.tsv");
        var results = new HashMap<String, Result>();
        if (!Files.exists(file, LinkOption.NOFOLLOW_LINKS)) {
            return results;
        }
        require(Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS), "manual.tsv must be a regular file");
        var eligible = new HashSet<String>();
        for (var map : List.of(original, extra)) {
            map.values().stream().flatMap(List::stream).filter(p -> !p.optional() && p.selectors().isEmpty())
                    .map(Part::key).forEach(eligible::add);
        }
        int row = 0;
        for (String line : Files.readAllLines(file)) {
            row++;
            var fields = line.split("\t", -1);
            String where = "manual.tsv line " + row;
            require(fields.length == 4 && tree.equals(fields[0]) && !fields[3].isBlank(),
                    where + ": expected tree, part key, status and evidence/reason");
            String key = fields[1];
            require(eligible.contains(key), where + ": not a required non-automatic part: " + key);
            require(!key.startsWith("RUN-WEB-01/") || !fields[2].equals("PASS"), where + ": diagnostics cannot PASS");
            var status = switch (fields[2]) {
                case "PASS" -> Status.PASS;
                case "FAIL" -> Status.FAIL;
                case "BLOCKED" -> Status.NOT_RUN;
                default -> throw new IllegalArgumentException(where + ": invalid status " + fields[2]);
            };
            var result = new Result(status, false, "manual " + fields[2] + ": " + fields[3]);
            require(results.putIfAbsent(key, result) == null, where + ": duplicate manual key " + key);
        }
        return results;
    }

    private static Map<String, List<TestCase>> readReports(Path dir) throws Exception {
        var factory = DocumentBuilderFactory.newInstance();
        factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
        factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
        factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
        var parser = factory.newDocumentBuilder();
        parser.setErrorHandler(new DefaultHandler() {
            @Override
            public void fatalError(SAXParseException e) throws SAXException {
                throw e;
            }
        });
        var index = new HashMap<String, List<TestCase>>();
        try (var reports = Files.newDirectoryStream(dir, "TEST-*.xml")) {
            var files = new TreeSet<Path>();
            reports.forEach(files::add);
            for (Path report : files) {
                require(Files.isRegularFile(report, LinkOption.NOFOLLOW_LINKS), report.getFileName() + ": not a regular file");
                try (var xml = Files.newInputStream(report)) {
                    var suite = parser.parse(xml).getDocumentElement();
                    require(suite.getTagName().equals("testsuite"), report.getFileName() + ": expected testsuite");
                    var cases = suite.getElementsByTagName("testcase");
                    for (int i = 0; i < cases.getLength(); i++) {
                        var test = (Element) cases.item(i);
                        require(test.getParentNode() == suite, report.getFileName() + ": misplaced testcase");
                        String className = test.getAttribute("classname");
                        String name = test.getAttribute("name");
                        var status = has(test, "failure") || has(test, "error") ? Status.FAIL
                                : has(test, "skipped") ? Status.NOT_RUN : Status.PASS;
                        require(!className.isBlank() && test.hasAttribute("name"),
                                report.getFileName() + ": incomplete testcase identity");
                        if (name.isEmpty() && status != Status.PASS) {
                            // Surefire emits unnamed cases for class lifecycle errors, not method executions.
                            continue;
                        }
                        require(!name.isBlank(), report.getFileName() + ": incomplete testcase name");
                        index.computeIfAbsent(className, ignored -> new ArrayList<>()).add(new TestCase(name, status));
                    }
                } catch (SAXException e) {
                    throw new IOException(report.getFileName() + ": invalid XML: " + e.getMessage(), e);
                }
            }
        }
        return index;
    }

    private static boolean has(Element node, String tag) {
        return node.getElementsByTagName(tag).getLength() > 0;
    }

    private static Result judge(Selector selector, Map<String, List<TestCase>> index) {
        var cases = index.getOrDefault(selector.className(), List.of());
        if (selector.count() == 0) {
            var matches = cases.stream().filter(test -> test.name().equals(selector.name())).toList();
            return exact(matches);
        }
        var invocation = Pattern.compile(Pattern.quote(selector.name()) + "(\\([^)]*\\))\\[([0-9]+)]");
        var signature = new HashSet<String>();
        var indexed = new TreeMap<Integer, List<TestCase>>();
        for (var test : cases) {
            var parsed = invocation.matcher(test.name());
            if (parsed.matches()) {
                signature.add(parsed.group(1));
                try {
                    int number = Integer.parseInt(parsed.group(2));
                    if (number < 1 || !parsed.group(2).equals(Integer.toString(number))) {
                        return automatic(Status.NOT_RUN, "invalid parameter index");
                    }
                    indexed.computeIfAbsent(number, ignored -> new ArrayList<>()).add(test);
                } catch (NumberFormatException e) {
                    return automatic(Status.NOT_RUN, "parameter index out of range");
                }
            }
        }
        if (signature.size() > 1) {
            return automatic(Status.NOT_RUN, "mixed parameter signatures");
        }
        var failed = new TreeSet<Integer>();
        var unresolved = new TreeSet<Integer>();
        indexed.forEach((number, attempts) -> {
            if (number > selector.count() || attempts.size() != 1 || attempts.getFirst().status() == Status.NOT_RUN) {
                unresolved.add(number);
            } else if (attempts.getFirst().status() == Status.FAIL) {
                failed.add(number);
            }
        });
        if (!failed.isEmpty()) {
            return automatic(Status.FAIL, "test failure/error at parameter indices " + failed);
        }
        if (indexed.size() != selector.count() || !unresolved.isEmpty()) {
            return automatic(Status.NOT_RUN, "requires indices 1…" + selector.count() + " once each; found "
                    + indexed.keySet() + ", invalid/ambiguous/skipped " + unresolved);
        }
        return automatic(Status.PASS, "all " + selector.count() + " invocations passed");
    }

    private static Result exact(List<TestCase> matches) {
        return switch (matches.size()) {
            case 0 -> automatic(Status.NOT_RUN, "no exact testcase");
            case 1 -> switch (matches.getFirst().status()) {
                case PASS -> automatic(Status.PASS, "testcase passed");
                case FAIL -> automatic(Status.FAIL, "test failure/error");
                default -> automatic(Status.NOT_RUN, "testcase skipped");
            };
            default -> automatic(Status.NOT_RUN, "ambiguous duplicate testcase");
        };
    }

    private static Result automatic(Status status, String reason) {
        return new Result(status, true, reason);
    }

    private static Result judge(Part part, Map<String, List<TestCase>> reports, Map<String, Result> manual) {
        if (part.optional()) {
            return new Result(Status.EXCLUDED, false, "optional outside MVP");
        }
        if (part.selectors().isEmpty()) {
            return manual.getOrDefault(part.key(), new Result(Status.NOT_RUN, false, part.source() + ": no manual fact"));
        }
        var reasons = new ArrayList<String>();
        var statuses = new ArrayList<Status>();
        for (var selector : part.selectors()) {
            var result = judge(selector, reports);
            reasons.add(selector.reference() + "=" + result.reason());
            statuses.add(result.status());
        }
        return automatic(combine(statuses), String.join("; ", reasons));
    }

    private static Status combine(List<Status> required) {
        if (required.contains(Status.FAIL)) {
            return Status.FAIL;
        }
        if (required.contains(Status.NOT_RUN)) {
            return Status.NOT_RUN;
        }
        return required.isEmpty() ? Status.EXCLUDED : Status.PASS;
    }

    private static String summarize(String heading, Map<String, List<Part>> rows, Map<String, List<TestCase>> reports,
            Map<String, Result> manual) {
        var details = new TreeMap<String, Verdict>();
        var ids = new TreeMap<String, Status>();
        var reduced = new TreeMap<String, String>();
        var residual = new ArrayList<String>();
        rows.forEach((id, parts) -> {
            var required = new ArrayList<Status>();
            int automated = 0;
            for (var part : parts) {
                var result = judge(part, reports, manual);
                details.put(part.key(), new Verdict(part, result));
                if (!part.optional()) {
                    required.add(result.status());
                    if (result.automatic() && result.status() == Status.PASS) {
                        automated++;
                    } else {
                        residual.add(part.key());
                    }
                }
            }
            ids.put(id, combine(required));
            reduced.put(id, required.isEmpty() ? "EXCLUDED" : automated == required.size() ? "FULL"
                    : automated == 0 ? "NONE" : "PARTIAL");
        });
        var out = new StringBuilder().append('\n').append(heading).append(" ids=").append(ids.size())
                .append(" parts=").append(details.size()).append('\n');
        for (var status : Status.values()) {
            var byId = ids.entrySet().stream().filter(e -> e.getValue() == status).map(Map.Entry::getKey).toList();
            var byPart = details.values().stream().filter(v -> v.result().status() == status).toList();
            out.append(status).append(" ids=").append(byId.size()).append(' ').append(byId)
                    .append(" parts=").append(byPart.size()).append('\n');
            for (var verdict : byPart) {
                var part = verdict.part();
                var result = verdict.result();
                out.append("  ").append(part.key()).append(" | ").append(part.source()).append(" | ")
                        .append(result.automatic() ? "auto: " : "").append(result.reason()).append(" | ")
                        .append(part.observation()).append('\n');
            }
        }
        for (String group : List.of("FULL", "PARTIAL", "NONE", "EXCLUDED")) {
            var list = reduced.entrySet().stream().filter(e -> e.getValue().equals(group)).map(Map.Entry::getKey).toList();
            out.append("reduction ").append(group).append(" ids=").append(list.size()).append(' ').append(list).append('\n');
        }
        return out.append("repeat/open parts=").append(residual.size()).append(' ').append(residual).append('\n').toString();
    }

    private static void require(boolean valid, String message) {
        if (!valid) {
            throw new IllegalArgumentException(message);
        }
    }
}
