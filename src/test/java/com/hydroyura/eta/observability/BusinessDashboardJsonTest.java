package com.hydroyura.eta.observability;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class BusinessDashboardJsonTest {

    private static final Path DASHBOARD = Path.of("observability", "grafana", "dashboards", "eta-business.json");

    private static final String FEEDBACK_METRIC = "eta_exercise_feedback_total";

    @Test
    void dashboardShouldStayValidAndKeepExistingPanels() throws IOException {
        var root = new ObjectMapper().readTree(DASHBOARD.toFile());

        assertThat(root.get("uid").asText()).isEqualTo("eta-business");
        assertThat(root.get("title").asText()).isNotBlank();
        assertThat(root.get("schemaVersion").isInt()).isTrue();

        var panels = root.get("panels");
        assertThat(panels.isArray()).isTrue();
        assertThat(panels.size()).isEqualTo(8);
        var ids = new ArrayList<Integer>();
        panels.forEach(panel -> ids.add(panel.get("id").asInt()));
        assertThat(ids).doesNotHaveDuplicates().containsExactlyInAnyOrder(1, 2, 3, 4, 5, 6, 7, 8);
        for (var id = 1; id <= 7; id++) {
            assertThat(panelById(panels, id).get("title").asText()).as("panel %d", id).isNotBlank();
        }
    }

    @Test
    void dashboardShouldContainFeedbackPanelWithRatingAndTypeBreakdown() throws IOException {
        var root = new ObjectMapper().readTree(DASHBOARD.toFile());
        var panel = panelById(root.get("panels"), 8);

        assertThat(panel.get("title").asText()).isNotBlank();
        assertThat(panel.get("title").asText()).contains("Оценки упражнений");
        assertThat(panel.get("type").asText()).isEqualTo("timeseries");
        assertThat(panel.get("datasource").get("type").asText()).isEqualTo("prometheus");
        assertThat(panel.get("datasource").get("uid").asText()).isEqualTo("prometheus");

        var targets = panel.get("targets");
        assertThat(targets.isArray()).isTrue();
        assertThat(targets).isNotEmpty();
        var target = targets.get(0);
        var expr = target.get("expr").asText();
        assertThat(expr).contains(FEEDBACK_METRIC).contains("rating").contains("type");
        assertThat(target.get("legendFormat").asText()).contains("{{rating}}").contains("{{type}}");
    }

    private static JsonNode panelById(JsonNode panels, int id) {
        var matches = new ArrayList<JsonNode>();
        panels.forEach(panel -> {
            if (panel.get("id").asInt() == id) {
                matches.add(panel);
            }
        });
        assertThat(matches).as("panel id %d", id).hasSize(1);
        return matches.getFirst();
    }
}
