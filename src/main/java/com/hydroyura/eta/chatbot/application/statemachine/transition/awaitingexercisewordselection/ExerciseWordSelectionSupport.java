package com.hydroyura.eta.chatbot.application.statemachine.transition.awaitingexercisewordselection;

import com.hydroyura.eta.chatbot.application.config.properties.ChatbotPaginationProperties;
import com.hydroyura.eta.chatbot.application.statemachine.transition.StudentSupport;
import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.chat.Chat;
import com.hydroyura.eta.chatbot.view.exercise.ExerciseWordSelectionView;
import com.hydroyura.eta.chatbot.view.util.ViewUtils;
import com.hydroyura.eta.dictionary.api.dictionary.DictionaryId;
import com.hydroyura.eta.dictionary.api.dictionary.FindWords;
import com.hydroyura.eta.dictionary.api.word.WordInfoId;
import com.hydroyura.eta.dictionary.api.word.WordProjection;
import com.hydroyura.eta.student.api.student.CefrLevel;
import com.hydroyura.eta.student.api.student.StudentQuery;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.SELECTION_PAGE;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.WORD_FILTER;
import static com.hydroyura.eta.chatbot.domain.chat.ContextKey.WORD_SELECTION;

@RequiredArgsConstructor
@Component
public final class ExerciseWordSelectionSupport {

    private final StudentQuery studentQuery;

    private final FindWords findWords;

    private final ChatbotPaginationProperties paginationProperties;

    public ActionResult render(Chat chat, int messageId) {
        var words = sortedFilteredWords(chat);
        var totalPages = ViewUtils.pageCount(words.size(), paginationProperties.getPageSize());
        var page = clampPage(currentPage(chat), totalPages);
        var pageWords = ViewUtils.pageSlice(words, page, paginationProperties.getPageSize());

        return ExerciseWordSelectionView.selection(messageId, pageWords, page, totalPages,
                selectedIdStrings(chat), currentFilter(chat));
    }

    public ActionResult renderWithNotice(Chat chat, int messageId, String notice) {
        var words = sortedFilteredWords(chat);
        var totalPages = ViewUtils.pageCount(words.size(), paginationProperties.getPageSize());
        var page = clampPage(currentPage(chat), totalPages);
        var pageWords = ViewUtils.pageSlice(words, page, paginationProperties.getPageSize());

        return ExerciseWordSelectionView.selectionWithNotice(messageId, notice, pageWords, page, totalPages,
                selectedIdStrings(chat), currentFilter(chat));
    }

    public ActionResult renderFresh(Chat chat) {
        var words = sortedFilteredWords(chat);
        var totalPages = ViewUtils.pageCount(words.size(), paginationProperties.getPageSize());
        var page = clampPage(currentPage(chat), totalPages);
        var pageWords = ViewUtils.pageSlice(words, page, paginationProperties.getPageSize());

        return ExerciseWordSelectionView.selectionFresh(pageWords, page, totalPages,
                selectedIdStrings(chat), currentFilter(chat));
    }

    public DictionaryId dictionaryId(Chat chat) {
        var studentId = StudentSupport.selectedStudentId(chat);
        return studentQuery.getDictionaryId(studentId)
                .orElseThrow(() -> new IllegalStateException("No dictionary for student " + studentId));
    }

    public CefrLevel cefrLevel(Chat chat) {
        var studentId = StudentSupport.selectedStudentId(chat);
        return studentQuery.getCefrLevel(studentId)
                .orElseThrow(() -> new IllegalStateException("No level for student " + studentId));
    }

    public Set<WordInfoId> selectedWordIds(Chat chat) {
        return selectedIdStrings(chat).stream()
                .map(UUID::fromString)
                .map(WordInfoId::new)
                .collect(Collectors.toSet());
    }

    public List<WordProjection> selectedWords(Chat chat) {
        var selected = selectedWordIds(chat);
        if (selected.isEmpty()) {
            return List.of();
        }
        return new ArrayList<>(findWords.findByDictionaryIdAndWordIds(dictionaryId(chat), selected)).stream()
                .sorted(Comparator.comparing(WordProjection::value, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    public List<WordProjection> sortedFilteredWords(Chat chat) {
        var words = new ArrayList<>(findWords.findByDictionaryId(dictionaryId(chat)));
        words.sort(Comparator.comparing(WordProjection::value, String.CASE_INSENSITIVE_ORDER));
        return ExerciseWordSelectionView.applyFilter(Set.copyOf(words), currentFilter(chat)).stream()
                .sorted(Comparator.comparing(WordProjection::value, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    public String currentFilter(Chat chat) {
        return chat.getOrDefault(WORD_FILTER, String.class, ExerciseWordSelectionView.FILTER_IN_PROGRESS);
    }

    public void toggleWord(Chat chat, String id) {
        var selection = new HashSet<>(selectedIdStrings(chat));
        if (!selection.remove(id)) {
            selection.add(id);
        }
        chat.putStringSet(WORD_SELECTION, selection);
    }

    public void setFilter(Chat chat, String filter) {
        chat.put(WORD_FILTER, filter);
        chat.put(SELECTION_PAGE, 0);
    }

    public void setPage(Chat chat, int page) {
        chat.put(SELECTION_PAGE, Math.max(0, page));
    }

    public static int currentPage(Chat chat) {
        return chat.getOrDefault(SELECTION_PAGE, Integer.class, 0);
    }

    private static Set<String> selectedIdStrings(Chat chat) {
        var selection = chat.getStringSet(WORD_SELECTION);
        return selection == null ? Set.of() : selection;
    }

    private static int clampPage(int page, int totalPages) {
        return Math.min(Math.max(page, 0), Math.max(totalPages - 1, 0));
    }
}
