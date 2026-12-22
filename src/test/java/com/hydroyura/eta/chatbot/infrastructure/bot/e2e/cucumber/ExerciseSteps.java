package com.hydroyura.eta.chatbot.infrastructure.bot.e2e.cucumber;

import com.hydroyura.eta.chatbot.application.config.properties.ChatbotExerciseGenerationProperties;
import com.hydroyura.eta.chatbot.infrastructure.bot.e2e.BotButton;
import com.hydroyura.eta.chatbot.infrastructure.bot.e2e.KeyboardKind;
import com.hydroyura.eta.dictionary.api.dictionary.AddWordCommand;
import com.hydroyura.eta.dictionary.api.dictionary.AddWordToDictionary;
import com.hydroyura.eta.dictionary.api.word.PartOfSpeech;
import com.hydroyura.eta.exercise.ExerciseLlmFixtures;
import com.hydroyura.eta.exercise.api.exercise.ExerciseType;
import com.hydroyura.eta.exercise.application.port.CustomTopicValidator;
import com.hydroyura.eta.exercise.application.port.ExerciseLlmClient;
import com.hydroyura.eta.exercise.application.port.LlmCompletion;
import com.hydroyura.eta.exercise.application.port.LlmRequest;
import com.hydroyura.eta.exercise.application.topic.GrammarTopicCatalog;
import com.hydroyura.eta.student.api.student.StudentId;
import com.hydroyura.eta.student.api.student.StudentQuery;
import io.cucumber.java.ru.И;
import io.cucumber.java.ru.Когда;
import io.cucumber.java.ru.Тогда;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import static com.hydroyura.eta.chatbot.view.Messages.CHOOSE_EXERCISE_TYPE_HINT;
import static com.hydroyura.eta.chatbot.view.Messages.PREMIUM_REQUIRED;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.when;

/**
 * Шаги сценария генерации упражнения (AC-5), трассируемого на
 * {@code e2e-bot-testing / E2E-сценарий генерации упражнения / Полный флоу генерации и Индикатор
 * генерации}.
 */
public class ExerciseSteps {

    @Autowired
    private CucumberScenarioState state;

    @Autowired
    private StudentQuery studentQuery;

    @Autowired
    private AddWordToDictionary addWordToDictionary;

    @Autowired
    private ExerciseLlmClient exerciseLlmClient;

    @Autowired
    private GrammarTopicCatalog topicCatalog;

    @Autowired
    private CustomTopicValidator customTopicValidator;

    @Autowired
    private ChatbotExerciseGenerationProperties exerciseGenerationProperties;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private List<Integer> menuIdsBeforeDenial = List.of();

    private String addedWord;

    /** Первый ожидаемый ответ ревью для сильного ассерта (задаётся каждым stub-шагом). */
    private String stubbedFirstAnswer = "";

    @И("в словарь добавлено слово {string} с переводом {string}")
    public void вСловарьДобавленоСлово(String word, String translation) {
        var dictionaryId = studentQuery.getDictionaryId(new StudentId(UUID.fromString(state.getStudentId())))
                .orElseThrow();
        var wordInfoId = addWordToDictionary.execute(
                new AddWordCommand(dictionaryId, word, List.of(translation), PartOfSpeech.NOUN))
                .value()
                .toString();
        state.setWordInfoId(wordInfoId);
        addedWord = word;
    }

    @И("мок генератора возвращает сгенерированное упражнение")
    public void мокГенератораВозвращаетУпражнение() {
        when(exerciseLlmClient.complete(any(LlmRequest.class))).thenAnswer(invocation -> {
            var request = (LlmRequest) invocation.getArgument(0);
            var slug = ExerciseLlmFixtures.topicSlug(request, topicCatalog);
            stubbedFirstAnswer = ExerciseLlmFixtures.firstAnswerForTopic(slug);
            return new LlmCompletion(
                    ExerciseLlmFixtures.gapFillJsonForTopic(slug, ExerciseLlmFixtures.DEFAULT_COUNT));
        });
    }

    @И("мок генератора возвращает невалидный ответ, затем валидный")
    public void мокГенератораНевалидныйЗатемВалидный() {
        var invalid = ExerciseLlmFixtures.gapFillJson("She ___ to work every day.", "goes",
                ExerciseLlmFixtures.DEFAULT_COUNT);
        var valid = ExerciseLlmFixtures.gapFillJson("I ___ (eat) an apple.", "eat",
                ExerciseLlmFixtures.DEFAULT_COUNT);
        stubbedFirstAnswer = "eat";
        when(exerciseLlmClient.complete(any(LlmRequest.class)))
                .thenReturn(new LlmCompletion(invalid))
                .thenReturn(new LlmCompletion(valid));
    }

    @И("мок генератора всегда возвращает невалидный ответ")
    public void мокГенератораВсегдаНевалидный() {
        when(exerciseLlmClient.complete(any(LlmRequest.class))).thenReturn(new LlmCompletion(
                ExerciseLlmFixtures.gapFillJson("She ___ to work every day.", "goes",
                        ExerciseLlmFixtures.DEFAULT_COUNT)));
    }

