---
id: feature
title: Feature
agents:
  - product-owner
  - analyst
  - architect
  - qa-planner
  - developer
  - code-reviewer
  - qa-tester
gates:
  - QG-PRODUCT-BRIEF-STRUCTURE
  - QG-REQUIREMENTS-STRUCTURE
  - QG-DESIGN-STRUCTURE
  - QG-TEST-PLAN-STRUCTURE
  - QG-BUILD
  - QG-TESTS
  - QG-STYLE
  - QG-DIFF-SIZE
  - QG-EXISTING-TEST-CHANGES
  - QG-TEST-REPORT-STRUCTURE
human-checkpoints:
  - product-direction
  - requirements
  - design
  - test-plan
  - residual-risk
  - acceptance
integrations: []
---

## Purpose

Deliver a new or intentionally changed capability. The sponsor decides whether to accept
one candidate with independent evidence of code quality and observable behaviour.

## When to use / When not to use

Use for a change such as letting tutors export progress for the first time. Start with
product framing when value, audience or scope needs a decision. A small change with
agreed intent and boundaries can start at step 2. Use [bug fix](bug-fix.md) to restore an
existing obligation, not to introduce one. Research or documentation alone needs no code.

## Inputs

- Sponsor, task reference, intended audience and outcome, constraints and prior decisions.
  Identify whether a brief applies; supply available product evidence when it does.
- Target repository, fixed pre-change base, conventions, accepted check policy and agreed
  change-document paths. Identify authorised build, test and isolated QA environments.

## Steps

Use steps 1 and 9 only for product-driven work. An existing brief can supply step 1's
result only with its exact passing evidence and sponsor agreement. For a bounded change
without a brief, go from step 8 directly to `acceptance`. Use step 5 only when the project
keeps a separate checklist. Do not write code or tests before `test-plan` approval.

| # | Agent | Inputs | Outputs | Gate(s) | Handoff condition | On failure → |
| --- | --- | --- | --- | --- | --- | --- |
| 1 | product-owner | Initiative, evidence and constraints | Brief comparing alternatives, MVP boundaries, priorities and phased success criteria | QG-PRODUCT-BRIEF-STRUCTURE | Structural pass, then sponsor agreement at `product-direction` | Product Owner corrects the brief; sponsor resolves disputed goals |
| 2 | analyst | Bounded task or agreed brief, baseline behaviour | Requirements with linked acceptance criteria, corner cases and unchanged behaviour | QG-REQUIREMENTS-STRUCTURE | Structural pass, then sponsor approval at `requirements` | Analyst corrects requirements; return product choices to sponsor and step 1 |
| 3 | architect | Passed and approved requirements, project constraints | Design delta, coverage, decisions, risks and ordered breakdown | QG-DESIGN-STRUCTURE | Structural pass against approved requirements, then sponsor approval at `design` | Architect revises design; Analyst and sponsor resolve requirement conflicts |
| 4 | qa-planner | Approved requirements and design, agreed brief if applicable, environment limits | Test plan mapping technical and pre-release business criteria and risks to scenarios; entry and exit conditions | QG-TEST-PLAN-STRUCTURE | Structural pass against approved criteria, then sponsor approval at `test-plan` | QA Planner corrects plan; refer untestable inputs to their authors and sponsor |
| 5 | architect | Approved design breakdown and approved plan | Final checklist referencing agreed automated scenarios | | Checklist reflects both without changing either | Architect corrects list; sponsor and affected author resolve conflicts |
| 6 | developer | Approved requirements, design, plan, applicable checklist, base and check policy | Code, automated scenarios, unit tests and implementation report with pinned machine evidence | QG-BUILD, QG-TESTS, QG-STYLE, QG-DIFF-SIZE, QG-EXISTING-TEST-CHANGES | Complete candidate and report; mandatory checks satisfied or explicitly waived by the sponsor before independent inspection | Developer fixes implementation or evidence; sponsor and input owner resolve upstream conflicts |
| 7 | code-reviewer | Complete base-to-candidate diff, approvals, conventions and implementation report | Independent static review verdict, located findings and notes for testing in final message | | APPROVE or APPROVE WITH FINDINGS; build and tests both PASSED | Developer addresses code or evidence gaps; reviewer completes incomplete review; sponsor adjudicates disputes |
| 8 | qa-tester | Same candidate, implementation evidence, review notes, approved plan and its passing evidence, safe isolated environment and entry checks | Independent execution of the entire plan, including manual cases; evidence and exit verdict in final message | QG-TEST-REPORT-STRUCTURE | Resolve pending risk decisions at `residual-risk`, then require EXIT CRITERIA MET and check the exact final message against the approved plan | QA Tester corrects report or closes it against the sponsor's risk decision; Developer fixes defects; sponsor and QA Planner address disputed expectations |
| 9 | product-owner | Agreed brief, QA report and any sponsor-supplied outcome data | Evidence per business criterion and recommendation to accept, revise or stop | | Recommendation distinguishes measured results from unknowns; sponsor decides at `acceptance` | Product Owner clarifies evidence gaps; sponsor decides on missing data or scope changes |

