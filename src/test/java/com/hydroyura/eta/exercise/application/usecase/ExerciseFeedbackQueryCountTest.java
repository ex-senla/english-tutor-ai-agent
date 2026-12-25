package com.hydroyura.eta.exercise.application.usecase;

import com.hydroyura.eta.PostgresIntegrationTestBase;
import com.hydroyura.eta.exercise.api.exercise.ExerciseFeedbackQuery;
import com.hydroyura.eta.testsupport.SqlStatementRecorder;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import static org.assertj.core.api.Assertions.assertThat;

class ExerciseFeedbackQueryCountTest extends PostgresIntegrationTestBase {

    private static final String[] TOPICS = {"present-simple",
            "past-simple",
            "present-continuous",
            "present-perfect",
            "future-simple"};

    private static final String[] TYPES = {"FILL_IN_THE_BLANK",
            "MULTIPLE_CHOICE"};

    @Autowired
    private ExerciseFeedbackQuery feedbackQuery;

    @Test
    void overviewShouldAlwaysIssueTwoStatementsRegardlessOfDataVolume() {
        seed(1, 1);

        var small = countStatements();

        seed(25, 15);
        clearSession();
        var large = countStatements();

        assertThat(small).isEqualTo(2);
        assertThat(large).isEqualTo(2);
    }

    @Test
    void overviewShouldReturnRecentBadTotalAndFullAggregateOnRealDatabase() {
        seed(25, 15);
        clearSession();

        var overview = feedbackQuery.overview();

        assertThat(overview.recentBad()).hasSize(10);
        assertThat(overview.totalBad()).isEqualTo(15L);
        assertThat(overview.aggregates()).hasSize(10);
        assertThat(overview.recentBad().getFirst().topicDisplay()).isNotBlank();
    }

    private void seed(int exerciseCount, int badCount) {
        var teacherId = UUID.randomUUID();
        var start = Instant.parse("2026-01-01T10:00:00Z");
        for (var i = 0; i < exerciseCount; i++) {
            var exerciseId = UUID.randomUUID();
            var topic = TOPICS[i % TOPICS.length];
            var type = TYPES[i % TYPES.length];
            jdbcTemplate.update("""
                    INSERT INTO exercise (id, exercise_type, topic, topic_kind, status, content,
                            expected_answers, items, version)
                    VALUES (?, ?, ?, 'catalog', 'GENERATED', 'content', '["answer"]'::jsonb, '[]'::jsonb, 0)
                    """, exerciseId, type, topic);
            var rating = i < badCount ? "BAD" : "GOOD";
            jdbcTemplate.update("""
                    INSERT INTO exercise_feedback (exercise_id, teacher_id, rating, rated_at)
                    VALUES (?, ?, ?, ?)
                    """, exerciseId, teacherId, rating,
                    java.time.OffsetDateTime.ofInstant(start.plusSeconds(i), java.time.ZoneOffset.UTC));
        }
    }

    private int countStatements() {
        SqlStatementRecorder.start();
        try {
            feedbackQuery.overview();
        } finally {
            SqlStatementRecorder.stop();
        }
        return SqlStatementRecorder.statements().size();
    }
}
