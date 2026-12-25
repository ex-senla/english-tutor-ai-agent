package com.hydroyura.eta.chatbot.view;

import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.chat.ChatState;
import com.hydroyura.eta.chatbot.view.exercise.TopicSelectionView;
import com.hydroyura.eta.chatbot.view.lesson.LessonView;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;

import static com.hydroyura.eta.chatbot.view.Messages.ACCOUNT_HINT;
import static com.hydroyura.eta.chatbot.view.Messages.ADMIN_FEEDBACK_HINT;
import static com.hydroyura.eta.chatbot.view.Messages.ADMIN_MENU_HINT;
import static com.hydroyura.eta.chatbot.view.Messages.ADMIN_TEACHERS_HINT;
import static com.hydroyura.eta.chatbot.view.Messages.ADMIN_TEACHER_STUDENTS_HINT;
import static com.hydroyura.eta.chatbot.view.Messages.ADMIN_THREADS_HINT;
import static com.hydroyura.eta.chatbot.view.Messages.ADMIN_THREAD_VIEW_HINT;
import static com.hydroyura.eta.chatbot.view.Messages.CHOOSE_EXERCISE_TYPE;
import static com.hydroyura.eta.chatbot.view.Messages.CHOOSE_LEVEL;
import static com.hydroyura.eta.chatbot.view.Messages.CHOOSE_NEW_LEVEL;
import static com.hydroyura.eta.chatbot.view.Messages.CHOOSE_POS;
import static com.hydroyura.eta.chatbot.view.Messages.CHOOSE_STUDENT;
import static com.hydroyura.eta.chatbot.view.Messages.ENTER_STUDENT_NAME;
import static com.hydroyura.eta.chatbot.view.Messages.ENTER_YOUR_NAME;
import static com.hydroyura.eta.chatbot.view.Messages.LESSON_INSTRUCTION;
import static com.hydroyura.eta.chatbot.view.Messages.SEARCH_PROMPT;
import static com.hydroyura.eta.chatbot.view.Messages.SUPPORT_HINT;
import static com.hydroyura.eta.chatbot.view.Messages.TOPIC_SELECTION;
import static com.hydroyura.eta.chatbot.view.Messages.TOPIC_SELF_INPUT;
import static com.hydroyura.eta.chatbot.view.Messages.TRANSLATION_PROMPT;
import static com.hydroyura.eta.chatbot.view.Messages.UNKNOWN_COMMAND;
import static com.hydroyura.eta.chatbot.view.Messages.USE_BUTTONS_BELOW;
import static com.hydroyura.eta.chatbot.view.Messages.WELCOME;

/**
 * Статическая карта дефолтных ответов чат-бота по состоянию {@link ChatState}.
 *
 * <p>Раньше каждый дефолт жил в отдельном {@code @Component}-хендлере
 * {@code application/statemachine/handler}, который игнорировал {@code Chat} и возвращал
 * константу. Сборка карты в presentation-слое убирает зависимость
 * {@code application -> view} из routing-слоя: {@code StateMachine} получает готовые ответы
 * инъекцией бина и не знает о {@code Messages}/{@code LessonView}/{@code TopicSelectionView}.</p>
 */
@Configuration
public class DefaultResponsesConfig {

