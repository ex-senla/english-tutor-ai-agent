---
id: market-research
title: Market research
agents:
  - product-owner
gates:
  - QG-PRODUCT-BRIEF-STRUCTURE
human-checkpoints:
  - research-scope
  - compile-note
  - independent-challenge
  - sponsor-decision
integrations: []
---

## Purpose

Answer a bounded market question with a source-backed comparison of realistic alternatives,
including the current workaround and doing nothing. Distinguish what the evidence supports
from what remains uncertain. Recommend a product direction only when requested.

## When to use / When not to use

Use to compare how a particular audience can do a job, for example how independent tutors
share progress today. Choose **evidence only** for a comparative note or **product brief**
when the sponsor wants a proposed direction and success measures. Neither mode delivers
code, runs QA, proves demand or commits the sponsor to building a feature.

## Inputs

- Sponsor, task reference, decision question, audience and situation, geography, date
  range, comparison criteria, available authorised sources and time budget.
- Requested mode, agreed project documentation path and named independent human reader.
  For evidence only, name a different human compiler. For a brief, supply product goals,
  constraints, prior decisions and any available measurement evidence.

## Steps

At `research-scope` agree the mode before step 1. In evidence-only mode, go from step 1
to the external human `compile-note` handoff; omit step 2 and its gate. In brief mode,
go from step 1 to step 2 without compiling a separate note. Both routes require
`independent-challenge` before `sponsor-decision`.

| # | Agent | Inputs | Outputs | Gate(s) | Handoff condition | On failure → |
| --- | --- | --- | --- | --- | --- | --- |
| 1 | product-owner | Agreed question, segment, criteria, sources and time budget | Discovery comparison using market-evidence, with dated support, uncertainties and gaps | | Claims are traceable and comparable for the same user job; hand to human compiler or proceed to brief | Product Owner revisits unsupported comparisons; sponsor resolves scope, access or budget limits |
| 2 | product-owner | Brief mode only: comparison, constraints and product goals | Product brief with alternatives, proposed direction, MVP boundaries, priorities, phased measures, risks and decisions | QG-PRODUCT-BRIEF-STRUCTURE | Structural pass for this brief, then independent human challenge before sponsor agreement | Product Owner corrects and rechecks brief; return evidence defects to step 1 and disputed goals to sponsor |

For each consequential claim record the source, evidence date, relevant market or segment,
observation, confidence and reason. Separate advertised capability from demonstrated use,
preference or adoption. Identify inference, conflicting sources and missing evidence;
not finding a capability does not prove its absence.

## Human decision points

- `research-scope`: the sponsor confirms the question, breadth, sources, budget and whether
  a product recommendation is wanted. Agree the mode, revise the request or stop.
- `compile-note` (evidence only): the named human compiler turns discovery into a standalone
  comparative note at the agreed path. Include limitations and unresolved questions, not
  an invented brief, baseline or success metric. Submit for challenge or return factual
  gaps to the Product Owner. The Product Owner's discovery contribution is not authorship
  of this note.
- `independent-challenge`: a human independent of the author and compiler checks the exact
  note or brief against the sources, dates, segment and plausible counterexamples. Record
  supported conclusions, overclaims and gaps. Accept for decision or return corrections
  to the compiler or Product Owner. Repeat challenge on any revision.
- `sponsor-decision`: review the challenged comparison, limits and, in brief mode, the
  structural pass and proposed trade-offs. Accept the evidence-only note or agree the
  brief, request more evidence or revision, or stop without agreement. Acceptance can end
  the inquiry with no further action. Any product work requires a separate decision.

## Required artifacts

In the project's agreed documentation area, separate from installed references, keep
**one** deliverable: the human-compiled comparative note for evidence only, or the Product
Owner's product brief in brief mode. Keep discovery evidence, independent challenge,
applicable machine result and sponsor decisions with the step results or completion report.

## Completion criteria

The chosen artifact is present, traceable to dated evidence, independently challenged and
explicitly accepted by the sponsor, with no unresolved blocker or required decision.
Evidence only has no machine gate. For a brief, the mandatory gate is subject to the
[gate rules](../quality-gates/README.md); the Product Owner also requires a structural
pass before submitting for sponsor agreement. Completion says nothing about adoption.

## Blockers and escalation

Send blockers and `userDecisionRequired: true` findings to the sponsor with sources,
uncertainty, options and implications. Stop affected work for missing essential evidence,
unresolved scope, unavailable independent challenge or an exhausted budget; the sponsor
can narrow the question, authorise further work or stop. Never convert gaps into facts.

For a brief, record the actual machine result and evidence for the exact revision.
A missing verdict stops handoff. Escalate `BLOCKED` to the sponsor and prerequisite owner;
stop until resolved, never waive it. Return `FAILED` to the Product Owner for correction
and recheck. An authorised human's `WAIVED-BY-HUMAN: <who> — <why>` leaves `FAILED`
unchanged and cannot supply the required pass or sponsor agreement. Recheck a revised
brief before renewed challenge and decision.

## Completion report

Follow the [mandatory report](README.md#completion-report--mandatory-section) even if stopped:

1. **Outcome** — `market-research` / Market research, task, start and end timestamps,
   `COMPLETED` or `STOPPED` with reason. Identify question, mode, period, segment, artifact
   path, presence and revision, author or compiler, evidence limits, independent challenge,
   sponsor decision and open `userDecisionRequired: true` findings. Give the brief gate's
   status or absence, evidence and any waiver line; in evidence-only mode explain why no
   verdict was expected. No code review or QA applies.
2. **Metrics table** — Step, Agent, Run reference, Model, Duration, Tokens, LLM cost,
   Tool calls, Turns. Use one row per reported Product Owner attempt including retries,
   failures and stops, never human work. Include totals and known cost subtotals by agent
   and by model when comparing; follow the model's currency, partial total and explained
   `n/a` rules.
3. **Notes** — deviations, retries and reasons, human decisions, unanswered questions and
   any agreed next research or separate product decision.
