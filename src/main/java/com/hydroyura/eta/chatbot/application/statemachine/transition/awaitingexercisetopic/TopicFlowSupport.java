package com.hydroyura.eta.chatbot.application.statemachine.transition.awaitingexercisetopic;

import com.hydroyura.eta.chatbot.application.config.properties.ChatbotPaginationProperties;
import com.hydroyura.eta.chatbot.application.statemachine.transition.ChatTeacherResolver;
import com.hydroyura.eta.chatbot.application.statemachine.transition.StudentSupport;
import com.hydroyura.eta.chatbot.application.statemachine.transition.awaitingexercisewordselection.ExerciseWordSelectionSupport;
import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.chat.Chat;
import com.hydroyura.eta.chatbot.domain.chat.ChatState;
import com.hydroyura.eta.chatbot.view.exercise.ExerciseWordSelectionView;
import com.hydroyura.eta.chatbot.view.exercise.TopicSelectionView;
import com.hydroyura.eta.chatbot.view.util.ViewUtils;
import com.hydroyura.eta.dictionary.api.dictionary.FindWords;
import com.hydroyura.eta.dictionary.api.word.WordStatus;
import com.hydroyura.eta.exercise.api.exercise.CatalogTopic;
import com.hydroyura.eta.exercise.api.exercise.CustomTopic;
import com.hydroyura.eta.exercise.api.exercise.ExerciseTopic;
import com.hydroyura.eta.exercise.api.exercise.ExerciseTopics;
import com.hydroyura.eta.exercise.api.exercise.TopicAccess;
import com.hydroyura.eta.exercise.api.exercise.TopicAccessDeniedException;
import com.hydroyura.eta.exercise.api.exercise.TopicUnavailableException;
import com.hydroyura.eta.exercise.api.exercise.TopicView;
import com.hydroyura.eta.student.api.student.StudentQuery;
import com.hydroyura.eta.teacher.api.teacher.TeacherId;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.EXERCISE_TOPIC;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.SELECTION_PAGE;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.TOPIC_NAVIGATION_KEYS;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.TOPIC_NODE;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.TOPIC_PAGE;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.TOPIC_SEARCH_QUERY;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.WORD_FILTER;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.WORD_SELECTION;
import static com.hydroyura.eta.chatbot.view.Messages.PREMIUM_REQUIRED;
import static com.hydroyura.eta.chatbot.view.Messages.TOPIC_TREE_NODE;
import static com.hydroyura.eta.chatbot.view.Messages.TOPIC_TREE_ROOT;
import static com.hydroyura.eta.chatbot.view.Messages.TOPIC_UNAVAILABLE;

/**
 * Общая логика флоу выбора грамматической темы: дерево/поиск/своя тема и вход в выбор слов.
 */
@RequiredArgsConstructor
@Component
public final class TopicFlowSupport {

    public static final int MAX_TOPIC_LENGTH = 100;

    /** Значение «своей темы» для проверки права на сам режим «Своя тема» (текст ещё не введён). */
    private static final String SELF_TOPIC_PROBE = "custom";

    private final StudentQuery studentQuery;

    private final FindWords findWords;

    private final ExerciseTopics exerciseTopics;

    private final ChatbotPaginationProperties paginationProperties;

    private final ExerciseWordSelectionSupport exerciseWordSelectionSupport;

    private final TopicAccess topicAccess;

    private final ChatTeacherResolver teacherResolver;

    public ActionResult enterTopicSelection(Chat chat, int messageId) {
        clearTopicNavigation(chat);
        chat.put(TOPIC_PAGE, 0);
        return renderTree(chat, messageId);
    }

