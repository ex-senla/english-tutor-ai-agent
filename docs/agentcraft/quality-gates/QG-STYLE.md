---
id: QG-STYLE
title: Configured style checks pass
category: shared
scope: Project lint and formatting checks for the candidate
verification: executable
verifier: executable-command
independent: true
not-applicable-allowed: true
mandatory: true
---

## Purpose

Detect violations of the project's enforced style without relying on reviewer taste.

## Applies to

The implementation candidate and every path covered by the project's style policy.

## Conditions

Pin the required lint and formatting checks, options, rulesets, covered paths and failure
thresholds from accepted project policy under the [common evidence rules](README.md).
Use check mode, not a command that silently rewrites the candidate.

## Pass criteria

Every configured check runs for its required scope and exits zero with no violations at
or above the policy's failure threshold. No required check is disabled or skipped.

## Verification method

Run the prescribed check commands (for example `make lint` where defined), or reuse the
equivalent native CI results. Compare the executed checks, scope and diagnostics with the
pinned policy. Apply the exception below only when no style check is configured.

- `PASSED`: all criteria met.
- `FAILED`: a style check fails, exceeds the permitted violations or omits required checks
  or paths, even if an enclosing job exits zero.
- `BLOCKED`: policy cannot be established or evaluation is impossible, e.g. required
  checker or environment unavailable.

## Required evidence

Give the expected and executed checks, ruleset references, checked scope, violation counts
and failing diagnostics, or the policy evidence for the exception below.

## On failure

Send violations or omissions to the Developer for correction and rechecking. Escalate a
blocker to the sponsor and stop rather than treating a missing tool as an exemption.

## When NOT_APPLICABLE

Only when the accepted project policy genuinely configures no style check. Cite the
policy revision and configuration inspected and record that reason. A candidate deleting
configuration, a skipped job or an unavailable checker does not qualify.
