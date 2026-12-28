# Skills — catalogue and model

A **skill** is a reusable, self-contained instruction package that an agent loads on demand:
a technique, a convention, a checklist, or stack-specific know-how. Skills are the second
layer of an agent's behaviour, on top of its [contract](../agents/README.md): the contract
says *what the role is responsible for*, skills say *how to do specific kinds of work well*.

## Developer profile

The following skills are assigned to [`developer`](../agents/developer.md). The first
three are general implementation techniques; the others cover Java/Spring Boot and DDD.

| Skill | Technique |
|---|---|
| `implementation-slices` | Locate the code that owns a behaviour and change it in small, verifiable slices. |
| `plan-driven-tests` | Turn approved automated scenarios into deterministic tests with traceable assertions. |
| `change-verification` | Run required checks and capture verification evidence before handoff. |
| `java-readable-code` | Match the target's Java style, use domain names and favour visible dependencies. |
| `spring-module-boundaries` | Place use cases, HTTP adapters and dependencies within existing module boundaries. |
| `spring-data-persistence` | Check query shape, mappings, migrations and transactions. |
| `spring-boot-test-slices` | Use a focused test setup at the approved verification level. |
| `ddd-context-contracts` | Preserve domain ownership and communicate through public contracts. |
| `ddd-aggregates-and-invariants` | Put lifecycle rules and state transitions where their invariants are owned. |
| `ddd-domain-events` | Distinguish business facts, append-only history and post-commit reactions. |
| `ddd-aggregate-persistence` | Preserve identity, ordering and concurrency guarantees across save and restore. |

See `docs/decisions/ADR-0014-developer-java-spring-profile.md` and
`docs/decisions/ADR-0015-developer-ddd-practices.md` in the source repository for evidence
and profile decisions.

## Product Owner profile

These skills are assigned to [`product-owner`](../agents/product-owner.md):

| Skill | Technique |
|---|---|
| `product-discovery-interview` | Turn a requested feature into an evidence-backed user problem. |
| `market-evidence` | Compare alternatives for the same user job, with sources, dates and confidence. |
| `mvp-tradeoffs` | Choose one useful first increment and explain inclusions and exclusions. |
| `business-outcomes` | Define success measurements and distinguish pre-release from post-release evidence. |

The `business-outcomes` skill includes a short hypothetical English Tutor brief. See
`docs/decisions/ADR-0017-product-owner-brief.md` in the source repository.

## Analyst profile

These skills are assigned to [`analyst`](../agents/analyst.md) for bounded tasks and for
detailed analysis of agreed product briefs:

| Skill | Technique |
|---|---|
| `current-behaviour-analysis` | Establish observed versus expected behaviour and regression boundaries. |
| `requirements-clarification` | Resolve behavioural ambiguities and raise decisions to the sponsor. |
| `observable-requirements` | Specify normal behaviour and relevant corner cases without turning them into a design. |
| `requirement-traceability` | Keep stable references from the task to requirements and acceptance criteria. |

The `observable-requirements` skill includes a hypothetical English Tutor bug example. See
`docs/decisions/ADR-0018-analyst-requirements.md` in the source repository.

## Architect profile

These skills are assigned to [`architect`](../agents/architect.md):

| Skill | Technique |
|---|---|
| `architecture-baseline` | Trace the current structure, execution path, dependencies and applicable constraints. |
| `domain-boundary-design` | Decide module ownership, public contracts and where invariants are enforced. |
| `architecture-decisions` | Select a concrete pattern or simpler mechanism and document alternatives and trade-offs. |
| `spring-runtime-design` | Specify Spring dependencies, interaction, validation, failure and transaction behaviour. |
| `design-to-implementation` | Trace requirements to named design elements and ordered steps without writing the QA plan. |

The `design-to-implementation` skill includes a design for the same hypothetical bug as the
Analyst example. See `docs/decisions/ADR-0019-architect-design-profile.md` in the source
repository.

## QA Planner profile

These skills are assigned to [`qa-planner`](../agents/qa-planner.md):

| Skill | Technique |
|---|---|
| `risk-based-test-planning` | Choose verification depth by the impact and likelihood of failure. |
| `observable-test-scenarios` | Turn approved behaviour and boundary cases into scenarios with observable results. |
| `spring-test-level-selection` | Plan focused Java/Spring checks at the level needed to prove the behaviour. |
| `test-plan-traceability` | Map technical and pre-release criteria to scenarios and protect the approved baseline. |

The `test-plan-traceability` skill includes the hypothetical English Tutor test plan for
the Analyst and Architect examples. See `docs/decisions/ADR-0020-qa-planner-test-plan.md`
in the source repository.

## QA Tester profile

These skills are assigned to [`qa-tester`](../agents/qa-tester.md):

| Skill | Technique |
|---|---|
| `qa-scenario-execution` | Independently run the approved cases and report actual responses and state. |
| `qa-test-data-and-evidence` | Use isolated, identifiable fixtures and retain concrete before/after observations. |
| `qa-visual-verification` | Capture the actual UI state under controlled conditions, with relevant non-visual evidence. |
| `qa-defect-reporting` | Provide reproducible expected-versus-actual findings and close the acceptance mapping. |

The `qa-test-data-and-evidence` skill includes an illustrative English Tutor final report
with synthetic inputs and visible per-scenario results. It is not evidence of a real run.
See `docs/decisions/ADR-0021-qa-tester-evidence.md` in the source repository.

## Code Reviewer profile

