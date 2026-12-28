---
id: QG-TESTS
title: Required automated tests run and pass
category: shared
scope: Full automated test suites for the candidate
verification: executable
verifier: executable-command
independent: true
not-applicable-allowed: false
mandatory: true
---

## Purpose

Catch regressions and prevent a filtered, skipped or empty test run from appearing green.

## Applies to

All automated suites required for the implementation candidate. This does not assess the
adequacy of the tests or replace QA execution of the approved test plan.

## Conditions

Pin the required suites, discovery rules, expected tests, permitted exclusions, commands,
fixtures and services from the accepted project configuration and approved test inputs
under the [common evidence rules](README.md). Do not derive the expected set solely from
what the candidate discovers.

## Pass criteria

Every required command exits zero. Every required suite executes at least one test, all
required tests run and pass, and there are no failures, errors or unapproved omissions.
A skip, exclusion or expected failure cannot count as an executed passing test.

## Verification method

Run the prescribed full test commands or reuse an equivalent native CI run. Compare the
runner's discovered, executed, skipped and failed tests with the pinned expectations for
each suite, not just the aggregate exit code.

For example, in a Spring project where `./mvnw -B verify` is the accepted Maven command
for unit and integration tests, check each required module's fresh Surefire and Failsafe
reports (`target/surefire-reports/` and `target/failsafe-reports/`) against its expected
suites. If Spotless is bound to `verify`, its separate check result can also supply
[style evidence](QG-STYLE.md). Use the target's actual bindings, not Maven by default.

- `PASSED`: all criteria met.
- `FAILED`: test failure or error, nonzero test result, missing required suite or test,
  zero executed tests in a required suite, or a required test skipped, filtered out,
  disabled or marked as an expected failure. A successful wrapper does not change this.
- `BLOCKED`: evaluation impossible, e.g. unavailable runner, required service or fixture.

## Required evidence

Identify expected and observed suites and tests by report reference. Give per-suite
executed, passed, failed, errored and skipped counts, reasons and policy references for
exclusions, and the identifiers and diagnostics for failures or omissions.

## On failure

Return failures and omissions to the Developer for investigation and a full rerun. Do not
weaken tests to turn the result green. Escalate a blocker to the sponsor and stop until
the prerequisites are restored.
