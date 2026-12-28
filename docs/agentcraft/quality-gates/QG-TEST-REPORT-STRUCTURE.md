---
id: QG-TEST-REPORT-STRUCTURE
title: Independent QA report accounts for every approved scenario
category: agent-specific
scope: One independent QA Tester final report, checked against its approved test plan
owner: qa-tester
verification: executable
verifier: executable-command
independent: true
not-applicable-allowed: false
mandatory: true
---

## Purpose

Check the integrity and completeness of the execution record, not the quality of the
checks, the validity of screenshots or other evidence, whether the stated outcomes
follow from the observations, or whether the candidate should be approved. A report
with failing or unexecuted scenarios may pass this gate.

## Applies to

Whenever the [QA Tester](../agents/qa-tester.md) is expected to deliver an independent
final report, after QA and before the report handoff is considered complete. This is
not an implementation handoff gate. The report remains the QA Tester's final message;
the caller may check an unchanged temporary export of that message. The QA Tester must
not write a report file.

## Conditions

Pin the exact candidate, the approved test plan and its approval reference, and the
original QA message (or exact report draft being checked) under the
[common rules](README.md). Check the same report that is handed off; rerun if it changes.
The caller supplies only the exact pinned plan and an unchanged Markdown copy of the
report, as readable regular UTF-8 files without symlinks. The pinned plan must already
have passed [QG-TEST-PLAN-STRUCTURE](QG-TEST-PLAN-STRUCTURE.md) and been approved. The caller
checks those prerequisites and the identity and provenance of both inputs, not the
command. If they cannot be established, report `BLOCKED` instead of running.

## Pass criteria

Use this Markdown subset, with exact English headings, labels and status values:

- An optional `# Title` comes first. The six non-empty `##` sections, in order, are
  `Candidate and plan`, `Entry criteria`, `Scenario results`, `Acceptance closure`,
  `Findings`, and `Exit criteria`. No other headings are allowed. `Candidate and plan`
  contains exactly three non-empty lines in this order: `Candidate: ...`, `Plan: ...`,
  and `Environment: ...`. The command checks content presence in the narrative sections,
  not their meaning or their agreement with the plan. Use explicit text even when there
  are no findings.
- `Scenario results` contains one contiguous outer-pipe table with the exact columns
  `Scenario | Status | Fixture | Expected | Actual | Evidence | Finding`, in that order.
  The separator uses at least three hyphens per column. Literal and escaped pipes inside
  cells are not supported. Use one row per approved scenario, with no extras or
  duplicates. The approved IDs come only from unique `### S-01: ...` headings in the
  approved plan's `## Test scenarios` section. IDs use two or more ASCII digits.
- The status is `PASS`, `FAIL`, `BLOCKED`, or `NOT EXECUTED`. `Fixture` describes the
  actual synthetic input, baseline or reset, or names a fixture; for `BLOCKED` or
  `NOT EXECUTED`, record what was unavailable. `Expected` and `Actual` contain meaningful
  text, including what prevented an observation when applicable.
  `Evidence` contains an inline observation, external reference or a bare local ID such
  as `E-01`. Each such ID must resolve to one unique `- E-01: ...` record with meaningful
  text in `Acceptance closure`. Use the exact sentinel `none` only for `BLOCKED` or
  `NOT EXECUTED`. The checker does not follow external references or verify observations.
- Each `FAIL` row names one `F-01`-style finding. Other rows may name a finding or use
  `none`. Every named finding resolves to a unique `- F-01: ...` record with meaningful
  text in `Findings`. Other prose, including human rationale, is allowed there. A finding
  need not be linked from a scenario. Reserve `- E-` and `- F-` for these single-line
  records. Use two or more ASCII digits per ID, with no markup around references.
- Use LF or CRLF and unindented prose or simple lists outside the table. Top-level fenced
  examples or logs must open and close at column one. They do not count as content,
  headings, rows or records and cannot split the table. No HTML, character references,
  block quotes, indented code, Setext headings, link definitions or nested fences. Use
  literal UTF-8 and simple inline links with a label and a destination without parentheses.
  Each narrative line and record body must
  contain text beyond list markers, checkboxes, common whitespace or punctuation, link
  destinations and bare `TBD`, `TODO`, `N/A` or `Unknown`. Bare `none` cannot supply a
  required value or record body; it can state the absence of findings.

## Verification method

