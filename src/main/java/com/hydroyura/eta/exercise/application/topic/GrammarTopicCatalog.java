package com.hydroyura.eta.exercise.application.topic;

import com.hydroyura.eta.exercise.api.exercise.AccessTier;
import com.hydroyura.eta.exercise.api.exercise.CatalogTopic;
import com.hydroyura.eta.exercise.api.exercise.CustomTopic;
import com.hydroyura.eta.exercise.api.exercise.ExerciseTopic;
import com.hydroyura.eta.exercise.api.exercise.NoTopic;
import com.hydroyura.eta.exercise.api.exercise.ExerciseTopics;
import com.hydroyura.eta.exercise.api.exercise.ReviewTopic;
import com.hydroyura.eta.exercise.api.exercise.TopicView;
import com.hydroyura.eta.exercise.domain.topic.CefrLevel;
import com.hydroyura.eta.exercise.domain.topic.GrammarNode;
import com.hydroyura.eta.exercise.domain.topic.GrammarSection;
import com.hydroyura.eta.exercise.domain.topic.GrammarTopic;
import com.hydroyura.eta.exercise.domain.topic.TopicSpecification;
import com.hydroyura.eta.exercise.domain.topic.TopicSpecification.CommonError;
import com.hydroyura.eta.exercise.domain.topic.TopicSpecification.Example;
import com.hydroyura.eta.exercise.domain.topic.TopicSpecification.GenerationConstraints;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

/**
 * Загружает иерархический каталог грамматики при старте и отвечает на запросы по нему.
 *
 * <p>Каталог состоит из <b>индекса</b> (плоский JSON-массив узлов: дерево и признаки листьев) и
 * <b>спецификаций</b> тем — по файлу {@code specs/<slug>.json} рядом с индексом. Спецификация
 * обязательна для {@code enabled}-листа и отсутствует у заготовок.</p>
 *
 * <p>Загрузка fail-fast: любое нарушение контракта данных (дубликат slug, отсутствующий родитель,
 * цикл, tier у раздела, лист без CEFR/tier, {@code enabled} без полной спецификации, неякорный
 * regex, дубль названия листа, файл спецификации без записи в индексе и т. д.) приводит к
 * {@link IllegalStateException} в момент старта, а не в момент выбора темы.</p>
 *
 * <p>Запросы {@link ExerciseTopics} возвращают только <em>видимые</em> узлы: лист видим при
 * {@code published ∧ enabled}, раздел — если в его поддереве есть видимый лист. Отображаемое имя
 * и путь ({@link #displayTopic}, {@link #path}) строятся по <em>полному</em> каталогу, чтобы тема
 * снятого с публикации узла продолжала отображаться названием, а не slug.</p>
 */
public class GrammarTopicCatalog implements ExerciseTopics {

    private static final String PATH_SEPARATOR = " › ";

    private static final String SPECS_DIRECTORY = "specs/";

    private static final String SPEC_SUFFIX = ".json";

    private static final int MAX_SUBTOPICS_IN_DISPLAY = 5;

    private final JsonMapper jsonMapper = JsonMapper.builder()
            .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .build();

    private final Map<String, GrammarNode> bySlug;

    private final Map<String, List<GrammarNode>> childrenByParent;

    private final List<GrammarNode> roots;

    private final Map<String, TopicSpecification> specs;

    private final Set<String> visibleSlugs;

    /**
     * @param indexResourcePath classpath-путь индекса, например {@code /exercise/topics/grammar-topics.json};
     *                          спецификации читаются из {@code specs/} рядом с ним
     */
    public GrammarTopicCatalog(String indexResourcePath) {
        Objects.requireNonNull(indexResourcePath, "indexResourcePath must not be null");
        var rawNodes = loadIndex(indexResourcePath);
        checkStructure(rawNodes);
        var nodes = buildNodes(rawNodes);
        this.bySlug = indexBySlug(nodes);
        this.childrenByParent = groupChildren(nodes);
        this.roots = nodes.stream()
                .filter(node -> node.parentSlug() == null)
                .sorted(Comparator.comparingInt(GrammarNode::sortOrder))
                .toList();
        checkUniqueLeafNames();
        this.specs = loadSpecifications(specsDirectory(indexResourcePath));
        this.visibleSlugs = computeVisibleSlugs();
    }

