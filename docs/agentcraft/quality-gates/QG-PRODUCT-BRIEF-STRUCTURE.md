---
id: QG-PRODUCT-BRIEF-STRUCTURE
title: Product brief has the required sections and business criteria
category: agent-specific
scope: One product brief submitted for sponsor approval
owner: product-owner
verification: executable
verifier: executable-command
independent: true
not-applicable-allowed: false
mandatory: true
---

## Purpose

Catch missing scope boundaries and incomplete business-criterion records before asking
the sponsor to decide. This checks structure, not the quality of evidence, feasibility
of a threshold or merit of a proposal.

## Applies to

Every required [Product Owner](../agents/product-owner.md) brief, including revisions
submitted for agreement. Inspect the brief alone; no test plan or QA report is required.

## Conditions

Supply the single agreed brief path from the [pinned candidate](README.md) as a readable,
regular text file. Use Bash and AWK. If the candidate or path cannot be established,
report `BLOCKED`; do not search for a likely file or substitute the current working copy.

## Pass criteria

Use this small Markdown subset, not arbitrary rendered Markdown:

- Optional `# Title` first, then exactly these non-empty `##` sections in order:
  `Problem and goal`, `Users and evidence`, `Alternatives`, `MVP scope`, `Priorities`,
  `Success criteria`, `Risks and assumptions`, `Decisions`. Use the exact spelling and
  one space after the hashes. No other headings except the two below.
- `MVP scope` contains exactly `### In scope` then `### Out of scope`, each with content.
- Use unindented text or simple lists. No fences, HTML comments or tags, block quotes,
  indented blocks or link definitions. Blank lines are allowed between blocks. Use LF or CRLF.
- `Success criteria` contains just one uninterrupted pipe table with outer pipes,
  one line per row, no escaped pipes, and these exact columns in order:
  `ID | Phase | Population | Measure | Baseline | Threshold | Window | Evidence source`.
  Each separator cell is at least three hyphens. Include at least one data row.
  IDs match `B-[0-9][0-9]+` in full and are unique. Phase is `pre-release` or
  `post-release`. Surrounding cell spaces do not count.
- Use the exact English labels above, but write the content in your project's language
  (UTF-8). Each title, nonblank text line and data cell needs text beyond a list marker
  or checkbox. Common whitespace and punctuation, `&nbsp;`, empty links and bare
  `TBD`, `TODO`, `N/A` or `Unknown` do not count. Describe an unknown baseline rather
  than leaving a placeholder. This is a presence check, not a Unicode parser or an
  assessment of the explanation.

## Verification method

Pass only the agreed file path as `$1` in Bash (for example, `set -- 'product brief.md'`
before pasting the command). Redirection keeps the path out of AWK's option parsing.

```bash
(
  export LC_ALL=C
  if (( $# != 1 )) || [[ ! -f $1 || ! -r $1 || -L $1 ]]; then
    echo 'BLOCKED: supply one readable regular brief file' >&2
    exit 2
  fi
  # Some AWK implementations silently truncate lines at a NUL byte.
  if IFS= read -r -d '' bytes < "$1"; then
    echo 'BLOCKED: binary input' >&2
    exit 2
  fi
  if ! result=$(awk '
    function fail(reason) { if (!error) error = "line " NR ": " reason }
    function filled(s) {
      sub(/^([*+-]|[0-9]+[.)])([ ]+|$)/, "", s)
      sub(/^\[[xX ]\]([ ]+|$)/, "", s)
      gsub(/&nbsp;|\[[ ]*\]\([^)]*\)/, "", s)
      # Common UTF-8 separators and decoration, independent of AWK locale availability.
      gsub(/ | |​|﻿|–|—|…|•|«|»|“|”|‘|’/, "", s)
      sub(/^[[:punct:][:space:]]+/, "", s)
      sub(/[[:punct:][:space:]]+$/, "", s)
      return s ~ /[[:alnum:]\200-\377]/ && tolower(s) !~ /^(tbd|todo|n\/a|unknown)$/
    }
    BEGIN {
      count = split("## Problem and goal|## Users and evidence|## Alternatives|## MVP scope|" \
                    "### In scope|### Out of scope|## Priorities|## Success criteria|" \
                    "## Risks and assumptions|## Decisions", heading, /[|]/)
      split("ID|Phase|Population|Measure|Baseline|Threshold|Window|Evidence source", column, /[|]/)
    }
    { sub(/\r$/, "") }
    /^[ \t]*$/ { if (rows) gap = 1; next }
    /^[ \t>]|```|~~~|<[!\/?a-zA-Z]|^\[.*\]:/ { fail("unsupported Markdown"); next }
    /^# [^ \t]/ && !part && !title && filled(substr($0, 3)) { title = 1; next }
    /^#/ {
      if (part && section != "## MVP scope" && !content) fail("empty " section)
      section = heading[++part]
      if ($0 != section) fail("unexpected heading: " $0)
      content = 0
      next
    }
    !part || section == "## MVP scope" { fail("expected a heading"); next }
    section == "## Success criteria" {
      if (gap || !/^\|.*\|$/ || /\\\|/ || split($0, cells, /[|]/) != 10) {
        fail("expected a contiguous eight-column table"); next
      }
      rows++
      for (i = 1; i <= 8; i++) {
        s = cells[i + 1]
        gsub(/^ +| +$/, "", s)
        if (rows == 1) {
          if (s != column[i]) fail("expected column " column[i])
        } else if (rows == 2) {
          if (s !~ /^---+$/) fail("invalid table separator")
        } else {
          if (!filled(s)) fail("empty " column[i])
          if (i == 1 && (s !~ /^B-[0-9][0-9]+$/ || seen[s]++)) fail("invalid or duplicate ID")
          if (i == 2 && s !~ /^(pre-release|post-release)$/) fail("invalid phase")
        }
      }
      content = (rows >= 3)
      next
    }
    { if (!filled($0)) fail("empty text"); content = 1 }
    END {
      if (part != count || !content) fail("incomplete brief")
      if (error) print "FAILED: " error
      else print "PASSED: sections=8 criteria=" rows - 2
    }' < "$1"); then
    echo 'BLOCKED: unable to read or check brief' >&2
    exit 2
  fi
  printf '%s\n' "$result"
  case $result in
    PASSED:*) exit 0 ;;
    FAILED:*) exit 1 ;;
    *) echo 'BLOCKED: invalid checker output' >&2; exit 2 ;;
  esac
)
```

Exit **0** means `PASSED`, **1** means `FAILED` (including an empty brief), **2** means
`BLOCKED` (input or checker unavailable or invalid). Discard partial output on tool error.

## Required evidence

Record the candidate revision or reproducible snapshot, brief path within it, approved
command version, environment, exit and output per the [common rules](README.md). Include
the section and criterion counts on success or the diagnostic otherwise.

## On failure

Return structural errors to the Product Owner for correction and recheck the revised
brief. For a blocker, stop and escalate the missing prerequisite to the sponsor. Apply
the [mandatory gate rules](README.md); the machine result never grants sponsor approval.
