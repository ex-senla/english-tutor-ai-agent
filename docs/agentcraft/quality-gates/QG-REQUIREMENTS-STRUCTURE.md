---
id: QG-REQUIREMENTS-STRUCTURE
title: Requirements have explicit scope and linked acceptance criteria
category: agent-specific
scope: One requirements document submitted for sponsor approval
owner: analyst
verification: executable
verifier: executable-command
independent: true
not-applicable-allowed: false
mandatory: true
---

## Purpose

Catch missing sections, ambiguous IDs and requirements with no acceptance criterion.
The check cannot decide whether a behaviour is correct, a criterion is observable or
all corner cases have been considered. It does not approve the requirements.

## Applies to

Every required [Analyst](../agents/analyst.md) requirements document, including revisions.
Check the document alone, whether the task started with a bounded bug report, a small
feature request or an approved product brief. No brief, design or test plan is required.

## Conditions

Establish the exact agreed path in the [pinned candidate](README.md). Supply one readable
regular UTF-8 text file, not a symlink. Use Bash and AWK. If the candidate or path cannot
be verified, report `BLOCKED` rather than guessing or searching for another file.

## Pass criteria

Use this small Markdown subset, with exact English labels and prose in the project's
language:

- An optional `# Title` comes first. The non-empty `##` sections in order are `Task summary`,
  `Scope`, `Requirements`, `Acceptance criteria`, `Corner cases`, `Assumptions`, `Open questions`.
  Only `## Notes for design` may follow; if present it must have content.
- `Scope` contains exactly `### In scope` then `### Out of scope`, each with content.
  Use one space after the hashes. No other headings are allowed.
- `Requirements` contains only records like `- R-01: The learner sees one active lesson.`
  Each ID matches `R-[0-9][0-9]+` in full and is unique.
- `Acceptance criteria` contains only records like `- AC-01 [R-01]: Starting again leaves one active lesson.`
  Each ID matches `AC-[0-9][0-9]+` in full and is unique. Each record names one existing
  requirement in brackets. Every requirement has at least one criterion.
- In both lists use one record per line with the punctuation and spaces shown. Text after
  the colon is required. Neither modal verbs nor Given/When/Then keywords are checked.
- Elsewhere use unindented prose or simple lists. Describe corner cases or explain why
  none were identified. The check requires text, not links from this prose or proof of
  coverage. State explicitly if there are no assumptions or open questions.
- Use LF or CRLF. Blank lines are allowed. No fences, HTML comments or tags, block quotes,
  indented blocks or link definitions. Each title, nonblank prose line and record body needs
  text beyond a list marker or checkbox. Common whitespace and punctuation, `&nbsp;`, empty
  links and bare `TBD`, `TODO`, `N/A` or `Unknown` do not count as text.

## Verification method

Pass only the agreed file path as `$1` in Bash (for example, `set -- 'requirements.md'`
before pasting the command). Redirection prevents AWK from interpreting the path as an
option or variable assignment.

