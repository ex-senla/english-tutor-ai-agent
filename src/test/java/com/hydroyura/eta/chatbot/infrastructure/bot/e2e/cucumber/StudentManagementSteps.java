package com.hydroyura.eta.chatbot.infrastructure.bot.e2e.cucumber;

import com.hydroyura.eta.chatbot.infrastructure.bot.e2e.BotButton;
import com.hydroyura.eta.chatbot.infrastructure.bot.e2e.BotTester;
import com.hydroyura.eta.chatbot.view.Buttons;
import io.cucumber.java.ru.Дано;
import io.cucumber.java.ru.И;
import io.cucumber.java.ru.Когда;
import io.cucumber.java.ru.Тогда;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;

import static com.hydroyura.eta.chatbot.view.Messages.SEARCH_NOTHING_FOUND;
import static com.hydroyura.eta.chatbot.view.Messages.SEARCH_PROMPT;
import static com.hydroyura.eta.chatbot.view.Messages.STUDENT_DELETE_CONFIRM;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Шаги фичи управления учениками (карточка, смена уровня, удаление, поиск), трассируемой на
 * {@code e2e-bot-testing / E2E-сценарий карточки ученика / E2E-сценарий смены уровня ученика /
 * E2E-сценарий удаления ученика / E2E-сценарий поиска учеников}.
 */
public class StudentManagementSteps {

    @Autowired
    private CucumberScenarioState state;

    private List<Map<String, Object>> studentsBeforeSearch;

    @Дано("зафиксированы ID учеников {string} и {string}")
    public void зафиксированыIdУчеников(String first, String second) {
        studentsBeforeSearch = state.getBotTester().rows("student");
        assertThat(studentsBeforeSearch).extracting(row -> row.get("name")).containsExactlyInAnyOrder(first, second);
        assertThat(studentsBeforeSearch).extracting(row -> row.get("id")).doesNotContainNull().doesNotHaveDuplicates();
        assertThat(studentsBeforeSearch).extracting(row -> row.get("deleted")).containsOnly(false);
    }

    @Когда("учитель вводит фрагмент поиска {string}")
    public void учительВводитФрагментПоиска(String fragment) {
        state.getBotTester().text(fragment);
    }

    @Когда("учитель выбирает подсказку {string}")
    public void учительВыбираетПодсказку(String name) {
        var botTester = state.getBotTester();
        var button = botTester.lastMessage().inlineButtons().stream()
                .flatMap(List::stream)
                .filter(b -> name.equals(b.label()))
                .findFirst()
                .orElseThrow(() -> new AssertionError("Не найдена подсказка поиска с меткой: " + name));
        botTester.callback(button.callbackData());
    }

    @Тогда("бот показывает промпт поиска и переходит в состояние {string}")
    public void ботПоказываетПромптПоиска(String chatState) {
        var botTester = state.getBotTester();
        assertThat(botTester.chatState()).isEqualTo(chatState);
        assertThat(botTester.lastMessage().text()).isEqualTo(SEARCH_PROMPT);
    }

    @Тогда("ответ содержит подсказку {string}")
    public void ответСодержитПодсказку(String name) {
        var botTester = state.getBotTester();
        assertThat(botTester.lastMessage().text()).isEqualTo("🔍 Найдено:");
        assertThat(flattenLabels(botTester.lastMessage().inlineButtons())).containsExactly(name, "🔙 Назад");
    }

    @Тогда("ответ не содержит подсказку {string}")
    public void ответНеСодержитПодсказку(String name) {
        assertThat(flattenLabels(state.getBotTester().lastMessage().inlineButtons())).doesNotContain(name);
    }

    @Тогда("бот показывает что ничего не найдено и остаётся в состоянии {string}")
    public void ботПоказываетЧтоНичегоНеНайдено(String chatState) {
        var botTester = state.getBotTester();
        assertThat(botTester.chatState()).isEqualTo(chatState);
        assertThat(botTester.lastMessage().text()).isEqualTo(SEARCH_NOTHING_FOUND);
        assertThat(botTester.lastMessage().inlineButtons())
                .containsExactly(List.of(new BotButton("🔙 Назад", "back:main")));
    }

