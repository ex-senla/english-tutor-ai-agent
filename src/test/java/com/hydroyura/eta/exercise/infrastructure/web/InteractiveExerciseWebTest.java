package com.hydroyura.eta.exercise.infrastructure.web;

import java.util.Map;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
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
import com.hydroyura.eta.exercise.api.exercise.NoTopic;
import com.hydroyura.eta.exercise.api.interactive.PublishInteractiveExercise;
import com.hydroyura.eta.exercise.api.interactive.PublishInteractiveExerciseCommand;
import com.hydroyura.eta.exercise.domain.exercise.Exercise;
import com.hydroyura.eta.exercise.domain.exercise.ExerciseRepository;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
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

    @Test
    void matchingPageShouldRenderRadiosAndScoreSubmittedTranslations() throws Exception {
        var token = publishMatching();

        mockMvc.perform(get("/exercises/" + token))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Matching")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString(
                        "<input type=\"radio\" name=\"answer0\" value=\"яблоко\"/>")))
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString(
                        "Topic:"))));

        mockMvc.perform(post("/exercises/" + token + "/submit")
                .param("answer0", "яблоко").param("answer1", "кот"))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("100%")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Пройдено")));
    }

    @Test
    void matchingPartialSubmitShouldGivePerItemVerdict() throws Exception {
        var token = publishMatching();

        mockMvc.perform(get("/exercises/" + token));
        mockMvc.perform(post("/exercises/" + token + "/submit")
                .param("answer0", "яблоко").param("answer1", "яблоко"))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("50%")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("✅ Верно")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("❌ Неверно")));
    }

    @Test
    void sentenceTransformationPageShouldRenderTextInputWithoutBlank() throws Exception {
        var token = publishSentenceTransformation();

        mockMvc.perform(get("/exercises/" + token))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Sentence transformation")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString(
                        "<input type=\"text\" name=\"answer0\">")))
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString(
                        "I went to school."))));

        mockMvc.perform(post("/exercises/" + token + "/submit")
                .param("answer0", "i went to school").param("answer1", "wrong answer"))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("50%")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("✅ Верно")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("❌ Неверно")));
    }

    @ParameterizedTest
    @EnumSource(value = ExerciseType.class, names = {"OPEN_CLOZE",
            "SENTENCE_TRANSFORMATION"})
    void earlierLinkShouldKeepInputPositionKeyAndCompletedResult(ExerciseType type) throws Exception {
        var saved = savedLegacyExercise(type);
        var token = publish(saved);
        var form = "/exercises/" + token;
        var html = mockMvc.perform(get(form)).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(html).doesNotContain("key alpha", "key beta", "key gamma", "type=\"radio\"");
        var rendered = Pattern.compile("<div class=\"sentence\">([^\\r\\n]*?)</div>")
                .matcher(html).results().map(match -> match.group(1)).toList();
        if (type == ExerciseType.OPEN_CLOZE) {
            assertThat(rendered).containsExactly("Read " + answerInput(0) + " aloud",
                    "Please read " + answerInput(1) + " slowly", "We read " + answerInput(2) + " together");
            assertThat(html).doesNotContain("___");
        } else {
            assertThat(rendered).containsExactly("Rewrite alpha " + answerInput(0), "Read beta " + answerInput(1),
                    "Read gamma " + answerInput(2));
        }
        var opening = jdbcTemplate.queryForList("SELECT started_at FROM interactive_exercise");
        mockMvc.perform(get(form)).andExpect(status().isOk());
        assertThat(jdbcTemplate.queryForList("SELECT started_at FROM interactive_exercise")).isEqualTo(opening);
        var before = jdbcTemplate.queryForList("SELECT * FROM word_info");
        var firstResult = mockMvc.perform(post(form + "/submit").param("answer0", "  KEY alpha ")
                .param("answer1", "wrong").param("answer2", ""))
                .andExpect(status().isOk()).andExpect(content().string(org.hamcrest.Matchers.containsString("33%")))
                .andReturn().getResponse().getContentAsString();
        assertThat(java.util.regex.Pattern.compile("✅ Верно|❌ Неверно").matcher(firstResult).results()
                .map(java.util.regex.MatchResult::group)).containsExactly("✅ Верно", "❌ Неверно", "❌ Неверно");
        assertThat(jdbcTemplate.queryForMap("SELECT status, attempts_used FROM interactive_exercise"))
                .containsAllEntriesOf(Map.of("status", "IN_PROGRESS", "attempts_used", 1));
        assertThat(jdbcTemplate.queryForList("SELECT * FROM word_info")).isEqualTo(before);
        mockMvc.perform(correctAnswers(token, saved.exercise().getExpectedAnswers()))
                .andExpect(status().isOk()).andExpect(content().string(org.hamcrest.Matchers.containsString("100%")));
        var publication = jdbcTemplate.queryForMap("SELECT status, attempts_used FROM interactive_exercise");
        assertThat(publication).containsAllEntriesOf(Map.of("status", "COMPLETED", "attempts_used", 2));
        var after = jdbcTemplate.queryForList("SELECT * FROM word_info");
        var events = jdbcTemplate.queryForList("SELECT * FROM word_info_status_event");
        mockMvc.perform(post(form + "/submit").param("answer0", "wrong"))
                .andExpect(status().isOk()).andExpect(content().string(org.hamcrest.Matchers.containsString("100%")));
        assertThat(jdbcTemplate.queryForList("SELECT * FROM word_info")).isEqualTo(after);
        assertThat(jdbcTemplate.queryForList("SELECT * FROM word_info_status_event")).isEqualTo(events);
        assertThat(jdbcTemplate.queryForMap("SELECT status, attempts_used FROM interactive_exercise")).isEqualTo(
                publication);
        var loaded = exerciseRepository.findById(saved.exercise().getId()).orElseThrow();
        assertThat(loaded.getItems()).isEqualTo(saved.exercise().getItems());
        assertThat(loaded.getExpectedAnswers()).isEqualTo(saved.exercise().getExpectedAnswers());
        assertThat(loaded.getWordInfoIds()).isEqualTo(saved.exercise().getWordInfoIds());
        assertThat(loaded.getType()).isEqualTo(type);
        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM exercise", Integer.class)).isEqualTo(1);
    }

    @ParameterizedTest
    @EnumSource(value = ExerciseType.class, names = {"OPEN_CLOZE",
            "SENTENCE_TRANSFORMATION"})
    void invalidLinksAndClosedWindowsShouldNotAccommodateAnswers(ExerciseType type) throws Exception {
        var saved = savedLegacyExercise(type);
        var token = publish(saved);
        var inactive = "Ссылка недействительна";
        var expired = "Время истекло";
        var answers = saved.exercise().getExpectedAnswers();
        assertThat(answers).hasSize(3);
        assertInvalidGetAndPost("unknown-test-link", inactive, answers);
        assertRejectedSubmit(token, expired, answers);
        var id = saved.exercise().getId().value();
        jdbcTemplate.update(
                "UPDATE interactive_exercise SET expires_at = now() - interval '1 minute' WHERE exercise_id = ?", id);
        assertInvalidGetAndPost(token, inactive, answers);
        jdbcTemplate.update("""
                UPDATE interactive_exercise SET expires_at = now() + interval '1 hour',
                    started_at = now() - interval '40 minutes', status = 'IN_PROGRESS' WHERE exercise_id = ?
                """, id);
        assertRejectedSubmit(token, expired, answers);
        assertThat(jdbcTemplate.queryForObject("SELECT status FROM exercise WHERE id = ?", String.class, id))
                .isEqualTo("GENERATED");
    }

    private String answerInput(int index) {
        return "<input type=\"text\" name=\"answer" + index + "\">";
    }

    private MockHttpServletRequestBuilder correctAnswers(String token, List<String> answers) {
        var request = post("/exercises/{token}/submit", token);
        for (int i = 0; i < answers.size(); i++) {
            request.param("answer" + i, answers.get(i));
        }
        return request;
    }

    private void assertInvalidGetAndPost(String token, String expected, List<String> answers) throws Exception {
        var rows = untouchedState();
        mockMvc.perform(get("/exercises/{token}", token)).andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString(expected)));
        assertThat(untouchedState()).isEqualTo(rows);
        assertRejectedSubmit(token, expected, answers);
    }

    private void assertRejectedSubmit(String token, String expected, List<String> answers) throws Exception {
        var rows = untouchedState();
        mockMvc.perform(correctAnswers(token, answers)).andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString(expected)));
        assertThat(untouchedState()).isEqualTo(rows);
    }

    private List<List<Map<String, Object>>> untouchedState() {
        return List.of(jdbcTemplate.queryForList("SELECT * FROM exercise ORDER BY id"),
                jdbcTemplate.queryForList("SELECT * FROM exercise_word_info ORDER BY exercise_id, word_info_id"),
                jdbcTemplate.queryForList("SELECT * FROM interactive_exercise ORDER BY exercise_id"),
                jdbcTemplate.queryForList("SELECT * FROM word_info ORDER BY id"),
                jdbcTemplate.queryForList("SELECT * FROM word_info_status_event ORDER BY id"));
    }

    private record SavedLegacyExercise(com.hydroyura.eta.dictionary.api.dictionary.DictionaryId dictionaryId,
            Exercise exercise) {
    }

    private SavedLegacyExercise savedLegacyExercise(ExerciseType type) {
        var dictionary = createDictionary.execute(new CreateDictionaryCommand("compatibility"));
        var word = addWordToDictionary.execute(new AddWordCommand(dictionary, "read", List.of("читать"),
                PartOfSpeech.VERB));
        var saved = Exercise.create(ExerciseId.generate(), type, new CatalogTopic("present-simple"), null, Set.of(
                word));
        var prompts = type == ExerciseType.OPEN_CLOZE
                ? List.of("Read ___ aloud", "Please read ___ slowly", "We read ___ together")
                : List.of("Rewrite alpha", "Read beta", "Read gamma");
        var items = List.of(new ExerciseItem(prompts.get(0), List.of(), "key alpha"),
                new ExerciseItem(prompts.get(1), List.of(), "key beta"),
                new ExerciseItem(prompts.get(2), List.of(), "key gamma"));
        saved.setItems(items);
        saved.setExpectedAnswers(items.stream().map(ExerciseItem::correctAnswer).toList());
        saved.setContent(String.join("\n", prompts));
        exerciseRepository.save(saved);
        return new SavedLegacyExercise(dictionary, saved);
    }

    private String publish(SavedLegacyExercise saved) {
        return tokenOf(publishInteractiveExercise.execute(
                new PublishInteractiveExerciseCommand(saved.exercise().getId(), saved.dictionaryId(), CHAT_ID, "Anna"))
                .url());
    }

    private String publishMatching() {
        var dictionaryId = createDictionary.execute(new CreateDictionaryCommand("dict-matching"));
        var pool = List.of("яблоко", "кот");
        var exercise = Exercise.create(ExerciseId.generate(), ExerciseType.MATCHING, NoTopic.INSTANCE, null,
                Set.of());
        exercise.setContent("1. apple\n2. cat");
        exercise.setExpectedAnswers(List.of("яблоко", "кот"));
        exercise.setItems(List.of(new ExerciseItem("apple", pool, "яблоко"),
                new ExerciseItem("cat", pool, "кот")));
        exerciseRepository.save(exercise);

        var published = publishInteractiveExercise.execute(
                new PublishInteractiveExerciseCommand(exercise.getId(), dictionaryId, CHAT_ID, "Anna"));
        return tokenOf(published.url());
    }

    private String publishSentenceTransformation() {
        var dictionaryId = createDictionary.execute(new CreateDictionaryCommand("dict-st"));
        var exercise = Exercise.create(ExerciseId.generate(), ExerciseType.SENTENCE_TRANSFORMATION,
                new CatalogTopic("present-simple"), null, Set.of());
        exercise.setContent("1. Rewrite: I go to school.\n2. Rewrite: She likes tea.");
        exercise.setExpectedAnswers(List.of("I went to school.", "She does not like tea."));
        exercise.setItems(List.of(
                new ExerciseItem("Rewrite: I go to school.", List.of(), "I went to school."),
                new ExerciseItem("Rewrite: She likes tea.", List.of(), "She does not like tea.")));
        exerciseRepository.save(exercise);

        var published = publishInteractiveExercise.execute(
                new PublishInteractiveExerciseCommand(exercise.getId(), dictionaryId, CHAT_ID, "Anna"));
        return tokenOf(published.url());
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
