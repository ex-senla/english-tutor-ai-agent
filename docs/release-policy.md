# Релизная политика

> Назначение: зафиксировать, как код попадает в `master`, как идентифицируются прод- и
> тест-релизы, как выполняется переход test→prod и откат прода. Прод-пайплайн в рамках
> этой политики **не автоматизируется** (см. «Переход test→prod»).

## 1. Ветвление (trunk-based)

- Единственная долгоживущая ветка — `master`.
- Вся работа ведётся в короткоживущих фича-ветках вида `feat/<issue>-<slug>`
  (например, `feat/47-example`).
- Прямые push в `master` **запрещены** (branch protection). Любое изменение попадает в
  `master` только через pull request.
- После мержа фича-ветка удаляется.

## 2. Мерж (PR + squash)

- PR в `master` обязан ссылаться на issue.
- Мерж выполняется **только squash-мержем** — один коммит на PR, история `master` линейная.
- Перед мержем обязателен проходящий CI-гейт: job `build` из
  `.github/workflows/test-deploy.yml` (`./mvnw -B verify`). Упавший `build` блокирует мерж.
- Force push и прямые коммиты в `master` запрещены branch protection.

## 3. Версионирование

- **Прод-релиз** = аннотированный git-тег `v<major>.<minor>.<patch>` (semver) на коммите
  в `master`, созданный **вручную**.
- **Тестовое окружение** = rolling: на каждый push в `master` собирается Docker-образ с
  тегом, равным SHA коммита, и деплоится в тест.
- Версия в `pom.xml` **всегда** остаётся `0.0.1-SNAPSHOT` и не связана с релизами.
- Образы immutable: тег никогда не перезаписывается.

## 4. Переход test→prod (ручной)

