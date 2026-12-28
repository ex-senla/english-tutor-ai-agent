# Eta English tutor agent

> Актуальные открытые задачи: https://github.com/ex-senla/english-tutor-ai-agent/issues
> Порядок работы над задачами: [сценарии AgentCraft](agentcraft/workflows/README.md).

## Version 1.0.0

This is application (AI agent) for helping English tutor in work. UI is implemented via telegram bot.
In version 1.0.0 we must have follow functionality:
1. Teacher can start session (lesson) in tg bot and send to bot unknown words during lesson. Bot saves these words and
make reference with student.
2. After lesson (and in any other moment) teacher can get and send dictionary with words to student.
3. Teacher can generate via an agent exercise according specified topic with using words from dictionary.

## Ссылки

Каноническое описание стека, архитектуры и границ модулей — в `AGENTS.md`; отдельные аспекты
разнесены по документам и здесь не дублируются:

- [`AGENTS.md`](../AGENTS.md) — стек, архитектура, модульные границы, named interfaces, конвенции.
- [`docs/modules/`](modules/) — дизайн-доки модулей (bounded contexts).
- [`docs/TODO.md`](TODO.md) — рабочий статус фич и инфраструктуры.
- [`docs/mvp-scope.md`](mvp-scope.md) — граница релиза v1.0.0.
- [`docs/chat-bot-state-machine.md`](chat-bot-state-machine.md) — стейт-машина и команды чат-бота.
- [`docs/grammar-topics-catalog.md`](grammar-topics-catalog.md) — каталог грамматических тем (таксономия,
  FREE/PREMIUM); [`docs/exercise-types.md`](exercise-types.md) / [`docs/exercise-prompt-architecture.md`](exercise-prompt-architecture.md)
  / [`docs/exercise-validation.md`](exercise-validation.md) / [`docs/exercise-access-model.md`](exercise-access-model.md) —
  типы, промпты, валидация и доступ генерации упражнений.
