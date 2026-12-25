package com.hydroyura.eta.chatbot.view.videos;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit-тесты каталога обучающих тем (issue #113, spec {@code learning-videos}): ровно шесть тем
 * в фиксированном порядке, уникальные стабильные id (они же ключи конфигурации и payload
 * callback), русские plain-text подписи и caption в лимитах Telegram.
 */
class VideoTopicTest {

    private static final List<String> EXPECTED_ORDER = List.of(
            "registration", "student", "lesson", "exercise", "account", "support");

    private static final int MAX_BUTTON_BYTES = 64;

    private static final int MAX_CAPTION_LENGTH = 1024;

    @Test
    void catalogShouldContainExactlySixTopicsInFixedOrder() {
        var ids = Arrays.stream(VideoTopic.values()).map(VideoTopic::id).toList();

        assertThat(ids).containsExactlyElementsOf(EXPECTED_ORDER);
        assertThat(VideoTopic.values()).hasSize(6);
    }

    @Test
    void idsShouldBeUniqueNonBlankAndResolvableById() {
        var ids = Arrays.stream(VideoTopic.values()).map(VideoTopic::id).toList();

        assertThat(ids).doesNotHaveDuplicates().noneMatch(String::isBlank);
        for (var topic : VideoTopic.values()) {
            assertThat(VideoTopic.byId(topic.id())).contains(topic);
        }
        assertThat(VideoTopic.byId("unknown-topic")).isEmpty();
        assertThat(VideoTopic.byId(null)).isEmpty();
    }

    @ParameterizedTest
    @MethodSource("topics")
    void buttonLabelShouldBeRussianPlainTextWithinTelegramLimit(VideoTopic topic) {
        var label = topic.buttonLabel();

        assertThat(label).isNotBlank();
        assertThat(label.getBytes(StandardCharsets.UTF_8).length).as("подпись кнопки %s", topic.id())
                .isLessThanOrEqualTo(MAX_BUTTON_BYTES);
        assertRussianPlainText(label);
    }

    @ParameterizedTest
    @MethodSource("topics")
    void captionShouldBeRussianPlainTextWithinTelegramLimit(VideoTopic topic) {
        var caption = topic.caption();

        assertThat(caption).isNotBlank();
        assertThat(caption.length()).as("длина caption %s", topic.id())
                .isLessThanOrEqualTo(MAX_CAPTION_LENGTH);
        assertRussianPlainText(caption);
    }

    @Test
    void buttonLabelsAndCaptionsShouldBeUnique() {
        var labels = Arrays.stream(VideoTopic.values()).map(VideoTopic::buttonLabel).toList();
        var captions = Arrays.stream(VideoTopic.values()).map(VideoTopic::caption).toList();

        assertThat(labels).doesNotHaveDuplicates();
        assertThat(captions).doesNotHaveDuplicates();
    }

    private static Stream<VideoTopic> topics() {
        return Stream.of(VideoTopic.values());
    }

    private static void assertRussianPlainText(String value) {
        assertThat(value).containsPattern("[А-Яа-яЁё]");
        assertThat(value).doesNotContain("<b>", "<i>", "**", "`", "_", "http://", "https://", "data:video");
    }
}