## Human decision points

For each approval, the sponsor reviews the exact version, machine evidence and open
questions. Approve, return to its author with reasons, or stop. Record the decision and
version separately from the machine verdict.

- `product-direction` (when applicable): weigh evidence, alternatives, exclusions and
  measures before agreeing to the proposed scope.
- `requirements`: confirm observable outcomes, boundaries and edge cases.
- `design`: judge coverage, technical trade-offs, dependencies and compatibility risks.
- `test-plan`: judge coverage, observability, environments and residual risk. Approval
  freezes the plan before implementation.
- `residual-risk` (only when pending): after independent execution, the sponsor reviews
  the QA evidence for the pinned candidate. Before the final QA exit verdict, record which
  residual risks the sponsor accepts, which require correction, or why work stops. Acceptance
  of a risk does not convert an unmet test into a pass. QA Tester records the decision in
  the final message; the caller checks that exact message, rechecking if it was revised.
- `acceptance`: use the candidate, gate records, review, QA, residual risks and applicable
  product recommendation. Accept explicitly, request revision from the responsible owner
  or stop. Unavailable post-release outcomes remain unmeasured, with a reason and date
  for reassessment; QA cannot establish them.

## Required artifacts

Keep the approved requirements, design with breakdown, `test-plan.md`, applicable product
brief and any required final checklist in the project's agreed change documentation,
not installed references. An existing OpenSpec change directory is optional. Identify
all changed source and test paths in the target candidate. Keep the implementation report,
gate evidence, approvals and applicable acceptance recommendation with the step results.
Retain review and QA final messages there, not as files written by the reviewers.

## Completion criteria

All applicable artifacts and approvals are present. Mandatory gates are satisfied or
explicitly waived under their rules. The same complete candidate has an approving review,
independent execution of the whole approved plan with exit criteria met, no unresolved
blocker or required decision, and explicit sponsor acceptance of the result and residual
risk. Product-driven work also has the step 9 recommendation.

## Blockers and escalation

Apply the [gate rules](../quality-gates/README.md) to each pinned revision. Record actual
tool or CI evidence in the step result; use the same fixed base and complete candidate for
both diff checks. Only `PASSED` or a permitted, justified `NOT_APPLICABLE` satisfies a gate.
A missing mandatory verdict stops handoff. Escalate mandatory `BLOCKED` to the sponsor
and prerequisite owner; stop until resolved, never waive it. Return mandatory `FAILED`
to its owner unless an authorised human records `WAIVED-BY-HUMAN: <who> — <why>`.
It remains `FAILED`. Only the sponsor can waive a mandatory failure for the handoff to
independent code review. A waiver does not replace approval prerequisites, make a candidate
green, permit review approval without passing build and tests, or turn a QA failure into
success. Report structure alone proves no scenario passed.

An existing-test `WARN` means advisory `FAILED`. Record this or an advisory `BLOCKED`
without stopping. Forward flagged edits to the Developer for inspection and record the
response, including reasons for retained edits.
Surface blockers and `userDecisionRequired: true` findings to the sponsor with evidence,
options and consequences. Stop affected work. Recheck and obtain fresh approval for
revised inputs and affected downstream documents. After candidate changes, repeat affected
checks, independent review and whole-plan QA; the caller rechecks each replacement message.

## Completion report

Follow the [mandatory report](README.md#completion-report--mandatory-section) even if stopped:

1. **Outcome** — `feature` / Feature, task, start and end timestamps, `COMPLETED`,
   `COMPLETED-WITH-WAIVER` or `STOPPED` with reason. Give base, candidate, artifact paths
   and presence, approvals, each gate's status or absence, evidence, exceptions and waiver
   lines. Separate review verdict, QA exit, business outcomes and recommendation when
   applicable, sponsor decision and open `userDecisionRequired: true` findings.
2. **Metrics table** — Step, Agent, Run reference, Model, Duration, Tokens, LLM cost,
   Tool calls, Turns. Use one row per reported attempt including retries, failures and
   stops. Include totals and known cost subtotals by agent and by model when comparing;
   follow the model's currency, partial total and explained `n/a` rules.
3. **Notes** — deviations, retries and reasons, human decisions, deferred measurements
   and recommendations.
