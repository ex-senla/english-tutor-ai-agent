package com.hydroyura.eta.chatbot.infrastructure.bot.e2e.cucumber;

import com.hydroyura.eta.BotEnabledIntegrationTestBase;
import io.cucumber.spring.CucumberContextConfiguration;

/**
 * Контекст Cucumber-прогона: наследует конфигурацию bot-e2e из
 * {@link BotEnabledIntegrationTestBase} (реальный {@code EnglishTutorBot}, {@code @Primary}-мок
 * {@code ResponseSender}, моки исходящих портов) и делит Spring-контекст с JUnit E2E-классами
 * в одном surefire-JVM. Datasource поставляется общим инициализатором из singleton-холдера
 * Testcontainers-PostgreSQL.
 */
@CucumberContextConfiguration
public class BotE2eCucumberConfig extends BotEnabledIntegrationTestBase {
}