    // ------------------------------------------------------------------ loading

    private List<NodeJson> loadIndex(String resourcePath) {
        try (InputStream in = GrammarTopicCatalog.class.getResourceAsStream(resourcePath)) {
            if (in == null) {
                throw new IllegalStateException("Grammar topics resource not found: " + resourcePath);
            }
            return List.of(jsonMapper.readValue(in, NodeJson[].class));
        } catch (IOException | JacksonException e) {
            throw new IllegalStateException("Failed to load grammar topics resource: " + resourcePath, e);
        }
    }

    private static void checkStructure(List<NodeJson> rawNodes) {
        var slugs = new HashSet<String>();
        for (var raw : rawNodes) {
            if (raw.slug() == null) {
                throw new IllegalStateException("Grammar node without slug (name: '%s')".formatted(raw.name()));
            }
            if (!slugs.add(raw.slug())) {
                throw new IllegalStateException("Duplicate grammar topic slug: " + raw.slug());
            }
        }
        var parentBySlug = new HashMap<String, String>();
        for (var raw : rawNodes) {
            if (raw.parentSlug() != null && !slugs.contains(raw.parentSlug())) {
                throw new IllegalStateException("Grammar topic '%s' references missing parent '%s'"
                        .formatted(raw.slug(), raw.parentSlug()));
            }
            parentBySlug.put(raw.slug(), raw.parentSlug());
        }
        for (var slug : parentBySlug.keySet()) {
            var visited = new HashSet<String>();
            for (var current = slug; current != null; current = parentBySlug.get(current)) {
                if (!visited.add(current)) {
                    throw new IllegalStateException(
                            "Grammar topics tree contains a cycle at '%s'".formatted(slug));
                }
            }
        }
    }

    private static List<GrammarNode> buildNodes(List<NodeJson> rawNodes) {
        var parents = rawNodes.stream()
                .map(NodeJson::parentSlug)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        var nodes = new ArrayList<GrammarNode>();
        for (var raw : rawNodes) {
            try {
                nodes.add(parents.contains(raw.slug()) ? raw.toSection() : raw.toTopic());
            } catch (IllegalArgumentException | NullPointerException e) {
                throw new IllegalStateException(
                        "Invalid grammar node '%s': %s".formatted(raw.slug(), e.getMessage()), e);
            }
        }
        return nodes;
    }

    private static Map<String, GrammarNode> indexBySlug(List<GrammarNode> nodes) {
        var index = new LinkedHashMap<String, GrammarNode>();
        nodes.forEach(node -> index.put(node.slug(), node));
        return Collections.unmodifiableMap(index);
    }

    private static Map<String, List<GrammarNode>> groupChildren(List<GrammarNode> nodes) {
        var map = new HashMap<String, List<GrammarNode>>();
        for (var node : nodes) {
            if (node.parentSlug() != null) {
                map.computeIfAbsent(node.parentSlug(), key -> new ArrayList<>()).add(node);
            }
        }
        map.values().forEach(list -> list.sort(Comparator.comparingInt(GrammarNode::sortOrder)));
        return map;
    }

    private void checkUniqueLeafNames() {
        var firstSlugByName = new HashMap<String, String>();
        for (var node : bySlug.values()) {
            if (node instanceof GrammarTopic topic) {
                var previous = firstSlugByName.putIfAbsent(normalizeName(topic.name()), topic.slug());
                if (previous != null) {
                    throw new IllegalStateException("Grammar topics '%s' and '%s' have the same normalized name '%s'"
                            .formatted(previous, topic.slug(), topic.name()));
                }
            }
        }
    }

    private static String normalizeName(String name) {
        return name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", " ").trim();
    }

    private static String specsDirectory(String indexResourcePath) {
        var lastSlash = indexResourcePath.lastIndexOf('/');
        return indexResourcePath.substring(0, lastSlash + 1) + SPECS_DIRECTORY;
    }

