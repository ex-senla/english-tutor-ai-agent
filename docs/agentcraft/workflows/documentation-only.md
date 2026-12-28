---
id: documentation-only
title: Documentation only
agents:
  - analyst
gates: []
human-checkpoints:
  - reader-task
  - author-draft
  - independent-read
  - acceptance
integrations: []
---

## Purpose

Give readers an accurate guide to existing behaviour on a named version. A human author
writes the document and an independent human reader checks that the instructions work.

## When to use / When not to use

Use when the reader needs help with an existing task, such as resuming an interrupted
lesson. The only agent contribution is factual discovery about observable behaviour.
Do not use this for new requirements, technical design, a product change or a defect fix.
If the product needs to change, raise a separate proposal; do not document a hoped-for
capability as available.

## Inputs

- Sponsor, task reference, intended reader, reader's starting point and goal, scope,
  authoritative version, source links and permission to inspect relevant evidence safely.
- Agreed documentation path, applicable project documentation checks, named human author
  and a different human reader familiar with the subject and able to follow the steps.

## Steps

Start with `reader-task`. After step 1, the external human handoffs are `author-draft`,
`independent-read` and `acceptance`, in that order. They are not agent runs.

| # | Agent | Inputs | Outputs | Gate(s) | Handoff condition | On failure → |
| --- | --- | --- | --- | --- | --- | --- |
| 1 | analyst | Agreed reader task, version, authorised sources and safe observations | Discovery notes linking observable behaviour, prerequisites and limits to evidence; distinguish reported from confirmed facts | | Human author can trace each consequential claim to the named version without guessing | Analyst corrects discovery gaps; sponsor resolves conflicting sources, missing access or scope |

Discovery does not commission a requirements document or give the Analyst responsibility
for writing the guide. No code, tests, configuration, implementation gates or QA plan
are part of this scenario.

## Human decision points

- `reader-task`: the sponsor checks the audience, intended result, version, target path,
  sources and named participants. Confirm the scope, narrow it or stop before discovery.
- `author-draft`: the named human author uses the notes and sources to write the standalone
  document at the agreed path. Include prerequisites, steps, examples and observable result
  as appropriate. Submit the exact draft for reading or return unsupported claims to the
  Analyst for evidence and the sponsor for scope decisions.
- `independent-read`: the independent human reader follows the instructions safely on the
  named version, checks facts, labels, examples and links against sources, and uses existing
  documentation checks where available. Record the draft revision, evidence, check results
  and limitations. Confirm the reader task succeeds or return located issues to the author.
  Repeat the independent check on the revised document.
- `acceptance`: the sponsor compares the checked document, reader result and changed paths
  with the agreed objective. Accept that revision, request a revision or stop.

## Required artifacts

The human-authored document at the agreed target documentation path is the only required
file. Keep discovery notes, source and version references, the independent reader's result,
applicable check evidence and human decisions in the step result or completion report,
not in installed reference files.

## Completion criteria

The exact document exists, only agreed documentation changed, the independent reader
verified the facts, instructions, links and reader outcome, and the sponsor accepted it.
All required checks and decisions are accounted for, with no unresolved blocker or
required decision. No machine gate applies; a gate waiver cannot substitute for reading.

## Blockers and escalation

Stop affected work for missing authority, unsafe instructions, an unavailable independent
reader, failed required documentation checks or contradictory evidence. Send blockers
and `userDecisionRequired: true` findings to the sponsor with the claim, evidence and
options. Return discovery issues to the Analyst and text or link defects to the human
author. The sponsor can provide prerequisites, agree a narrower task for fresh review or
stop. Do not assign a machine `BLOCKED` verdict to a human decision.

## Completion report

Follow the [mandatory report](README.md#completion-report--mandatory-section) even if stopped:

1. **Outcome** — `documentation-only` / Documentation only, task, start and end timestamps,
   `COMPLETED` or `STOPPED` with reason. Name reader task, version, author, document path,
   presence and revision, changed paths, independent reader, evidence and conclusion,
   sponsor decision and open `userDecisionRequired: true` findings. State no machine gates,
   code review or QA apply; record project documentation checks separately.
2. **Metrics table** — Step, Agent, Run reference, Model, Duration, Tokens, LLM cost,
   Tool calls, Turns. Use one row per reported Analyst attempt including retries, failures
   and stops, never human work. Include totals and known cost subtotals by agent and by
   model when comparing; follow the model's currency, partial total and explained `n/a` rules.
3. **Notes** — deviations, retries and reasons, human decisions, limitations and any
   separate proposals or recommendations.
