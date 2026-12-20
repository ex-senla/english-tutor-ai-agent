package com.hydroyura.eta.chatbot.infrastructure.bot.e2e.cucumber;

import com.hydroyura.eta.chatbot.infrastructure.bot.e2e.BotButton;
import com.hydroyura.eta.chatbot.infrastructure.bot.e2e.BotTester;
import com.hydroyura.eta.chatbot.infrastructure.bot.e2e.KeyboardKind;
import io.cucumber.java.ru.И;
import io.cucumber.java.ru.Тогда;
import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;

import static com.hydroyura.eta.chatbot.view.Messages.TRANSLATION_PROMPT;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Шаги фичи урока и словаря (завершение урока, ручной ввод слова, дубляж, пагинация),
 * трассируемой на {@code e2e-bot-testing / E2E-сценарий завершения урока / E2E-сценарий ручного
 * ввода слова / E2E-сценарий дубляжа слова / E2E-сценарий пагинации словаря}.
 */
public class LessonDictionarySteps {

    @Autowired
    private CucumberScenarioState state;

    @Тогда("бот показывает итог урока со словом {string}")
    public void ботПоказываетИтогУрока(String word) {
        var botTester = state.getBotTester();
        assertThat(botTester.chatState()).isEqualTo("STUDENT_OPTIONS");
        assertThat(botTester.lastMessage().text()).contains(word);
    }

    @Тогда("бот показывает меню части речи и переходит в состояние {string}")
    public void ботПоказываетМенюЧастиРечи(String chatState) {
        var botTester = state.getBotTester();
        assertThat(botTester.chatState()).isEqualTo(chatState);
        var message = botTester.lastMessage();
        assertThat(message.keyboard()).isEqualTo(KeyboardKind.INLINE);
        assertThat(flattenCallbacks(message.inlineButtons()))
                .containsExactly("pos:noun", "pos:verb", "pos:adjective", "pos:expression");
    }

    @Тогда("бот просит ввести переводы и переходит в состояние {string}")
    public void ботПроситВвестиПереводы(String chatState) {
        var botTester = state.getBotTester();
        assertThat(botTester.chatState()).isEqualTo(chatState);
        assertThat(lastEditText(botTester)).contains(TRANSLATION_PROMPT);
    }

    @Тогда("бот сообщает что слово уже есть {string} с переводом {string}")
    public void ботСообщаетЧтоСловоУжеЕсть(String word, String translation) {
        var message = state.getBotTester().lastMessage();
        assertThat(message.text()).contains("уже есть").contains(word).contains(translation);
    }

    @Тогда("бот показывает словарь и переходит в состояние {string}")
    public void ботПоказываетСловарь(String chatState) {
        var botTester = state.getBotTester();
        assertThat(botTester.chatState()).isEqualTo(chatState);
        assertThat(lastEditText(botTester)).isNotBlank();
    }

    @И("страница словаря содержит слово {string}")
    public void страницаСловаряСодержитСлово(String word) {
        assertThat(lastEditText(state.getBotTester())).contains(word);
    }

    @И("страница словаря не содержит слово {string}")
    public void страницаСловаряНеСодержитСлово(String word) {
        assertThat(lastEditText(state.getBotTester())).doesNotContain(word);
    }

    @И("страница словаря содержит кнопку {string}")
    public void страницаСловаряСодержитКнопку(String callback) {
        assertThat(flattenCallbacks(lastEdit(state.getBotTester()).buttons())).contains(callback);
    }

    @И("страница словаря не содержит кнопку {string}")
    public void страницаСловаряНеСодержитКнопку(String callback) {
        assertThat(flattenCallbacks(lastEdit(state.getBotTester()).buttons())).doesNotContain(callback);
    }

    @И("в контексте чата поле {string} равно {int}")
    public void вКонтекстеЧатаПолеРавно(String key, int value) {
        assertThat(state.getBotTester().chatContextDecoded().get(key)).isEqualTo(value);
    }

    @И("в базе слово {string} имеет часть речи {string}")
    public void вБазеСловоИмеетЧастьРечи(String word, String partOfSpeech) {
        var rows = state.getBotTester().rows("word_info").stream()
                .filter(row -> word.equals(row.get("word_value")))
                .toList();
        assertThat(rows).hasSize(1);
        assertThat(rows.get(0).get("part_of_speech")).isEqualTo(partOfSpeech);
    }

    @И("в базе слово {string} имеет переводы {string}")
    public void вБазеСловоИмеетПереводы(String word, String translations) {
        var botTester = state.getBotTester();
        var wordRows = botTester.rows("word_info").stream()
                .filter(row -> word.equals(row.get("word_value")))
                .toList();
        assertThat(wordRows).hasSize(1);
        var wordInfoId = wordRows.get(0).get("id");

        var translationRows = botTester.rows("word_info_translation").stream()
                .filter(row -> wordInfoId.equals(row.get("word_info_id")))
                .sorted(java.util.Comparator.comparingInt(
                        row -> ((Number) row.get("position")).intValue()))
                .map(row -> row.get("translation").toString())
                .toList();
        assertThat(translationRows).containsExactly(translations.split(",\\s*"));
    }

    private static com.hydroyura.eta.chatbot.infrastructure.bot.e2e.BotCall.EditedMessage lastEdit(
            BotTester botTester) {
        var edits = botTester.edits();
        assertThat(edits).isNotEmpty();
        return edits.get(edits.size() - 1);
    }

    private static String lastEditText(BotTester botTester) {
        return lastEdit(botTester).text();
    }

    private static List<String> flattenCallbacks(List<List<BotButton>> buttons) {
        return buttons.stream()
                .flatMap(List::stream)
                .map(BotButton::callbackData)
                .toList();
    }
}