    private Map<String, TopicSpecification> loadSpecifications(String specsDirectory) {
        var files = listSpecificationFiles(specsDirectory);
        for (var fileSlug : files.keySet()) {
            if (!(bySlug.get(fileSlug) instanceof GrammarTopic)) {
                throw new IllegalStateException(
                        "Specification file '%s%s%s' has no matching leaf topic in the index"
                                .formatted(SPECS_DIRECTORY, fileSlug, SPEC_SUFFIX));
            }
        }
        var result = new LinkedHashMap<String, TopicSpecification>();
        for (var node : bySlug.values()) {
            if (!(node instanceof GrammarTopic topic)) {
                continue;
            }
            var resource = files.get(topic.slug());
            if (resource != null) {
                var raw = readSpecification(topic.slug(), resource);
                if (topic.enabled()) {
                    result.put(topic.slug(), buildSpecification(topic, raw));
                }
            } else if (topic.enabled()) {
                throw new IllegalStateException(
                        "Topic '%s' is enabled but has no specification file '%s%s%s'"
                                .formatted(topic.slug(), SPECS_DIRECTORY, topic.slug(), SPEC_SUFFIX));
            }
        }
        return Collections.unmodifiableMap(result);
    }

    private static Map<String, Resource> listSpecificationFiles(String specsDirectory) {
        var pattern = "classpath*:" + specsDirectory.replaceFirst("^/", "") + "*" + SPEC_SUFFIX;
        try {
            var files = new TreeMap<String, Resource>();
            for (var resource : new PathMatchingResourcePatternResolver().getResources(pattern)) {
                var filename = Objects.requireNonNull(resource.getFilename(), "resource filename");
                files.put(filename.substring(0, filename.length() - SPEC_SUFFIX.length()), resource);
            }
            return files;
        } catch (IOException e) {
            throw new IllegalStateException("Failed to list grammar topic specifications: " + specsDirectory, e);
        }
    }

    private SpecJson readSpecification(String slug, Resource resource) {
        try (InputStream in = resource.getInputStream()) {
            var raw = jsonMapper.readValue(in, SpecJson.class);
            if (!Objects.equals(slug, raw.slug())) {
                throw new IllegalStateException(
                        "Specification file '%s%s%s' declares slug '%s' that does not match the file name"
                                .formatted(SPECS_DIRECTORY, slug, SPEC_SUFFIX, raw.slug()));
            }
            return raw;
        } catch (IOException | JacksonException e) {
            throw new IllegalStateException(
                    "Failed to read specification '%s%s%s'".formatted(SPECS_DIRECTORY, slug, SPEC_SUFFIX), e);
        }
    }

    private static TopicSpecification buildSpecification(GrammarTopic topic, SpecJson raw) {
        try {
            var specification = raw.toDomain();
            if (topic.cefrLevels().size() >= 2) {
                var missing = topic.cefrLevels().stream()
                        .filter(level -> !specification.levelScope().containsKey(level))
                        .toList();
                if (!missing.isEmpty()) {
                    throw new IllegalArgumentException(
                            "levelScope does not cover CEFR levels " + missing);
                }
            }
            return specification;
        } catch (IllegalArgumentException | NullPointerException e) {
            throw new IllegalStateException(
                    "Invalid specification of enabled topic '%s' (%s%s%s): %s"
                            .formatted(topic.slug(), SPECS_DIRECTORY, topic.slug(), SPEC_SUFFIX, e.getMessage()), e);
        }
    }

    private Set<String> computeVisibleSlugs() {
        var visible = new HashSet<String>();
        for (var node : bySlug.values()) {
            if (node instanceof GrammarTopic topic && topic.visible()) {
                for (var current = (GrammarNode) topic; current != null;
                     current = current.parentSlug() == null ? null : bySlug.get(current.parentSlug())) {
                    visible.add(current.slug());
                }
            }
        }
        return Set.copyOf(visible);
    }

    // ------------------------------------------------------------------ ExerciseTopics (visible only)

    @Override
    public List<TopicView> roots() {
        return roots.stream().filter(this::isVisible).map(GrammarTopicCatalog::toView).toList();
    }

    @Override
    public List<TopicView> children(String slug) {
        return visibleChildren(slug).stream().map(GrammarTopicCatalog::toView).toList();
    }

    @Override
    public List<TopicView> search(String query) {
        if (query == null || query.isBlank()) {
            return List.of();
        }
        var normalized = query.trim().toLowerCase(Locale.ROOT);
        return visibleLeaves().stream()
                .filter(topic -> topic.name().toLowerCase(Locale.ROOT).contains(normalized))
                .map(GrammarTopicCatalog::toView)
                .toList();
    }

