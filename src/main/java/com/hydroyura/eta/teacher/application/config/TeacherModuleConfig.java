package com.hydroyura.eta.teacher.application.config;

import com.hydroyura.eta.dictionary.api.dictionary.AddWordToDictionary;
import com.hydroyura.eta.dictionary.api.dictionary.CreateDictionary;
import com.hydroyura.eta.student.api.student.CreateStudent;
import com.hydroyura.eta.student.api.student.StudentQuery;
import com.hydroyura.eta.teacher.api.teacher.CompleteOnboarding;
import com.hydroyura.eta.teacher.api.teacher.CreateStudentWithDictionary;
import com.hydroyura.eta.teacher.api.teacher.FindSubscriptionPlan;
import com.hydroyura.eta.teacher.api.teacher.FindTeacher;
import com.hydroyura.eta.teacher.api.teacher.RegisterTeacher;
import com.hydroyura.eta.teacher.api.teacher.TeacherDirectory;
import com.hydroyura.eta.teacher.application.config.properties.DemoStudentsSpringProperties;
import com.hydroyura.eta.teacher.application.demo.DemoStudentsConfig;
import com.hydroyura.eta.teacher.application.demo.DemoStudentsSeeder;
import com.hydroyura.eta.teacher.application.event.TeacherRegisteredEventListener;
import com.hydroyura.eta.teacher.application.usecase.CompleteOnboardingAttempt;
import com.hydroyura.eta.teacher.application.usecase.CompleteOnboardingUseCase;
import com.hydroyura.eta.teacher.application.usecase.CreateStudentWithDictionaryAttempt;
import com.hydroyura.eta.teacher.application.usecase.CreateStudentWithDictionaryUseCase;
import com.hydroyura.eta.teacher.application.usecase.FindSubscriptionPlanService;
import com.hydroyura.eta.teacher.application.usecase.FindTeacherService;
import com.hydroyura.eta.teacher.application.usecase.RegisterTeacherUseCase;
import com.hydroyura.eta.teacher.application.usecase.TeacherDirectoryService;
import com.hydroyura.eta.teacher.domain.teacher.TeacherRepository;
import java.util.Random;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties(DemoStudentsSpringProperties.class)
public class TeacherModuleConfig {

    @Bean
    RegisterTeacher registerTeacher(TeacherRepository repository, ApplicationEventPublisher eventPublisher) {
        return new RegisterTeacherUseCase(repository, eventPublisher);
    }

    @Bean
    TeacherRegisteredEventListener teacherRegisteredEventListener(DemoStudentsSeeder demoStudentsSeeder) {
        return new TeacherRegisteredEventListener(demoStudentsSeeder);
    }

    @Bean
    FindTeacher findTeacher(TeacherRepository repository) {
        return new FindTeacherService(repository);
    }

    @Bean
    FindSubscriptionPlan findSubscriptionPlan(TeacherRepository repository) {
        return new FindSubscriptionPlanService(repository);
    }

    @Bean
    CompleteOnboardingAttempt completeOnboardingAttempt(TeacherRepository repository) {
        return new CompleteOnboardingAttempt(repository);
    }

    @Bean
    CompleteOnboarding completeOnboarding(CompleteOnboardingAttempt attempt) {
        return new CompleteOnboardingUseCase(attempt);
    }

    @Bean
    TeacherDirectory teacherDirectory(TeacherRepository repository) {
        return new TeacherDirectoryService(repository);
    }

    @Bean
    DemoStudentsSeeder demoStudentsSeeder(
            DemoStudentsConfig config,
            CreateStudentWithDictionary createStudentWithDictionary,
            StudentQuery studentQuery,
            AddWordToDictionary addWordToDictionary,
            TeacherRepository teacherRepository) {
        return new DemoStudentsSeeder(config, createStudentWithDictionary, studentQuery, addWordToDictionary,
                teacherRepository, new Random(42L));
    }

    @Bean
    CreateStudentWithDictionaryAttempt createStudentWithDictionaryAttempt(
            TeacherRepository teacherRepository,
            StudentQuery studentQuery,
            CreateDictionary createDictionary,
            CreateStudent createStudent) {
        return new CreateStudentWithDictionaryAttempt(teacherRepository, studentQuery, createDictionary, createStudent);
    }

    @Bean
    CreateStudentWithDictionary createStudentWithDictionary(
            CreateStudentWithDictionaryAttempt attempt) {
        return new CreateStudentWithDictionaryUseCase(attempt);
    }
}
