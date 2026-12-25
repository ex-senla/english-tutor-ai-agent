# ETA — Иерархический каталог грамматических тем английского языка

**Версия:** 2.0 (issue [#166](https://github.com/ex-senla/english-tutor-ai-agent/issues/166), PR-1 «Каталог v2»)
**Назначение:** единый глобальный справочник грамматических тем платформы ETA: таксономия,
иерархия, формат хранения, доступность FREE/PREMIUM и инструкция «как добавить тему».

> **Статус.** Каталог v2 — 9 разделов верхнего уровня, 38 подразделов и 157 тем (листьев);
> **опубликованы 22 темы**: 2 FREE и 20 PREMIUM. Остальные 135 тем — заготовки (черновики):
> они лежат в дереве, но не видны в боте и не принимаются генерацией, пока не получат
> методическую спецификацию и не будут опубликованы изменением данных.
> Paywall реализован (PR-2 серии #166): `accessTier` и тарифный план проверяет `TopicAccessPolicy`.

## 1. Таксономия

Девять корней сохранены из требований issue; они покрывают все ветки Cambridge Grammar Today и
блоки British Council LearnEnglish (исследование: `docs/grammar-taxonomy-research.md`). Принципы:

- **Одна страница учебника = одна конструкция = один лист.** Метаязык («члены предложения»,
  «типичные ошибки») не раздел, а поля спецификации темы.
- **Один дом для конструкции.** Глагольные темы живут только в корнях «Tenses and Aspects» и
  «Verb Forms and Structures»; дубли (`adjective-order`, `inversion`, `contrast`, …) слиты в один лист.
- **Форма и конструкция разделены:** `comparative-adjectives` (форма, раздел Adjectives) и
  структуры сравнения (`as-as`, `the-the`, …) — разные учебные цели.
- **CEFR листа** — диапазон уровней, где тема *преподаётся* (British Council A1–C1 с поправкой на
  Cambridge: `present-perfect` — B1, future continuous/perfect — B2). Не «где уместна».
- **Идентификаторы стабильны.** Все 42 активных id каталога v1 сохранены (листья остались листьями,
  разделы — разделами); 103 неактивных id v1 удалены/слиты и никогда не были выбираемы
  (`legacy-active-ids.txt`, `removed-ids.txt`, `v1-ids.txt` в `src/test/resources/exercise/topics/`).

**Итого:** 9 корней, 38 подразделов, 157 тем, 22 опубликованных тем.

## 2. Иерархия

Формат строки листа: `название — CEFR · уровень доступа · статус (slug)`; раздела —
`**название** — русское название (slug)`. Дерево сверяется с каталогом автотестом
`DocumentationCatalogFactsTest`: каждый узел индекса присутствует ровно один раз.

- **Tenses and Aspects** — Времена и виды (`tenses-and-aspects`)
  - **Present** — Настоящее время (`present`)
    - Verb to be (am / is / are, was / were) — A1 · PREMIUM · черновик (`verb-to-be`)
    - Present Simple — A1–B1 · FREE · ✅ опубликована (`present-simple`)
    - Present Continuous — A1–A2 · PREMIUM · ✅ опубликована (`present-continuous`)
    - Present Perfect Simple — A2–B1 · PREMIUM · ✅ опубликована (`present-perfect`)
    - Present Perfect Continuous — B1–B2 · PREMIUM · черновик (`present-perfect-continuous`)
    - Have got — A1–A2 · PREMIUM · черновик (`have-got`)
    - Stative (non-progressive) verbs — B1–B2 · PREMIUM · черновик (`stative-verbs`)
  - **Past** — Прошедшее время (`past`)
    - Past Simple — A1–B1 · FREE · ✅ опубликована (`past-simple`)
    - Past Continuous — A2–B1 · PREMIUM · ✅ опубликована (`past-continuous`)
    - Past Perfect Simple — B1–B2 · PREMIUM · ✅ опубликована (`past-perfect`)
    - Past Perfect Continuous — B2 · PREMIUM · черновик (`past-perfect-continuous`)
    - Past habits: used to and would — B1 · PREMIUM · черновик (`used-to-and-would`)
  - **Future** — Будущее время (`future`)
    - Future Simple (will / shall) — A2–B1 · PREMIUM · ✅ опубликована (`future-simple`)
    - Future Continuous — B2 · PREMIUM · черновик (`future-continuous`)
    - Future Perfect Simple — B2 · PREMIUM · черновик (`future-perfect`)
    - Future Perfect Continuous — C1 · PREMIUM · черновик (`future-perfect-continuous`)
    - Future in the Past (would, was going to) — B2–C1 · PREMIUM · черновик (`future-in-the-past`)
  - **Other ways of expressing the future** — Другие способы выражения будущего (`other-ways-of-expressing-the-future`)
    - Be going to — A2–B1 · PREMIUM · ✅ опубликована (`be-going-to`)
    - Present Continuous for future arrangements — A2–B1 · PREMIUM · черновик (`present-continuous-for-future`)
    - Present Simple for future timetables — B1 · PREMIUM · черновик (`present-simple-for-future`)
  - **Tense contrasts** — Сравнение времён (`tense-contrasts`)
    - Present Simple or Present Continuous — A2–B1 · PREMIUM · черновик (`present-simple-or-continuous`)
    - Past Simple or Past Continuous — A2–B1 · PREMIUM · черновик (`past-simple-or-past-continuous`)
    - Past Simple or Present Perfect — B1–B2 · PREMIUM · черновик (`past-simple-or-present-perfect`)
- **Parts of Speech** — Части речи (`parts-of-speech`)
  - **Nouns** — Существительные (`nouns`)
    - Common and proper nouns — A1 · PREMIUM · черновик (`common-and-proper-nouns`)
    - Countable and uncountable nouns — A1–A2 · PREMIUM · ✅ опубликована (`countable-uncountable-nouns`)
    - Singular and plural nouns — A1–A2 · PREMIUM · черновик (`singular-plural-nouns`)
    - Possessive 's and of — A1–A2 · PREMIUM · черновик (`possessive-nouns`)
    - Compound nouns — B1–B2 · PREMIUM · черновик (`compound-nouns`)
    - Collective nouns — B2 · PREMIUM · черновик (`collective-nouns`)
  - **Pronouns** — Местоимения (`pronouns`)
    - Subject pronouns — A1 · PREMIUM · черновик (`subject-pronouns`)
    - Object pronouns — A1 · PREMIUM · черновик (`object-pronouns`)
    - Possessive pronouns (mine, yours) — A2 · PREMIUM · черновик (`possessive-pronouns`)
    - Reflexive pronouns — A2–B1 · PREMIUM · черновик (`reflexive-pronouns`)
    - Indefinite pronouns (someone, anything) — A2–B1 · PREMIUM · черновик (`indefinite-pronouns`)
    - Reciprocal pronouns (each other) — B2 · PREMIUM · черновик (`reciprocal-pronouns`)
  - **Adjectives** — Прилагательные (`adjectives`)
    - Adjectives ending in -ed and -ing — A2–B1 · PREMIUM · черновик (`adjectives-ed-ing`)
    - Adjective order — B1 · PREMIUM · черновик (`adjective-order`)
    - Comparative adjectives — A1–A2 · PREMIUM · ✅ опубликована (`comparative-adjectives`)
    - Superlative adjectives — A1–A2 · PREMIUM · ✅ опубликована (`superlative-adjectives`)
    - Gradable and non-gradable adjectives — B2 · PREMIUM · черновик (`gradable-and-non-gradable-adjectives`)
    - Adjectives with prepositions — B1–B2 · PREMIUM · черновик (`adjectives-with-prepositions`)
  - **Adverbs** — Наречия (`adverbs`)
    - Adverbs of manner — A2 · PREMIUM · черновик (`adverbs-of-manner`)
    - Adverbs of time — A2 · PREMIUM · черновик (`adverbs-of-time`)
    - Adverbs of place — A2 · PREMIUM · черновик (`adverbs-of-place`)
    - Adverbs of frequency — A1–A2 · PREMIUM · ✅ опубликована (`adverbs-of-frequency`)
    - Adverbs of degree — B1 · PREMIUM · черновик (`adverbs-of-degree`)
    - Adverbs of certainty and opinion — B2 · PREMIUM · черновик (`adverbs-of-certainty`)
    - Position of adverbs — B1–B2 · PREMIUM · черновик (`adverb-position`)
  - **Prepositions** — Предлоги (`prepositions`)
    - Prepositions of time (at, in, on) — A1–A2 · PREMIUM · черновик (`prepositions-of-time`)
    - Prepositions of place — A1–A2 · PREMIUM · черновик (`prepositions-of-place`)
    - Prepositions of movement — A2 · PREMIUM · черновик (`prepositions-of-movement`)
    - Verbs and nouns with dependent prepositions — B1–B2 · PREMIUM · черновик (`dependent-prepositions`)
  - **Conjunctions** — Союзы (`conjunctions`)
    - Coordinating conjunctions (and, but, or, so) — A2 · PREMIUM · черновик (`coordinating-conjunctions`)
    - Correlative conjunctions (both…and, either…or, neither…nor) — B1–B2 · PREMIUM · черновик (`correlative-conjunctions`)
- **Determiners and Articles** — Артикли и определители (`articles-and-determiners`)
  - **Articles** — Артикли (`articles`)
    - Indefinite article (a / an) — A1–A2 · PREMIUM · ✅ опубликована (`indefinite-article`)
    - Definite article (the) — A1–B1 · PREMIUM · ✅ опубликована (`definite-article`)
    - Zero article — A2–B1 · PREMIUM · черновик (`zero-article`)
    - Articles with geographical names — B1–B2 · PREMIUM · черновик (`articles-with-geographical-names`)
  - **Quantifiers** — Количественные определители (`quantifiers`)
    - Some and any — A1–A2 · PREMIUM · ✅ опубликована (`some-any`)
    - Much, many, a lot of — A1–A2 · PREMIUM · черновик (`much-many`)
    - Few and a few — B1 · PREMIUM · черновик (`few-a-few`)
    - Little and a little — B1 · PREMIUM · черновик (`little-a-little`)
    - Enough and too — B1 · PREMIUM · черновик (`enough-and-too`)
    - All, both, either, neither — B1–B2 · PREMIUM · черновик (`all-both-either-neither`)
  - **Demonstratives and possessives** — Указательные и притяжательные слова (`demonstratives-and-possessives`)
    - This, that, these, those — A1 · PREMIUM · черновик (`this-that-these-those`)
    - Possessive adjectives (my, your) — A1 · PREMIUM · черновик (`possessive-adjectives`)
  - **Numbers and distributives** — Числительные и распределительные слова (`numbers-and-distributives`)
    - Cardinal numbers — A1 · PREMIUM · черновик (`cardinal-numbers`)
    - Ordinal numbers — A1–A2 · PREMIUM · черновик (`ordinal-numbers`)
    - Each and every — B1 · PREMIUM · черновик (`each-every`)
- **Verb Forms and Structures** — Формы глагола и конструкции (`verb-forms-and-structures`)
  - **Basic verb forms** — Основные формы глагола (`basic-verb-forms`)
    - Regular and irregular verbs — A1–B1 · PREMIUM · черновик (`regular-and-irregular-verbs`)
    - Auxiliary verbs (do, be, have) — A1–A2 · PREMIUM · черновик (`auxiliary-verbs`)
    - Linking verbs — B1 · PREMIUM · черновик (`linking-verbs`)
    - Transitive and intransitive verbs — B2 · PREMIUM · черновик (`transitive-and-intransitive-verbs`)
    - Present and past participles — B1–B2 · PREMIUM · черновик (`participles`)
  - **Modal verbs** — Модальные глаголы (`modal-verbs`)
    - Ability: can, could, be able to — A1–A2 · PREMIUM · ✅ опубликована (`modal-ability`)
    - Permission and requests — A2–B1 · PREMIUM · черновик (`permission`)
    - Obligation: must, have to, don't have to — A2–B1 · PREMIUM · ✅ опубликована (`modal-obligation`)
    - Advice: should, ought to — A2–B1 · PREMIUM · ✅ опубликована (`modal-advice`)
    - Possibility: may, might, could — B1 · PREMIUM · черновик (`possibility`)
    - Deduction: must, can't — B1–B2 · PREMIUM · черновик (`probability`)
    - Modal perfect (should have, might have) — B2 · PREMIUM · черновик (`modal-perfect`)
  - **Passive voice** — Страдательный залог (`passive-voice`)
    - Present passive — B1 · PREMIUM · черновик (`present-passive`)
    - Past passive — B1 · PREMIUM · черновик (`past-passive`)
    - Future passive — B1–B2 · PREMIUM · черновик (`future-passive`)
    - Perfect passive — B2 · PREMIUM · черновик (`perfect-passive`)
    - Modal passive — B2 · PREMIUM · черновик (`modal-passive`)
    - Passive with two objects — C1 · PREMIUM · черновик (`passive-with-two-objects`)
  - **Causative structures** — Каузативные конструкции (`causative-structures`)
    - Have / get something done — B2 · PREMIUM · черновик (`have-get-something-done`)
    - Make, let, get someone to do — B2 · PREMIUM · черновик (`make-let-get-someone-do`)
  - **Verb patterns** — Глагольные модели (`verb-patterns`)
    - Verbs followed by -ing — B1 · PREMIUM · черновик (`verbs-gerund`)
    - Verbs followed by to-infinitive — B1 · PREMIUM · черновик (`verbs-infinitive`)
    - Verbs followed by -ing or to-infinitive — B1–B2 · PREMIUM · черновик (`verbs-gerund-or-infinitive`)
    - Change of meaning (stop, remember, try) — B2 · PREMIUM · черновик (`changes-in-meaning`)
    - Verb + object + infinitive — B1 · PREMIUM · черновик (`verb-object-infinitive`)
  - **Phrasal verbs** — Фразовые глаголы (`phrasal-verbs`)
    - Separable phrasal verbs — B1 · PREMIUM · черновик (`separable-phrasal-verbs`)
    - Inseparable phrasal verbs — B1 · PREMIUM · черновик (`inseparable-phrasal-verbs`)
    - Three-word phrasal verbs — B2 · PREMIUM · черновик (`three-word-phrasal-verbs`)
- **Sentence Structure** — Структура предложения (`sentence-structure`)
  - **Sentence types and basic patterns** — Типы предложений и базовые модели (`sentence-types`)
    - Statements and basic word order — A1 · PREMIUM · черновик (`declarative-sentences`)
    - Imperatives — A1–A2 · PREMIUM · черновик (`imperative-sentences`)
    - Exclamations (What a…! How…!) — B1 · PREMIUM · черновик (`exclamatory-sentences`)
    - There is / there are — A1–A2 · PREMIUM · ✅ опубликована (`there-is-there-are`)
    - Introductory it — B1–B2 · PREMIUM · черновик (`introductory-it`)
    - Direct and indirect objects — B1 · PREMIUM · черновик (`direct-and-indirect-objects`)
    - Complements — B2 · PREMIUM · черновик (`complements`)
  - **Questions** — Вопросы (`questions`)
    - Yes/No questions — A1–A2 · PREMIUM · черновик (`yes-no-questions`)
    - Wh-questions — A1–B1 · PREMIUM · черновик (`wh-questions`)
    - Subject and object questions — B1 · PREMIUM · черновик (`subject-and-object-questions`)
    - Question tags — B1 · PREMIUM · черновик (`tag-questions`)
    - Indirect (embedded) questions — B1–B2 · PREMIUM · черновик (`indirect-questions`)
  - **Negation** — Отрицание (`negation`)
    - Negative sentences — A1–A2 · PREMIUM · черновик (`negative-sentences`)
    - Negative questions — B1 · PREMIUM · черновик (`negative-questions`)
    - Negative words (no, none, nobody, never) — B1 · PREMIUM · черновик (`negative-words`)
    - Avoiding double negatives — B1–B2 · PREMIUM · черновик (`double-negatives`)
- **Clauses and Complex Sentences** — Придаточные и сложные предложения (`clauses`)
  - **Compound and complex sentences** — Сложносочинённые и сложноподчинённые предложения (`sentence-complexity`)
    - Compound sentences — A2–B1 · PREMIUM · черновик (`compound-sentences`)
    - Complex sentences — B1 · PREMIUM · черновик (`complex-sentences`)
  - **Relative clauses** — Определительные придаточные (`relative-clauses`)
    - Defining relative clauses — B1 · PREMIUM · черновик (`defining-relative-clauses`)
    - Non-defining relative clauses — B2 · PREMIUM · черновик (`non-defining-relative-clauses`)
    - Reduced relative clauses — C1 · PREMIUM · черновик (`reduced-relative-clauses`)
  - **Noun clauses** — Именные придаточные (`noun-clauses`)
    - That-clauses — B2 · PREMIUM · черновик (`that-clauses`)
    - Wh-clauses — B2 · PREMIUM · черновик (`wh-clauses`)
    - Whether / if clauses — B2 · PREMIUM · черновик (`whether-if-clauses`)
  - **Adverbial clauses** — Обстоятельственные придаточные (`adverbial-clauses`)
    - Time clauses — B1 · PREMIUM · черновик (`time-clauses`)
    - Reason clauses — B1 · PREMIUM · черновик (`reason-clauses`)
    - Purpose clauses and infinitive of purpose — A2–B1 · PREMIUM · черновик (`purpose-clauses`)
    - Result clauses (so… that, such… that) — B1–B2 · PREMIUM · черновик (`result-clauses`)
  - **Reduced clauses** — Сокращённые обороты (`reduced-clauses`)
    - Participle clauses — C1 · PREMIUM · черновик (`participle-clauses`)
- **Conditionals and Unreal Situations** — Условные предложения и нереальные ситуации (`conditional-sentences`)
  - **Conditionals** — Условные предложения (`conditionals`)
    - Zero conditional — A2–B1 · PREMIUM · ✅ опубликована (`zero-conditional`)
    - First conditional — A2–B1 · PREMIUM · ✅ опубликована (`first-conditional`)
    - Second conditional — B1–B2 · PREMIUM · ✅ опубликована (`second-conditional`)
    - Third conditional — B2 · PREMIUM · черновик (`third-conditional`)
    - Mixed conditionals — B2–C1 · PREMIUM · черновик (`mixed-conditionals`)
  - **Alternatives to if** — Альтернативы if (`conditional-alternatives`)
    - Unless — B1 · PREMIUM · черновик (`unless`)
    - In case — B1 · PREMIUM · черновик (`in-case`)
    - As long as, provided that, even if — B2 · PREMIUM · черновик (`as-long-as-provided-that`)
    - Inverted conditionals (Should you…, Had I…) — C1 · PREMIUM · черновик (`inverted-conditionals`)
  - **Wishes and unreal situations** — Желания и нереальные ситуации (`wishes-and-unreal-situations`)
    - Wish and if only — B2 · PREMIUM · черновик (`wish-and-if-only`)
    - It's time (we left) — B2 · PREMIUM · черновик (`its-time`)
    - Would rather — B2 · PREMIUM · черновик (`would-rather`)
- **Reported Speech** — Косвенная речь (`reported-speech`)
  - **Reported statements, questions and commands** — Косвенные утверждения, вопросы и приказы (`reported-speech-basics`)
    - Reported statements (backshift) — B1 · PREMIUM · черновик (`reported-statements`)
    - Reported questions — B1–B2 · PREMIUM · черновик (`reported-questions`)
    - Reported commands and requests — B1–B2 · PREMIUM · черновик (`reported-commands-and-requests`)
    - Say and tell — A2–B1 · PREMIUM · черновик (`say-and-tell`)
  - **Reporting verbs** — Глаголы передачи речи (`reporting-verbs`)
    - Reporting verbs and their patterns — B2–C1 · PREMIUM · черновик (`reporting-verbs-patterns`)
- **Comparison, Linking and Usage** — Сравнение, связки и употребление (`comparison-linking-and-usage`)
  - **Comparison structures** — Конструкции сравнения (`comparison-structures`)
    - As … as — A2–B1 · PREMIUM · черновик (`as-as`)
    - Comparison of adverbs — B1 · PREMIUM · черновик (`comparison-of-adverbs`)
    - Modifiers of comparison (much, slightly) — B1 · PREMIUM · черновик (`comparative-modifiers`)
    - The more…, the more… — B2 · PREMIUM · черновик (`the-the`)
  - **Linking words** — Слова-связки (`linking-words`)
    - Addition (also, as well as, in addition) — B1 · PREMIUM · черновик (`addition-linkers`)
    - Contrast (although, despite, however, whereas) — B1–B2 · PREMIUM · черновик (`contrast-linkers`)
    - Cause and effect (because, so, therefore) — B1 · PREMIUM · черновик (`cause-and-effect-linkers`)
    - Sequence (first, then, finally) — A2–B1 · PREMIUM · черновик (`sequence-linkers`)
  - **Emphasis and focus** — Эмфаза и фокус (`emphasis-and-focus`)
    - So and such — B1–B2 · PREMIUM · черновик (`so-and-such`)
    - Emphatic do — B2 · PREMIUM · черновик (`emphatic-do`)
    - Cleft sentences — C1 · PREMIUM · черновик (`cleft-sentences`)
    - Inversion after negative adverbials — C1 · PREMIUM · черновик (`negative-inversion`)
  - **Agreement and ellipsis** — Согласование и эллипсис (`agreement-and-ellipsis`)
    - Subject–verb agreement — B1 · PREMIUM · черновик (`subject-verb-agreement`)
    - Ellipsis and substitution — C1 · PREMIUM · черновик (`ellipsis-and-substitution`)

## 3. Формат хранения

Каталог состоит из двух частей, склеиваемых загрузчиком `GrammarTopicCatalog` при старте.

### 3.1. Индекс — `src/main/resources/exercise/topics/grammar-topics.json`

Плоский JSON-массив узлов (дерево и признаки листьев):

```json
{ "slug": "present", "parentSlug": "tenses-and-aspects", "name": "Present", "nameRu": "Настоящее время", "sortOrder": 1 }
{ "slug": "present-simple", "parentSlug": "present", "name": "Present Simple", "nameRu": null, "sortOrder": 2,
  "cefrLevels": ["A1", "A2", "B1"], "accessTier": "FREE", "published": true, "enabled": true }
```

- **Раздел:** `slug`, `parentSlug` (`null` у корня), `name`, `nameRu`, `sortOrder`. Признаки листа у
  раздела запрещены (ошибка загрузки).
- **Лист** (узел без детей) дополнительно: `cefrLevels` (подмножество A1…C2, не пусто),
  `accessTier` (`FREE` | `PREMIUM`), `published`, `enabled`.
- **Видимость** = `published ∧ enabled`; раздел виден, если в его поддереве есть видимый лист. Скрытое не
  отдаётся деревом, поиском, списком тем для LLM-валидации «своей темы» и не принимается генерацией
  (`TopicUnavailableException`). Название и путь снятой темы по-прежнему строятся по полному каталогу.
- **Три независимых понятия:** `published` (витрина), `enabled` (методика готова — есть полная
  спецификация), `accessTier` (кому доступна). Тема, которую нельзя показывать, — `published=false`.

### 3.2. Спецификация темы — `src/main/resources/exercise/topics/specs/<slug>.json`

Имя файла = `slug`. Обязательна для `enabled=true`, у заготовок отсутствует. Образец —
`src/main/resources/exercise/topics/specs/present-simple.json`. Поля (тексты английские — они идут в LLM):

| Поле | Минимум для `enabled` | Роль |
|---|---|---|
| `slug` | да | = имя файла и запись индекса |
| `description` | да | что тема учит и когда применяется |
| `learningObjectives` | ≥ 2 | наблюдаемые цели |
| `grammarRules` | ≥ 3 | формы, правила, орфография, употребление |
| `examples` | ≥ 4 | корректные примеры (`text`, `note`) |
| `commonErrors` | ≥ 2 | типичные ошибки (`incorrect`, `correct`, `explanation`) — основа дистракторов |
| `generationConstraints.allowed` | ≥ 1 | допустимые конструкции/контексты |
| `generationConstraints.forbidden` | ≥ 1 | недопустимые конструкции (чужие времена, смешение тем) |
| `generationConstraints.answerMustNotMatch` | нет | regex запрещённой формы **правильного ответа** |
| `levelScope` | при ≥ 2 уровней: ключи = `cefrLevels` | область применения темы на каждом уровне |

Запрещено в тексте спецификации: названия типов упражнений (`fill-in`, `multiple choice`, `gap`),
плейсхолдеры `{…}`, `JSON`, `options` — спецификация описывает тему, а не формат упражнения.

**Правила `answerMustNotMatch`:** только якорные шаблоны `^…$`; закрытые классы служебных слов вместо
открытой морфологии; открытый суффикс (`-ing`, `-ed`, `-s`) допустим только со списком исключений
`(?!…)`. Для каждой спецификации в `src/test/resources/exercise/topics/answer-corpus/<slug>.txt` лежит
корпус «верных ответов» (включая слова-ловушки: `sing`, `bring`, `ring`, `swing`, `wing`) и «чужих
форм»: ни один шаблон не имеет права отбросить верный ответ, и каждый шаблон обязан отбросить чужую форму.

### 3.3. Контракты загрузки (fail-fast)

Любое нарушение — `IllegalStateException` при старте, а не при выборе темы: дубликат slug · родитель не
найден · цикл · slug вне `[a-z0-9-]{1,40}` · лист без/с недопустимым `cefrLevels` · `accessTier`/
`published`/`enabled` у раздела · лист без `accessTier` · файл спецификации без записи в индексе или с
чужим `slug` · `enabled=true` без спецификации или с неполной · `levelScope` не покрывает `cefrLevels` ·
некомпилируемый или неякорный regex · два листа с одинаковым нормализованным названием.

## 4. Доступность FREE / PREMIUM

Опубликованы 22 темы. **FREE — 2 темы** (бесплатные для любого преподавателя):

- `present-simple`
- `past-simple`

**PREMIUM, опубликованные — 20 тем:**

- `present-continuous`
- `present-perfect`
- `future-simple`
- `be-going-to`
- `countable-uncountable-nouns`
- `comparative-adjectives`
- `indefinite-article`
- `modal-obligation`
- `first-conditional`
- `second-conditional`
- `past-continuous`
- `past-perfect`
- `superlative-adjectives`
- `adverbs-of-frequency`
- `definite-article`
- `some-any`
- `modal-ability`
- `modal-advice`
- `there-is-there-are`
- `zero-conditional`

Остальные 135 тем — PREMIUM-заготовки (`published=false`, `enabled=false`). Состав опубликованных тем
и деление на FREE/PREMIUM закреплены тестом `GrammarCatalogContentTest` (заменил прежний ActiveTopicCatalogTest):
изменение состава — осознанное изменение эталона в том же PR. Из 24 листьев v1 с публикации сняты 5
(остались в дереве как заготовки): `singular-plural-nouns`, `prepositions-of-time`, `much-many`,
`yes-no-questions`, `wh-questions`.

## 5. Как добавить тему

Добавление темы — изменение **данных**, без правок Java (подтверждается тестом `AddTopicWithoutCodeTest`).

1. **Найдите родителя.** Выберите подраздел в индексе `grammar-topics.json`; если подходящего нет — добавьте
   раздел (запись без `cefrLevels`/`accessTier`/`published`/`enabled`).
2. **Придумайте slug:** `[a-z0-9-]`, не длиннее 40 символов, без токена уровня (`a1`…`c2`), уникальный.
   Payload кнопки `topicnav:<slug>` не должен превышать 64 байта (лимит Telegram) — это проверяет
   `GrammarCatalogContentTest`.
3. **Добавьте лист-черновик** в индекс: `cefrLevels`, `accessTier`, `"published": false, "enabled": false`,
   уникальное `name` (нормализованное название листа не должно совпадать с другим листом).
4. **Напишите спецификацию** `specs/<slug>.json` по образцу `present-simple.json` (раздел 3.2) и корпус
   `answer-corpus/<slug>.txt` для regex-запретов (верные ответы и чужие формы).
5. **Включите и опубликуйте:** `"enabled": true, "published": true`. Без полной спецификации приложение не
   стартует (fail-fast); неполная спецификация тоже отвергается.
6. **Обновите эталоны тестов** в том же PR: список опубликованных тем и счётчики в
   `GrammarCatalogContentTest`; корпус добавляется в `TopicSpecificationContentTest` автоматически.
   Отдельный текстовый промпт для темы не нужен: спецификация рендерится в запрос единым шаблоном
   (`docs/exercise-prompt-architecture.md`).
7. **Проверьте:** `./mvnw test -Dtest='GrammarCatalogContentTest,TopicSpecificationContentTest,AddTopicWithoutCodeTest'`
   и полный `./mvnw verify`.
8. **Не меняйте опубликованный slug.** Опубликованный id неизменяем; удаление или слияние опубликованного
   узла требует отображения id→id и Flyway-переноса — отдельного изменения.

## 6. Операторский запрос перед релизом

Темы упражнений хранятся по slug (`topic_kind='catalog'`). Перед выкладкой убедитесь, что все
использованные темы присутствуют в новом каталоге (ничего не «осиротело»):

```sql
SELECT DISTINCT topic FROM exercise WHERE topic_kind='catalog';
```

Результат должен быть подмножеством slug'ов каталога (получить список:
`jq -r '.[].slug' src/main/resources/exercise/topics/grammar-topics.json`). Идентификаторы 42 активных тем v1
сохранены, поэтому для текущих данных расхождений быть не должно; снятая с публикации тема продолжает
отображаться названием (`displayTopic` строится по полному каталогу), а не slug'ом.

## 7. Тесты, фиксирующие каталог

| Тест | Что гарантирует |
|---|---|
| `GrammarTopicCatalogTest` | fail-fast загрузчика: по фикстуре на каждое нарушение контракта |
| `GrammarTopicCatalogVisibilityTest` | видимость `published ∧ enabled`, поиск только по листьям, путь по полному каталогу |
| `GrammarCatalogContentTest` | счётчики 9/38/157/22, ровно 2 FREE, список 22 опубликованных, размер payload |
| `LegacyTopicIdsTest` | сохранность 42 id v1, `v1 ∖ v2 == removed` |
| `TopicSpecificationContentTest` | полнота спецификаций, regex-запреты против корпусов |
| `TopicSpecificationPurityTest` | в спецификациях нет названий типов, плейсхолдеров, `JSON` |
| `DocumentationCatalogFactsTest` | перечни FREE/PREMIUM, счётчики и дерево этого документа совпадают с каталогом |
| `DocumentationReferencesTest` | пути и имена классов в документах (`docs-under-test.txt`) существуют |
