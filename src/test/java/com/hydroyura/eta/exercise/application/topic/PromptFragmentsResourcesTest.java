package com.hydroyura.eta.exercise.application.topic;

import com.hydroyura.eta.exercise.domain.topic.GrammarTopic;
import java.io.IOException;
import java.util.Arrays;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Guard ресурсов промпт-фрагментов тем (до PR-3 серии #166): в {@code topics/prompts/} остаются
 * ровно 12 фрагментов опубликованных тем — по одному на каждую выбираемую тему, без осиротевших
 * файлов снятых с публикации (v1) тем.
 */
class PromptFragmentsResourcesTest {

    private static final String PROMPTS_PATTERN = "classpath*:exercise/topics/prompts/*.txt";

    private static final int EXPECTED_FRAGMENTS = 12;

    @Test
    void shouldContainExactlyTwelveFragmentsOfPublishedTopics() throws IOException {
        var catalog = new GrammarTopicCatalog("/exercise/topics/grammar-topics.json");
        var selectable = catalog.visibleLeaves().stream()
                .map(GrammarTopic::slug)
                .collect(Collectors.toCollection(TreeSet::new));

        Set<String> fragments = Arrays.stream(new PathMatchingResourcePatternResolver().getResources(PROMPTS_PATTERN))
                .map(resource -> Objects.requireNonNull(resource.getFilename()))
                .map(name -> name.substring(0, name.length() - ".txt".length()))
                .collect(Collectors.toCollection(TreeSet::new));

        assertThat(fragments).hasSize(EXPECTED_FRAGMENTS);
        assertThat(selectable).hasSize(EXPECTED_FRAGMENTS);
        assertThat(fragments)
                .as("prompt fragments must match exactly the published topics")
                .isEqualTo(selectable);
    }
}