    @Override
    public boolean exists(String slug) {
        return slug != null && visibleSlugs.contains(slug);
    }

    @Override
    public Optional<TopicView> find(String slug) {
        return visibleNode(slug).map(GrammarTopicCatalog::toView);
    }

    @Override
    public Optional<TopicView> parent(String slug) {
        return visibleNode(slug)
                .map(GrammarNode::parentSlug)
                .flatMap(this::visibleNode)
                .map(GrammarTopicCatalog::toView);
    }

    /** Путь от корня до узла по <em>полному</em> каталогу; пустая строка для неизвестного slug. */
    @Override
    public String path(String slug) {
        var node = slug == null ? null : bySlug.get(slug);
        if (node == null) {
            return "";
        }
        var names = new ArrayList<String>();
        for (var current = node; current != null;
             current = current.parentSlug() == null ? null : bySlug.get(current.parentSlug())) {
            names.add(0, current.name());
        }
        return String.join(PATH_SEPARATOR, names);
    }

    /**
     * Строит отображаемую тему для генерации/PDF: путь каталога для предустановленной темы (по
     * полному каталогу, включая черновики; для раздела — с пометкой «раздел» и ограниченным
     * перечнем видимых подтем) и свободный текст для «своей темы».
     */
    @Override
    public String displayTopic(ExerciseTopic topic) {
        Objects.requireNonNull(topic, "topic must not be null");
        if (topic instanceof CustomTopic custom) {
            return custom.name();
        }
        if (topic instanceof CatalogTopic catalog) {
            return displayCatalogTopic(catalog.slug());
        }
        if (topic instanceof ReviewTopic) {
            return ReviewTopic.LABEL;
        }
        if (topic instanceof NoTopic) {
            return "";
        }
        throw new IllegalArgumentException("Unsupported ExerciseTopic: " + topic.getClass());
    }

    private String displayCatalogTopic(String slug) {
        var node = bySlug.get(slug);
        if (node == null) {
            return slug;
        }
        var path = path(slug);
        var visibleChildren = visibleChildren(slug).stream().map(GrammarNode::name).toList();
        if (visibleChildren.isEmpty()) {
            return path;
        }
        var limited = visibleChildren.stream()
                .limit(MAX_SUBTOPICS_IN_DISPLAY)
                .collect(Collectors.joining(", "));
        var suffix = visibleChildren.size() > MAX_SUBTOPICS_IN_DISPLAY ? ", …" : "";
        return path + " (раздел: " + limited + suffix + ")";
    }

    // ------------------------------------------------------------------ catalog queries (application)

    /**
     * Тема, доступная для выбора и генерации: лист с {@code published ∧ enabled}. Раздел,
     * черновик, {@code enabled=false}, неизвестный и пустой slug дают пустой результат.
     */
    public Optional<GrammarTopic> findSelectable(String slug) {
        if (slug == null || slug.isBlank()) {
            return Optional.empty();
        }
        return Optional.ofNullable(bySlug.get(slug))
                .filter(GrammarTopic.class::isInstance)
                .map(GrammarTopic.class::cast)
                .filter(GrammarTopic::visible);
    }

    /** Методическая спецификация включённого листа; пусто для раздела, заготовки и неизвестного slug. */
    public Optional<TopicSpecification> topicSpec(String slug) {
        return Optional.ofNullable(slug).map(specs::get);
    }

    /** Все видимые листья в порядке обхода дерева (для списка тем LLM-валидации «своей темы»). */
    public List<GrammarTopic> visibleLeaves() {
        var result = new ArrayList<GrammarTopic>();
        for (var root : roots) {
            collectVisibleLeaves(root, result);
        }
        return result;
    }

    /** Все узлы полного каталога (включая черновики) в порядке обхода дерева. */
    public List<GrammarNode> allNodes() {
        var result = new ArrayList<GrammarNode>();
        for (var root : roots) {
            collectAll(root, result);
        }
        return result;
    }

    private void collectVisibleLeaves(GrammarNode node, List<GrammarTopic> result) {
        if (!isVisible(node)) {
            return;
        }
        if (node instanceof GrammarTopic topic) {
            result.add(topic);
            return;
        }
        childrenByParent.getOrDefault(node.slug(), List.of()).forEach(child -> collectVisibleLeaves(child, result));
    }