```bash
(
  export LC_ALL=C
  if (( $# != 1 )) || [[ ! -f $1 || ! -r $1 || -L $1 ]]; then
    echo 'BLOCKED: supply one readable regular requirements file' >&2
    exit 2
  fi
  # Some AWK implementations silently truncate lines at a NUL byte.
  if IFS= read -r -d '' bytes < "$1"; then
    echo 'BLOCKED: binary input' >&2
    exit 2
  fi
  if ! result=$(awk '
    function fail(reason) { if (!error) error = "line " NR ": " reason }
    function invalid_utf8(s) {
      gsub(multibyte, "", s)
      return s ~ /[\200-\377]/
    }
    function filled(s) {
      sub(/^([*+-]|[0-9]+[.)])([ \t]+|$)/, "", s)
      sub(/^\[[xX ]\]([ \t]+|$)/, "", s)
      gsub(/&nbsp;|\[[ \t]*\]\([^)]*\)/, "", s)
      gsub(/ | |​|﻿|–|—|…|•|«|»|“|”|‘|’/, "", s)
      sub(/^[[:punct:][:space:]]+/, "", s)
      sub(/[[:punct:][:space:]]+$/, "", s)
      return s ~ /[[:alnum:]\200-\377]/ && tolower(s) !~ /^(tbd|todo|n\/a|unknown)$/
    }
    function finish_section() {
      if (part && section != "## Scope" && !content) fail("empty " section)
    }
    BEGIN {
      # Complete UTF-8 sequences of two, three or four bytes in the byte locale.
      multibyte = "[\302-\337][\200-\277]|" \
                  "(\340[\240-\277]|[\341-\354\356-\357][\200-\277]|\355[\200-\237])[\200-\277]|" \
                  "(\360[\220-\277]|[\361-\363][\200-\277]|\364[\200-\217])[\200-\277][\200-\277]"
      count = split("## Task summary|## Scope|### In scope|### Out of scope|## Requirements|" \
                    "## Acceptance criteria|## Corner cases|## Assumptions|## Open questions|" \
                    "## Notes for design", heading, /[|]/)
    }
    invalid_utf8($0) { blocked = "line " NR ": invalid UTF-8"; exit }
    { sub(/\r$/, "") }
    /^[ \t]*$/ { next }
    /^[ \t>]|```|~~~|<[!\/?a-zA-Z]|^\[.*\]:/ { fail("unsupported Markdown"); next }
    /^# [^ \t]/ && !part && !title && filled(substr($0, 3)) { title = 1; next }
    /^#/ {
      finish_section()
      section = heading[++part]
      if ($0 != section) fail("unexpected heading: " $0)
      content = 0
      next
    }
    !part || section == "## Scope" { fail("expected a heading"); next }
    section == "## Requirements" {
      if (!match($0, /^- R-[0-9][0-9]+: /)) { fail("invalid requirement"); next }
      id = substr($2, 1, length($2) - 1)
      if (known[id]++) fail("duplicate requirement ID")
      requirement[++requirements] = id
      $0 = substr($0, RLENGTH + 1)
    }
    section == "## Acceptance criteria" {
      if (!match($0, /^- AC-[0-9][0-9]+ \[R-[0-9][0-9]+\]: /)) { fail("invalid criterion"); next }
      if (seen[$2]++) fail("duplicate criterion ID")
      ref = substr($3, 2, length($3) - 3)
      if (!(ref in known)) fail("unknown requirement " ref)
      covered[ref] = 1
      criteria++
      $0 = substr($0, RLENGTH + 1)
    }
    /^[ \t]/ { fail("unexpected indentation"); next }
    { if (!filled($0)) fail("empty text"); content = 1 }
    END {
      if (blocked) { print "BLOCKED: " blocked; exit }
      finish_section()
      if (part < count - 1) fail("incomplete requirements")
      for (i = 1; i <= requirements; i++)
        if (!(requirement[i] in covered)) fail("uncovered requirement " requirement[i])
      if (error) print "FAILED: " error
      else print "PASSED: sections=" part - 2 " requirements=" requirements " criteria=" criteria
    }' < "$1"); then
    echo 'BLOCKED: unable to read or check requirements' >&2
    exit 2
  fi
  printf '%s\n' "$result"
  case $result in
    PASSED:*) exit 0 ;;
    FAILED:*) exit 1 ;;
    BLOCKED:*) exit 2 ;;
    *) echo 'BLOCKED: invalid checker output' >&2; exit 2 ;;
  esac
)
```

Exit **0** means `PASSED`, **1** means `FAILED` (including an empty document), **2** means
`BLOCKED` (invalid or unavailable input or verifier). Discard partial output on tool error.
A project-native checker may substitute only if its evidence demonstrates the same
structural predicates for the agreed artifact, not merely a successful validation exit.

## Required evidence

Record the candidate, requirements path, approved command version, environment, exit and
output per the [common rules](README.md). Include the counts of top-level sections,
requirements and criteria on success or the diagnostic otherwise.

## On failure

Return structural failures to the Analyst for correction and recheck the revision. For
`BLOCKED`, stop and escalate the missing prerequisite to the sponsor. Apply the
[mandatory gate rules](README.md); the sponsor still decides approval.
