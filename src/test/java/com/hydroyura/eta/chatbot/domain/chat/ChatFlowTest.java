package com.hydroyura.eta.chatbot.domain.chat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Контракт флоу чата: состав {@link ChatFlow}, framework-free домена, тотальность и
 * фиксированное распределение 2/21/5/8 состояний {@link ChatState} по флоу.
 */
class ChatFlowTest {

    @Test
    void shouldDeclareExactlyFourFlows() {
        assertThat(ChatFlow.values())
                .containsExactlyInAnyOrder(ChatFlow.REGISTRATION, ChatFlow.MAIN, ChatFlow.LESSON, ChatFlow.EXERCISE);
    }

    @Test
    void shouldBeFrameworkFree() throws IOException {
        var source = Files.readString(Path.of(
                "src", "main", "java", "com", "hydroyura", "eta", "chatbot", "domain", "chat", "ChatFlow.java"));

        assertThat(source).doesNotContain("import org.springframework");
        assertThat(source).doesNotContain("import jakarta");
        assertThat(source).doesNotContain("import javax.persistence");
    }

    @Test
    void everyChatStateShouldDeclareExactlyOneFlow() {
        for (var state : ChatState.values()) {
            assertThat(state.getFlow())
                    .as("flow for %s", state)
                    .isNotNull();
            assertThat(ChatFlow.values()).contains(state.getFlow());
        }
    }

    @Test
    void flowsShouldPartitionAllStatesByName() {
        var byFlow = new EnumMap<ChatFlow, List<ChatState>>(ChatFlow.class);
        for (var flow : ChatFlow.values()) {
            byFlow.put(flow, Arrays.stream(ChatState.values())
                    .filter(state -> state.getFlow() == flow)
                    .toList());
        }

        assertThat(byFlow.get(ChatFlow.REGISTRATION))
                .containsExactly(ChatState.INITIAL, ChatState.AWAITING_REGISTRATION_NAME);
        assertThat(byFlow.get(ChatFlow.MAIN)).containsExactly(
                ChatState.ACTIVE,
                ChatState.AWAITING_STUDENT_NAME,
                ChatState.AWAITING_STUDENT_LEVEL,
                ChatState.STUDENTS_LIST,
                ChatState.STUDENT_OPTIONS,
                ChatState.STUDENT_DETAILS,
                ChatState.AWAITING_STUDENT_LEVEL_CHANGE,
                ChatState.AWAITING_STUDENT_DELETE,
                ChatState.STUDENT_SEARCH,
                ChatState.STUDENT_DICTIONARY,
                ChatState.STUDENT_REVIEW,
                ChatState.ACCOUNT,
                ChatState.SUPPORT,
                ChatState.ADMIN_MENU,
                ChatState.ADMIN_TEACHERS,
                ChatState.ADMIN_TEACHER_STUDENTS,
                ChatState.ADMIN_THREADS,
                ChatState.ADMIN_THREAD_VIEW,
                ChatState.ADMIN_FEEDBACK,
                ChatState.STUDENT_PROGRESS,
                ChatState.STUDENT_PROGRESS_LESSON);
        assertThat(byFlow.get(ChatFlow.LESSON)).containsExactly(
                ChatState.IN_LESSON,
                ChatState.AWAITING_POS,
                ChatState.AWAITING_TRANSLATION_CHOICE,
                ChatState.AWAITING_MANUAL_TRANSLATION,
                ChatState.AWAITING_DEDUP);
        assertThat(byFlow.get(ChatFlow.EXERCISE)).containsExactly(
                ChatState.AWAITING_EXERCISE_TYPE,
                ChatState.AWAITING_EXERCISE_TOPIC,
                ChatState.AWAITING_CUSTOM_TOPIC,
                ChatState.AWAITING_EXERCISE_TOPIC_CONFIRM,
                ChatState.AWAITING_EXERCISE_THEMATIC_TOPIC,
                ChatState.AWAITING_EXERCISE_WORD_SELECTION,
                ChatState.EXERCISE_REVIEW,
                ChatState.AWAITING_EXERCISE_REMARK);

        assertThat(byFlow.get(ChatFlow.REGISTRATION)).hasSize(2);
        assertThat(byFlow.get(ChatFlow.MAIN)).hasSize(21);
        assertThat(byFlow.get(ChatFlow.LESSON)).hasSize(5);
        assertThat(byFlow.get(ChatFlow.EXERCISE)).hasSize(8);

        var total = byFlow.values().stream().mapToInt(List::size).sum();
        assertThat(total).isEqualTo(ChatState.values().length);
        assertThat(ChatState.values()).hasSize(36);
    }
}
