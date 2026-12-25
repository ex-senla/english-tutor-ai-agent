package com.hydroyura.eta.exercise.application.access;

import com.hydroyura.eta.exercise.api.exercise.AccessTier;
import com.hydroyura.eta.exercise.api.exercise.CatalogTopic;
import com.hydroyura.eta.exercise.api.exercise.CustomTopic;
import com.hydroyura.eta.exercise.api.exercise.ExerciseTopic;
import com.hydroyura.eta.exercise.api.exercise.NoTopic;
import com.hydroyura.eta.exercise.api.exercise.ReviewTopic;
import com.hydroyura.eta.exercise.api.exercise.TopicAccess;
import com.hydroyura.eta.exercise.api.exercise.TopicAccessDeniedException;
import com.hydroyura.eta.exercise.api.exercise.TopicUnavailableException;
import com.hydroyura.eta.exercise.application.topic.GrammarTopicCatalog;
import com.hydroyura.eta.teacher.api.teacher.FindSubscriptionPlan;
import com.hydroyura.eta.teacher.api.teacher.SubscriptionPlan;
import com.hydroyura.eta.teacher.api.teacher.TeacherId;
import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Единственное место правила «какой план даёт доступ к какому tier» (design D10, раздел (д)).
 *
 * <p>Правило задано картой «план → доступные tier»; новый план = новая константа
 * {@link SubscriptionPlan} + строка карты, без правок генератора, каталога и Telegram-обработчиков.
 * Конструктор требует строку карты для каждого плана — забытый план не откроет и не закроет доступ
 * молча. Порядок проверки: сначала доступность темы (для любого плана, в т. ч. PREMIUM и администратора),
 * затем план. Tier «своей темы» задаётся настройкой.</p>
 *
 * <p>Реализует порт {@link TopicAccess} для chatbot и вызывается use case генерации — решение
 * принимается в одном компоненте.</p>
 */
public class TopicAccessPolicy implements TopicAccess {

    /** Карта по умолчанию: FREE → {FREE}, PREMIUM → {FREE, PREMIUM}. */
    public static final Map<SubscriptionPlan, Set<AccessTier>> DEFAULT_TIERS_BY_PLAN = Map.of(
            SubscriptionPlan.FREE, Set.of(AccessTier.FREE),
            SubscriptionPlan.PREMIUM, Set.of(AccessTier.FREE, AccessTier.PREMIUM));

    private final FindSubscriptionPlan findSubscriptionPlan;

    private final GrammarTopicCatalog topicCatalog;

    private final Map<SubscriptionPlan, Set<AccessTier>> tiersByPlan;

    private final AccessTier customTopicTier;

    public TopicAccessPolicy(FindSubscriptionPlan findSubscriptionPlan, GrammarTopicCatalog topicCatalog,
            AccessTier customTopicTier) {
        this(findSubscriptionPlan, topicCatalog, customTopicTier, DEFAULT_TIERS_BY_PLAN);
    }

    public TopicAccessPolicy(FindSubscriptionPlan findSubscriptionPlan, GrammarTopicCatalog topicCatalog,
            AccessTier customTopicTier, Map<SubscriptionPlan, Set<AccessTier>> tiersByPlan) {
        this.findSubscriptionPlan = Objects.requireNonNull(findSubscriptionPlan,
                "findSubscriptionPlan must not be null");
        this.topicCatalog = Objects.requireNonNull(topicCatalog, "topicCatalog must not be null");
        this.customTopicTier = Objects.requireNonNull(customTopicTier, "customTopicTier must not be null");
        Objects.requireNonNull(tiersByPlan, "tiersByPlan must not be null");
        var copy = new EnumMap<SubscriptionPlan, Set<AccessTier>>(SubscriptionPlan.class);
        for (var plan : SubscriptionPlan.values()) {
            var tiers = tiersByPlan.get(plan);
            if (tiers == null) {
                throw new IllegalArgumentException("No access tiers configured for plan " + plan);
            }
            copy.put(plan, Set.copyOf(tiers));
        }
        this.tiersByPlan = copy;
    }

    /** Tier, доступные плану. */
    public Set<AccessTier> availableTiers(SubscriptionPlan plan) {
        Objects.requireNonNull(plan, "plan must not be null");
        return tiersByPlan.get(plan);
    }

    /** Решение для плана и tier темы: {@code true}, если план даёт этот tier. */
    public boolean allows(SubscriptionPlan plan, AccessTier requiredTier) {
        Objects.requireNonNull(requiredTier, "requiredTier must not be null");
        return availableTiers(plan).contains(requiredTier);
    }

    /**
     * Tier, необходимый теме: {@code accessTier} листа каталога либо настроенный tier «своей темы».
     *
     * @throws TopicUnavailableException тема каталога неизвестна, не лист, не опубликована или не включена
     */
    public AccessTier requiredTier(ExerciseTopic topic) {
        Objects.requireNonNull(topic, "topic must not be null");
        return switch (topic) {
            case CatalogTopic catalog -> topicCatalog.findSelectable(catalog.slug())
                    .orElseThrow(() -> new TopicUnavailableException(catalog.slug()))
                    .accessTier();
            case CustomTopic ignored -> customTopicTier;
            case ReviewTopic ignored -> throw new IllegalArgumentException(
                    "Review topic has no access tier (issue #102, design D7)");
            case NoTopic ignored -> throw new IllegalStateException(
                    "No-topic has no access tier (issue #103, design D4)");
        };
    }

    @Override
    public Set<AccessTier> availableTiers(TeacherId teacherId) {
        Objects.requireNonNull(teacherId, "teacherId must not be null");
        return availableTiers(findSubscriptionPlan.execute(teacherId));
    }

    @Override
    public AccessTier customTopicTier() {
        return customTopicTier;
    }

    @Override
    public void requireAccess(TeacherId teacherId, ExerciseTopic topic) {
        Objects.requireNonNull(teacherId, "teacherId must not be null");
        Objects.requireNonNull(topic, "topic must not be null");
        if (topic instanceof ReviewTopic) {
            // Режим «Повторение» доступен любому тарифу: план не читается (design D7).
            return;
        }
        if (topic instanceof NoTopic) {
            // Детерминированный тип без темы доступен любому тарифу: план и каталог не читаются (design D4).
            return;
        }
        var requiredTier = requiredTier(topic);
        var plan = findSubscriptionPlan.execute(teacherId);
        if (!allows(plan, requiredTier)) {
            throw new TopicAccessDeniedException(label(topic), requiredTier);
        }
    }

    private static String label(ExerciseTopic topic) {
        if (topic instanceof CatalogTopic catalog) {
            return catalog.slug();
        }
        if (topic instanceof ReviewTopic) {
            return "review";
        }
        return topic instanceof NoTopic ? "no-topic" : "custom-topic";
    }
}
