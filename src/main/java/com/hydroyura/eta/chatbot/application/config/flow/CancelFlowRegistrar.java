package com.hydroyura.eta.chatbot.application.config.flow;

import com.hydroyura.eta.audit.api.audit.RecordAdminAudit;
import com.hydroyura.eta.chatbot.application.statemachine.StateMachine;
import com.hydroyura.eta.chatbot.application.statemachine.TransitionRegistrar;
import com.hydroyura.eta.chatbot.application.statemachine.transition.ActiveMenuSupport;
import com.hydroyura.eta.chatbot.application.statemachine.transition.ActingTeacherResolver;
import com.hydroyura.eta.chatbot.application.statemachine.transition.StudentSupport;
import com.hydroyura.eta.chatbot.application.statemachine.transition.admin.ImpersonationExitCmdActiveTransition;
import com.hydroyura.eta.chatbot.application.statemachine.transition.admin.AdminGuard;
import com.hydroyura.eta.chatbot.application.statemachine.transition.cancel.CancelCmdTransition;
import com.hydroyura.eta.chatbot.application.statemachine.transition.cancel.CancelRule;
import com.hydroyura.eta.chatbot.application.statemachine.transition.cancel.CancelScreenRenderer;
import com.hydroyura.eta.chatbot.application.statemachine.transition.cancel.NoCancelCmdTransition;
import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.chat.ChatState;
import com.hydroyura.eta.chatbot.domain.chat.ContextKey;
import com.hydroyura.eta.chatbot.view.Commands;
import com.hydroyura.eta.chatbot.view.admin.AdminView;
import com.hydroyura.eta.chatbot.view.lesson.LessonView;
import com.hydroyura.eta.chatbot.view.students.StudentView;
import com.hydroyura.eta.student.api.student.StudentQuery;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;

import static com.hydroyura.eta.chatbot.view.Messages.LESSON_INSTRUCTION;
import static com.hydroyura.eta.chatbot.view.Messages.WELCOME;

@Component
@RequiredArgsConstructor
public class CancelFlowRegistrar implements TransitionRegistrar {

    private final StudentQuery studentQuery;

    private final ActiveMenuSupport activeMenuSupport;

    private final ActingTeacherResolver resolver;

    private final AdminGuard adminGuard;

    private final RecordAdminAudit recordAdminAudit;