    public ActionResult renderTree(Chat chat, int messageId) {
        var current = currentTopicNode(chat);
        var nodes = current == null ? exerciseTopics.roots() : exerciseTopics.children(current);
        var totalPages = ViewUtils.pageCount(nodes.size(), paginationProperties.getPageSize());
        var page = clampPage(currentPage(chat), totalPages);
        var slice = ViewUtils.pageSlice(nodes, page, paginationProperties.getPageSize());

        var parentSlug = current == null ? null
                : exerciseTopics.parent(current).map(TopicView::slug).orElse(null);
        var title = current == null ? TOPIC_TREE_ROOT : TOPIC_TREE_NODE.formatted(exerciseTopics.path(current));

        return TopicSelectionView.tree(messageId, title, slice, page, totalPages, current, parentSlug,
                accessMarks(chat));
    }

    public ActionResult navigate(Chat chat, String slug, int messageId) {
        chat.remove(TOPIC_SEARCH_QUERY);
        if (slug == null || slug.isBlank()) {
            chat.remove(TOPIC_NODE);
        } else {
            chat.put(TOPIC_NODE, slug);
        }
        chat.put(TOPIC_PAGE, 0);
        return renderTree(chat, messageId);
    }

    public ActionResult page(Chat chat, String direction, int messageId) {
        var query = currentSearchQuery(chat);
        var current = currentTopicNode(chat);
        var nodes = query != null ? exerciseTopics.search(query)
                : (current == null ? exerciseTopics.roots() : exerciseTopics.children(current));
        var totalPages = ViewUtils.pageCount(nodes.size(), paginationProperties.getPageSize());
        var page = "next".equals(direction) ? currentPage(chat) + 1 : currentPage(chat) - 1;
        chat.put(TOPIC_PAGE, clampPage(page, totalPages));
        return render(chat, messageId);
    }

    public ActionResult render(Chat chat, int messageId) {
        var query = currentSearchQuery(chat);
        if (query != null) {
            return renderSearch(chat, messageId, query, false);
        }
        return renderTree(chat, messageId);
    }

    public ActionResult search(Chat chat, String query) {
        chat.put(TOPIC_SEARCH_QUERY, query);
        chat.put(TOPIC_PAGE, 0);
        return renderSearch(chat, 0, query, true);
    }

    public ActionResult searchPrompt(Chat chat, int messageId) {
        return TopicSelectionView.searchPrompt(messageId, currentTopicNode(chat));
    }

    public ActionResult searchPromptFresh(Chat chat) {
        return TopicSelectionView.searchPromptFresh(currentTopicNode(chat));
    }

    /**
     * «✍️ Своя тема»: пользователь без права на tier «своей темы» получает сообщение о платном доступе
     * без смены состояния; режим ввода (и LLM-валидация) не включается.
     */
    public ActionResult enterSelf(Chat chat, int messageId) {
        try {
            topicAccess.requireAccess(teacherId(chat), new CustomTopic(SELF_TOPIC_PROBE));
        } catch (TopicAccessDeniedException e) {
            return new ActionResult.TextResponse(PREMIUM_REQUIRED);
        }
        chat.updateState(ChatState.AWAITING_CUSTOM_TOPIC);
        return TopicSelectionView.selfInput(messageId);
    }

    public ActionResult backToTopicSelection(Chat chat, int messageId) {
        clearTopicNavigation(chat);
        chat.put(TOPIC_PAGE, 0);
        chat.updateState(ChatState.AWAITING_EXERCISE_TOPIC);
        return renderTree(chat, messageId);
    }

    /**
     * Выбор темы каталога по {@code topic:<slug>} / {@code topiccatalog:<slug>} (design D23).
     *
     * <p>Скрытая, черновая и неизвестная тема — {@code Messages.TOPIC_UNAVAILABLE} без изменения
     * состояния и контекста чата; раздел (устаревшая кнопка) — навигация внутрь; платная тема без доступа
     * по плану — {@code Messages.PREMIUM_REQUIRED} также без смены состояния; иначе — шаг тематики.</p>
     */
    public ActionResult selectCatalogTopic(Chat chat, String slug, int messageId) {
        var view = exerciseTopics.find(slug);
        if (view.isEmpty()) {
            return new ActionResult.TextResponse(TOPIC_UNAVAILABLE);
        }
        if (!view.get().leaf()) {
            clearTopicNavigation(chat);
            chat.updateState(ChatState.AWAITING_EXERCISE_TOPIC);
            return navigate(chat, slug, messageId);
        }
        var topic = new CatalogTopic(slug);
        try {
            topicAccess.requireAccess(teacherId(chat), topic);
        } catch (TopicUnavailableException e) {
            return new ActionResult.TextResponse(TOPIC_UNAVAILABLE);
        } catch (TopicAccessDeniedException e) {
            return new ActionResult.TextResponse(PREMIUM_REQUIRED);
        }
        return enterThematicTopicStep(chat, topic);
    }

