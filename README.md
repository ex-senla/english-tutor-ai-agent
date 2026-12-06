# ETA — English Tutor AI Agent

Telegram-бот преподавателя английского. Помогает вести уроки: собирает незнакомые слова
ученика в словарь, связывает их с уроками и генерирует упражнения
(fill-in-the-blank / multiple choice) с PDF-экспортом для ученика и учителя.

## Стек

Java 26 · Spring Boot 4.1.0 · Spring Modulith (модульный монолит + DDD) · PostgreSQL + Flyway ·
Spring AI · TelegramBots · OpenHTMLtoPDF.

## Быстрый старт

```bash
./mvnw test                 # все тесты (нужен Docker/Testcontainers)
./mvnw verify               # тесты + Modulith + Spotless
./mvnw spring-boot:run      # запуск (нужны env: TELEGRAM_BOT_TOKEN, AI_API_KEY, AI_BASE_URL, AI_CHAT_MODEL)
```

## Документация

Структура и указатель документации — [`docs/README.md`](docs/README.md).
Правила работы агента — [`AGENTS.md`](AGENTS.md).

## Задачи

Актуальные открытые задачи (single source of truth):
https://github.com/ex-senla/english-tutor-ai-agent/issues
