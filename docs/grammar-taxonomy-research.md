# Исследование образовательных ресурсов и принципы таксономии грамматики Eta

> Входной материал для issue [#166](https://github.com/ex-senla/english-tutor-ai-agent/issues/166)
> «Grammar Catalog & Exercise Generation Refactoring». Дата сбора: 2026-12-21.
> Итоговая таксономия и решения — в OpenSpec-change `openspec/changes/166-grammar-catalog/design.md`;
> после реализации справочник дерева будет в `docs/grammar-topics-catalog.md`.

## 1. Источники

| Ресурс | URL | Как получен доступ |
|---|---|---|
| Cambridge Dictionary — Grammar Today (British Grammar) | <https://dictionary.cambridge.org/grammar/british-grammar/> | прямой HTTP-запрос |
| British Council LearnEnglish — Grammar | <https://learnenglish.britishcouncil.org/free-resources/grammar> | web fetch |
| BBC Learning English — Grammar | <https://www.bbc.co.uk/learningenglish/english/grammar> | web fetch |

Замечание: страница, указанная в задаче (`…/learningenglish/english/features/grammar`), отдаёт 404;
актуальный раздел — `…/learningenglish/english/grammar`.

## 2. Cambridge Grammar Today — классификация по частям речи и конструкциям

Корневые разделы (8 + алфавитный индекс A–Z):

1. Adjectives and adverbs — forms, order, types, comparison, position, typical errors.
2. Easily confused words.
3. Nouns, pronouns and determiners — determiners (position/order), a/an/the, quantifiers, typical errors.
4. Prepositions and particles.
5. Using English.
6. **Verbs** — самый крупный раздел; подразделы: *Tenses and time*, *Verb forms*, *Verb patterns*,
   *Phrasal and multi-word verbs*, *Passive voice*, *Modal verbs and modality*, *Conditionals and wishes*,
   *Using verbs*, *Table of irregular verbs*.
7. Words, sentences and clauses — clauses (finite/non-finite), clause types, imperatives, negation,
   questions, relative clauses, comparison clauses.
8. Common mistakes in English.

Наблюдения, существенные для Eta:

- *Tenses and time* разбит до отдельных страниц-конструкций: present simple / continuous; past simple /
  continuous / «past continuous or past simple»; past perfect (+continuous); present perfect (+continuous);
  будущее — `will`/`shall`, `be going to`, future continuous, future perfect simple/continuous,
  present simple/continuous для будущего, *future in the past*. **Одна страница = одна конструкция =
  одна учебная цель.**
- *Conditionals and wishes* — единая ветка: conditionals (`if`), другие выражения (`unless`, `as long as`),
  typical errors. Желания (`wish`) относятся к той же ветке, что и условные.
- У большинства тем есть отдельная страница **typical errors** — прямой прообраз поля `commonErrors`
  в спецификации темы Eta (и источник «правдоподобных ошибок» для distractors в Multiple Choice).
- Сравнение (comparison) живёт внутри «Adjectives and adverbs» (формы) и «clauses» (конструкции сравнения).

## 3. British Council LearnEnglish — классификация по уровню CEFR

Организация по уровням: **A1–A2 grammar**, **B1–B2 grammar**, **C1 grammar** + отдельный
*English grammar reference* по частям речи (Pronouns, Determiners and quantifiers, Possessives, Adjectives,
Adverbials, Nouns, Verbs). Каждый урок — конкретная тема с интерактивными упражнениями.

Примеры тем и их уровни:

- **A1–A2:** Present simple; Present simple `have got`; Past continuous and past simple; Articles
  a/an/the; Articles the or no article; Nouns countable/uncountable; Comparative adjectives; Adjectives
  `-ed/-ing`; Adjectives and prepositions; Possessive `'s`; Prepositions of place (in/on/at); Prepositions of
  time (at/in/on); Infinitive of purpose.
- **B1–B2:** Present perfect (simple/continuous; just/yet/still/already); Past perfect; Past habits
  (`used to`/`would`); Future forms (will / be going to / present continuous); Future continuous and perfect;
  Conditionals zero/first/second; Conditionals third and mixed; Passives; Modals (permission/obligation,
  deductions); Reported speech (statements, questions, reporting verbs); Relative clauses (defining /
  non-defining); Question tags; Reflexive pronouns; Stative verbs; Phrasal verbs; Contrasting ideas
  (although/despite); Intensifiers so/such; Using `enough`; Verbs and prepositions.
- **C1:** Advanced passives; Advanced present simple/continuous; Avoiding repetition; Ellipsis; Emphasis
  (cleft sentences, inversion); Inversion after negative adverbials; Inversion and conditionals; Modals
  of probability; Participle clauses; Patterns with reporting verbs; Contrasting ideas.

Наблюдения:

- CEFR — **отдельная ось**: одна и та же конструкция может иметь версии на разных уровнях
  (*Present simple* A1–A2 и *Advanced present simple* C1), т. е. уровень — свойство темы, а не её имя.
- Тема = узкая цель: *Conditionals zero/first/second* и *third/mixed* разнесены по разным урокам и уровням.

## 4. BBC Learning English — классификация по формату

Материалы мультиформатные: подкаст *Learning English Grammar*, видео *Grammar with Georgie*, справочные
страницы (reference), *Grammar Gameshow*, *Masterclass* для advanced. Таксономии тем как таковой нет.

Полезное разделение: **«объяснение/справочник» отдельно от «практика/игра»** — формат упражнения не
является частью темы.

## 5. Сравнение осей классификации

| Ресурс | Основная ось | Роль CEFR | Роль формата упражнения |
|---|---|---|---|
| Cambridge | часть речи / функция / конструкция | не используется | не используется |
| British Council | уровень CEFR (затем тема) | первичная ось | интерактивные упражнения внутри урока |
| BBC Learning English | формат подачи | не используется | первичная ось |

## 6. Принципы таксономии Eta (выводы)

1. **Дерево строится по грамматической функции** (как у Cambridge): часть речи → конструкция.
2. **CEFR — отдельный атрибут темы** (как у British Council), задаётся набором уровней; не кодируется в
   идентификаторе, названии и родителе.
3. **Тип упражнения — независимая ось** (как у BBC): тема не знает про формат упражнения, тип не знает про тему.
4. **Лист = одна конструкция = одна учебная цель** (гранулярность страниц Cambridge «future» и уроков BC).
   Крупные темы (будущее, условные) разбиваются на отдельные листья; контрастные пары
   («past simple or past continuous») — отдельные листья.
5. **У каждой темы есть «типичные ошибки»** (Cambridge *typical errors*): обязательное поле спецификации.
6. **Один дом для каждой конструкции.** В отличие от плоской v1-ветки (где `modal-verbs`, `determiners`,
   `adjective-order`, `adverb-position`, `either-neither`, relative pronouns встречались в двух местах),
   каждая тема имеет ровно одного родителя; методическая разница форма vs. употребление оформляется
   разными листьями, а не копиями.
7. **Метаязык без практической цели не публикуется как тема** (subject/predicate/object, «common
   mistakes» как раздел): типичные ошибки — свойство темы, а не отдельная ветка.
8. **Название раздела не совпадает с названием листа-потомка.** Cambridge называет и страницу, и тему
   «Participle clauses»; в дереве Eta подраздел, содержащий лист `participle-clauses`, называется
   «Reduced clauses» (id подраздела `reduced-clauses` не меняется), иначе хлебные крошки читаются
   «Participle clauses › Participle clauses». Правило защищено тестом каталога (нет листа с названием
   предка-раздела).

## 7. Сопоставление 9 корневых разделов из задачи с источниками

| Корень Eta | Cambridge | British Council |
|---|---|---|
| Tenses and Aspects | Verbs › Tenses and time | A1–C1 grammar: present/past/future, perfect, continuous |
| Parts of Speech | Adjectives and adverbs; Nouns, pronouns; Prepositions and particles | Reference: Nouns, Pronouns, Adjectives, Adverbials |
| Determiners and Articles | Nouns, pronouns and determiners | Reference: Determiners and quantifiers, Possessives |
| Verb Forms and Structures | Verbs › Verb forms, Verb patterns, Phrasal, Passive, Modal | B1–B2: Passives, Modals, Phrasal verbs |
| Sentence Structure | Words, sentences and clauses (negation, questions, imperatives) | A1–B2: question tags, negation |
| Clauses and Complex Sentences | Words, sentences and clauses (relative, clause types) | B1–C1: relative clauses, participle clauses |
| Conditionals and Unreal Situations | Verbs › Conditionals and wishes | B1–C1: conditionals 0–3, mixed, inversion |
| Reported Speech | Verbs › Using verbs (reporting) | B1–C1: reported speech, reporting verbs |
| Comparison, Linking and Usage | Using English; Easily confused words; comparison clauses | B2–C1: contrasting ideas, emphasis, ellipsis |

Вывод: девять корней из задачи методически разумны и покрывают все ветки Cambridge/BC; изменения
(описаны в design.md, решение D14) — это **перенос** конструкций между разделами для устранения
дублей и **удаление** метаязыковых узлов, а не смена набора корней.

## 8. Виды упражнений (замечание)

Источники различаются: Cambridge — справочник без упражнений; British Council — интерактивные
упражнения внутри уроков; BBC — игры/подкасты. Оценка 8 форматов (Gap Fill, Multiple Choice, Sentence
Transformation, Word Order, Error Correction, Matching, Translation, Sentence Completion) по критериям
педагогической ценности, применимости, автопроверки, сложности генерации, PDF и интерактива — собственная
оценка проекта, приведена в `openspec/changes/166-grammar-catalog/design.md` (решение D15) и после
реализации переносится в документ спецификации типов упражнений.
