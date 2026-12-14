package com.hydroyura.eta.chatbot.domain.action;

import java.util.List;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class CallbackDataTest {

    @Test
    void shouldParsePrefixOnlyWithEmptyPayload() {
        var data = CallbackData.parse("topicnav");

        assertThat(data.prefix()).isEqualTo("topicnav");
        assertThat(data.parts()).containsExactly("topicnav");
        assertThat(data.subAction()).isEmpty();
        assertThat(data.payload()).isEmpty();
        assertThat(data.raw()).isEqualTo("topicnav");
    }

    @Test
    void shouldParseTrailingColonAsEmptyPayload() {
        var data = CallbackData.parse("topicnav:");

        assertThat(data.prefix()).isEqualTo("topicnav");
        assertThat(data.parts()).containsExactly("topicnav", "");
        assertThat(data.payload()).isEmpty();
        assertThat(data.raw()).isEqualTo("topicnav:");
    }

    @Test
    void shouldParseMultiPartPayload() {
        var data = CallbackData.parse("adm:back:menu");

        assertThat(data.prefix()).isEqualTo("adm");
        assertThat(data.parts()).containsExactly("adm", "back", "menu");
        assertThat(data.subAction()).contains("back");
        assertThat(data.arg(0)).isEqualTo("back");
        assertThat(data.arg(1)).isEqualTo("menu");
        assertThat(data.payload()).isEqualTo("back:menu");
    }

    @Test
    void shouldExposeSingleArgument() {
        var teacher = CallbackData.parse("teacher:123e4567-e89b-12d3-a456-426614174000");
        var topic = CallbackData.parse("topic:past-simple");

        assertThat(teacher.prefix()).isEqualTo("teacher");
        assertThat(teacher.subAction()).contains("123e4567-e89b-12d3-a456-426614174000");
        assertThat(teacher.arg(0)).isEqualTo("123e4567-e89b-12d3-a456-426614174000");
        assertThat(teacher.payload()).isEqualTo("123e4567-e89b-12d3-a456-426614174000");

        assertThat(topic.prefix()).isEqualTo("topic");
        assertThat(topic.subAction()).contains("past-simple");
        assertThat(topic.arg(0)).isEqualTo("past-simple");
        assertThat(topic.payload()).isEqualTo("past-simple");
    }

    @Test
    void shouldExposeSubActionAndArgumentForPrefixedPayload() {
        var data = CallbackData.parse("adm:teacher:123e4567-e89b-12d3-a456-426614174000");

        assertThat(data.prefix()).isEqualTo("adm");
        assertThat(data.subAction()).contains("teacher");
        assertThat(data.arg(1)).isEqualTo("123e4567-e89b-12d3-a456-426614174000");
        assertThat(data.payload()).isEqualTo("teacher:123e4567-e89b-12d3-a456-426614174000");
    }

    @Test
    void shouldReconstructTailPayloadWithColonInsideToken() {
        var data = CallbackData.parse("topic:foo:bar");

        assertThat(data.prefix()).isEqualTo("topic");
        assertThat(data.parts()).containsExactly("topic", "foo", "bar");
        assertThat(data.payload()).isEqualTo("foo:bar");
    }

    @Test
    void shouldTreatEmptyDataAsEmptyPrefix() {
        var data = CallbackData.parse("");

        assertThat(data.prefix()).isEmpty();
        assertThat(data.parts()).containsExactly("");
        assertThat(data.subAction()).isEmpty();
        assertThat(data.payload()).isEmpty();
        assertThat(data.raw()).isEmpty();
    }

    @Test
    void shouldRoundTripParseRawParse() {
        for (var raw : List.of("adm:back:menu", "teacher:123e4567-e89b-12d3-a456-426614174000", "topic:foo:bar",
                "topicnav", "topicnav:")) {
            assertThat(CallbackData.parse(raw).raw()).isEqualTo(raw);
            assertThat(CallbackData.parse(CallbackData.parse(raw).raw())).isEqualTo(CallbackData.parse(raw));
        }
    }

    @Test
    void shouldReturnNullForOutOfRangeArg() {
        var data = CallbackData.parse("adm:back:menu");

        assertThat(data.arg(-1)).isNull();
        assertThat(data.arg(2)).isNull();
        assertThat(data.arg(10)).isNull();
    }

    @Test
    void shouldSerializeTokensOf() {
        assertThat(CallbackData.of("adm", "back", "menu").raw()).isEqualTo("adm:back:menu");
        assertThat(CallbackData.of("topicnav").raw()).isEqualTo("topicnav");
        assertThat(CallbackData.of().raw()).isEmpty();
    }
}
