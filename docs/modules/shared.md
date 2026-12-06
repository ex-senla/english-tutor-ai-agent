# Shared

Общий модуль с кроссплатформенными контрактами. Доступен всем остальным модулям.

## Составляющие

### NamedInterface: `shared`

### NamedInterface: `llm`

Пакет `shared.infrastructure.metrics` (объявлен как `@NamedInterface("llm")`) — единая точка
учёта токенов/стоимости LLM-вызовов, доступная модулям exercise и dictionary:
- `LlmCostProperties` (`eta.llm.cost`) — цены в рублях за 1M токенов: `default.input/output` +
  `models.<model>.input/output`, дефолт 0;
- `LlmUsageRecorder.record(LlmOperation, LlmUsage)` — пишет счётчики `eta.llm.tokens`
  (`operation` × `direction`) и `eta.llm.cost` (`operation` × `model`), при отсутствии usage —
  WARN + нулевые приращения, исключений не бросает;
- `SharedLlmMetricsConfig` — сборка бина recorder'а с fallback-моделью
  `${spring.ai.openai.chat.model:unknown}`.

Фреймворк-независимая лексика в `shared.api`: `LlmMetrics` (имена метрик и теги),
`LlmOperation`, `LlmUsage` (record input/output токенов и модели).

### NamedInterface: `ai`

Пакет `shared.infrastructure.ai` (объявлен как `@NamedInterface("ai")`) — единый дом
`ChatClient`-бина приложения, доступный модулям exercise и dictionary:
- `AiConfig` (`@Configuration`) — объявляет единственный `ChatClient`-бин с неизменным
  контрактом: `defaultSystem` = «You are a professional English tutor AI. Respond only with
  valid JSON objects, no other text.» и ровно один `SimpleLoggerAdvisor` в `defaultAdvisors`.

Потребители (`SpringAiExerciseGenerator`, `SpringAiTopicValidator` в exercise;
`SpringAiWordTranslator` в dictionary) инжектят Spring AI `ChatClient` напрямую и не
импортируют `AiConfig`.

### Specification\<T\> (Interface)
- Паттерн Specification для валидации и фильтрации.
- Методы: `isSatisfiedBy(T)`, `and()`, `or()`, `not()`.
- Используется в `dictionary` для `WordInfoSpecifications` (валидация слов).

### DomainException (Abstract Class)
- Базовый класс для всех доменных исключений.
- `DomainException(String message)`, `DomainException(String message, Throwable cause)`.
- Все модульные исключения наследуются от него.

## Зависимости
```java
@ApplicationModule(allowedDependencies = {})
```

Не зависит ни от одного другого модуля.
