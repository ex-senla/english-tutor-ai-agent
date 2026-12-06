package com.hydroyura.eta.teacher.application.event;

import com.hydroyura.eta.teacher.application.demo.DemoStudentsSeeder;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Запускает dev-only демо-наполнение после фиксации транзакции регистрации преподавателя.
 *
 * <p>Слушатель выполняется в фазе {@code AFTER_COMMIT}, когда синхронизация родительской
 * транзакции ещё активна, поэтому сидирование запускается в отдельной транзакции
 * ({@code REQUIRES_NEW}), чтобы вложенные {@code @Transactional(REQUIRED)} операции портов
 * не присоединялись к уже зафиксированной транзакции регистрации.</p>
 *
 * <p>Сбой сидирования не откатывает регистрацию: исключение перехватывается и логируется WARN,
 * чтобы из {@code RegisterTeacher.execute} ничего не выбрасывалось после успешного коммита.</p>
 */
@RequiredArgsConstructor
@Slf4j
public class TeacherRegisteredEventListener {

    private final DemoStudentsSeeder demoStudentsSeeder;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void onTeacherRegistered(TeacherRegisteredEvent event) {
        try {
            demoStudentsSeeder.seed(event.teacherId());
        } catch (RuntimeException e) {
            log.warn("Demo students seeding failed for teacher {}: {}",
                    event.teacherId().value(), e.getMessage(), e);
        }
    }
}
