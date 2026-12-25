package com.hydroyura.eta.exercise.application.access;

import com.hydroyura.eta.exercise.api.exercise.AccessTier;
import com.hydroyura.eta.exercise.api.exercise.CatalogTopic;
import com.hydroyura.eta.exercise.api.exercise.CustomTopic;
import com.hydroyura.eta.exercise.api.exercise.ExerciseGenerationException;
import com.hydroyura.eta.exercise.api.exercise.NoTopic;
import com.hydroyura.eta.exercise.api.exercise.ReviewTopic;
import com.hydroyura.eta.exercise.api.exercise.TopicAccessDeniedException;
import com.hydroyura.eta.exercise.api.exercise.TopicUnavailableException;
import com.hydroyura.eta.exercise.application.topic.GrammarTopicCatalog;
import com.hydroyura.eta.shared.api.DomainException;
import com.hydroyura.eta.teacher.api.teacher.FindSubscriptionPlan;
import com.hydroyura.eta.teacher.api.teacher.SubscriptionPlan;
import com.hydroyura.eta.teacher.api.teacher.TeacherId;
import com.hydroyura.eta.teacher.api.teacher.TeacherNotFoundException;
import java.util.EnumMap;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Матрица правила доступа: план × tier × каталожная/своя тема × настройка tier «своей темы».
 * Каталог тестовый: present-simple/past-simple — FREE, present-continuous — PREMIUM,
 * future-simple — черновик (PREMIUM), tenses-and-aspects — раздел.
 */
class TopicAccessPolicyTest {

    private static final GrammarTopicCatalog CATALOG =
            new GrammarTopicCatalog("/exercise/topics/v2/standard/grammar-topics.json");

    private static final TeacherId TEACHER = TeacherId.generate();

    private static TopicAccessPolicy policy(SubscriptionPlan plan, AccessTier customTier) {
        return new TopicAccessPolicy(id -> plan, CATALOG, customTier);
    }

    static Stream<Arguments> catalogMatrix() {
        return Stream.of(
                Arguments.of(SubscriptionPlan.FREE, "present-simple", true),
                Arguments.of(SubscriptionPlan.FREE, "past-simple", true),
                Arguments.of(SubscriptionPlan.FREE, "present-continuous", false),
                Arguments.of(SubscriptionPlan.PREMIUM, "present-simple", true),
                Arguments.of(SubscriptionPlan.PREMIUM, "present-continuous", true));
    }

    @ParameterizedTest(name = "{0} × {1} → allowed={2}")
    @MethodSource("catalogMatrix")
    void shouldApplyPlanToCatalogTopicTier(SubscriptionPlan plan, String slug, boolean allowed) {
        var policy = policy(plan, AccessTier.PREMIUM);

        if (allowed) {
            assertThatCode(() -> policy.requireAccess(TEACHER, new CatalogTopic(slug))).doesNotThrowAnyException();
        } else {
            assertThatThrownBy(() -> policy.requireAccess(TEACHER, new CatalogTopic(slug)))
                    .isInstanceOfSatisfying(TopicAccessDeniedException.class, e -> {
                        assertThat(e.requiredTier()).isEqualTo(AccessTier.PREMIUM);
                        assertThat(e.topicLabel()).isEqualTo(slug);
                    });
        }
    }

    static Stream<Arguments> customTopicMatrix() {
        return Stream.of(
                Arguments.of(SubscriptionPlan.FREE, AccessTier.PREMIUM, false),
                Arguments.of(SubscriptionPlan.PREMIUM, AccessTier.PREMIUM, true),
                Arguments.of(SubscriptionPlan.FREE, AccessTier.FREE, true),
                Arguments.of(SubscriptionPlan.PREMIUM, AccessTier.FREE, true));
    }

    @ParameterizedTest(name = "{0} × custom tier {1} → allowed={2}")
    @MethodSource("customTopicMatrix")
    void shouldApplyPlanToCustomTopicUsingConfiguredTier(SubscriptionPlan plan, AccessTier customTier,
            boolean allowed) {
        var policy = policy(plan, customTier);

        if (allowed) {
            assertThatCode(() -> policy.requireAccess(TEACHER, new CustomTopic("Past Perfect")))
                    .doesNotThrowAnyException();
        } else {
            assertThatThrownBy(() -> policy.requireAccess(TEACHER, new CustomTopic("Past Perfect")))
                    .isInstanceOfSatisfying(TopicAccessDeniedException.class, e -> {
                        assertThat(e.requiredTier()).isEqualTo(customTier);
                        assertThat(e.getMessage()).doesNotContain("Past Perfect");
                    });
        }
        assertThat(policy.customTopicTier()).isEqualTo(customTier);
    }

    @ParameterizedTest
    @EnumSource(SubscriptionPlan.class)
    void unavailableTopicShouldBeRejectedForEveryPlanBeforePlanIsEvenResolved(SubscriptionPlan plan) {
        FindSubscriptionPlan mustNotBeCalled = id -> {
            throw new AssertionError("plan must not be resolved for an unavailable topic");
        };
        var policy = new TopicAccessPolicy(mustNotBeCalled, CATALOG, AccessTier.PREMIUM);

        for (var slug : new String[]{"future-simple",
                "tenses-and-aspects",
                "unknown-slug"}) {
            assertThatThrownBy(() -> policy.requireAccess(TEACHER, new CatalogTopic(slug)))
                    .isInstanceOf(TopicUnavailableException.class)
                    .isInstanceOf(ExerciseGenerationException.class);
        }
        assertThat(plan).isNotNull();
    }

