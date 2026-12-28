# Документация ETA — структура и указатель

> Единый указатель документации проекта. Каждая тема описана **ровно в одном месте** —
> дублирования фактов между файлами нет; вместо копирования ссылайся на нужный документ.
> Если темы нет в этом указателе — она не описана в документации (заведи документ по
> правилам ниже).

## Слои документации

### 1. Входные точки (корень репозитория)
- [`../README.md`](../README.md) — что за проект, стек, быстрый старт.
- [`../AGENTS.md`](../AGENTS.md) — правила работы агента: архитектура, модульные границы,
  конвенции кода, build/test, CI/CD, GitHub automation.

### 2. Планирование и статус
- [`roadmap.md`](roadmap.md) — цели и направление развития (зачем проект, куда идём).
- [`mvp-scope.md`](mvp-scope.md) — граница релиза v1.0.0: что входит / что post-MVP,
  критерии готовности. **Единственный** источник границы конкретного релиза.
- [`TODO.md`](TODO.md) — рабочий статус фич/инфраструктуры/техдолга (что сделано/в работе).

### 3. Процессы
- [`release-policy.md`](release-policy.md) — как выпускаем: ветки, версии, деплой, rollback.
- [`manual-test-cases.md`](manual-test-cases.md) — ручной чек-лист прогона по тестовому боту и критерии готовности к опытной эксплуатации.

### 4. Дизайн модулей (`docs/modules/`)
По одному файлу на модуль — каноническое описание архитектуры модуля (слои, ключевые
классы, инварианты):
- [`shared.md`](modules/shared.md)
- [`dictionary.md`](modules/dictionary.md)
- [`student.md`](modules/student.md)
- [`teacher.md`](modules/teacher.md)
- [`exercise.md`](modules/exercise.md)
- [`generator.md`](modules/generator.md)
- [`support.md`](modules/support.md)
- [`chatbot.md`](modules/chatbot.md)
- [`audit.md`](modules/audit.md)

### 5. Рабочие сценарии AgentCraft
- [Установка и порядок работы в ETA](agentcraft-installation.md) — зафиксированная версия,
  настройки моделей и проверка перед началом задачи.
- [Сценарии](agentcraft/workflows/README.md) — фича, багфикс, документация и исследование рынка.
- [Машинные проверки и формат замечаний](agentcraft/quality-gates/README.md).
- [Опциональная интеграция OpenSpec](agentcraft/integrations/openspec/README.md).
- [Варианты E2E-тестирования Telegram-бота](agentcraft/e2e-testing-options.md) — исследование ETA.

### 6. Глубокие референсы (`docs/`)
Тематические глубокие разборы, на которые ссылаются модульные доки (не дублируют их,
а детализируют отдельную сквозную тему):
- [`chat-bot-state-machine.md`](chat-bot-state-machine.md) — состояния, флоу, переходы стейт-машины.
- [`exercise-generation-flow.md`](exercise-generation-flow.md) — flow генерации упражнений.
- [`grammar-topics-catalog.md`](grammar-topics-catalog.md) — каталог грамматических тем (таксономия,
  иерархия, формат спецификации, инструкция «как добавить тему»).
- [`exercise-types.md`](exercise-types.md) — контракты Gap Fill / Multiple Choice и инструкция
  «как добавить тип упражнения».
- [`exercise-prompt-architecture.md`](exercise-prompt-architecture.md) — трёхслойные промпты (Core +
  Type + Topic) и контекст ученика.
- [`exercise-validation.md`](exercise-validation.md) — 10 проверок валидатора, retry и таймауты.
- [`exercise-access-model.md`](exercise-access-model.md) — модель FREE/PREMIUM и проверка доступа.
- [`exercise-content-revision.md`](exercise-content-revision.md) — цикл ревизии контента генерации
  (триггеры, объекты, обязательные проверки, журнал ревизий).
- [`grammar-taxonomy-research.md`](grammar-taxonomy-research.md) — исследование таксономии (источники).
- [`topic-examples-mcp-evaluation.md`](topic-examples-mcp-evaluation.md) — оценка MCP-сервера
  примеров vs курируемые промпты (решение #57, follow-up #91).

## Правила

- **Одна тема — один файл.** Не дублируй факты между документами — ссылайся.
- Документация и комментарии — на русском; идентификаторы и код — на английском
  (конвенция из `AGENTS.md`).
- Изменил дизайн модуля → обнови `docs/modules/<модуль>.md`.
- Изменил границу релиза → обнови `mvp-scope.md`.
- Добавил новый сквозной документ → добавь его в этот указатель.
- Канон списка модулей, таблицы зависимостей и named interfaces — `AGENTS.md`; здесь эти
  факты не дублируются.
