package com.hydroyura.eta;

import com.hydroyura.eta.dictionary.api.dictionary.AddWordToDictionary;
import com.hydroyura.eta.dictionary.api.dictionary.FindWords;
import com.hydroyura.eta.dictionary.api.dictionary.IncrementWordRepetitions;
import com.hydroyura.eta.exercise.application.port.ExerciseGenerator;
import org.junit.jupiter.api.BeforeEach;
import org.mockito.Mockito;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * Промежуточная база seeded-mocks: демо-сидинг включён аннотацией и замоканы порты инъекции
 * сбоев для тестов атомарности генерации и отката сидинга.
 *
 * <p>Свойства задаются через {@code @TestPropertySource} (без переобъявления
 * {@code @SpringBootTest}), чтобы сохранить токен бота/LLM-эндпоинт/статистику Hibernate из
 * main-базы.</p>
 */
@TestPropertySource(properties = {
        "eta.demo-students.enabled=true",
        "eta.demo-students.student-count=3",
        "eta.demo-students.min-words-per-student=1",
        "eta.demo-students.max-words-per-student=1"
})
public abstract class SeededMocksIntegrationTestBase extends PostgresIntegrationTestBase {

    @MockitoBean
    protected FindWords findWords;

    @MockitoBean
    protected ExerciseGenerator exerciseGenerator;

    @MockitoBean
    protected IncrementWordRepetitions incrementWordRepetitions;

    @MockitoBean
    protected AddWordToDictionary addWordToDictionary;

    @BeforeEach
    void resetMocks() {
        Mockito.reset(findWords, exerciseGenerator, incrementWordRepetitions, addWordToDictionary);
    }
}