    @Bean
    public Map<ChatState, ActionResult> defaultResponses() {
        var responses = new EnumMap<ChatState, ActionResult>(ChatState.class);

        responses.put(ChatState.INITIAL, new ActionResult.TextResponse(WELCOME));
        responses.put(ChatState.AWAITING_REGISTRATION_NAME, new ActionResult.TextResponse(ENTER_YOUR_NAME));
        responses.put(ChatState.ACTIVE, new ActionResult.TextResponse(UNKNOWN_COMMAND));
        responses.put(ChatState.AWAITING_STUDENT_NAME, new ActionResult.TextResponse(ENTER_STUDENT_NAME));
        responses.put(ChatState.AWAITING_STUDENT_LEVEL, new ActionResult.TextResponse(CHOOSE_LEVEL));
        responses.put(ChatState.STUDENTS_LIST, new ActionResult.TextResponse(CHOOSE_STUDENT));
        responses.put(ChatState.STUDENT_OPTIONS, new ActionResult.TextResponse(USE_BUTTONS_BELOW));
        responses.put(ChatState.STUDENT_DETAILS, new ActionResult.TextResponse(USE_BUTTONS_BELOW));
        responses.put(ChatState.AWAITING_STUDENT_LEVEL_CHANGE, new ActionResult.TextResponse(CHOOSE_NEW_LEVEL));
        responses.put(ChatState.AWAITING_STUDENT_DELETE, new ActionResult.TextResponse(USE_BUTTONS_BELOW));
        responses.put(ChatState.IN_LESSON, LessonView.lessonKeyboard(LESSON_INSTRUCTION));
        responses.put(ChatState.AWAITING_POS, new ActionResult.TextResponse(CHOOSE_POS));
        responses.put(ChatState.AWAITING_TRANSLATION_CHOICE, new ActionResult.TextResponse(USE_BUTTONS_BELOW));
        responses.put(ChatState.AWAITING_MANUAL_TRANSLATION, new ActionResult.TextResponse(TRANSLATION_PROMPT));
        responses.put(ChatState.AWAITING_DEDUP, new ActionResult.TextResponse(USE_BUTTONS_BELOW));
        responses.put(ChatState.STUDENT_SEARCH, new ActionResult.TextResponse(SEARCH_PROMPT));
        responses.put(ChatState.AWAITING_EXERCISE_TYPE, new ActionResult.TextResponse(CHOOSE_EXERCISE_TYPE));
        responses.put(ChatState.AWAITING_EXERCISE_TOPIC, new ActionResult.TextResponse(TOPIC_SELECTION));
        responses.put(ChatState.AWAITING_CUSTOM_TOPIC, new ActionResult.TextResponse(TOPIC_SELF_INPUT));
        responses.put(ChatState.AWAITING_EXERCISE_TOPIC_CONFIRM, new ActionResult.TextResponse(USE_BUTTONS_BELOW));
        responses.put(ChatState.AWAITING_EXERCISE_THEMATIC_TOPIC, TopicSelectionView.thematicPromptFresh());
        responses.put(ChatState.AWAITING_EXERCISE_WORD_SELECTION, new ActionResult.TextResponse(USE_BUTTONS_BELOW));
        responses.put(ChatState.EXERCISE_REVIEW, new ActionResult.TextResponse(USE_BUTTONS_BELOW));
        responses.put(ChatState.AWAITING_EXERCISE_REMARK, new ActionResult.TextResponse(USE_BUTTONS_BELOW));
        responses.put(ChatState.STUDENT_DICTIONARY, new ActionResult.TextResponse(USE_BUTTONS_BELOW));
        responses.put(ChatState.STUDENT_REVIEW, new ActionResult.TextResponse(USE_BUTTONS_BELOW));
        responses.put(ChatState.ACCOUNT, new ActionResult.TextResponse(ACCOUNT_HINT));
        responses.put(ChatState.SUPPORT, new ActionResult.TextResponse(SUPPORT_HINT));
        responses.put(ChatState.ADMIN_MENU, new ActionResult.TextResponse(ADMIN_MENU_HINT));
        responses.put(ChatState.ADMIN_TEACHERS, new ActionResult.TextResponse(ADMIN_TEACHERS_HINT));
        responses.put(ChatState.ADMIN_TEACHER_STUDENTS, new ActionResult.TextResponse(ADMIN_TEACHER_STUDENTS_HINT));
        responses.put(ChatState.ADMIN_THREADS, new ActionResult.TextResponse(ADMIN_THREADS_HINT));
        responses.put(ChatState.ADMIN_THREAD_VIEW, new ActionResult.TextResponse(ADMIN_THREAD_VIEW_HINT));
        responses.put(ChatState.ADMIN_FEEDBACK, new ActionResult.TextResponse(ADMIN_FEEDBACK_HINT));
        responses.put(ChatState.STUDENT_PROGRESS, new ActionResult.TextResponse(USE_BUTTONS_BELOW));
        responses.put(ChatState.STUDENT_PROGRESS_LESSON, new ActionResult.TextResponse(USE_BUTTONS_BELOW));

        requireComplete(responses);

        return Collections.unmodifiableMap(responses);
    }

    static void requireComplete(Map<ChatState, ActionResult> responses) {
        if (!responses.keySet().containsAll(EnumSet.allOf(ChatState.class))) {
            throw new IllegalStateException("defaultResponses must contain an entry for every ChatState");
        }
    }
}
