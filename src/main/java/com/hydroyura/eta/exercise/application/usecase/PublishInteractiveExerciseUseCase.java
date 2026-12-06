package com.hydroyura.eta.exercise.application.usecase;

import com.hydroyura.eta.exercise.api.interactive.InteractiveExerciseAlreadyPublishedException;
import com.hydroyura.eta.exercise.api.interactive.PublishInteractiveExercise;
import com.hydroyura.eta.exercise.api.interactive.PublishInteractiveExerciseCommand;
import com.hydroyura.eta.exercise.api.interactive.PublishedInteractiveExercise;
import com.hydroyura.eta.exercise.application.config.properties.InteractiveExerciseProperties;
import com.hydroyura.eta.exercise.domain.interactive.InteractiveExercise;
import com.hydroyura.eta.exercise.domain.interactive.InteractiveExerciseId;
import com.hydroyura.eta.exercise.domain.interactive.InteractiveExerciseRepository;
import com.hydroyura.eta.exercise.domain.interactive.TokenGenerator;
import com.hydroyura.eta.exercise.domain.interactive.TokenHasher;
import java.time.Clock;
import java.util.Objects;

/**
 * Публикует одобренное упражнение: создаёт не-угадываемый токен ссылки, хранит в БД только
 * SHA-256 хэш токена и строит URL {@code {base-url}/exercises/{token}}.
 *
 * <p>Guard идемпотентности: активная (неистёкшая по TTL) публикация того же {@code exerciseId}
 * не дублируется — повторная публикация отклоняется исключением
 * {@link InteractiveExerciseAlreadyPublishedException}.</p>
 */
public class PublishInteractiveExerciseUseCase implements PublishInteractiveExercise {

    private final InteractiveExerciseRepository repository;

    private final TokenGenerator tokenGenerator;

    private final TokenHasher tokenHasher;

    private final InteractiveExerciseProperties properties;

    private final Clock clock;

    public PublishInteractiveExerciseUseCase(InteractiveExerciseRepository repository,
            TokenGenerator tokenGenerator, TokenHasher tokenHasher,
            InteractiveExerciseProperties properties, Clock clock) {
        this.repository = Objects.requireNonNull(repository, "repository must not be null");
        this.tokenGenerator = Objects.requireNonNull(tokenGenerator, "tokenGenerator must not be null");
        this.tokenHasher = Objects.requireNonNull(tokenHasher, "tokenHasher must not be null");
        this.properties = Objects.requireNonNull(properties, "properties must not be null");
        this.clock = Objects.requireNonNull(clock, "clock must not be null");
    }

    @Override
    public PublishedInteractiveExercise execute(PublishInteractiveExerciseCommand command) {
        Objects.requireNonNull(command, "command must not be null");

        var now = clock.instant();
        var existing = repository.findActiveByExerciseId(command.exerciseId(), now);
        if (existing.isPresent()) {
            throw new InteractiveExerciseAlreadyPublishedException(command.exerciseId());
        }

        var token = tokenGenerator.generate();
        var tokenHash = tokenHasher.hash(token);
        var exercise = InteractiveExercise.publish(InteractiveExerciseId.generate(), command.exerciseId(),
                command.dictionaryId(), command.teacherChatId(), command.studentName(), tokenHash,
                now, now.plus(properties.getTtl()));
        repository.save(exercise);

        return new PublishedInteractiveExercise(buildUrl(token));
    }

    private String buildUrl(String token) {
        return properties.getBaseUrl().replaceAll("/+$", "") + "/exercises/" + token;
    }
}
