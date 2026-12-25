package com.hydroyura.eta.chatbot.application.config.properties;

import com.hydroyura.eta.chatbot.view.videos.VideoTopic;
import java.io.IOException;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.io.ClassPathResource;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit- и binding-тесты конфигурации обучающих роликов (issue #113, design D10, F1):
 * {@code eta.chatbot.videos.file-ids.<topic-id>} — отдельное значение {@code file_id} на тему,
 * пустое/отсутствующее значение допустимо; {@code application.yaml} объявляет ровно 6 ключей тем
 * с пустыми env-плейсхолдерами {@code ${ETA_VIDEO_<TOPIC>:}}.
 */
class ChatbotVideoPropertiesTest {

    private static final String PREFIX = "eta.chatbot.videos.file-ids.";

    @Test
    void emptyConfigurationShouldGiveNullForEveryTopic() {
        var properties = new ChatbotVideoProperties();

        for (var topic : VideoTopic.values()) {
            assertThat(properties.fileId(topic.id())).as("fileId(%s)", topic.id()).isNull();
        }
    }

    @Test
    void eachTopicShouldHaveIndependentValue() {
        var properties = new ChatbotVideoProperties();
        properties.getFileIds().put("registration", "id-registration");

        assertThat(properties.fileId("registration")).isEqualTo("id-registration");
        for (var topic : VideoTopic.values()) {
            if (!"registration".equals(topic.id())) {
                assertThat(properties.fileId(topic.id())).as("fileId(%s)", topic.id()).isNull();
            }
        }
    }

    @Test
    void blankOrSpacedValueShouldBeTreatedAsMissing() {
        var properties = new ChatbotVideoProperties();
        properties.getFileIds().put("registration", "   ");
        properties.getFileIds().put("student", "");
        properties.getFileIds().put("lesson", " \n ");
        properties.getFileIds().put("exercise", null);
        properties.getFileIds().put("account", "  id-account  ");
        properties.getFileIds().put("support", "id-support");

        assertThat(properties.fileId("registration")).isNull();
        assertThat(properties.fileId("student")).isNull();
        assertThat(properties.fileId("lesson")).isNull();
        assertThat(properties.fileId("exercise")).isNull();
        assertThat(properties.fileId("account")).isEqualTo("id-account");
        assertThat(properties.fileId("support")).isEqualTo("id-support");
    }

    @Test
    void missingOrNullKeyShouldBeNull() {
        var properties = new ChatbotVideoProperties();
        properties.getFileIds().put("registration", "id-registration");

        assertThat(properties.fileId("unknown")).isNull();
        assertThat(properties.fileId(null)).isNull();
    }

    @Test
    void everyCatalogTopicShouldResolveByItsId() {
        var properties = new ChatbotVideoProperties();
        for (var topic : VideoTopic.values()) {
            properties.getFileIds().put(topic.id(), "file-id-" + topic.id());
        }

        for (var topic : VideoTopic.values()) {
            assertThat(properties.fileId(topic.id())).isEqualTo("file-id-" + topic.id());
        }
    }

    @Test
    void binderShouldBindKebabCaseFileIdsForAllSixTopics() {
        var source = new MapConfigurationPropertySource(Map.of(
                "eta.chatbot.videos.file-ids.registration", "reg",
                "eta.chatbot.videos.file-ids.student", "stu",
                "eta.chatbot.videos.file-ids.lesson", "les",
                "eta.chatbot.videos.file-ids.exercise", "exe",
                "eta.chatbot.videos.file-ids.account", "acc",
                "eta.chatbot.videos.file-ids.support", "sup"));

        var properties = new Binder(source)
                .bind("eta.chatbot.videos", Bindable.of(ChatbotVideoProperties.class))
                .get();

        assertThat(properties.getFileIds()).hasSize(VideoTopic.values().length);
        assertThat(properties.fileId("registration")).isEqualTo("reg");
        assertThat(properties.fileId("student")).isEqualTo("stu");
        assertThat(properties.fileId("lesson")).isEqualTo("les");
        assertThat(properties.fileId("exercise")).isEqualTo("exe");
        assertThat(properties.fileId("account")).isEqualTo("acc");
        assertThat(properties.fileId("support")).isEqualTo("sup");
    }

    @Test
    void binderShouldGiveEmptyMapForMissingSection() {
        var source = new MapConfigurationPropertySource(Map.of("eta.chatbot.videos.other", "value"));

        var properties = new Binder(source)
                .bind("eta.chatbot.videos", Bindable.of(ChatbotVideoProperties.class))
                .orElseGet(ChatbotVideoProperties::new);

        assertThat(properties.getFileIds()).isEmpty();
    }

    @Test
    void applicationYamlShouldDeclareExactlySixEmptyEnvFileIdPlaceholders() throws IOException {
        var yamlFileIds = applicationYamlFileIds();

        assertThat(yamlFileIds.keySet())
                .containsExactlyInAnyOrderElementsOf(Arrays.stream(VideoTopic.values())
                        .map(VideoTopic::id)
                        .toList());
        for (var topic : VideoTopic.values()) {
            assertThat(yamlFileIds.get(topic.id())).as("application.yaml file-id темы %s", topic.id())
                    .isEqualTo("${ETA_VIDEO_" + topic.id().toUpperCase(Locale.ROOT) + ":}");
        }
    }

    private static Map<String, String> applicationYamlFileIds() throws IOException {
        var sources = new YamlPropertySourceLoader().load("application", new ClassPathResource("application.yaml"));
        var result = new LinkedHashMap<String, String>();
        for (var propertySource : sources) {
            if (!(propertySource instanceof MapPropertySource mapSource)) {
                continue;
            }
            for (var entry : mapSource.getSource().entrySet()) {
                if (entry.getKey().startsWith(PREFIX)) {
                    result.put(entry.getKey().substring(PREFIX.length()), String.valueOf(entry.getValue()));
                }
            }
        }
        return result;
    }

    @Test
    void applicationYamlShouldNotContainUnexpectedVideoKeys() throws IOException {
        var sources = new YamlPropertySourceLoader().load("application", new ClassPathResource("application.yaml"));
        var known = Arrays.stream(VideoTopic.values()).map(VideoTopic::id).collect(Collectors.toSet());

        Set<String> configured = new TreeSet<>();
        for (var propertySource : sources) {
            if (propertySource instanceof MapPropertySource mapSource) {
                mapSource.getSource().keySet().stream()
                        .filter(key -> key.startsWith(PREFIX))
                        .map(key -> key.substring(PREFIX.length()))
                        .forEach(configured::add);
            }
        }

        assertThat(configured).isEqualTo(known);
    }
}
