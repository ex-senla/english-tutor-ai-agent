package com.hydroyura.eta.student.application.config;

import com.hydroyura.eta.dictionary.api.dictionary.FindWordProgress;
import com.hydroyura.eta.dictionary.api.dictionary.FindWords;
import com.hydroyura.eta.student.api.lesson.AddWordToLesson;
import com.hydroyura.eta.student.api.lesson.FindActiveLesson;
import com.hydroyura.eta.student.api.student.ChangeStudentLevel;
import com.hydroyura.eta.student.api.student.CreateStudent;
import com.hydroyura.eta.student.api.student.DeleteStudent;
import com.hydroyura.eta.student.api.lesson.EndLesson;
import com.hydroyura.eta.student.api.lesson.StartLesson;
import com.hydroyura.eta.student.api.student.FindStudentProgress;
import com.hydroyura.eta.student.api.student.StudentQuery;
import com.hydroyura.eta.student.application.usecase.AddWordToLessonAttempt;
import com.hydroyura.eta.student.application.usecase.AddWordToLessonUseCase;
import com.hydroyura.eta.student.application.usecase.ChangeStudentLevelAttempt;
import com.hydroyura.eta.student.application.usecase.ChangeStudentLevelUseCase;
import com.hydroyura.eta.student.application.usecase.CreateStudentUseCase;
import com.hydroyura.eta.student.application.usecase.DeleteStudentAttempt;
import com.hydroyura.eta.student.application.usecase.DeleteStudentUseCase;
import com.hydroyura.eta.student.application.usecase.EndLessonAttempt;
import com.hydroyura.eta.student.application.usecase.EndLessonUseCase;
import com.hydroyura.eta.student.application.usecase.FindActiveLessonService;
import com.hydroyura.eta.student.application.usecase.StartLessonUseCase;
import com.hydroyura.eta.student.application.usecase.StudentProgressQueryService;
import com.hydroyura.eta.student.application.usecase.StudentQueryService;
import com.hydroyura.eta.student.domain.student.LessonRepository;
import com.hydroyura.eta.student.domain.student.StudentRepository;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class StudentModuleConfig {

    @Bean
    CreateStudent createStudent(StudentRepository repository) {
        return new CreateStudentUseCase(repository);
    }

    @Bean
    ChangeStudentLevelAttempt changeStudentLevelAttempt(StudentRepository repository) {
        return new ChangeStudentLevelAttempt(repository);
    }

    @Bean
    ChangeStudentLevel changeStudentLevel(ChangeStudentLevelAttempt attempt) {
        return new ChangeStudentLevelUseCase(attempt);
    }

    @Bean
    DeleteStudentAttempt deleteStudentAttempt(StudentRepository repository, LessonRepository lessonRepository) {
        return new DeleteStudentAttempt(repository, lessonRepository);
    }

    @Bean
    DeleteStudent deleteStudent(DeleteStudentAttempt attempt) {
        return new DeleteStudentUseCase(attempt);
    }

    @Bean
    StartLesson startLesson(LessonRepository lessonRepository, StudentRepository studentRepository) {
        return new StartLessonUseCase(studentRepository, lessonRepository);
    }

    @Bean
    AddWordToLessonAttempt addWordToLessonAttempt(LessonRepository repository) {
        return new AddWordToLessonAttempt(repository);
    }

    @Bean
    AddWordToLesson addWordToLesson(AddWordToLessonAttempt attempt) {
        return new AddWordToLessonUseCase(attempt);
    }

    @Bean
    EndLessonAttempt endLessonAttempt(LessonRepository repository) {
        return new EndLessonAttempt(repository);
    }

    @Bean
    EndLesson endLesson(EndLessonAttempt attempt) {
        return new EndLessonUseCase(attempt);
    }

    @Bean
    StudentQuery studentQuery(StudentRepository studentRepository,
            FindWords findWords,
            FindActiveLesson findActiveLesson) {
        return new StudentQueryService(studentRepository, findWords, findActiveLesson);
    }

    @Bean
    FindActiveLesson findActiveLesson(LessonRepository lessonRepository) {
        return new FindActiveLessonService(lessonRepository);
    }

    @Bean
    FindStudentProgress findStudentProgress(StudentRepository studentRepository,
            LessonRepository lessonRepository, FindWordProgress findWordProgress, FindWords findWords) {
        return new StudentProgressQueryService(studentRepository, lessonRepository, findWordProgress, findWords);
    }
}