    @Тогда("бот показывает сообщение об ошибке генерации")
    public void ботПоказываетСообщениеОбОшибкеГенерации() {
        assertThat(state.getBotTester().lastMessage().text()).isEqualTo(exerciseGenerationProperties.getErrorMessage());
    }

    @И("мок генератора вызван дважды")
    public void мокГенератораВызванДважды() {
        verify(exerciseLlmClient, times(2)).complete(any(LlmRequest.class));
    }

    /** План выдаётся так же, как оператор до монетизации: прямым обновлением колонки (design D1). */
    @И("учителю выдан план {string}")
    public void учителюВыданПлан(String plan) {
        var updated = jdbcTemplate.update("UPDATE teacher SET subscription_plan = ?", plan);
        assertThat(updated).isEqualTo(1);
    }

    @Когда("учитель вводит текст {string}")
    public void учительВводитТекст(String text) {
        state.getBotTester().text(text);
    }

    @Тогда("в меню тем есть кнопка {string}")
    public void вМенюТемЕстьКнопка(String label) {
        assertThat(lastMenuLabels()).contains(label);
    }

    @Тогда("в меню тем нет кнопки {string}")
    public void вМенюТемНетКнопки(String label) {
        assertThat(lastMenuLabels()).doesNotContain(label);
    }

    @И("запомнено активное меню выбора темы")
    public void запомненоАктивноеМеню() {
        menuIdsBeforeDenial = state.getBotTester().liveInlineMenuIds();
        assertThat(menuIdsBeforeDenial).hasSize(1);
    }

    @И("меню выбора темы остаётся активным")
    public void менюВыбораТемыОстаётсяАктивным() {
        assertThat(state.getBotTester().liveInlineMenuIds()).isEqualTo(menuIdsBeforeDenial);
    }

    @Тогда("бот показывает сообщение о платном доступе")
    public void ботПоказываетСообщениеОПлатномДоступе() {
        assertThat(state.getBotTester().lastMessage().text()).isEqualTo(PREMIUM_REQUIRED);
    }

    @Тогда("бот отвечает текстом {string}")
    public void ботОтвечаетТекстом(String text) {
        assertThat(state.getBotTester().lastMessage().text()).isEqualTo(text);
    }

    @И("мок генератора не вызывался")
    public void мокГенератораНеВызывался() {
        verifyNoInteractions(exerciseLlmClient);
    }

    @И("валидатор своей темы не вызывался")
    public void валидаторСвоейТемыНеВызывался() {
        verifyNoInteractions(customTopicValidator);
    }

    @Когда("учитель выбирает слово {string}")
    public void учительВыбираетСлово(String word) {
        state.getBotTester().callback("exword:" + state.getWordInfoId());
    }

    @Тогда("бот показывает подсказку о типах упражнения")
    public void ботПоказываетПодсказкуОТипахУпражнения() {
        var botTester = state.getBotTester();
        var edits = botTester.edits();
        assertThat(edits).isNotEmpty();
        assertThat(edits.get(edits.size() - 1).text()).isEqualTo(CHOOSE_EXERCISE_TYPE_HINT);
    }

    @Тогда("бот показывает упражнение на ревью")
    public void ботПоказываетУпражнениеНаРевью() {
        var botTester = state.getBotTester();
        assertThat(botTester.chatState()).isEqualTo("EXERCISE_REVIEW");
        assertThat(botTester.documents()).isEmpty();

        var review = botTester.lastMessage();
        assertThat(review.keyboard()).isEqualTo(KeyboardKind.INLINE);
        // Сильный ассерт: в ревью не только метка «✅ Ответ:», но и конкретный ожидаемый ответ stub'а.
        assertThat(review.text()).contains("✅ Ответ: " + stubbedFirstAnswer);

        assertThat(botTester.messages()).anyMatch(message -> message.text() != null
                && message.text().contains("Генерирую"));
        assertThat(botTester.deletes()).isNotEmpty();
    }

    @И("мок генератора вызван с типом {string}, темой {string} и выбранным словом")
    public void мокГенератораВызван(String type, String topic) {
        // запрос к LLM целиком собирается в application: тип, тема, уровень и слово видны в захваченных сообщениях
        var captor = ArgumentCaptor.forClass(LlmRequest.class);
        verify(exerciseLlmClient).complete(captor.capture());
        var request = captor.getValue();
        var exerciseType = ExerciseType.valueOf(type);
        var topicName = topicCatalog.findSelectable(topic).orElseThrow().name();
        assertThat(request.systemPrompt())
                .contains("=== EXERCISE TYPE: " + exerciseType.label().toUpperCase(Locale.ROOT) + " ===")
                .contains("=== GRAMMAR TOPIC: " + topicName + " ===");
        assertThat(request.userPrompt())
                .contains("Grammar topic: " + topicName + "\n")
                .contains("Language level: " + state.getStudentLevel() + " ")
                .doesNotContain("General topic")
                .contains("  - " + addedWord + " (NOUN)");
        assertThat(request.userPrompt().lines().filter(line -> line.startsWith("  - "))).hasSize(1);
    }

    private List<String> lastMenuLabels() {
        var edits = state.getBotTester().edits();
        assertThat(edits).isNotEmpty();
        return edits.get(edits.size() - 1).buttons().stream()
                .flatMap(List::stream)
                .map(BotButton::label)
                .toList();
    }
}
