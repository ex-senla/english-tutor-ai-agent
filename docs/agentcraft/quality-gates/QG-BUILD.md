---
id: QG-BUILD
title: Required build succeeds
category: shared
scope: Full project build for the candidate
verification: executable
verifier: executable-command
independent: true
not-applicable-allowed: false
mandatory: true
---

## Purpose

Catch compilation, assembly and packaging failures before independent review and QA.

## Applies to

The complete implementation candidate, including all targets required by the project.

## Conditions

Pin the build entry points, targets, required outputs, toolchain and environment using the
[common evidence rules](README.md). The candidate and required dependencies must be available.

## Pass criteria

Every required build command exits zero, every required target succeeds and the expected
outputs are present for this candidate. An empty or skipped build does not pass.

## Verification method

Run the project's prescribed build (for example `make build` only if that is the accepted
entry point), or use the equivalent native CI job. Compare the exit codes, target results
and output list against the pinned build definition.

- `PASSED`: all criteria met.
- `FAILED`: build error, required target omitted or unsuccessful, or expected output missing,
  even if a wrapper reports success.
- `BLOCKED`: the build cannot be evaluated, e.g. unavailable toolchain or environment.

## Required evidence

Include the required and observed targets, output paths or artifact references, and the
build summary or first failing target and diagnostic. A build result alone does not prove
that tests or style checks ran.

## On failure

Return build failures to the Developer for correction and verification on the revised
candidate. Report a blocker to the sponsor and stop pending the missing prerequisite.
