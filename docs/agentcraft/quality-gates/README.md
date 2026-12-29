# Quality Gates — model and library

A **Quality Gate (QG)** is a named, deterministic check with a pass criterion and required
machine evidence. No language model, reviewer or author decides whether the criterion is
true. AgentCraft supplies definitions, not a runner. A person can run the commands locally
or use the target project's existing CI results.

## Product brief

When a product brief is required, the [Product Owner](../agents/product-owner.md) reports
[QG-PRODUCT-BRIEF-STRUCTURE](QG-PRODUCT-BRIEF-STRUCTURE.md) **before sponsor approval**.
This mandatory check covers the brief's sections, scope and success-criteria table. It
requires no test plan. The sponsor judges the proposal; passing the check neither approves
the scope nor establishes that any business outcome has been achieved.

## Requirements

When a requirements document is expected, the [Analyst](../agents/analyst.md) reports
[QG-REQUIREMENTS-STRUCTURE](QG-REQUIREMENTS-STRUCTURE.md) **before sponsor approval**.
This mandatory check covers the sections, scope boundaries and links from acceptance
criteria to requirements. It needs no product brief, design or test plan. It cannot
establish that the requirements are correct or that all corner cases are covered.

## Design

When a design is required, the [Architect](../agents/architect.md) reports
[QG-DESIGN-STRUCTURE](QG-DESIGN-STRUCTURE.md) before sponsor approval of the design.
This mandatory check uses only the approved requirements and the candidate design. It checks
sections and references through coverage and breakdown, not whether the design is sound or
ready for approval. It requires no product brief or test plan.

## Test plan

The [QA Planner](../agents/qa-planner.md) reports
[QG-TEST-PLAN-STRUCTURE](QG-TEST-PLAN-STRUCTURE.md) before sponsor approval of a required
plan. This mandatory check uses the approved requirements, the candidate plan and, when
applicable, the approved product brief. It checks plan structure and traceability to
technical criteria, pre-release business criteria and named risks. Approved design is a
planning prerequisite, not a checker input. Passing the gate does not establish testability
or sufficient coverage, and does not approve the plan.

## Implementation handoff

Use these shared checks on the same complete candidate **before independent code review
and QA**. The Developer reports the verdicts and evidence in the implementation report.

| Gate | Check | Effect |
|---|---|---|
| [QG-BUILD](QG-BUILD.md) | Required project build succeeds | Mandatory |
| [QG-TESTS](QG-TESTS.md) | Full required automated suites run and pass | Mandatory |
| [QG-STYLE](QG-STYLE.md) | Configured style checks pass | Mandatory; justified `NOT_APPLICABLE` only if not configured |
| [QG-DIFF-SIZE](QG-DIFF-SIZE.md) | At most 500 added plus deleted lines across the whole change | Mandatory pilot; file count informational |
| [QG-EXISTING-TEST-CHANGES](QG-EXISTING-TEST-CHANGES.md) | No existing test file modified, renamed or deleted | Advisory; `WARN` on a match |

A small, green change may still be wrong. The Developer reconsiders flagged test changes
and explains any retained edits. The [Code Reviewer](../agents/code-reviewer.md) reads
these records and statically assesses maintainability, design and scope, including changed
tests as code. The QA Tester independently verifies behaviour against the approved plan.
Neither review judgements nor human approvals are machine gates. Passing the gates is not
acceptance.

A [workflow](../workflows/README.md) step references gates by id in its `Gate(s)` column;
it does not define or own a private copy. [Agent contracts](../agents/README.md) describe
responsibility for the work, not the order of steps. No scenario file is needed to use
these checks.

## Independent QA report

After independent QA, when a [QA Tester](../agents/qa-tester.md) final report is expected,
[QG-TEST-REPORT-STRUCTURE](QG-TEST-REPORT-STRUCTURE.md) is mandatory. The caller may check an
unchanged temporary Markdown copy of that message against the exact approved plan. The
check covers the report's sections, scenario rows, and local evidence and finding
references. It is not an implementation handoff check and does not validate test quality
or evidence, judge the outcomes, or approve the candidate.

## Inputs and evidence common to all gates

- **Pin the candidate.** Identify the exact revision or reproducible snapshot including all
  proposed files. For both diff gates, use the same fixed pre-change base and candidate
  (full Git commit or tree object ids in `BASE` and `CANDIDATE`). Compare the two trees
  directly, not just the last commit, index or working tree. Include proposed untracked
  files in the snapshot. If either endpoint is unknown or incomplete, report `BLOCKED`.
- **Pin the policy.** Take commands, targets, suites, expected checks, path rules, options
  and prerequisites from a recorded, accepted project configuration or approved revision
  of it. A candidate cannot redefine its own checks. Missing or ambiguous rules that
  prevent evaluation mean `BLOCKED`, not a reduced scope chosen by the author.
- **Record provenance.** For each gate give its id, status, candidate, applicable base,
  policy reference, exact command and options or equivalent job definition, environment,
  exit or tool result and relevant output or stable evidence link. For `BLOCKED`, give the
  missing prerequisite or diagnostic instead of inventing a result. Keep this with the
  work or step result, not in a separate tracking file.
