package com.hydroyura.eta.testsupport;

import java.util.Objects;
import org.springframework.context.ApplicationContext;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Кросс-движковый witness идентичности Spring-контекста между JUnit E2E и Cucumber-прогоном.
 *
 * <p>Оба движка пишут в один static-холдер в одном surefire-JVM: первая запись запоминает
 * {@code ApplicationContext}, повторная детерминированно ассертит {@code isSameAs}. Отдельный
 * Cucumber-контекст (нарушение канонических 3 конфигураций) валит проверку на полном прогоне;
 * изолированный запуск одного движка видит единственную запись и остаётся зелёным.</p>
 */
public final class E2eContextWitness {

    private static ApplicationContext recordedContext;

    private E2eContextWitness() {
    }

    public static synchronized void record(ApplicationContext applicationContext) {
        Objects.requireNonNull(applicationContext, "applicationContext must not be null");

        if (recordedContext == null) {
            recordedContext = applicationContext;
        } else {
            assertThat(applicationContext).isSameAs(recordedContext);
        }
    }
}
