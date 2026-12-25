package com.hydroyura.eta.chatbot.application.config.flow;

import com.hydroyura.eta.chatbot.application.config.properties.ChatbotSearchProperties;
import com.hydroyura.eta.chatbot.application.progress.ProgressPeriods;
import com.hydroyura.eta.chatbot.application.statemachine.StateMachine;
import com.hydroyura.eta.chatbot.application.statemachine.TransitionRegistrar;
import com.hydroyura.eta.chatbot.application.statemachine.transition.ActiveMenuSupport;
import com.hydroyura.eta.chatbot.application.statemachine.transition.ChatTeacherResolver;
import com.hydroyura.eta.chatbot.application.statemachine.transition.NewStudentTransition;
import com.hydroyura.eta.chatbot.application.statemachine.transition.StudentOptionsSupport;
import com.hydroyura.eta.chatbot.application.statemachine.transition.awaitingstudentdelete.BackCbAwaitingStudentDeleteTransition;
import com.hydroyura.eta.chatbot.application.statemachine.transition.awaitingstudentdelete.DeleteConfirmCbAwaitingStudentDeleteTransition;
import com.hydroyura.eta.chatbot.application.statemachine.transition.awaitingstudentlevel.LevelCbAwaitingStudentLevelTransition;
import com.hydroyura.eta.chatbot.application.statemachine.transition.awaitingstudentlevelchange.BackCbAwaitingStudentLevelChangeTransition;
import com.hydroyura.eta.chatbot.application.statemachine.transition.awaitingstudentlevelchange.LevelCbAwaitingStudentLevelChangeTransition;
import com.hydroyura.eta.chatbot.application.statemachine.transition.awaitingstudentname.InputAwaitingStudentNameTransition;
import com.hydroyura.eta.chatbot.application.statemachine.transition.lesson.ActiveLessonSupport;
import com.hydroyura.eta.chatbot.application.statemachine.transition.studentdetails.BackCbStudentDetailsTransition;
import com.hydroyura.eta.chatbot.application.statemachine.transition.studentdetails.DeleteCbStudentDetailsTransition;
import com.hydroyura.eta.chatbot.application.statemachine.transition.studentdetails.LevelChangeCbStudentDetailsTransition;
import com.hydroyura.eta.chatbot.application.statemachine.transition.studentdictionary.BackCbStudentDictionaryTransition;
import com.hydroyura.eta.chatbot.application.statemachine.transition.studentdictionary.ExportCbStudentDictionaryTransition;
import com.hydroyura.eta.chatbot.application.statemachine.transition.studentdictionary.PageCbStudentDictionaryTransition;
import com.hydroyura.eta.chatbot.application.statemachine.transition.studentdictionary.ResetCbStudentDictionaryTransition;
import com.hydroyura.eta.chatbot.application.statemachine.transition.studentdictionary.StudentDictionarySupport;
import com.hydroyura.eta.chatbot.application.statemachine.transition.studentoptions.ActionCbStudentOptionsTransition;
import com.hydroyura.eta.chatbot.application.statemachine.transition.studentprogress.BackCbStudentProgressLessonTransition;
import com.hydroyura.eta.chatbot.application.statemachine.transition.studentprogress.BackCbStudentProgressTransition;
import com.hydroyura.eta.chatbot.application.statemachine.transition.studentprogress.LessonCbStudentProgressTransition;
import com.hydroyura.eta.chatbot.application.statemachine.transition.studentprogress.PageCbStudentProgressTransition;
import com.hydroyura.eta.chatbot.application.statemachine.transition.studentprogress.PdfCbStudentProgressTransition;
import com.hydroyura.eta.chatbot.application.statemachine.transition.studentprogress.PeriodCbStudentProgressTransition;
import com.hydroyura.eta.chatbot.application.statemachine.transition.studentprogress.ProgressCbStudentDetailsTransition;
import com.hydroyura.eta.chatbot.application.statemachine.transition.studentprogress.StudentProgressSupport;
import com.hydroyura.eta.chatbot.application.statemachine.transition.studentsearch.BackCbStudentSearchTransition;
import com.hydroyura.eta.chatbot.application.statemachine.transition.studentsearch.InputStudentSearchTransition;
import com.hydroyura.eta.chatbot.application.statemachine.transition.studentsearch.StudentCbStudentSearchTransition;
import com.hydroyura.eta.chatbot.application.statemachine.transition.studentslist.BackCbStudentsListTransition;
import com.hydroyura.eta.chatbot.application.statemachine.transition.studentslist.ListCmdStudentsListTransition;
import com.hydroyura.eta.chatbot.application.statemachine.transition.studentslist.StudentCbStudentsListTransition;
import com.hydroyura.eta.chatbot.view.Buttons;
import com.hydroyura.eta.chatbot.view.Callbacks;
import com.hydroyura.eta.chatbot.view.Commands;
import com.hydroyura.eta.dictionary.api.dictionary.FindWords;
import com.hydroyura.eta.dictionary.api.dictionary.ResetWordLearning;
import com.hydroyura.eta.generator.api.document.GenerateDictionaryPdf;
import com.hydroyura.eta.generator.api.document.GenerateProgressPdf;
import com.hydroyura.eta.student.api.lesson.FindActiveLesson;
import com.hydroyura.eta.student.api.lesson.StartLesson;
import com.hydroyura.eta.student.api.student.ChangeStudentLevel;
import com.hydroyura.eta.student.api.student.DeleteStudent;
import com.hydroyura.eta.student.api.student.FindStudentProgress;
import com.hydroyura.eta.student.api.student.StudentQuery;
import com.hydroyura.eta.teacher.api.teacher.CreateStudentWithDictionary;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import static com.hydroyura.eta.chatbot.domain.chat.ChatState.AWAITING_STUDENT_DELETE;
import static com.hydroyura.eta.chatbot.domain.chat.ChatState.AWAITING_STUDENT_LEVEL;
import static com.hydroyura.eta.chatbot.domain.chat.ChatState.AWAITING_STUDENT_LEVEL_CHANGE;
import static com.hydroyura.eta.chatbot.domain.chat.ChatState.AWAITING_STUDENT_NAME;
import static com.hydroyura.eta.chatbot.domain.chat.ChatState.STUDENT_DETAILS;
import static com.hydroyura.eta.chatbot.domain.chat.ChatState.STUDENT_DICTIONARY;
import static com.hydroyura.eta.chatbot.domain.chat.ChatState.STUDENT_OPTIONS;
import static com.hydroyura.eta.chatbot.domain.chat.ChatState.STUDENT_PROGRESS;
import static com.hydroyura.eta.chatbot.domain.chat.ChatState.STUDENT_PROGRESS_LESSON;
import static com.hydroyura.eta.chatbot.domain.chat.ChatState.STUDENT_SEARCH;
import static com.hydroyura.eta.chatbot.domain.chat.ChatState.STUDENTS_LIST;