These skills are assigned to [`code-reviewer`](../agents/code-reviewer.md) for static
review. Use the stack-specific techniques only where applicable in the target.

| Skill | Technique |
|---|---|
| `review-change-in-context` | Trace changed decisions through callers, approved scope and local conventions. |
| `java-code-maintainability-review` | Read Java names, control flow, responsibilities, dependencies and test seams. |
| `spring-domain-boundary-review` | Check Spring invocation paths and ownership of domain rules and state. |
| `actionable-review-findings` | Locate concrete consequences, prioritise findings and reassess fixes. |

The `actionable-review-findings` skill includes a hypothetical English Tutor Java diff
and review, not a QA result. See `docs/decisions/ADR-0022-code-reviewer-maintainability.md`
in the source repository.

## Layout

```
skills/
├── README.md                      # this file
└── <group>/                       # free-form grouping directory (any depth)
    └── <skill-name>/              # one directory per skill; name is the skill id
        ├── SKILL.md               # required: frontmatter + instructions
        ├── examples/              # optional supporting material
        └── templates/             # optional supporting material
```

Rules:

- Every skill is a **directory** that contains exactly one `SKILL.md`. Supporting files
  (examples, templates, reference tables) live next to it, inside the same directory.
- Group directories are **free-form**. They exist to keep the catalogue navigable, not to
  carry meaning. Expected groups are `core/` for stack-independent skills (analysis
  techniques, review checklists, test planning) and per-stack groups such as `java-spring/`,
  but any grouping — by stack, by topic, by role — is allowed, at any depth. The `ddd/`
  group covers modelling techniques independent of the Java/Spring implementation.
- The **skill name is the directory name**, not the group path. Skill names are therefore
  globally unique across the whole `skills/` tree. Two skills with the same directory name
  in different groups are an error.

## Format

Skills follow the **Agent Skills specification** unchanged. `SKILL.md` starts with a flat
YAML frontmatter and continues with free-form Markdown instructions:

```markdown
---
name: domain-modeling
description: Builds a domain model (entities, value objects, aggregates, invariants) from requirements. Use before designing persistence or APIs for a new bounded context.
---

# Domain modeling

<instructions the agent follows when the skill is active>
```

Frontmatter fields:

| Field | Required | Rule |
|---|---|---|
| `name` | yes | lowercase letters, digits and hyphens (`kebab-case`); **must equal the directory name** |
| `description` | yes | one or two sentences: **what the skill does** and **when to apply it**; this is the text the agent platform shows when deciding whether to load the skill, so it must be specific |

No other fields are required. Keep the frontmatter flat (scalars and lists only — see the
storage rule in `ADR-0008`, `docs/decisions/ADR-0008-markdown-flat-yaml-frontmatter.md`);
nested YAML is not supported by the validator.

The body is written for the agent, in English, and should be actionable: steps, rules,
examples, anti-patterns. A skill must not redefine a role's responsibilities or boundaries —
those belong to the agent contract. A skill must not reference platform-specific tools,
escalation mechanisms or install paths; it has to stay valid on any platform that can run
the contract.

## Installation

`setup.sh` copies skill directories from `skills/**` into the target repository's skills
location for the chosen platform, preserving the directory structure. See the
[platform documentation](../platforms/README.md) for each implementation's destination
and discovery behaviour.

## Assignment to agents

A skill is assigned to an agent **by name only**, and only in the **platform adapter** layer.
The core contract's `Assigned Skills` section explains the intent of each assignment or
states that the role has none. It does not configure assignments in frontmatter.

Assignment is **explicit and exclusive**: every platform adapter disables inheritance of the
host project's skills, so an agent receives *exactly* the skills listed for it — nothing from
the target repository, nothing from other agents, nothing by accident. If a skill is not
named, the agent does not have it. This is deliberate: an agent's capabilities must be
readable from its definition, not discovered at run time.

Consequences:

- Adding a skill to an agent is a one-line change in the platform adapter, plus a review of
  whether the contract's `Assigned Skills` section still describes the intent.
- Removing or renaming a skill directory requires updating every adapter that names it; the
  validator rejects references to missing skills.
- The same skill may be assigned to several agents (e.g. a review checklist shared by
  `code-reviewer` and `qa-tester`).

How assignment is expressed per platform is the platform's concern — see
[`platforms/README.md`](../platforms/README.md), responsibility (2).

## What the validator checks

`tests/validate.mjs` reports the skills checks as **N/A** while no `SKILL.md` exists. As soon
as the first skill is added, the following checks become mandatory and must pass:

1. Every `skills/**/SKILL.md` has a parseable flat frontmatter with `name` and `description`.
2. `name` equals the directory that contains `SKILL.md`, and is `kebab-case`.
3. `description` is non-empty.
4. No two skills share the same `name` anywhere in the tree.

The validator also checks that each explicit adapter skill list is non-empty, references
known skills, and contains no duplicates. Omit the list for an unassigned role.
Run the checks with `bash tests/run.sh`.

## How to add a skill

1. Choose or create a group directory under `skills/`.
2. Create `skills/<group>/<skill-name>/SKILL.md` with `name: <skill-name>` and a specific
   `description`.
3. Write the instructions; add `examples/` or `templates/` next to `SKILL.md` if useful.
4. Assign the skill by name in each relevant platform adapter and document the intent in
   the agent's `Assigned Skills` section.
5. Run `bash tests/run.sh`; fix any `FAIL` lines.

## What is deferred

- Review of remaining prior skills before deciding whether to migrate them.
