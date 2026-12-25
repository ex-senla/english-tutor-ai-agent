package com.hydroyura.eta.chatbot.view.exercise;

import com.hydroyura.eta.PostgresIntegrationTestBase;
import com.hydroyura.eta.chatbot.view.Callbacks;
import com.hydroyura.eta.chatbot.view.util.ViewUtils;
import com.hydroyura.eta.exercise.api.exercise.ExerciseTopics;
import com.hydroyura.eta.exercise.api.exercise.TopicView;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Guard-инвариант данных: payload-ы навигации/выбора темы, построенные реальными префиксами
 * view-слоя chatbot, помещаются в лимит Telegram (64 байта UTF-8).
 *
 * <p>Использует существующий канонический контекст {@link PostgresIntegrationTestBase}
 * (без нового Spring-контекста — бюджет {@code eta.test.expected-contexts} не меняется).</p>
 */
class TopicCallbackPayloadLimitTest extends PostgresIntegrationTestBase {

    @Autowired
    private ExerciseTopics exerciseTopics;

    @Test
    void allActiveTopicCallbacksShouldFitTelegramPayloadLimit() {
        var slugs = new ArrayList<String>();
        collectActiveSlugs(exerciseTopics.roots(), slugs);

        var tooLong = new ArrayList<String>();
        for (var slug : slugs) {
            for (var prefix : List.of(Callbacks.TOPIC_NAV, Callbacks.TOPIC, Callbacks.TOPIC_CATALOG)) {
                var payload = ViewUtils.createCallbackData(prefix, slug);
                var length = payload.getBytes(StandardCharsets.UTF_8).length;
                if (length > 64) {
                    tooLong.add(payload + " (" + length + " bytes)");
                }
            }
        }

        assertThat(tooLong)
                .as("active topic callbacks must fit Telegram payload limit; too long:\n%s", tooLong)
                .isEmpty();
    }

    @Test
    void allExerciseTypeSelectionCallbacksShouldFitTelegramPayloadLimit() {
        for (var payload : List.of(Callbacks.FILL_IN_THE_BLANK, Callbacks.MULTIPLE_CHOICE, Callbacks.MATCHING,
                Callbacks.SENTENCE_TRANSFORMATION, Callbacks.OPEN_CLOZE)) {
            var data = ViewUtils.createCallbackData(Callbacks.EXERCISE, payload);
            assertThat(data.getBytes(StandardCharsets.UTF_8).length)
                    .as("callback data %s", data).isLessThanOrEqualTo(64);
        }
    }

    private void collectActiveSlugs(List<TopicView> nodes, List<String> slugs) {
        for (var node : nodes) {
            slugs.add(node.slug());
            collectActiveSlugs(exerciseTopics.children(node.slug()), slugs);
        }
    }
}