    @Override
    public void register(StateMachine stateMachine) {
        var noCancel = new NoCancelCmdTransition();

        CancelScreenRenderer initialRenderer = chat -> new ActionResult.TextResponse(WELCOME);
        CancelScreenRenderer activeRenderer = activeMenuSupport::render;
        CancelScreenRenderer lessonRenderer = chat -> LessonView.lessonKeyboard(LESSON_INSTRUCTION);
        CancelScreenRenderer studentOptionsRenderer = chat -> StudentView.optionsFresh(
                chat.getOrDefault(ContextKey.SELECTED_STUDENT_NAME, String.class, "?"));
        CancelScreenRenderer studentDetailsRenderer = chat -> StudentSupport.studentDetailsFresh(studentQuery, chat);
        CancelScreenRenderer adminRenderer = chat -> AdminView.menu();

        var renderers = Map.of(
                ChatState.INITIAL, initialRenderer,
                ChatState.ACTIVE, activeRenderer,
                ChatState.IN_LESSON, lessonRenderer,
                ChatState.STUDENT_OPTIONS, studentOptionsRenderer,
                ChatState.STUDENT_DETAILS, studentDetailsRenderer,
                ChatState.ADMIN_MENU, adminRenderer);

        var cancelRules = new EnumMap<ChatState, CancelRule>(ChatState.class);
        cancelRules.put(ChatState.AWAITING_REGISTRATION_NAME, new CancelRule(ChatState.INITIAL, List.of()));
        cancelRules.put(ChatState.AWAITING_STUDENT_NAME,
                new CancelRule(ChatState.ACTIVE, EnumSet.of(ContextKey.PENDING_STUDENT_NAME)));
        cancelRules.put(ChatState.AWAITING_STUDENT_LEVEL,
                new CancelRule(ChatState.ACTIVE, EnumSet.of(ContextKey.PENDING_STUDENT_NAME)));
        cancelRules.put(ChatState.AWAITING_STUDENT_LEVEL_CHANGE, new CancelRule(ChatState.STUDENT_DETAILS, List.of()));
        cancelRules.put(ChatState.AWAITING_STUDENT_DELETE, new CancelRule(ChatState.STUDENT_DETAILS, List.of()));
        cancelRules.put(ChatState.AWAITING_POS, new CancelRule(ChatState.IN_LESSON, EnumSet.of(ContextKey.WORD_VALUE)));
        cancelRules.put(ChatState.AWAITING_TRANSLATION_CHOICE,
                new CancelRule(ChatState.IN_LESSON, ContextKey.WORD_FLOW_KEYS));
        cancelRules.put(ChatState.AWAITING_MANUAL_TRANSLATION,
                new CancelRule(ChatState.IN_LESSON, ContextKey.WORD_FLOW_KEYS));
        cancelRules.put(ChatState.AWAITING_DEDUP,
                new CancelRule(ChatState.IN_LESSON, ContextKey.WORD_FLOW_KEYS));
        cancelRules.put(ChatState.STUDENT_SEARCH, new CancelRule(ChatState.ACTIVE, List.of()));
        cancelRules.put(ChatState.AWAITING_EXERCISE_TYPE, new CancelRule(ChatState.STUDENT_OPTIONS, List.of()));
        cancelRules.put(ChatState.AWAITING_EXERCISE_TOPIC,
                new CancelRule(ChatState.STUDENT_OPTIONS,
                        EnumSet.of(ContextKey.EXERCISE_TYPE, ContextKey.TOPIC_SEARCH_QUERY, ContextKey.TOPIC_PAGE)));
        cancelRules.put(ChatState.AWAITING_CUSTOM_TOPIC,
                new CancelRule(ChatState.STUDENT_OPTIONS, EnumSet.of(ContextKey.EXERCISE_TYPE)));
        cancelRules.put(ChatState.AWAITING_EXERCISE_TOPIC_CONFIRM,
                new CancelRule(ChatState.STUDENT_OPTIONS,
                        EnumSet.of(ContextKey.EXERCISE_TYPE, ContextKey.TOPIC_CANONICAL_NAME,
                                ContextKey.TOPIC_MATCHED_SLUG)));
        cancelRules.put(ChatState.AWAITING_EXERCISE_THEMATIC_TOPIC,
                new CancelRule(ChatState.STUDENT_OPTIONS, ContextKey.EXERCISE_SETUP_KEYS));
        cancelRules.put(ChatState.AWAITING_EXERCISE_WORD_SELECTION,
                new CancelRule(ChatState.STUDENT_OPTIONS,
                        union(ContextKey.EXERCISE_SETUP_KEYS, ContextKey.WORD_SELECTION_KEYS)));
        cancelRules.put(ChatState.EXERCISE_REVIEW,
                new CancelRule(ChatState.STUDENT_OPTIONS,
                        union(ContextKey.EXERCISE_FLOW_KEYS, ContextKey.WORD_SELECTION_KEYS)));
        cancelRules.put(ChatState.AWAITING_EXERCISE_REMARK,
                new CancelRule(ChatState.STUDENT_OPTIONS,
                        union(ContextKey.EXERCISE_FLOW_KEYS, ContextKey.WORD_SELECTION_KEYS)));
        cancelRules.put(ChatState.STUDENT_DICTIONARY,
                new CancelRule(ChatState.STUDENT_DETAILS, EnumSet.of(ContextKey.DICTIONARY_PAGE)));

        cancelRules.put(ChatState.ACCOUNT, new CancelRule(ChatState.ACTIVE, List.of()));
        cancelRules.put(ChatState.SUPPORT,
                new CancelRule(ChatState.ACTIVE, EnumSet.of(ContextKey.SUPPORT_THREAD_ID)));
        cancelRules.put(ChatState.ADMIN_TEACHERS,
                new CancelRule(ChatState.ADMIN_MENU, ContextKey.ADMIN_SESSION_KEYS));
        cancelRules.put(ChatState.ADMIN_TEACHER_STUDENTS,
                new CancelRule(ChatState.ADMIN_MENU, ContextKey.ADMIN_SESSION_KEYS));
        cancelRules.put(ChatState.ADMIN_THREADS,
                new CancelRule(ChatState.ADMIN_MENU, ContextKey.ADMIN_SESSION_KEYS));
        cancelRules.put(ChatState.ADMIN_THREAD_VIEW,
                new CancelRule(ChatState.ADMIN_MENU, ContextKey.ADMIN_SESSION_KEYS));
        cancelRules.put(ChatState.ADMIN_MENU,
                new CancelRule(ChatState.ADMIN_MENU, ContextKey.ADMIN_SESSION_KEYS));

        cancelRules.forEach((state, rule) -> stateMachine.onCommand(state, Commands.CANCEL,
                new CancelCmdTransition(rule, renderers.get(rule.target()))));

        // INITIAL / STUDENTS_LIST / STUDENT_OPTIONS / STUDENT_DETAILS / IN_LESSON — no-op
        for (var state : List.of(ChatState.INITIAL, ChatState.STUDENTS_LIST, ChatState.STUDENT_OPTIONS,
                ChatState.STUDENT_DETAILS, ChatState.IN_LESSON)) {
            stateMachine.onCommand(state, Commands.CANCEL, noCancel);
        }
        // ACTIVE: имперсонация выходит, иначе no-op
        stateMachine.onCommand(ChatState.ACTIVE, Commands.CANCEL,
                new ImpersonationExitCmdActiveTransition(resolver, adminGuard, recordAdminAudit));
    }

    private static EnumSet<ContextKey> union(EnumSet<ContextKey> first, EnumSet<ContextKey> second) {
        var keys = EnumSet.copyOf(first);
        keys.addAll(second);
        return keys;
    }
}
