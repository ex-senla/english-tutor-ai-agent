package com.hydroyura.eta.exercise.api.interactive;

import com.hydroyura.eta.shared.api.DomainException;

/**
 * Доменное исключение: публикация по токену ссылки не найдена. Единая страница «ссылка
 * недействительна» не раскрывает причину (неизвестный токен или истёкший TTL).
 */
public class InteractiveExerciseNotFoundException extends DomainException {

    public InteractiveExerciseNotFoundException() {
        super("Interactive exercise not found");
    }
}
