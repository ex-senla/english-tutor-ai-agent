package com.hydroyura.eta.exercise.application.usecase;

import com.hydroyura.eta.dictionary.api.dictionary.DictionaryId;
import com.hydroyura.eta.exercise.api.exercise.ExerciseId;
import com.hydroyura.eta.exercise.api.interactive.InteractiveExerciseAlreadyPublishedException;
import com.hydroyura.eta.exercise.api.interactive.PublishInteractiveExerciseCommand;
import com.hydroyura.eta.exercise.application.config.properties.InteractiveExerciseProperties;
import com.hydroyura.eta.exercise.domain.interactive.InteractiveExercise;
import com.hydroyura.eta.exercise.domain.interactive.InteractiveExerciseId;
import com.hydroyura.eta.exercise.domain.interactive.InteractiveExerciseRepository;
import com.hydroyura.eta.exercise.domain.interactive.TokenGenerator;
import com.hydroyura.eta.exercise.domain.interactive.TokenHasher;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PublishInteractiveExerciseUseCaseTest {

    private static final Instant NOW = Instant.parse("2026-12-06T10:00:00Z");

    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

    @Test
    void shouldPublishWithStrongTokenAndHashedStorage() {
        var repository = new StubRepository();
        var properties = properties();
        var useCase = new PublishInteractiveExerciseUseCase(repository,
                new TokenGenerator(new SecureRandom()), new TokenHasher(), properties, CLOCK);

        var command = new PublishInteractiveExerciseCommand(ExerciseId.generate(), DictionaryId.generate(),
                1L, "Anna");
        var published = useCase.execute(command);

        var token = published.url().substring(published.url().lastIndexOf('/') + 1);
        assertThat(token).hasSize(43);
        assertThat(published.url()).startsWith("http://localhost:8080/exercises/");

        var stored = repository.single();
        assertThat(stored.getTokenHash()).isNotEqualTo(token);
        assertThat(stored.getTokenHash()).hasSize(64);
        assertThat(stored.getExpiresAt()).isEqualTo(NOW.plus(Duration.ofDays(7)));
        assertThat(stored.getTeacherChatId()).isEqualTo(1L);
        assertThat(stored.getStudentName()).isEqualTo("Anna");
    }

    @Test
    void shouldNotCreateSecondActivePublicationForSameExercise() {
        var repository = new StubRepository();
        var useCase = new PublishInteractiveExerciseUseCase(repository,
                new TokenGenerator(new SecureRandom()), new TokenHasher(), properties(), CLOCK);

        var exerciseId = ExerciseId.generate();
        var command = new PublishInteractiveExerciseCommand(exerciseId, DictionaryId.generate(), 1L, "Anna");

        useCase.execute(command);

        assertThatThrownBy(() -> useCase.execute(command))
                .isInstanceOf(InteractiveExerciseAlreadyPublishedException.class);
        assertThat(repository.size()).isEqualTo(1);
    }

    private InteractiveExerciseProperties properties() {
        var properties = new InteractiveExerciseProperties();
        properties.setAttempts(2);
        properties.setPassThresholdPercent(60);
        properties.setTimeLimit(Duration.ofMinutes(30));
        properties.setTtl(Duration.ofDays(7));
        properties.setBaseUrl("http://localhost:8080");
        return properties;
    }

    static class StubRepository implements InteractiveExerciseRepository {

        private final Map<InteractiveExerciseId, InteractiveExercise> store = new HashMap<>();

        @Override
        public InteractiveExercise save(InteractiveExercise exercise) {
            store.put(exercise.getId(), exercise);
            return exercise;
        }

        @Override
        public Optional<InteractiveExercise> findById(InteractiveExerciseId id) {
            return Optional.ofNullable(store.get(id));
        }

        @Override
        public Optional<InteractiveExercise> findByTokenHash(String tokenHash) {
            return store.values().stream().filter(e -> e.getTokenHash().equals(tokenHash)).findFirst();
        }

        @Override
        public Optional<InteractiveExercise> findActiveByExerciseId(ExerciseId exerciseId, Instant now) {
            return store.values().stream()
                    .filter(e -> e.getExerciseId().equals(exerciseId) && !e.isTtlExpired(now))
                    .findFirst();
        }

        InteractiveExercise single() {
            return store.values().iterator().next();
        }

        int size() {
            return store.size();
        }
    }
}