    @Test
    void unavailableTopicShouldBeRejectedForPremiumPlanToo() {
        var policy = policy(SubscriptionPlan.PREMIUM, AccessTier.PREMIUM);

        assertThatThrownBy(() -> policy.requireAccess(TEACHER, new CatalogTopic("future-simple")))
                .isInstanceOf(TopicUnavailableException.class);
    }

    @Test
    void accessDeniedShouldBeDomainExceptionButNotGenerationException() {
        assertThat(new TopicAccessDeniedException("present-continuous", AccessTier.PREMIUM))
                .isInstanceOf(DomainException.class)
                .isNotInstanceOf(ExerciseGenerationException.class);
    }

    @ParameterizedTest
    @EnumSource(SubscriptionPlan.class)
    void reviewTopicShouldBeAllowedForEveryPlanWithoutReadingPlan(SubscriptionPlan plan) {
        FindSubscriptionPlan mustNotBeCalled = id -> {
            throw new AssertionError("plan must not be resolved for review topic");
        };
        var policy = new TopicAccessPolicy(mustNotBeCalled, CATALOG, AccessTier.PREMIUM);

        assertThatCode(() -> policy.requireAccess(TEACHER, ReviewTopic.INSTANCE)).doesNotThrowAnyException();
        assertThat(plan).isNotNull();
    }

    @ParameterizedTest
    @EnumSource(SubscriptionPlan.class)
    void noTopicShouldBeAllowedForEveryPlanWithoutReadingPlan(SubscriptionPlan plan) {
        FindSubscriptionPlan mustNotBeCalled = id -> {
            throw new AssertionError("plan must not be resolved for no-topic");
        };
        var policy = new TopicAccessPolicy(mustNotBeCalled, CATALOG, AccessTier.PREMIUM);

        assertThatCode(() -> policy.requireAccess(TEACHER, NoTopic.INSTANCE)).doesNotThrowAnyException();
        assertThat(plan).isNotNull();
    }

    @Test
    void noTopicShouldHaveNoAccessTier() {
        var policy = policy(SubscriptionPlan.FREE, AccessTier.PREMIUM);

        assertThatThrownBy(() -> policy.requiredTier(NoTopic.INSTANCE))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void reviewTopicShouldHaveNoAccessTier() {
        var policy = policy(SubscriptionPlan.FREE, AccessTier.PREMIUM);

        assertThatThrownBy(() -> policy.requiredTier(ReviewTopic.INSTANCE))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void availableTiersShouldFollowPlan() {
        assertThat(policy(SubscriptionPlan.FREE, AccessTier.PREMIUM).availableTiers(TEACHER))
                .containsExactly(AccessTier.FREE);
        assertThat(policy(SubscriptionPlan.PREMIUM, AccessTier.PREMIUM).availableTiers(TEACHER))
                .containsExactlyInAnyOrder(AccessTier.FREE, AccessTier.PREMIUM);
    }

    @Test
    void teacherNotFoundShouldPropagateInsteadOfGrantingAccess() {
        var policy = new TopicAccessPolicy(id -> {
            throw new TeacherNotFoundException(id);
        }, CATALOG, AccessTier.PREMIUM);

        assertThatThrownBy(() -> policy.requireAccess(TEACHER, new CatalogTopic("present-simple")))
                .isInstanceOf(TeacherNotFoundException.class);
        assertThatThrownBy(() -> policy.availableTiers(TEACHER)).isInstanceOf(TeacherNotFoundException.class);
    }

    @Test
    void ruleShouldBeDrivenByThePlanMapSoPlansAreExtendedWithoutTouchingGeneratorCode() {
        // Канарейка расширяемости (A-7): другое соответствие план→tier задаётся только картой.
        var strict = new EnumMap<SubscriptionPlan, Set<AccessTier>>(SubscriptionPlan.class);
        strict.put(SubscriptionPlan.FREE, Set.of());
        strict.put(SubscriptionPlan.PREMIUM, Set.of(AccessTier.PREMIUM));
        var policy = new TopicAccessPolicy(id -> SubscriptionPlan.FREE, CATALOG, AccessTier.PREMIUM, strict);

        assertThatThrownBy(() -> policy.requireAccess(TEACHER, new CatalogTopic("present-simple")))
                .isInstanceOf(TopicAccessDeniedException.class);
    }

    @Test
    void shouldFailFastWhenAPlanHasNoRowInTheMap() {
        Map<SubscriptionPlan, Set<AccessTier>> incomplete = Map.of(SubscriptionPlan.FREE, Set.of(AccessTier.FREE));

        assertThatThrownBy(() -> new TopicAccessPolicy(id -> SubscriptionPlan.FREE, CATALOG, AccessTier.PREMIUM,
                incomplete))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("PREMIUM");
    }

    @Test
    void shouldRejectNullTeacherId() {
        var policy = policy(SubscriptionPlan.PREMIUM, AccessTier.PREMIUM);

        assertThatThrownBy(() -> policy.requireAccess(null, new CatalogTopic("present-simple")))
                .isInstanceOf(NullPointerException.class);
    }
}