Set Bash positional arguments to the approved plan path (`$1`) and QA report Markdown
copy (`$2`), for example `set -- 'approved plan.md' 'exported report.md'`. Paste this command.
Relative paths are prefixed with `./` so AWK treats them as paths, not options or assignments.

```bash
(
  export LC_ALL=C
  regular_input() {
    local prefix=$1
    [[ -f $prefix && -r $prefix ]] || return 1
    while [[ $prefix == */* ]]; do
      [[ ! -L $prefix ]] || return 1
      prefix=${prefix%/*}
    done
    [[ -z $prefix || ! -L $prefix ]]
  }
  if (( $# != 2 )); then
    echo 'BLOCKED: supply the approved plan and QA report copy paths' >&2
    exit 2
  fi
  for file in "$@"; do
    if ! regular_input "$file"; then
      printf 'BLOCKED: not a readable regular input without symlinks: %s\n' "$file" >&2
      exit 2
    fi
    # Some AWK implementations silently truncate lines at a NUL byte.
    if IFS= read -r -d '' bytes < "$file"; then
      printf 'BLOCKED: binary input: %s\n' "$file" >&2
      exit 2
    fi
  done
  plan=$1 report=$2
  [[ $plan == /* ]] || plan=./$plan
  [[ $report == /* ]] || report=./$report
  if ! result=$(awk '
    function reject(reason, location) {
      if (!location) location = source " line " FNR
      if (source == "plan") {
        if (!blocked) blocked = location ": " reason
      } else if (!error) error = location ": " reason
    }
    function invalid_utf8(s) {
      gsub(multibyte, "", s)
      return s ~ /[\200-\377]/
    }
    function trim(s) {
      gsub(/^[ \t]+|[ \t]+$/, "", s)
      return s
    }
    function strip_markers(s) {
      while (s ~ /^([*+-]|[0-9]+[.)]|\[[xX ]\])([ \t]+|$)/) {
        if (s ~ /^([*+-]|[0-9]+[.)])(     | *\t)/) return " " s
        sub(/^([*+-]|[0-9]+[.)]|\[[xX ]\])([ \t]+|$)/, "", s)
      }
      return s
    }
    function undecorated(s) {
      # Ignore punctuation escapes, emphasis, strikethrough and inline code delimiters.
      gsub(/[\\*_~`]/, "", s)
      # Unicode spaces and zero-width formatting marks in the byte locale.
      gsub(/\342\200[\200-\217\250-\257]|\342\201[\237-\257]|\343\200\200|\302\255| |﻿/, "", s)
      return s
    }
    function filled(s, reject_none) {
      s = strip_markers(s)
      if (s ~ /^([ \t>]|#+([ \t]|$)|\[.*\]:|[-=]+[ \t]*$)/) return 0
      if (source == "report") {
        if (s ~ /^(\||```|~~~)|&(#([0-9]+|[xX][[:xdigit:]]+)|[a-zA-Z][[:alnum:]]*);/) return 0
        # Count only visible link labels, never a URL behind a placeholder.
        if (s ~ /\[[ \t]*\]\(|\]\([ \t]*\)/) return 0
        gsub(/\]\([^()]*\)/, "]", s)
        if (s ~ /\]\(/) return 0
        s = strip_markers(undecorated(s))
      }
      gsub(/&nbsp;|\[[ \t]*\]\([^)]*\)/, "", s)
      gsub(/ | |​|﻿|–|—|…|•|«|»|“|”|‘|’/, "", s)
      sub(/^[[:punct:][:space:]]+/, "", s)
      sub(/[[:punct:][:space:]]+$/, "", s)
      s = tolower(s)
      return s ~ /[[:alnum:]\200-\377]/ && s !~ /^(tbd|todo|n\/a|unknown)$/ && !(reject_none && s == "none")
    }
    function fenced(line,    marker, n, suffix) {
      if (match(line, /^(```+|~~~+)/)) {
        n = RLENGTH
        marker = substr(line, 1, 1)
        suffix = substr(line, RLENGTH + 1)
        if (!fence) {
          if (marker == "`" && suffix ~ /`/) return 0
          fence = marker; fence_length = n
          return 1
        }
        if (fence == marker && n >= fence_length && suffix ~ /^[ \t]*$/) {
          fence = ""
          return 1
        }
      }
      return fence != ""
    }
    function finish_plan() {
      if (fence) reject("unclosed code fence", "plan")
      if (!total) reject("missing Test scenarios records", "plan")
    }
    function read_plan(    id) {
      if ($0 ~ /^##([ \t]|$)/) {
        in_scenarios = ($0 == "## Test scenarios")
        if (in_scenarios && scenario_heading_seen++) reject("duplicate Test scenarios heading")
      } else if (in_scenarios && /^###/) {
        if (!match($0, scenario_heading) || !filled(substr($0, RLENGTH + 1))) {
          reject("invalid scenario heading"); return
        }
        id = substr($2, 1, length($2) - 1)
        if (id in approved) { reject("duplicate scenario ID " id); return }
        approved[id] = 1
        scenario[++total] = id
      }
    }
    function finish_section() {
      if (section == 1 && candidate_fields < 3)
        reject("missing " candidate_label[candidate_fields + 1] " in Candidate and plan", "report")
      if (section == 3 && table_lines < 3) reject("missing Scenario results data rows", "report")
      if (section && !content) reject("empty " heading[section], "report")
    }
    function read_table(    cells, i, id, status, evidence, reference) {
      if (table_gap || !/^\|.*\|[ \t]*$/ || /\\\|/ || split($0, cells, /[|]/) != 9) {
        reject("expected one contiguous seven-column Scenario results table"); return
      }
      table_lines++
      for (i = 2; i <= 8; i++) cells[i] = trim(cells[i])
      if (table_lines <= 2) {
        for (i = 1; i <= 7; i++) {
          if (table_lines == 1 && cells[i + 1] != column[i]) reject("expected column " column[i])
          if (table_lines == 2 && cells[i + 1] !~ /^---+$/) reject("invalid table separator")
        }
        return
      }
      id = cells[2]; status = cells[3]; evidence = cells[7]; reference = cells[8]
      if (id !~ ("^" s_id "$")) { reject("invalid scenario ID " id); return }
      if (!(id in approved)) { reject("unknown scenario " id); return }
      if (id in reported) { reject("duplicate scenario " id); return }
      if (status !~ /^(PASS|FAIL|BLOCKED|NOT EXECUTED)$/) {
        reject("invalid status for " id ": " status); return
      }
      for (i = 4; i <= 6; i++) {
        if (!filled(cells[i], 1)) {
          reject("missing or placeholder " column[i - 1] " for " id); return
        }
      }
      if (!filled(evidence, 1) && !(evidence == "none" && status ~ /^(BLOCKED|NOT EXECUTED)$/)) {
        reject("missing or invalid Evidence for " id); return
      }
      if (!index(evidence, "](") && undecorated(evidence) ~ /^[[:punct:][:space:]]*[Ee]-[0-9]*[[:punct:][:space:]]*$/) {
        if (evidence !~ ("^" e_id "$")) { reject("invalid evidence ID for " id); return }
        linked_evidence[id] = evidence
      }
      if (reference ~ ("^" f_id "$")) linked_finding[id] = reference
      else if (reference != "none" || status == "FAIL") {
        reject("missing or invalid Finding for " id); return
      }
      reported[id] = 1
      counts[status]++
      content = 1
    }
    function read_candidate(    label, value) {
      if (candidate_fields == 3) { reject("unexpected text in Candidate and plan"); return }
      label = candidate_label[++candidate_fields]
      value = substr($0, length(label) + 2)
      if (index($0, label " ") != 1 || !filled(value, 1))
        reject("invalid or missing " label " in Candidate and plan")
      else content = 1
    }
    function read_report(    id, text) {
      if (/^#/) {
        if (/^# / && !section && !title && filled(substr($0, 3), 1)) { title = 1; return }
        if (/^## /) {
          finish_section()
          if ($0 != heading[++section]) reject("unexpected heading: " $0)
          content = 0
        } else reject("unexpected or malformed heading: " $0)
        return
      }
      if (!section) { reject("expected a report heading"); return }
      if (section == 1) { read_candidate(); return }
      if (section == 3) { read_table(); return }
      text = strip_markers($0)
      if (text != $0 && text ~ /^[EF]-/) {
        if (!(section in record) || !match($0, record[section]) || !filled(substr($0, RLENGTH + 1), 1)) {
          reject("invalid evidence or finding record"); return
        }
        id = substr($2, 1, length($2) - 1)
        if (records[id]++) reject("duplicate " (section == 4 ? "evidence " : "finding ") id)
      } else if (!filled($0, section != 5)) {
        reject("missing text or unsupported Markdown in " heading[section]); return
      }
      content = 1
    }
    BEGIN {
      # Complete UTF-8 sequences of two, three or four bytes in the byte locale.
      multibyte = "[\302-\337][\200-\277]|" \
                  "(\340[\240-\277]|[\341-\354\356-\357][\200-\277]|\355[\200-\237])[\200-\277]|" \
                  "(\360[\220-\277]|[\361-\363][\200-\277]|\364[\200-\217])[\200-\277][\200-\277]"
      sections = split("## Candidate and plan|## Entry criteria|## Scenario results|" \
                       "## Acceptance closure|## Findings|## Exit criteria", heading, /[|]/)
      split("Candidate:|Plan:|Environment:", candidate_label, /[|]/)
      split("Scenario|Status|Fixture|Expected|Actual|Evidence|Finding", column, /[|]/)
      s_id = "S-[0-9][0-9]+"; e_id = "E-[0-9][0-9]+"; f_id = "F-[0-9][0-9]+"
      scenario_heading = "^### " s_id ": "
      record[4] = "^- " e_id ": "
      record[5] = "^- " f_id ": "
    }
    source == "report" && !plan_checked {
      source = "plan"; finish_plan(); source = "report"; plan_checked = 1
    }
    invalid_utf8($0) { blocked = source " line " FNR ": invalid UTF-8"; exit }
    { sub(/\r$/, "") }
    /[\001-\010\013-\037\177]/ { blocked = source " line " FNR ": invalid control character"; exit }
    blocked { next }
    fenced($0) || /^[ \t]*$/ {
      if (source == "report" && section == 3 && table_lines) table_gap = 1
      next
    }
    /^[ \t>]|<[!?]|<\/?[a-zA-Z][a-zA-Z0-9-]*([ \t]+[^<>]*)?\/?>|^\[.*\]:|^[-=]+[ \t]*$/ {
      reject("unsupported Markdown"); next
    }
    source == "plan" { read_plan(); next }
    !error { read_report() }
    END {
      if (!plan_checked) { source = "plan"; finish_plan() }
      if (blocked) { print "BLOCKED: " blocked; exit }
      source = "report"
      if (!error) {
        if (fence) reject("unclosed code fence", "report")
        if (section != sections) reject("incomplete report sections", "report")
        finish_section()
        for (i = 1; i <= total; i++) {
          id = scenario[i]
          if (!(id in reported)) reject("missing scenario " id, "report")
          if (id in linked_evidence && !(linked_evidence[id] in records))
            reject("unknown evidence " linked_evidence[id] " for " id, "report")
          if (id in linked_finding && !(linked_finding[id] in records))
            reject("unknown finding " linked_finding[id] " for " id, "report")
        }
      }
      if (error) print "FAILED: " error
      else print "PASSED: report structure only; total=" total " passed=" counts["PASS"] + 0 " failed=" counts["FAIL"] + 0 \
                 " blocked=" counts["BLOCKED"] + 0 " not-executed=" counts["NOT EXECUTED"] + 0
    }' source=plan "$plan" source=report "$report"); then
    echo 'BLOCKED: unable to read or check inputs' >&2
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

Exit **0** means `PASSED` (report structure only); **1** means `FAILED` (unsupported or
incomplete report structure or unresolved record references); **2** means `BLOCKED`
(missing or invalid input, invalid source records or verifier error). Discard partial
output on verifier error. The command uses no other input file and does not rerun the
plan gate or verify approval. A project-native verifier may substitute only if its
machine evidence shows the same predicates on the same pinned inputs.

## Required evidence

Record the candidate, exact plan revision, plan structure gate result and approval
reference, and the checked report message or snapshot reference. Identify any temporary
copy with the original message. Keep the command version, environment, exit and output
alongside the checked report without altering it, under the [common rules](README.md).
Include the machine counts of total, passed, failed, blocked and not executed scenarios
for a structurally valid report, or the diagnostic otherwise. The counts reflect the
recorded statuses, not independent outcome judgments.

## On failure

Return report structure failures to the QA Tester and check the corrected final report.
For `BLOCKED`, identify the missing or invalid prerequisite and escalate to the sponsor
without modifying the approved plan. Apply the [mandatory gate rules](README.md); the QA
Tester still reports the exit criteria verdict and the sponsor decides acceptance.
