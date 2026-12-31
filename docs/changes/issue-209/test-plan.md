## Scope & goals
Исправление #209: согласованные requirements.md и design.md в том же каталоге (SHA-256 41b032e1d489bb28d67b707c5afa6a96fe729ac9f34234c5300a1d456dec2e55 и accb4b3749d2929180abf16635a6a05fb48b5896c909773f8cc7c9f7d7f5f9d1). Только актуальное подтверждение удаляет выбранного ученика; отказ сохраняет выбор и действия. Локальная коррекция без брифа: права, другие маршруты и доступность старой кнопки в Telegram не меняем и не оцениваем.
## Test levels
Автоматически: unit — реальные Chat и переходы с моками портов для изоляции условий отказа; integration — BotE2eTestBase, перехват ResponseSender и JDBC после каждого значимого Update для проверки маршрута и записи. Вручную на integration — сверка свежих отчётов и полей, не проверяемых строгим классом.
## Test scenarios
### S-01: Штатные действия без старой кнопки
Kind: positive
Level: integration
Mode: automated
Precondition: В двух независимых запусках открыто именное подтверждение B.
Stimulus: Нажать выданное «Да, удалить» либо отмену, затем заново открыть список через /start и /list.
Expected result: При удалении оба ID в БД, A неизменён, B.deleted=true, в списке только A. При отмене открыта карточка B, обе строки исходные, в списке A и B.
### S-02: Независимые условия отказа
Kind: negative
Level: unit
Mode: automated
Precondition: B выбран, открыто подтверждение с выданным токеном и активным messageId 42; каждый вариант начинается заново.
Stimulus: По одному: studentdelok без токена, пустой токен, лишняя часть после верного токена, верный токен с id 43, нет активного id, выбран A, привязка отсутствует или восстановлена неверного типа, неверный UUID токена или ученика даже при совпадении с привязкой.
Expected result: Только TextResponse(BUTTON_NOT_ACTIVE) без cleanup и исключения, состояние и снимок контекста прежние, нет обращений к DeleteStudent, ChatTeacherResolver и StudentQuery.
### S-03: Старое A, затем отмена B
Kind: negative
Level: integration
Mode: automated
Precondition: Сохранены кнопка подтверждения A и её messageId; через новый список открыто подтверждение B в другом сообщении.
Stimulus: Доставить исходное A, зафиксировать отказ до следующего действия, нажать сохранённую отмену B и заново открыть список.
Expected result: После отказа остаётся AWAITING_STUDENT_DELETE для B; отмена открывает карточку B, обе строки неизменны, в списке оба исходных ID.
### S-04: Старое A, затем подтверждение B
Kind: negative
Level: integration
Mode: automated
Precondition: Независимо подготовлены разные сообщения A и B как в S-03.
Stimulus: Доставить исходное A, зафиксировать отказ, лишь затем нажать сохранённое подтверждение B и заново открыть список.
Expected result: До нажатия B оба активны, остаётся AWAITING_STUDENT_DELETE для B; после — результат удаления S-01, все поля сверить по S-07.
### S-05: Старое A в карточке B
Kind: negative
Level: integration
Mode: automated
Precondition: После выдачи подтверждения A в другом сообщении открыта карточка B без подтверждения.
Stimulus: Доставить сохранённое A с исходным id, зафиксировать отказ, нажать прежнюю кнопку удаления в карточке B.
Expected result: Отказ сохраняет STUDENT_DETAILS для B; затем открывается именное подтверждение B, обе строки по-прежнему исходные.
### S-06: Старая версия и повторный edit одного сообщения
Kind: boundary
Level: unit
Mode: automated
Precondition: Старый Chat в AWAITING_STUDENT_DELETE для B с активным id 42 без привязки.
Stimulus: Передать studentdelok на 42, отменить через back:main и открыть подтверждение B на 42; отменить и повторить открытие там же. Передать первую выданную кнопку, затем вторую.
Expected result: Старая кнопка без токена и первая из новых дают отказ S-02 до следующего нажатия. Обе отмены возвращают карточку B без привязки; оба edit имеют id 42, разные studentdelok:UUID по 49 байт. Только вторая кнопка вызывает одно удаление B, переход в STUDENTS_LIST и очистку выбора и привязки.
### S-07: Доказательства одного кандидата
Kind: positive
Level: integration
Mode: manual
Precondition: Чистая копия без target, TREE равен HEAD^{tree}, новый приватный внешний RUN_DIR с этим значением в файле tree.
Stimulus: Выполнить ./mvnw -B verify, сохранить в RUN_DIR лог, код выхода, свежие target/surefire-reports/TEST-*.xml и target/spring-test-profiler/results.json; выполнить java tools/RegressionCoverage.java "$TREE" "$RUN_DIR". Сверить XML, карту, моки и diff. Отдельно повторить ./mvnw -Dtest=StudentDeleteConfirmationE2ETest -Dmaven.surefire.debug test с локальным jdb: на строке с первым assertThat(after) в confirmAndVerify (номер взять из проверяемого исходника) сравнить this.originalRows и after в обоих вызовах.
Expected result: В S-01 и S-04 у B меняются только deleted и растущая version. Verify и CLI выходят 0; в XML и RUN-C01 все пять методов PASS, отдельно staleConfirmationShouldLeaveCurrentCancellationWorking и staleConfirmationShouldLeaveCurrentConfirmationWorking без пропусков. Штатные JUnit и Cucumber сохранены и проходят, включая STU-07/08/11 (запрет при уроке, успех после окончания), проверки контекста, экранов и меню; BotTester и общий шаг не подменяют callback, нет внешних вызовов Telegram/LLM или новых контекстов, contextsCreated не более 4.
## Acceptance mapping
- AC-01 -> S-01, S-04, S-07
- AC-02 -> S-02, S-03, S-04
- AC-03 -> S-04, S-07
- AC-04 -> S-03
- AC-05 -> S-05
- AC-06 -> S-07
- RISK-01 -> S-02, S-06
## Environment & data
Java 26, Docker, TestPostgres 17 с Flyway, TestDatabaseCleaner перед каждым тестом, контейнер одноразовый. Только заглушки Telegram/LLM и фиктивные ключи. Для каждой ветки свой синтетический учитель с активными Анной A и Борисом B уровня B1, разные ID, уроков нет; снять обе строки до действий. В unit достаточно их идентификаторов и имён.
Отказ S-03–05: связать уникальный queryId с answerCallbackQuery и новым содержательным ответом без технической ошибки; до продолжения сверить обе строки целиком, сохранённые состояние, выбор B, activeInlineMenuId и единственное живое меню с прежними кнопками. Один ACK недостаточен.
## Risks & assumptions
- RISK-01: После edit старое подтверждение может удалить B; после обновления отказ старой кнопке может заблокировать повторное открытие.
Апдейты последовательны, версия одна. Гонки, откат версии и сбой доставки после сохранения не моделируются; дополнительный запуск с отладчиком нужен для сравнения всей строки B, не заменяет Verify.
## Entry / exit criteria
### Entry
План утверждён; чистый полный TREE от 440afabd7ad465ffa89b59c589fbe06559bf1366 включает документы и StudentDeleteConfirmationE2ETest (относительно исходного blob b9e52cfcee3cd7ff13702eb1e78e9a5ac035c102 допустимы только пробельные правки по Spotless). Обязательные гейты передачи пройдены, кроме измеренного превышения diff-бюджета для #209 с отдельным решением спонсора WAIVED-BY-HUMAN; среда, фикстуры и jdb доступны.
### Exit
QA независимо выполнил все сценарии и варианты на том же чистом TREE; для каждой связи есть успешный результат, команды, свежие отчёты и обезличенные наблюдения. Открытых блокеров нет, остаточные риски приняты спонсором.
