---
id: QG-EXISTING-TEST-CHANGES
title: Warn on changes to existing test files
category: shared
scope: Test files present at the pinned base
verification: executable
verifier: executable-command
independent: true
not-applicable-allowed: false
mandatory: false
---

## Purpose

Draw attention to existing tests that may need reconsideration. A path match says nothing
about the relevance, correctness or strength of a test.

## Applies to

Modifications (including file-type changes), renames and deletions of files classified as
tests at the base. New files alone do not trigger this warning.

## Conditions

Use the same [pinned snapshots and policy](README.md) as the size check. Pin the project's
base-relative test path rules before comparison, including all test roots and naming
conventions. An unknown test layout is not evidence that no tests changed.

## Pass criteria

No modified, renamed or deleted path was an existing test file at the base.

## Verification method

Example in Bash from the repository root for a project whose test files are exactly those
under `tests/` or any `src/test/`. Substitute the accepted project patterns in `case`.
Compare the full trees before matching **old** paths, so moving a test outside its test
root still warns. Git reports a move below the rename threshold as deletion plus addition;
the deletion still matches. Read NUL-delimited paths, including spaces, tabs and newlines.

```bash
(
  set -o pipefail
  export LC_ALL=C
  git diff --no-color --no-ext-diff --no-textconv --ignore-submodules=none \
    --diff-algorithm=myers --no-indent-heuristic --find-renames=50% -l0 \
    --name-status -z --diff-filter=MDTR "$BASE" "$CANDIDATE" -- |
  while IFS= read -r -d '' status; do
    IFS= read -r -d '' old || exit 2
    new=$old
    if [[ $status == R* ]]; then
      IFS= read -r -d '' new || exit 2
    elif [[ $status == D ]]; then
      new=''
    fi
    case $old in
      tests/*|src/test/*|*/src/test/*)
        printf 'WARN %s old=%q new=%q\n' "$status" "$old" "$new" ;;
    esac
  done
)
```

Read the **whole pipeline exit first**. A nonzero exit means `BLOCKED`; do not infer a
clean result from empty or partial output. On success, no matches means `PASSED`; one or
more `WARN` lines means `FAILED` **without blocking**. `WARN` is output, not a status.

## Required evidence

Give both object ids, Git version, test path rules, change codes, matching base paths and
rename destinations. Record zero matches explicitly or include the blocker diagnostic.

## On failure

Send the warning and paths to the Developer to reconsider the edits, revert unintended
changes or justify retained ones in the implementation report. A justification does not
turn a match into a pass. Report unavailable comparisons too. Neither `FAILED` nor
`BLOCKED` stops handoff or needs a waiver here. Independent review still assesses the
changes; the tool never decides whether they were warranted.
