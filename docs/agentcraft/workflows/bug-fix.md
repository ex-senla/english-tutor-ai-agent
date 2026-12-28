---
id: bug-fix
title: Bug fix
agents:
  - analyst
  - architect
  - qa-planner
  - developer
  - code-reviewer
  - qa-tester
gates:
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
  - expectation
  - correction
  - regression-plan
  - residual-risk
  - closure
integrations: []
---

## Purpose

Correct a confirmed departure from an existing obligation. Show how to distinguish the
fix from the defect and verify that nearby behaviour still works on the same candidate.

## When to use / When not to use

Use when a contract, prior decision or other authoritative evidence establishes what
should already happen. For example, starting an active lesson again must resume it, not
create a duplicate. If the expected result depends on an unresolved product choice, stop
for a sponsor decision. Use [feature](feature.md) for a new obligation. An unconfirmed
symptom without a reliable way to verify a correction is not a completed fix.

## Inputs

- Sponsor, task reference, affected revision, expected behaviour and its authority,
  reported symptom, reproduction steps or trustworthy evidence, and regression boundaries.
  A bounded correction needs no new product brief. Supply any applicable existing brief
  with its structural pass and sponsor agreement.
- Repository, fixed pre-change base, accepted project checks and conventions, agreed
  change-document paths and authorised environments for safe reproduction and isolated QA.

## Steps

Keep the documents proportionate, not optional. Use step 4 only for a separate final
checklist. No test code or fix before `regression-plan` approval. For the lesson example,
a fresh read of lesson identity, count and saved answers can reveal a duplicate even if
the screen looks right.

| # | Agent | Inputs | Outputs | Gate(s) | Handoff condition | On failure → |
| --- | --- | --- | --- | --- | --- | --- |
| 1 | analyst | Symptom, authority, affected revision and evidence | Requirements separating reports, safe observations and assumptions, with linked correction and regression criteria | QG-REQUIREMENTS-STRUCTURE | Structural pass, then sponsor confirms defect, expected result and requirements at `expectation` | Analyst corrects requirements; sponsor resolves conflicting authority or missing confirmation |
| 2 | architect | Passed and approved requirements, baseline code and evidence | Design delta distinguishing supported cause from hypothesis, smallest correction, risks and ordered breakdown | QG-DESIGN-STRUCTURE | Structural pass against approved requirements, then sponsor approval at `correction` | Architect revisits cause or design; Analyst and sponsor resolve behaviour gaps |
| 3 | qa-planner | Approved requirements and design, applicable agreed brief, available observations | Regression-first plan covering technical and applicable pre-release criteria, named risks and nearby behaviour, with entry and exit conditions | QG-TEST-PLAN-STRUCTURE | Structural pass against approved criteria, then sponsor approval at `regression-plan` | QA Planner corrects plan; escalate unobservable outcomes to sponsor and source owner |
| 4 | architect | Approved design breakdown and plan | Final checklist with agreed automated scenario references | | Checklist follows both approvals without changing them | Architect corrects list; sponsor and affected author resolve contradictions |
| 5 | developer | Approved requirements, design, plan, applicable checklist, base and check policy | Demonstrate the regression on the baseline where feasible, then supply focused fix, automated scenarios, unit tests and implementation report with pinned checks | QG-BUILD, QG-TESTS, QG-STYLE, QG-DIFF-SIZE, QG-EXISTING-TEST-CHANGES | Complete candidate and report, baseline limits explained; mandatory checks satisfied or explicitly waived by the sponsor before independent inspection | Developer repairs code, tests or evidence; refer contrary cause evidence to Architect and sponsor |
| 6 | code-reviewer | Full base-to-candidate diff, approvals, conventions and implementation report | Independent static verdict on scope, design and maintainability, located findings and testing notes in final message | | APPROVE or APPROVE WITH FINDINGS; build and tests both PASSED | Developer resolves code or evidence issues; reviewer completes incomplete review; sponsor resolves disputes |
| 7 | qa-tester | Same candidate, implementation evidence, review notes, approved plan and its passing evidence, safe isolated environment and entry checks | Independent execution of the whole plan including manual scenarios; correction and regression evidence and exit verdict in final message | QG-TEST-REPORT-STRUCTURE | Resolve pending risk decisions at `residual-risk`, then require EXIT CRITERIA MET and check the exact final message against the approved plan before `closure` | QA Tester corrects report or closes it against the sponsor's risk decision; Developer fixes defects; sponsor and QA Planner address disputed expectations |