- **Reuse only equivalent evidence.** An approved local or CI run may prove multiple gates
  if it identifies the same inputs and demonstrates each required check separately. A job
  badge, a successful wrapper exit alone or a filtered run is not proof. Repeat checks
  whose revision, scope, configuration or environment no longer matches.

## Fields of a gate entity (`quality-gates/QG-<NAME>.md`)

Flat YAML frontmatter. All fields are required except the conditional `owner`.

| Field | Values | Meaning |
|---|---|---|
| `id` | `QG-<NAME>` | Uppercase letters and digits in hyphen-separated segments; equals the file name without `.md` |
| `title` | text | Human-readable name |
| `category` | `agent-specific` \| `shared` | Checks one role's output or a change regardless of producer |
| `scope` | text | Object inspected |
| `owner` | agent id | Producing role, required for `agent-specific`, absent for `shared`; not the sponsor or verifier |
| `verification` | `executable` \| `automated` | Command with exit and output mapping or tool with machine-readable results |
| `verifier` | `executable-command` \| `tool:<name>` | Command for `executable` or named tool for `automated` |
| `independent` | `true` \| `false` | Whether evidence must be independent of the producer's discretion (rule 7) |
| `not-applicable-allowed` | `true` \| `false` | Whether a justified `NOT_APPLICABLE` is permitted |
| `mandatory` | `true` \| `false` | Whether an unsatisfied gate blocks handoff unless explicitly waived |

## Body sections of a gate entity

Use these non-empty `##` headings in order, with the last one only where indicated.

| Section | Content |
|---|---|
| `Purpose` | Defect or risk addressed |
| `Applies to` | Artifacts or changes inspected |
| `Conditions` | Required inputs and prerequisites |
| `Pass criteria` | Exact yes/no conditions for `PASSED` |
| `Verification method` | Command or tool, scope and mapping of machine results to statuses |
| `Required evidence` | Gate-specific facts in addition to the common evidence above |
| `On failure` | Handling of `FAILED` and `BLOCKED`, including who receives findings |
| `When NOT_APPLICABLE` | Present if and only if `not-applicable-allowed: true`; exhaustive cases and required justification |

## Statuses

| Status | Meaning |
|---|---|
| `PASSED` | All pass criteria verified true, evidence attached |
| `FAILED` | At least one criterion verified false, or a claimed result lacks required evidence |
| `BLOCKED` | Evaluation impossible, e.g. unavailable environment, missing input or verifier error |
| `NOT_APPLICABLE` | Gate permits it, an explicit exception matches and the reason is recorded |

`WARN` is diagnostic output, not a fifth status. A match in `QG-EXISTING-TEST-CHANGES`
means `FAILED` with a non-blocking finding. **Mandatory** determines whether a verdict
blocks progression, not whether the criterion is true. Record advisory failures and
blockers too; neither requires a waiver.

## System rules

1. **Absence of a check is not success.** An unevaluated gate has no status. Never infer a
   pass from silence, elapsed time or a person's assertion.
2. **Escalate a mandatory `BLOCKED` to a human.** Report the reason and stop. A blocked
   check is not a failure that can be waived.
3. **A mandatory gate cannot be skipped.** It is satisfied only by `PASSED` or a permitted,
   justified `NOT_APPLICABLE`. Producing the step's output alone is insufficient.
4. **A mandatory `FAILED` blocks progression** unless an authorised human explicitly
   waives the failure (rule 6).
5. **No pass without evidence.** The gate's `Required evidence` is part of the verdict.
   A claimed pass without it is `FAILED`.
6. **Only a human can waive a mandatory failure.** Record `WAIVED-BY-HUMAN: <who> — <why>`
   with the work, e.g. in the completion report or decision log. The gate remains `FAILED`.
7. **Independence concerns the evidence, not who starts the command.** With
   `independent: true`, require actual machine execution with approved provenance bound to
   the checked revision. The author may run and relay the result, not substitute a
   discretionary self-verdict. Even `false` does not permit a subjective check.

## Findings — the report format

Agents report gate results and review observations as **findings**. A finding describes
an issue; it does not prescribe a workflow or replace the gate's verdict.

| Field | Values | Meaning |
|---|---|---|
| `severity` | `critical` \| `major` \| `minor` \| `info` | Impact if left unresolved |
| `category` | free text, e.g. `correctness`, `security`, `tests` | Kind of problem |
| `blocking` | `true` \| `false` | Whether the finding itself blocks progression |
| `userDecisionRequired` | `true` \| `false` | Whether resolving it requires a human decision |
| `recommendation` | text | Concrete action to resolve it |
| `resolution` | `open` \| `fixed` \| `accepted` \| `rejected` | Current state; `accepted` and `rejected` require a human and a reason |

Reference locations precisely: file and line, artifact section or scenario id. A `PASSED`
gate may carry minor or informational non-blocking observations, never a failed criterion.
A blocking defect on a mandatory gate means `FAILED`; a fix requires re-evaluation. Never
downgrade severity to avoid a failure; mark disputed severity `userDecisionRequired: true`.