    private void collectAll(GrammarNode node, List<GrammarNode> result) {
        result.add(node);
        childrenByParent.getOrDefault(node.slug(), List.of()).forEach(child -> collectAll(child, result));
    }

    private boolean isVisible(GrammarNode node) {
        return visibleSlugs.contains(node.slug());
    }

    private Optional<GrammarNode> visibleNode(String slug) {
        if (slug == null || !visibleSlugs.contains(slug)) {
            return Optional.empty();
        }
        return Optional.of(bySlug.get(slug));
    }

    private List<GrammarNode> visibleChildren(String slug) {
        if (slug == null || !visibleSlugs.contains(slug)) {
            return List.of();
        }
        return childrenByParent.getOrDefault(slug, List.of()).stream().filter(this::isVisible).toList();
    }

    private static TopicView toView(GrammarNode node) {
        if (node instanceof GrammarTopic topic) {
            return new TopicView(topic.slug(), topic.name(), topic.nameRu(), true, topic.accessTier(),
                    topic.cefrLevels().stream().map(CefrLevel::name).toList());
        }
        return new TopicView(node.slug(), node.name(), node.nameRu(), false, null, List.of());
    }

    // ------------------------------------------------------------------ JSON DTOs

    /** Запись индекса: раздел (без полей листа) или лист (с {@code cefrLevels}/tier/published/enabled). */
    private record NodeJson(
            String slug,
            String parentSlug,
            String name,
            String nameRu,
            Integer sortOrder,
            List<String> cefrLevels,
            String accessTier,
            Boolean published,
            Boolean enabled
    ) {

        GrammarSection toSection() {
            if (cefrLevels != null || accessTier != null || published != null || enabled != null) {
                throw new IllegalArgumentException(
                        "section must not declare cefrLevels, accessTier, published or enabled");
            }
            return new GrammarSection(slug, parentSlug, name, nameRu, sortOrderOrZero());
        }

        GrammarTopic toTopic() {
            Objects.requireNonNull(cefrLevels, "leaf must declare cefrLevels");
            Objects.requireNonNull(accessTier, "leaf must declare accessTier");
            Objects.requireNonNull(published, "leaf must declare published");
            Objects.requireNonNull(enabled, "leaf must declare enabled");
            return new GrammarTopic(slug, parentSlug, name, nameRu, sortOrderOrZero(),
                    cefrLevels.stream().map(CefrLevel::parse).toList(),
                    AccessTier.valueOf(accessTier), published, enabled);
        }

        private int sortOrderOrZero() {
            return sortOrder == null ? 0 : sortOrder;
        }
    }

    private record SpecJson(
            String slug,
            String description,
            List<String> learningObjectives,
            List<String> grammarRules,
            List<ExampleJson> examples,
            List<ErrorJson> commonErrors,
            ConstraintsJson generationConstraints,
            Map<String, String> levelScope
    ) {

        TopicSpecification toDomain() {
            Objects.requireNonNull(examples, "examples must not be null");
            Objects.requireNonNull(commonErrors, "commonErrors must not be null");
            Objects.requireNonNull(generationConstraints, "generationConstraints must not be null");
            var scope = new TreeMap<CefrLevel, String>();
            if (levelScope != null) {
                levelScope.forEach((level, text) -> scope.put(CefrLevel.parse(level), text));
            }
            return new TopicSpecification(slug, description, learningObjectives, grammarRules,
                    examples.stream().map(e -> new Example(e.text(), e.note())).toList(),
                    commonErrors.stream().map(e -> new CommonError(e.incorrect(), e.correct(), e.explanation()))
                            .toList(),
                    new GenerationConstraints(generationConstraints.allowed(), generationConstraints.forbidden(),
                            GenerationConstraints.compileAnchored(generationConstraints.answerMustNotMatch())),
                    scope);
        }
    }

    private record ExampleJson(String text, String note) {
    }

    private record ErrorJson(String incorrect, String correct, String explanation) {
    }

    private record ConstraintsJson(List<String> allowed, List<String> forbidden, List<String> answerMustNotMatch) {
    }
}