## Human decision points

At each checkpoint, the sponsor reviews the evidence and exact revision, approves it,
returns it to the responsible owner with reasons, or stops. Record each decision separately.

- `expectation`: check the authority, actual versus reported result, evidence of the
  defect, acceptance criteria and unchanged behaviour. Without safe reproduction, require
  credible independent evidence and an agreed way to verify the fix; otherwise stop.
- `correction`: weigh cause evidence, design scope, failure paths and regression risks.
- `regression-plan`: confirm how the plan would expose the original defect and detect
  collateral changes, including any limits on baseline comparison. Approval freezes it.
- `residual-risk` (only when pending): after independent execution, the sponsor reviews
  the QA evidence for the pinned candidate. Before the final QA exit verdict, record which
  residual risks the sponsor accepts, which require correction, or why work stops. Acceptance
  of a risk does not convert an unmet test into a pass. QA Tester records the decision in
  the final message; the caller checks that exact message, rechecking if it was revised.
- `closure`: compare baseline and candidate evidence, gate results, independent review,
  QA exit and remaining risk. Explicitly accept the correction and residual risk, request
  revision or stop. A passing build alone cannot close the defect.

## Required artifacts

Keep approved requirements, design with breakdown, `test-plan.md`, any applicable existing
brief and required separate checklist in the project's agreed change documentation,
separate from installed references. An existing OpenSpec change directory is optional.
Identify the correction and test paths on the candidate. Keep baseline evidence and
limitations, decisions, gate evidence and implementation report with the step results.
Retain review and QA final messages there; neither read-only role writes a report file.

## Completion criteria

The confirmed defect has a focused correction and discriminating regression evidence.
All required artifacts and approvals are present, mandatory gates satisfied or explicitly
waived under their rules, and the same candidate has an approving review and independent
whole-plan QA with exit criteria met. No blocker or required decision remains unresolved.
The sponsor explicitly accepts closure and residual risk.

## Blockers and escalation

Use the [gate rules](../quality-gates/README.md). Record actual tool or CI evidence per
step for pinned inputs, with the same fixed base and complete candidate for both diff
checks. Only `PASSED` or a permitted, justified `NOT_APPLICABLE` satisfies a gate. Missing
mandatory verdicts stop handoff. Escalate mandatory `BLOCKED` to the sponsor and prerequisite
owner; stop until resolved, never waive it. Return mandatory `FAILED` to the owner unless
an authorised human records `WAIVED-BY-HUMAN: <who> — <why>`. It remains `FAILED`.
Only the sponsor can waive a mandatory failure for the handoff to independent code
review. A waiver cannot replace approval prerequisites, make a candidate green, obtain review
approval without passing build and tests or override QA exit. A structurally valid report
can still show that the defect persists.

An existing-test `WARN` means advisory `FAILED`. Record this or an advisory `BLOCKED`
without stopping. Forward flagged edits to the Developer for inspection and record the
response, including reasons for retained edits. Escalate
blockers and `userDecisionRequired: true` findings to the sponsor with evidence, options
and consequences. Pause affected work; do not broaden the fix or weaken a regression.
Recheck and renew approvals for changed inputs and affected downstream documents. After
candidate changes repeat affected checks, independent review and whole-plan QA, including
the original failure. The caller rechecks each replacement report.

## Completion report

Follow the [mandatory report](README.md#completion-report--mandatory-section) even if stopped:

1. **Outcome** — `bug-fix` / Bug fix, task, start and end timestamps, `COMPLETED`,
   `COMPLETED-WITH-WAIVER` or `STOPPED` with reason. Identify authority, affected revision,
   base, candidate, before-and-after evidence and limits, artifact paths and presence,
   approvals, each gate's status or absence, evidence, exceptions and waiver lines. Separate
   review verdict, QA exit, sponsor closure and open `userDecisionRequired: true` findings.
2. **Metrics table** — Step, Agent, Run reference, Model, Duration, Tokens, LLM cost,
   Tool calls, Turns. Use one row per reported attempt including retries, failures and
   stops. Include totals and known cost subtotals by agent and by model when comparing;
   follow the model's currency, partial total and explained `n/a` rules.
3. **Notes** — deviations, retries and reasons, human decisions, remaining uncertainties
   and recommendations.
