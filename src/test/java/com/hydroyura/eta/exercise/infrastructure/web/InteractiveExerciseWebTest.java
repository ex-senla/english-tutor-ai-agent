package com.hydroyura.eta.exercise.infrastructure.web;

import com.hydroyura.eta.PostgresIntegrationTestBase;
import com.hydroyura.eta.dictionary.api.dictionary.AddWordCommand;
import com.hydroyura.eta.dictionary.api.dictionary.AddWordToDictionary;
import com.hydroyura.eta.dictionary.api.dictionary.CreateDictionary;
import com.hydroyura.eta.dictionary.api.dictionary.CreateDictionaryCommand;
import com.hydroyura.eta.dictionary.api.word.PartOfSpeech;
import com.hydroyura.eta.exercise.api.exercise.CatalogTopic;
import com.hydroyura.eta.exercise.api.exercise.ExerciseId;
import com.hydroyura.eta.exercise.api.exercise.ExerciseItem;
import com.hydroyura.eta.exercise.api.exercise.ExerciseType;
import com.hydroyura.eta.exercise.api.interactive.PublishInteractiveExercise;
import com.hydroyura.eta.exercise.api.interactive.PublishInteractiveExerciseCommand;
import com.hydroyura.eta.exercise.domain.exercise.Exercise;
import com.hydroyura.eta.exercise.domain.exercise.ExerciseRepository;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.assertj.core.api.Assertions.assertThat;

class InteractiveExerciseWebTest extends PostgresIntegrationTestBase {

    private static final Long CHAT_ID = 1L;

    @Autowired
    private WebApplicationContext webApplicationContext;

    @Autowired
    private PublishInteractiveExercise publishInteractiveExercise;

    @Autowired
    private CreateDictionary createDictionary;

    @Autowired
    private AddWordToDictionary addWordToDictionary;

    @Autowired
    private ExerciseRepository exerciseRepository;

    private MockMvc mockMvc;

    @BeforeEach
    void setUpMockMvc() {
        mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext).build();
    }

    @Test
    void shouldOpenSolvePageWithoutExpectedAnswers() throws Exception {
        var token = publishExercise("eat");

        mockMvc.perform(get("/exercises/" + token))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Words in practice")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("apple")))
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("eat"))));
    }

    @Test
    void shouldShowSingleInvalidPageForUnknownToken() throws Exception {
        mockMvc.perform(get("/exercises/unknown-token"))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Ссылка недействительна")));
    }

    @Test
    void shouldRejectSubmitWithoutPriorOpenAsTimeExpired() throws Exception {
        var token = publishExercise("eat");

        mockMvc.perform(post("/exercises/" + token + "/submit").param("answer0", "eat"))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Время истекло")));

        assertThat(jdbcTemplate.queryForObject(
                "SELECT status FROM interactive_exercise", String.class)).isEqualTo("PUBLISHED");
    }

    private String publishExercise(String expectedAnswer) {
        var dictionaryId = createDictionary.execute(new CreateDictionaryCommand("dict"));
        addWordToDictionary.execute(
                new AddWordCommand(dictionaryId, "apple", List.of("яблоко"), PartOfSpeech.NOUN));

        var exercise = Exercise.create(ExerciseId.generate(), ExerciseType.FILL_IN_THE_BLANK,
                new CatalogTopic("present-simple"), null, Set.of());
        exercise.setContent("1. I ___ an apple.");
        exercise.setExpectedAnswers(List.of(expectedAnswer));
        exercise.setItems(List.of(new ExerciseItem("I ___ an apple.", List.of(), expectedAnswer)));
        exerciseRepository.save(exercise);

        var published = publishInteractiveExercise.execute(
                new PublishInteractiveExerciseCommand(exercise.getId(), dictionaryId, CHAT_ID, "Anna"));
        return tokenOf(published.url());
    }

    private String tokenOf(String url) {
        return url.substring(url.lastIndexOf('/') + 1);
    }
}