@Component
@RequiredArgsConstructor
public class StudentsFlowRegistrar implements TransitionRegistrar {

    private final ChatTeacherResolver resolver;

    private final StudentQuery studentQuery;

    private final CreateStudentWithDictionary createStudentWithDictionary;

    private final ActiveMenuSupport activeMenuSupport;

    private final StartLesson startLesson;

    private final StudentDictionarySupport studentDictionarySupport;

    private final FindActiveLesson findActiveLesson;

    private final ActiveLessonSupport activeLessonSupport;

    private final DeleteStudent deleteStudent;

    private final ChangeStudentLevel changeStudentLevel;

    private final ChatbotSearchProperties chatbotSearchProperties;

    private final ResetWordLearning resetWordLearning;

    private final FindWords findWords;

    private final GenerateDictionaryPdf generateDictionaryPdf;

    private final StudentOptionsSupport studentOptionsSupport;

    private final StudentProgressSupport studentProgressSupport;

    private final FindStudentProgress findStudentProgress;

    private final GenerateProgressPdf generateProgressPdf;

    private final ProgressPeriods progressPeriods;

    @Override
    public void register(StateMachine stateMachine) {
        var newStudentTransition = new NewStudentTransition();
        var listCmdStudentsListTransition = new ListCmdStudentsListTransition(resolver, studentQuery);

        stateMachine.onInput(AWAITING_STUDENT_NAME, new InputAwaitingStudentNameTransition());

        stateMachine.onCallback(AWAITING_STUDENT_LEVEL, Callbacks.LEVEL,
                new LevelCbAwaitingStudentLevelTransition(resolver, createStudentWithDictionary, activeMenuSupport));

        stateMachine.onCallback(STUDENTS_LIST, Callbacks.STUDENT,
                new StudentCbStudentsListTransition(resolver, studentQuery, studentOptionsSupport));
        stateMachine.onCallback(STUDENTS_LIST, Callbacks.BACK, new BackCbStudentsListTransition(activeMenuSupport));
        stateMachine.onCommand(STUDENTS_LIST, Commands.NEW, newStudentTransition);
        stateMachine.onCommand(STUDENTS_LIST, Commands.LIST, listCmdStudentsListTransition);
        stateMachine.onCommand(STUDENTS_LIST, Commands.HELP, listCmdStudentsListTransition);
        stateMachine.onButton(STUDENTS_LIST, Buttons.NEW_STUDENT, newStudentTransition);
        stateMachine.onCallback(STUDENTS_LIST, Callbacks.NEW_STUDENT, newStudentTransition);

        stateMachine.onCallback(STUDENT_OPTIONS, Callbacks.ACTION,
                new ActionCbStudentOptionsTransition(startLesson, resolver, studentQuery, studentDictionarySupport,
                        activeLessonSupport));

        stateMachine.onCallback(STUDENT_DETAILS, Callbacks.DETAILS,
                new BackCbStudentDetailsTransition(resolver, studentQuery, studentOptionsSupport));
        stateMachine.onCallback(STUDENT_DETAILS, Callbacks.LEVEL_CHANGE,
                new LevelChangeCbStudentDetailsTransition(studentQuery));
        stateMachine.onCallback(STUDENT_DETAILS, Callbacks.STUDENT_DELETE,
                new DeleteCbStudentDetailsTransition(findActiveLesson));

        stateMachine.onCallback(AWAITING_STUDENT_DELETE, Callbacks.STUDENT_DELETE_CONFIRM,
                new DeleteConfirmCbAwaitingStudentDeleteTransition(deleteStudent, resolver, studentQuery));
        stateMachine.onCallback(AWAITING_STUDENT_DELETE, Callbacks.BACK,
                new BackCbAwaitingStudentDeleteTransition(studentQuery));

        stateMachine.onCallback(AWAITING_STUDENT_LEVEL_CHANGE, Callbacks.LEVEL,
                new LevelCbAwaitingStudentLevelChangeTransition(studentQuery, changeStudentLevel));
        stateMachine.onCallback(AWAITING_STUDENT_LEVEL_CHANGE, Callbacks.BACK,
                new BackCbAwaitingStudentLevelChangeTransition(studentQuery));

        stateMachine.onInput(STUDENT_SEARCH,
                new InputStudentSearchTransition(resolver, studentQuery, chatbotSearchProperties));
        stateMachine.onCallback(STUDENT_SEARCH, Callbacks.STUDENT,
                new StudentCbStudentSearchTransition(resolver, studentQuery, studentOptionsSupport));
        stateMachine.onCallback(STUDENT_SEARCH, Callbacks.BACK, new BackCbStudentSearchTransition(activeMenuSupport));

        stateMachine.onCallback(STUDENT_DICTIONARY, Callbacks.WORD_DICTIONARY_PAGE,
                new PageCbStudentDictionaryTransition(studentDictionarySupport));
        stateMachine.onCallback(STUDENT_DICTIONARY, Callbacks.WORD_DICTIONARY_PDF,
                new ExportCbStudentDictionaryTransition(studentQuery, findWords, generateDictionaryPdf));
        stateMachine.onCallback(STUDENT_DICTIONARY, Callbacks.WORD_RESET,
                new ResetCbStudentDictionaryTransition(studentQuery, resetWordLearning, studentDictionarySupport));
        stateMachine.onCallback(STUDENT_DICTIONARY, Callbacks.WORD_DICTIONARY_BACK,
                new BackCbStudentDictionaryTransition(studentOptionsSupport));

        stateMachine.onCallback(STUDENT_DETAILS, Callbacks.PROGRESS,
                new ProgressCbStudentDetailsTransition(studentProgressSupport));
        stateMachine.onCallback(STUDENT_PROGRESS, Callbacks.PROGRESS_PERIOD,
                new PeriodCbStudentProgressTransition(studentProgressSupport));
        stateMachine.onCallback(STUDENT_PROGRESS, Callbacks.PROGRESS_PAGE,
                new PageCbStudentProgressTransition(studentProgressSupport));
        stateMachine.onCallback(STUDENT_PROGRESS, Callbacks.PROGRESS_LESSON,
                new LessonCbStudentProgressTransition(findStudentProgress));
        stateMachine.onCallback(STUDENT_PROGRESS, Callbacks.PROGRESS_PDF,
                new PdfCbStudentProgressTransition(findStudentProgress, generateProgressPdf, progressPeriods));
        stateMachine.onCallback(STUDENT_PROGRESS, Callbacks.PROGRESS_BACK,
                new BackCbStudentProgressTransition(studentQuery));
        stateMachine.onCallback(STUDENT_PROGRESS_LESSON, Callbacks.PROGRESS_BACK,
                new BackCbStudentProgressLessonTransition(studentProgressSupport));
    }
}