    public ActionResult enterThematicTopicStep(Chat chat, ExerciseTopic topic) {
        chat.put(EXERCISE_TOPIC, topic);
        clearTopicNavigation(chat);
        chat.updateState(ChatState.AWAITING_EXERCISE_THEMATIC_TOPIC);
        return TopicSelectionView.thematicPromptFresh();
    }

    public ActionResult enterWordSelection(Chat chat) {
        chat.put(WORD_FILTER, ExerciseWordSelectionView.FILTER_IN_PROGRESS);
        chat.put(SELECTION_PAGE, 0);
        clearTopicNavigation(chat);

        var studentId = StudentSupport.selectedStudentId(chat);
        var dictionaryId = studentQuery.getDictionaryId(studentId)
                .orElseThrow(() -> new IllegalStateException("No dictionary for student " + studentId));

        var selectedIds = findWords.findByDictionaryId(dictionaryId).stream()
                .filter(word -> word.status() == WordStatus.IN_PROGRESS)
                .map(word -> word.id().value().toString())
                .collect(Collectors.toSet());
        chat.putStringSet(WORD_SELECTION, selectedIds);

        chat.updateState(ChatState.AWAITING_EXERCISE_WORD_SELECTION);

        return exerciseWordSelectionSupport.renderFresh(chat);
    }

    private ActionResult renderSearch(Chat chat, int messageId, String query, boolean fresh) {
        var results = exerciseTopics.search(query);
        var backSlug = currentTopicNode(chat);
        if (results.isEmpty()) {
            return fresh
                    ? TopicSelectionView.searchNothingFoundFresh(backSlug)
                    : TopicSelectionView.searchNothingFound(messageId, backSlug);
        }

        var totalPages = ViewUtils.pageCount(results.size(), paginationProperties.getPageSize());
        var page = clampPage(currentPage(chat), totalPages);
        var slice = ViewUtils.pageSlice(results, page, paginationProperties.getPageSize());
        var buttons = slice.stream()
                .map(topic -> new TopicSelectionView.TopicButton(topic.slug(), exerciseTopics.path(topic.slug()),
                        topic.accessTier()))
                .toList();
        var marks = accessMarks(chat);

        if (fresh) {
            return TopicSelectionView.searchResultsFresh(buttons, page, totalPages, backSlug, marks);
        }
        return TopicSelectionView.searchResults(messageId, buttons, page, totalPages, backSlug, marks);
    }

    /** Отметки 💎: один запрос тарифа на рендер экрана (не на узел). */
    private TopicSelectionView.AccessMarks accessMarks(Chat chat) {
        return new TopicSelectionView.AccessMarks(topicAccess.availableTiers(teacherId(chat)),
                topicAccess.customTopicTier());
    }

    private TeacherId teacherId(Chat chat) {
        return teacherResolver.teacherId(chat.getId().chatId());
    }

    private void clearTopicNavigation(Chat chat) {
        chat.removeAll(TOPIC_NAVIGATION_KEYS);
    }

    private static String currentTopicNode(Chat chat) {
        return chat.get(TOPIC_NODE, String.class);
    }

    private static String currentSearchQuery(Chat chat) {
        return chat.get(TOPIC_SEARCH_QUERY, String.class);
    }

    private static int currentPage(Chat chat) {
        return chat.getOrDefault(TOPIC_PAGE, Integer.class, 0);
    }

    private static int clampPage(int page, int totalPages) {
        return Math.min(Math.max(page, 0), Math.max(totalPages - 1, 0));
    }
}