    @Тогда("бот возвращает главное меню, сохранив обоих учеников")
    public void ботВозвращаетГлавноеМенюСохранивОбоихУчеников() {
        var botTester = state.getBotTester();
        var menu = botTester.lastMessage();
        assertThat(botTester.chatState()).isEqualTo("ACTIVE");
        assertThat(menu.text()).isEqualTo("🏠 Главное меню:");
        assertThat(menu.inlineButtons()).hasSize(2);
        assertThat(menu.inlineButtons().stream().flatMap(List::stream)).extracting(BotButton::callbackData)
                .containsExactly("mainmenu:list", "mainmenu:new", "mainmenu:find", "mainmenu:account");
        assertThat(botTester.liveInlineMenuIds()).containsExactly(menu.messageId());
        assertThat(studentsBeforeSearch).hasSize(2);
        assertThat(botTester.rows("student")).containsExactlyInAnyOrderElementsOf(studentsBeforeSearch);
    }

    @Тогда("в списке остался тот же ученик {string}")
    public void вСпискеОсталсяТотЖеУченик(String name) {
        var botTester = state.getBotTester();
        assertThat(botTester.chatState()).isEqualTo("STUDENTS_LIST");
        assertThat(lastEdit(botTester).buttons().stream().flatMap(List::stream))
                .contains(new BotButton(name, "student:" + state.getStudentId()));
        assertThat(botTester.rows("student")).singleElement().satisfies(row -> assertThat(row.get("id").toString())
                .isEqualTo(state.getStudentId()));
    }

    @Тогда("бот показывает карточку ученика {string} с уровнем {string}")
    public void ботПоказываетКарточку(String name, String level) {
        var botTester = state.getBotTester();
        assertThat(botTester.chatState()).isEqualTo("STUDENT_DETAILS");
        assertThat(lastEditText(botTester)).contains(name).contains(level);
    }

    @И("в карточке счётчик слов равен {int}")
    public void вКарточкеСчётчикСлов(int total) {
        assertThat(lastEditText(state.getBotTester())).contains("всего " + total);
    }

    @Тогда("бот показывает подтверждение удаления ученика {string}")
    public void ботПоказываетПодтверждениеУдаления(String name) {
        var botTester = state.getBotTester();
        assertThat(botTester.chatState()).isEqualTo("AWAITING_STUDENT_DELETE");
        assertThat(lastEditText(botTester)).isEqualTo(STUDENT_DELETE_CONFIRM.formatted(name));
    }

    @Когда("учитель подтверждает удаление выданной кнопкой")
    public void учительПодтверждаетУдалениеВыданнойКнопкой() {
        var botTester = state.getBotTester();
        var confirmation = lastEdit(botTester);
        var confirm = confirmation.buttons().stream().flatMap(List::stream)
                .filter(button -> Buttons.DELETE_CONFIRM.equals(button.label())).findFirst().orElseThrow();
        botTester.callback(confirmation.messageId(), confirm.callbackData());
    }

    @Тогда("бот показывает список учеников без {string}")
    public void ботПоказываетСписокУчениковБез(String name) {
        var botTester = state.getBotTester();
        assertThat(botTester.chatState()).isEqualTo("STUDENTS_LIST");
        assertThat(flattenLabels(lastEdit(botTester).buttons())).doesNotContain(name);
    }

    @Тогда("бот показывает опции ученика {string}")
    public void ботПоказываетОпцииУченика(String name) {
        var botTester = state.getBotTester();
        assertThat(botTester.chatState()).isEqualTo("STUDENT_OPTIONS");
        assertThat(lastEditText(botTester)).contains(name);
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

    private static List<String> flattenLabels(List<List<BotButton>> buttons) {
        return buttons.stream()
                .flatMap(List::stream)
                .map(BotButton::label)
                .toList();
    }
}
