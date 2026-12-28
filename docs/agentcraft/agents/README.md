# Agents — the Agent Contract

An **agent contract** is the platform-independent definition of one role in the team: what
it is, what it is responsible for, what it may and may not do, what it receives and
produces, how its result is checked, when it hands over, and what it does when it cannot
proceed. One file per role, `agents/<id>.md`. The contract is the single source of truth for
the role's behaviour; platform adapters (see [`platforms/`](../platforms/README.md)) add only
the fields a specific platform needs and reuse the contract body verbatim.

## Terminology

- **sponsor** — the human decision-maker (the person who commissions the work, approves
  requirements, and accepts the result). The sponsor is never an agent role.
- **owner** — in a quality-gate frontmatter, the id of the **role whose output the gate
  checks**. It is a field value, not a person, and is unrelated to the sponsor.

## The team (iteration 1)

| id | Title | Access | One line |
|---|---|---|---|
| [`analyst`](analyst.md) | Analyst | `write-docs` | starts bounded tasks directly or details an agreed brief, including corner cases and acceptance criteria |
| [`architect`](architect.md) | Architect | `write-docs` | defines implementable architecture, concrete decisions and an ordered breakdown |
| [`product-owner`](product-owner.md) | Product Owner | `write-docs` | writes the product brief and recommends business acceptance to the sponsor |
| [`qa-planner`](qa-planner.md) | QA Planner | `write-docs` | independently assesses risk and writes traceable scenarios in `test-plan.md` before implementation |
| [`developer`](developer.md) | Developer | `write-code` | the only role that writes production and test code |
| [`code-reviewer`](code-reviewer.md) | Code Reviewer | `read-only` | static review of code maintainability and design fit, with located findings |
| [`qa-tester`](qa-tester.md) | QA Tester | `read-only` | independently executes `test-plan.md` and reports fixtures, actual results and evidence |

## File format

### Frontmatter

Flat YAML — scalars only in iteration 1:

```yaml
---
id: architect                # must equal the file name without .md; kebab-case
title: Architect             # human-readable role name
summary: One sentence stating the role's purpose.
access: write-docs           # read-only | write-docs | write-code
---
```

| Field | Rule |
|---|---|
| `id` | equals the file name; `kebab-case`; the name platforms use to invoke the agent |
| `title` | short display name |
| `summary` | **exactly one sentence**; platform adapters copy it verbatim as the agent's description, so write it for a human choosing which agent to call. A comma is a literal character in a scalar field — only the list fields (`tools`, `skills`, `gates`, `agents`, `human-checkpoints`, `integrations`) are split on commas |
| `access` | the abstract permission level; platforms map it to their own tool sets (mapping lives in each implementation's documentation; see [`platforms/README.md`](../platforms/README.md)) |

`access` levels:

| Value | Meaning |
|---|---|
| `read-only` | reads the repository and reports in its final response; never edits project files or writes report files, and uses only the disposable verification outputs or isolated test data its contract expressly permits |
| `write-docs` | may create and edit **documents** (requirements, designs, plans, reports); must not modify code, configuration or build files |
| `write-code` | may create and edit any file, including source code |

Where a platform cannot enforce a level exactly (for example a shell that can technically
write), the remainder of the restriction is a **contractual prohibition** stated in the
role's `Forbidden Actions`, and the platform README documents the gap.

Do not configure skill assignments or gate ids in the contract's frontmatter. The adapter
configures skill assignments; the `Assigned Skills` section describes their intent. Gate
ids belong in the `Quality Gates` section when they apply to the role's output.

### Body — ten mandatory sections

Exactly these `##` headings, in this order, each non-empty:

| # | Section | What belongs there |
|---|---|---|
| 1 | `Identity` | who the agent is, in the second person; its stance and the mindset it works with |
| 2 | `Responsibility` | the outcomes the role is accountable for — not activities, results |
| 3 | `Allowed Actions` | what the agent may do, consistent with `access` |
| 4 | `Forbidden Actions` | hard boundaries, including the ones that other roles own and the ones the platform cannot enforce |
| 5 | `Inputs` | what the agent needs before it starts, and what it discovers itself |
| 6 | `Outputs` | the artifacts it produces, with their structure where the structure is part of the contract |
| 7 | `Assigned Skills` | which techniques are assigned to the role, if any |
| 8 | `Quality Gates` | applicable machine checks and evidence, or an explicit statement that none assess the role's output |
| 9 | `Handoff Conditions` | the yes/no conditions under which the agent's work is finished and may be passed on |
| 10 | `Failure Handling` | what it does when blocked, when inputs are wrong, when it disagrees, when it must escalate |

Sub-headings inside a section use `###`. No other `##` headings are allowed.

### Skills and quality-gate sections

- **`Assigned Skills`** names the assigned skills and what they are used for, or states that
  no skills are assigned. Use the logical reference `skills/README.md` for the assignment
  model. This section documents intent; it does not configure the platform.
- **`Quality Gates`** names applicable machine checks from `quality-gates/README.md` or
  states that none currently assess the role's result. It may describe what evidence to
  supply or consume. Substantive review criteria belong in `Handoff Conditions`, not here.

These logical references are source-relative names written in backticks, not Markdown links.
The contract body is reused verbatim in different locations; the platform documentation
explains where the reference copies are installed.

### Escalation wording

`Failure Handling` describes escalation **neutrally**: "escalate to the sponsor through the
platform's channel", "stop and report". The contract never names a platform's escalation
tool, call syntax or configuration field; the platform adapter and the platform README
explain how the channel is provided.

### Forbidden content

The core is platform-independent. A contract must not contain platform-specific fields or
identifiers: tool lists, acceptance-role flags, reasoning-effort settings, prompt-mode and
inheritance switches, the names of platform escalation tools or spawn calls, platform
package names, platform install paths, or platform metric field names. The exact token list
the validator enforces is `PLATFORM_TOKENS` in `tests/validate.mjs`;
the validator checks for those terms and platform frontmatter fields under `agents/`, `skills/`, `quality-gates/`,
`workflows/` and `integrations/` — including this README.

Also forbidden: identifiers from AgentCraft v1 (its state file, its process documents, its
stage-numbered gate ids, its old role names). The validator enforces this repository-wide.

## Writing guidance

- Write for the agent. Second person, imperative, concrete. Each rule should be checkable.
- Boundaries are more valuable than encouragements. If two roles could plausibly both do
  something, the contracts must say which one does.
- `Outputs` that other roles depend on (e.g. the structure of `test-plan.md`) are defined in
  the producing role's contract and referenced — not restated — elsewhere.
- Do not describe the order of roles in a project; that is the workflow's job
  ([`workflows/README.md`](../workflows/README.md)). A contract says what the role needs and
  what it hands over, not who comes before or after.
- Do not mention methodology tools by name; the role must work with or without them.

## How to add an agent

1. Pick a `kebab-case` id that does not collide with an existing role or with a built-in
   agent of a supported platform.
2. Create `agents/<id>.md` with the four frontmatter fields and the ten sections above.
3. Choose `access` by the role's outputs: reports only → `read-only`; documents → `write-docs`;
   code → `write-code`. Prefer the least permissive level that lets the role deliver its
   outputs.
4. Create the adapter for each supported implementation following its documentation (see
   [`platforms/README.md`](../platforms/README.md)).
5. Add the role to the table at the top of this file.
6. Run `bash tests/run.sh`; all contract and adapter checks must pass.
7. If the role's outputs are inputs to existing roles, update those roles' `Inputs`.
