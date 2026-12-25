package com.hydroyura.eta.chatbot.application.config;

import com.hydroyura.eta.chatbot.application.config.flow.AccountFlowRegistrar;
import com.hydroyura.eta.chatbot.application.config.flow.AdminFlowRegistrar;
import com.hydroyura.eta.chatbot.application.config.flow.CancelFlowRegistrar;
import com.hydroyura.eta.chatbot.application.config.flow.ExerciseFlowRegistrar;
import com.hydroyura.eta.chatbot.application.config.flow.LessonFlowRegistrar;
import com.hydroyura.eta.chatbot.application.config.flow.MainMenuFlowRegistrar;
import com.hydroyura.eta.chatbot.application.config.flow.OnboardingFlowRegistrar;
import com.hydroyura.eta.chatbot.application.config.flow.ReviewFlowRegistrar;
import com.hydroyura.eta.chatbot.application.config.flow.StartFlowRegistrar;
import com.hydroyura.eta.chatbot.application.config.flow.StudentsFlowRegistrar;
import com.hydroyura.eta.chatbot.application.config.flow.SupportFlowRegistrar;
import com.hydroyura.eta.chatbot.application.config.flow.WordFlowRegistrar;
import com.hydroyura.eta.chatbot.application.config.properties.ChatbotExerciseGenerationProperties;
import com.hydroyura.eta.chatbot.application.config.properties.ChatbotPaginationProperties;
import com.hydroyura.eta.chatbot.application.config.properties.ChatbotReviewProperties;
import com.hydroyura.eta.chatbot.application.config.properties.ChatbotSearchProperties;
import com.hydroyura.eta.chatbot.application.config.properties.ChatbotVideoProperties;
import com.hydroyura.eta.chatbot.application.notification.BotNotifier;
import com.hydroyura.eta.chatbot.application.progress.ProgressPeriods;
import com.hydroyura.eta.chatbot.application.ratelimit.LlmRateLimiter;
import com.hydroyura.eta.chatbot.application.statemachine.StateMachine;
import com.hydroyura.eta.chatbot.application.statemachine.transition.ActiveMenuSupport;
import com.hydroyura.eta.chatbot.application.statemachine.transition.ChatTeacherResolver;
import com.hydroyura.eta.chatbot.application.statemachine.transition.LlmRateLimitSupport;
import com.hydroyura.eta.chatbot.application.statemachine.transition.StudentOptionsSupport;
import com.hydroyura.eta.chatbot.application.statemachine.transition.admin.AdminGuard;
import com.hydroyura.eta.chatbot.application.statemachine.transition.awaitingexercisetopic.TopicFlowSupport;
import com.hydroyura.eta.chatbot.application.statemachine.transition.awaitingexercisewordselection.ExerciseWordSelectionSupport;
import com.hydroyura.eta.chatbot.application.statemachine.transition.lesson.ActiveLessonSupport;
import com.hydroyura.eta.chatbot.application.statemachine.transition.studentdictionary.StudentDictionarySupport;
import com.hydroyura.eta.chatbot.application.statemachine.transition.studentprogress.StudentProgressSupport;
import com.hydroyura.eta.chatbot.application.statemachine.transition.studentreview.StudentReviewSupport;
import com.hydroyura.eta.chatbot.application.statemachine.transition.word.LessonWordSupport;
import com.hydroyura.eta.chatbot.domain.action.ActionResult;
import com.hydroyura.eta.chatbot.domain.chat.ChatState;
import com.hydroyura.eta.chatbot.view.ContextualButtonResponder;
import com.hydroyura.eta.chatbot.view.ContextualCommandResponder;
import com.hydroyura.eta.dictionary.api.dictionary.AddWordToDictionary;
import com.hydroyura.eta.dictionary.api.dictionary.CheckWord;
import com.hydroyura.eta.dictionary.api.dictionary.FindDueWords;
import com.hydroyura.eta.dictionary.api.dictionary.FindWords;
import com.hydroyura.eta.dictionary.api.dictionary.ResetWordLearning;
import com.hydroyura.eta.dictionary.api.dictionary.UpdateWordInDictionary;
import com.hydroyura.eta.dictionary.api.word.DueWords;
import com.hydroyura.eta.dictionary.api.word.WordTranslator;
import com.hydroyura.eta.exercise.api.exercise.AccessTier;
import com.hydroyura.eta.exercise.api.exercise.ExerciseFeedbackQuery;
import com.hydroyura.eta.exercise.api.exercise.ExerciseTopics;
import com.hydroyura.eta.exercise.api.exercise.FindExercise;
import com.hydroyura.eta.exercise.api.exercise.GenerateExercise;
import com.hydroyura.eta.exercise.api.exercise.RateExercise;
import com.hydroyura.eta.exercise.api.exercise.TopicAccess;
import com.hydroyura.eta.exercise.api.exercise.ValidateCustomTopic;
import com.hydroyura.eta.exercise.api.interactive.PublishInteractiveExercise;
import com.hydroyura.eta.generator.api.document.GenerateDictionaryPdf;
import com.hydroyura.eta.generator.api.document.GenerateExercisePdf;
import com.hydroyura.eta.generator.api.document.GenerateProgressPdf;
import com.hydroyura.eta.student.api.lesson.AddWordToLesson;
import com.hydroyura.eta.student.api.lesson.EndLesson;
import com.hydroyura.eta.student.api.lesson.FindActiveLesson;
import com.hydroyura.eta.student.api.lesson.StartLesson;
import com.hydroyura.eta.student.api.student.ChangeStudentLevel;
import com.hydroyura.eta.student.api.student.DeleteStudent;
import com.hydroyura.eta.student.api.student.FindStudentProgress;
import com.hydroyura.eta.student.api.student.StudentQuery;
import com.hydroyura.eta.support.api.support.AppendSupportMessage;
import com.hydroyura.eta.support.api.support.CloseSupportThread;
import com.hydroyura.eta.support.api.support.FindSupportMessages;
import com.hydroyura.eta.support.api.support.FindSupportThreads;
import com.hydroyura.eta.support.api.support.OpenSupportThread;
import com.hydroyura.eta.teacher.api.teacher.CompleteOnboarding;
import com.hydroyura.eta.teacher.api.teacher.CreateStudentWithDictionary;
import com.hydroyura.eta.teacher.api.teacher.FindTeacher;
import com.hydroyura.eta.teacher.api.teacher.RegisterTeacher;
import com.hydroyura.eta.teacher.api.teacher.TeacherDirectory;
import com.hydroyura.eta.teacher.api.teacher.TeacherId;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Собирает стейт-машину вручную (без Spring-контекста) точно так же, как production-wiring:
 * моки всех портов + те же support-бины и 11 конфигураторов, регистрируемые через тонкую
 * точку сборки {@link StateMachineConfig#stateMachine}.
 */
public class StateMachineTestHarness {

    public final FindTeacher findTeacher = mock(FindTeacher.class);

    public final StudentQuery studentQuery = mock(StudentQuery.class);

    public final FindActiveLesson findActiveLesson = mock(FindActiveLesson.class);

    public final EndLesson endLesson = mock(EndLesson.class);

    public final FindWords findWords = mock(FindWords.class);

    public final FindDueWords findDueWords = mock(FindDueWords.class, invocation -> new DueWords(List.of(), 0));

    public final StartLesson startLesson = mock(StartLesson.class);

    public final CreateStudentWithDictionary createStudentWithDictionary = mock(CreateStudentWithDictionary.class);

    public final RegisterTeacher registerTeacher = mock(RegisterTeacher.class);

    public final CompleteOnboarding completeOnboarding = mock(CompleteOnboarding.class);

    public final AddWordToDictionary addWordToDictionary = mock(AddWordToDictionary.class);

    public final AddWordToLesson addWordToLesson = mock(AddWordToLesson.class);

    public final ChangeStudentLevel changeStudentLevel = mock(ChangeStudentLevel.class);

    public final DeleteStudent deleteStudent = mock(DeleteStudent.class);

    public final GenerateExercise generateExercise = mock(GenerateExercise.class);

    public final FindExercise findExercise = mock(FindExercise.class);

    public final RateExercise rateExercise = mock(RateExercise.class);

    public final ExerciseFeedbackQuery exerciseFeedbackQuery = mock(ExerciseFeedbackQuery.class);

    public final PublishInteractiveExercise publishInteractiveExercise = mock(PublishInteractiveExercise.class);

    public final CheckWord checkWord = mock(CheckWord.class);

    public final WordTranslator wordTranslator = mock(WordTranslator.class);

    public final ResetWordLearning resetWordLearning = mock(ResetWordLearning.class);

    public final UpdateWordInDictionary updateWordInDictionary = mock(UpdateWordInDictionary.class);

    public final GenerateDictionaryPdf generateDictionaryPdf = mock(GenerateDictionaryPdf.class);

    public final GenerateExercisePdf generateExercisePdf = mock(GenerateExercisePdf.class);

    public final GenerateProgressPdf generateProgressPdf = mock(GenerateProgressPdf.class);

    public final FindStudentProgress findStudentProgress = mock(FindStudentProgress.class);

    public final Clock progressClock = Clock.fixed(Instant.parse("2026-12-21T15:00:00Z"), ZoneOffset.UTC);

    public final ProgressPeriods progressPeriods = new ProgressPeriods(progressClock, ZoneOffset.UTC);

    public final ExerciseTopics exerciseTopics = mock(ExerciseTopics.class);

    public final TopicAccess topicAccess = mock(TopicAccess.class);

    public final ValidateCustomTopic validateCustomTopic = mock(ValidateCustomTopic.class);

    public final TeacherDirectory teacherDirectory = mock(TeacherDirectory.class);

    public final OpenSupportThread openSupportThread = mock(OpenSupportThread.class);

    public final AppendSupportMessage appendSupportMessage = mock(AppendSupportMessage.class);

    public final CloseSupportThread closeSupportThread = mock(CloseSupportThread.class);

    public final FindSupportThreads findSupportThreads = mock(FindSupportThreads.class);

    public final FindSupportMessages findSupportMessages = mock(FindSupportMessages.class);

    public final BotNotifier botNotifier = mock(BotNotifier.class);

    public final ChatbotSearchProperties chatbotSearchProperties = new ChatbotSearchProperties();

    public final ChatbotPaginationProperties chatbotPaginationProperties = new ChatbotPaginationProperties();

    public final ChatbotExerciseGenerationProperties chatbotExerciseGenerationProperties =
            new ChatbotExerciseGenerationProperties();

    public final ChatbotReviewProperties chatbotReviewProperties = new ChatbotReviewProperties();

    public final ChatbotVideoProperties chatbotVideoProperties = new ChatbotVideoProperties();

    public StateMachine build(Map<ChatState, ActionResult> defaultResponses) {
        when(findTeacher.findByTelegramChatId(any())).thenReturn(Optional.of(TeacherId.generate()));
        var resolver = new ChatTeacherResolver(findTeacher);
        var activeLessonSupport = new ActiveLessonSupport(resolver, findActiveLesson, endLesson, studentQuery,
                findWords);
        var activeMenuSupport = new ActiveMenuSupport(findTeacher, teacherDirectory, activeLessonSupport);
        var studentOptionsSupport = new StudentOptionsSupport(activeLessonSupport, studentQuery, findDueWords,
                progressClock);
        var studentReviewSupport = new StudentReviewSupport(studentQuery, findDueWords,
                chatbotPaginationProperties, progressClock);
        var adminGuard = new AdminGuard(findTeacher, teacherDirectory);
        var lessonWordSupport = new LessonWordSupport(studentQuery, addWordToDictionary, findActiveLesson,
                addWordToLesson);
        var exerciseWordSelectionSupport = new ExerciseWordSelectionSupport(studentQuery, findWords,
                chatbotPaginationProperties);
        var studentDictionarySupport = new StudentDictionarySupport(studentQuery, findWords,
                chatbotPaginationProperties);
        var studentProgressSupport = new StudentProgressSupport(findStudentProgress, chatbotPaginationProperties,
                progressPeriods);
        // По умолчанию преподаватель видит все tier (без отметок 💎); отдельные тесты переопределяют.
        when(topicAccess.availableTiers(any())).thenReturn(Set.of(AccessTier.values()));
        when(topicAccess.customTopicTier()).thenReturn(AccessTier.PREMIUM);
        var topicFlowSupport = new TopicFlowSupport(studentQuery, findWords, exerciseTopics,
                chatbotPaginationProperties, exerciseWordSelectionSupport, topicAccess, resolver);

        var rateLimiter = mock(LlmRateLimiter.class);
        when(rateLimiter.tryAcquire(any(), any())).thenReturn(true);
        var llmRateLimitSupport = new LlmRateLimitSupport(resolver, rateLimiter);

        var registrars = List.of(
                new OnboardingFlowRegistrar(registerTeacher, completeOnboarding, activeMenuSupport),
                new MainMenuFlowRegistrar(resolver, studentQuery, activeMenuSupport, openSupportThread,
                        findSupportMessages, adminGuard, teacherDirectory, chatbotVideoProperties),
                new StudentsFlowRegistrar(resolver, studentQuery, createStudentWithDictionary, activeMenuSupport,
                        startLesson, studentDictionarySupport, findActiveLesson, activeLessonSupport, deleteStudent,
                        changeStudentLevel, chatbotSearchProperties, resetWordLearning, findWords,
                        generateDictionaryPdf, studentOptionsSupport, studentProgressSupport, findStudentProgress,
                        generateProgressPdf, progressPeriods),
                new LessonFlowRegistrar(checkWord, wordTranslator, llmRateLimitSupport, activeLessonSupport),
                new WordFlowRegistrar(wordTranslator, lessonWordSupport, llmRateLimitSupport, studentQuery,
                        updateWordInDictionary),
                new ExerciseFlowRegistrar(topicFlowSupport, validateCustomTopic, exerciseWordSelectionSupport,
                        generateExercise, findExercise, publishInteractiveExercise, generateExercisePdf,
                        chatbotExerciseGenerationProperties, llmRateLimitSupport, studentOptionsSupport,
                        topicAccess, resolver, rateExercise),
                new AccountFlowRegistrar(resolver, openSupportThread, findSupportMessages, activeMenuSupport,
                        teacherDirectory, studentQuery, chatbotVideoProperties),
                new SupportFlowRegistrar(appendSupportMessage, findSupportMessages, activeMenuSupport),
                new AdminFlowRegistrar(teacherDirectory, adminGuard, findSupportThreads, studentQuery,
                        findSupportMessages, activeMenuSupport, appendSupportMessage, closeSupportThread, botNotifier,
                        exerciseFeedbackQuery),
                new CancelFlowRegistrar(studentQuery, activeMenuSupport, studentOptionsSupport),
                new ReviewFlowRegistrar(studentReviewSupport, resolver, llmRateLimitSupport, generateExercise,
                        chatbotExerciseGenerationProperties, chatbotReviewProperties, studentOptionsSupport),
                new StartFlowRegistrar(activeMenuSupport));

        return new StateMachineConfig().stateMachine(defaultResponses, new ContextualCommandResponder(),
                new ContextualButtonResponder(), registrars);
    }
}
