---
id: QG-DIFF-SIZE
title: Candidate stays within the pilot diff budget
category: shared
scope: Full change from pinned base to candidate
verification: executable
verifier: executable-command
independent: true
not-applicable-allowed: false
mandatory: true
---

## Purpose

Limit the amount of changed text presented for one independent review.

## Applies to

The entire candidate across all commits and paths, including tests, documentation,
generated files and lockfiles. There is no per-commit allowance or file-count limit.

## Conditions

Use the [pinned snapshots](README.md) from the repository root with Git and AWK available.
Use the same Git version and accepted diff configuration and attributes for repeat runs.

## Pass criteria

The sum of Git additions and deletions is **at most 500 lines**. Replacing a line costs
two. Count a detected rename once with its reported edits; a pure rename costs zero lines.
File count is informational only.

## Verification method

Example in Bash with full object ids in `BASE` and `CANDIDATE`. Git quotes unusual paths
in this format, so one `--numstat` record occupies one line. Sum the first two fields only.

```bash
(
  set -o pipefail
  export LC_ALL=C
  if ! summary=$(
    git diff --no-color --no-ext-diff --no-textconv --ignore-submodules=none \
      --diff-algorithm=myers --no-indent-heuristic --find-renames=50% -l0 \
      --numstat "$BASE" "$CANDIDATE" -- |
    awk -F '\t' '
      NF < 3 || $1 !~ /^[0-9]+$/ || $2 !~ /^[0-9]+$/ { invalid = 1; next }
      { added += $1; deleted += $2 }
      END {
        if (invalid) exit 2
        total = added + deleted
        status = (total > 500 ? "FAILED" : "PASSED")
        printf "%s added=%.0f deleted=%.0f total=%.0f files=%d\n", status, added, deleted, total, NR
      }'
  ); then
    echo 'BLOCKED: Git comparison failed or line counts unavailable' >&2
    exit 2
  fi
  printf '%s\n' "$summary"
  case $summary in
    PASSED*) exit 0 ;;
    FAILED*) exit 1 ;;
    *) echo 'BLOCKED: invalid summary' >&2; exit 2 ;;
  esac
)
```

The subshell returns **0** for `PASSED` (0 through 500), **1** for `FAILED` (501 or
more), or **2** for `BLOCKED`. Discard partial counts on error. Unavailable objects and
unmeasurable records such as binary `-` counts block evaluation rather than count as zero.

## Required evidence

Give both object ids, Git version, additions, deletions, total, file count and pilot limit,
or the failing diagnostic and affected paths if measurement is impossible.

## On failure

Return the totals to the Developer to reduce or split the work into separately reviewable
changes. Recheck the full next candidate; extra commits alone do not reset the budget.
Escalate a blocker to the sponsor and stop pending a reliable comparison.