- Тестовое окружение проверяется вручную (тестовый бот отвечает, данные корректны).
- **Pre-deploy data-гейт (issue #73, миграция V6):** перед деплоем проверить отсутствие
  дублей активных уроков —
  `SELECT student_id, count(*) FROM lesson WHERE status='ACTIVE' GROUP BY student_id HAVING count(*) > 1;`.
  При наличии дублей деплой останавливается (миграция `CREATE UNIQUE INDEX ... WHERE status='ACTIVE'`
  упадёт), дубли чистятся вручную (например, лишнему ACTIVE-уроку проставляется ENDED) до деплоя.
- После ручной проверки владелец создаёт аннотированный тег `vX.Y.Z` на текущем коммите
  `master`.
- Прод-деплой выполняется **вручную** (по тегу), вне пайплайна #46. Автоматического
  продвижения в прод не существует.

## 5. Откат прода

- Откат = повторный деплой предыдущего immutable-тега `vX.Y.Z` (например, вернуть
  `v1.0.2` вместо дефектного `v1.1.0`).
- Отдельных rollback-артефактов не создаётся: теги не перезаписываются, поэтому
  повторный деплой возвращает прода в известное состояние.
- **Откат через #149 (V11, удаление имперсонации):** Flyway не перезапускает уже применённую
  миграцию `V11__remove_impersonation_context.sql`. При откате на образ до #149 и последующем
  повторном деплое вперёд вручную выполнить идемпотентный SQL из
  `src/main/resources/db/migration/V11__remove_impersonation_context.sql` (повторный запуск
  безопасен: скрипт обновляет только чаты с legacy-ключом смены учителя или ACTIVE-чаты с
  оставшимися teacher-bound ключами).
- **Откат через #136 (V12, порядок переводов):** Flyway не перезапускает уже применённую
  миграцию `V12__word_translation_position.sql`. При откате на образ до #136 старый маппер не
  пишет колонку `position INT NOT NULL`, поэтому вставка перевода упадёт на ограничении
  `NOT NULL`. Перед откатом вручную выполнить
  `ALTER TABLE word_info_translation ALTER COLUMN position DROP NOT NULL;` (или вернуть прежнюю
  схему без колонки `position`), иначе добавление/обновление переводов слов будет недоступно.
- **Откат через #138 (V13, порядок слов урока):** Flyway не перезапускает уже применённую
  миграцию `V13__lesson_word_position.sql`. При откате на образ до #138 старый маппер
  (`@ElementCollection Set<UUID>`) не пишет колонку `position INT NOT NULL`, поэтому вставка слова
  в урок упадёт на ограничении `NOT NULL`. Перед откатом вручную выполнить
  `ALTER TABLE lesson_word_info ALTER COLUMN position DROP NOT NULL;` (или вернуть прежнюю схему
  без колонки `position`), иначе добавление слов в урок будет недоступно.

## 6. Где живут секреты

Секреты хранятся **вне репозитория** и разделены по назначению:

| Место | Что хранит | Кто использует |
|---|---|---|
| GitHub Secrets (Environment `test`) | `TEST_HOST`, `TEST_USER`, `TEST_SSH_KEY`; GHCR-login — встроенный `GITHUB_TOKEN` | только CI: login в GHCR и SSH-деплой |
| `/opt/eta-test/.env` на VPS (вне git, права 600) | `TELEGRAM_BOT_TOKEN`, `TELEGRAM_BOT_USERNAME`, `AI_API_KEY`, `AI_BASE_URL`, `AI_CHAT_MODEL`, `POSTGRES_DB`, `POSTGRES_USER`, `POSTGRES_PASSWORD`, `GRAFANA_ADMIN_USER`, `GRAFANA_ADMIN_PASSWORD`, `ALERTING_BOT_TOKEN`, `ALERTING_CHAT_ID`, `ETA_PUBLIC_IP` | compose передаёт их в контейнеры при старте |

- Секреты приложения workflow **не читает и не синхронизирует**: деплой-агент по SSH
  синхронизирует только `docker-compose.test.yml` и каталоги `observability/` и `nginx/`, затем
  выполняет `docker compose pull` + `docker compose up -d`. `.env` на VPS агентом не затрагивается.
- В репозитории — только примеры с плейсхолдерами (`.env.test.example`, `.env.example`).
- Секреты никогда не появляются в логах workflow и не запекаются в Docker-образ
  (`.dockerignore` исключает `.env*`, `target/`, `.git/` и т.д.).

## 7. Чеклист ручной настройки (однократно, вне git)

### GitHub

- [ ] Включить branch protection на `master`: require PR, require status check `build`,
      squash-merge only, запрет force push и прямых push.
- [ ] Создать GitHub Environment `test` и добавить CI-секреты:
      `TEST_HOST`, `TEST_USER`, `TEST_SSH_KEY`. (GHCR-login использует встроенный
      `GITHUB_TOKEN` с `packages: write` — отдельный секрет не нужен.)
- [ ] Настроить GHCR-пакет `ghcr.io/ex-senla/english-tutor-ai-agent` (приватный или
      публичный — на выбор владельца; в образе секретов нет).

### Тестовый VPS

- [ ] Linux VPS с публичным SSH, установить Docker и Compose v2.
- [ ] Установить `rsync` (используется деплой-агентом для синхронизации конфигов на VPS).
- [ ] Дать SSH-деплой-пользователю (`TEST_USER`) sudo-право на `rsync`, иначе синхронизация
      конфигов молча падает (CI покажет success): файл `/etc/sudoers.d/eta-sync` —
      `<test_user> ALL=(root) NOPASSWD: /usr/bin/rsync` (chmod 440).
- [ ] Создать каталог `/opt/eta-test`. `docker-compose.test.yml` и каталоги `observability/`
      и `nginx/` синхронизируются деплой-агентом (scp + rsync) при каждом деплое — вручную
      обновлять compose-файл/конфиги мониторинга/nginx не нужно.
- [ ] Создать `/opt/eta-test/.env` (права 600, вне git) с app-секретами по шаблону
      `.env.test.example`, включая `GRAFANA_ADMIN_USER`/`GRAFANA_ADMIN_PASSWORD`,
      `ALERTING_BOT_TOKEN`/`ALERTING_CHAT_ID` и `ETA_PUBLIC_IP` (публичный IP VPS).
- [ ] Настроить `docker login ghcr.io` на VPS с PAT `read:packages` (если GHCR-пакет
      приватный) — выполняется от имени `TEST_USER` (того же пользователя, под которым
      SSH-деплой делает `docker compose pull`).
- [ ] Firewall: наружу публиковать только SSH и порты 80/443 (nginx); `8080`/`9090`/`3000` —
      loopback (`127.0.0.1`), `5432` — internal (наружу не публикуется). Prometheus/Grafana
      слушают только loopback VPS (`127.0.0.1:9090`, `127.0.0.1:3000`), actuator — на
      `127.0.0.1:8080` у `app`; доступ с рабочей машины — через SSH-туннель:
      `ssh -L 9090:127.0.0.1:9090 -L 3000:127.0.0.1:3000 -L 8080:127.0.0.1:8080 <user>@<host>`,
      затем `http://127.0.0.1:9090`, `http://127.0.0.1:3000` и
      `http://127.0.0.1:8080/actuator/prometheus`.
- [ ] Задать публичный IP VPS переменной `ETA_PUBLIC_IP` в `/opt/eta-test/.env`. Из неё
      формируются SAN самоподписанного сертификата nginx (`IP Address:<IP>`) и
      `ETA_EXERCISE_INTERACTIVE_BASE_URL` = `https://<IP>` (без порта и завершающего `/`).
- [ ] Примечание: `GRAFANA_ADMIN_PASSWORD` применяется Grafana'ой только при первом старте
      с пустым volume `eta-test-grafana`. Смена пароля в `.env` на уже инициализированном
      volume не действует — либо сбросьте volume (`docker volume rm eta-test-grafana`), либо
      смените пароль через UI Grafana.

### Тестовый бот и AI

- [ ] Создать отдельный тестовый Telegram-бот через @BotFather; его токен и username
      записать в `.env` на VPS (`TELEGRAM_BOT_TOKEN`, `TELEGRAM_BOT_USERNAME`).
- [ ] Подготовить отдельный тестовый AI-ключ (`AI_API_KEY`, `AI_BASE_URL`, `AI_CHAT_MODEL`).
- [ ] Задать реальные цены LLM (руб/1M токенов) через env-переопределение на стенде:
      `ETA_LLM_COST_DEFAULT_INPUT`/`ETA_LLM_COST_DEFAULT_OUTPUT` и per-model
      `ETA_LLM_COST_MODELS_<MODEL>_INPUT`/`ETA_LLM_COST_MODELS_<MODEL>_OUTPUT`; без этого
      счётчик `eta.llm.cost` остаётся нулевым при живых токенах (дефолт в репозитории — 0).

### Алертинг в Telegram (Alertmanager -> alertmanager-bot)

- [ ] Через @BotFather создать отдельного alerting-бота; токен записать в
      `ALERTING_BOT_TOKEN`.
- [ ] Узнать числовой Telegram user id оператора (например, через @userinfobot) и записать
      его в `ALERTING_CHAT_ID` (передаётся в `TELEGRAM_ADMIN` у `alertmanager-bot`).
- [ ] Написать alerting-боту `/start` в личном чате, чтобы он подписался на доставку
      алертов (подписка хранится в volume `eta-test-alertmanager-bot`).

## 8. Как это работает

- `pull_request` → `build` (`./mvnw -B verify`), `deploy` пропущен.
- `push` в `master` → `build` → `deploy`: образ `ghcr.io/ex-senla/english-tutor-ai-agent:<sha>`
  → push в GHCR → SSH на VPS → синхронизация `docker-compose.test.yml` + `observability/` +
  `nginx/` (scp/rsync) → `docker compose pull && up -d` (все семь сервисов: `postgres`, `app`,
  `nginx`, `prometheus`, `grafana`, `alertmanager`, `alertmanager-bot`).
- `workflow_dispatch` → то же, что push (ручной повторный деплой, идемпотентен).

Деплой выполняется как stop старого контейнера → start нового (long-polling допускает
ровно один живой инстанс на токен; без blue-green).

## 9. Многошаговые изменения (series)

Часть крупных задач реализуется серией PR (например, issue #166 — пять PR). Правила серии вытекают из
trunk-based модели (раздел 1) и не отменяют остальные разделы политики:

- **Каждый слитый PR серии деплоится на test.** Любой `push` в `master` запускает `build` → `deploy`
  (раздел 8), поэтому тестовое окружение проходит через все промежуточные состояния серии. Каждый PR
  обязан быть самодостаточным: зелёный `./mvnw -B verify`, собственные тесты и документация.
- **Баннер в описании PR.** Описание каждого промежуточного PR начинается строкой вида
  «**промежуточный PR серии #NNN — <чего ещё нет>, не для prod**» и перечисляет место PR в серии.
- **Prod-тег серии — только после последнего обязательного PR.** Тег `vX.Y.Z` (раздел 3) на коммите
  серии ставится после слияния PR, который делает серию безопасной для пользователей, и после проверки
  test-окружения (раздел 4). До этого момента тег на `master` не ставится: промежуточное состояние может
  содержать регресс или недостающую защиту.
- **Откат** — как обычно (раздел 5): повторный деплой предыдущего тега; промежуточные PR серии
  откатываются вместе с серией, а не по одному.

### Пример: серия #166 «Grammar Catalog & Exercise Generation Refactoring»

| PR | Что меняет | Состояние на test после слияния |
|---|---|---|
| PR-1 «Каталог v2» | новая таксономия 9/38/157, видимыми остаются 12 тем (было 24), FREE — 2 темы | **paywall ещё нет**: PREMIUM-темы доступны всем; 12 тем v1 скрыты |
| PR-2 «Доступ FREE/PREMIUM» | план преподавателя, paywall, отметки 💎 | промпты прежние |
| PR-3 «Контракты типов и промпты» | трёхслойные промпты, порт LLM | **новые промпты без валидатора результата** |
| PR-4 «Валидация и retry» | валидатор, повторы, таймауты | первое состояние, пригодное для пользователей |
| PR-5 «Интеграция и отчёт» | сквозные сценарии, синхронизация документов | финальное |

Prod-тег серии #166 ставится только после слияния PR-4 (желательно PR-5). PR-1 скрывает 12 ранее
доступных тем и при этом не вводит paywall; PR-3 даёт новые промпты без валидатора результата — оба
состояния допустимы только на test.
