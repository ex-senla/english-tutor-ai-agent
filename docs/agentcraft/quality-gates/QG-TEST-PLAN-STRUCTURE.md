---
id: QG-TEST-PLAN-STRUCTURE
title: Test plan has structured scenarios and traceable acceptance coverage
category: agent-specific
scope: One required test plan submitted for sponsor approval, checked against approved criteria
owner: qa-planner
verification: executable
verifier: executable-command
independent: true
not-applicable-allowed: false
mandatory: true
---

## Purpose

Catch incomplete scenarios and missing or broken traceability before plan approval. The
check cannot judge testability, correctness, sufficiency of coverage or risk, and does not
approve the plan or demonstrate that any test was run.

## Applies to

Every required [QA Planner](../agents/qa-planner.md) test plan, including revisions. Check
it against the approved requirements and, when applicable, the approved product brief.
The approved design is a prerequisite for the author, not an input to the checker. The
checker needs neither a design nor a separate implementation task file.

## Conditions

Pin each artifact's exact path and revision separately under the [common rules](README.md).
Use Bash and AWK and supply readable regular UTF-8 files without traversing symlinks.
Before running, verify that the pinned requirements passed
[QG-REQUIREMENTS-STRUCTURE](QG-REQUIREMENTS-STRUCTURE.md) and that any applicable pinned
brief passed [QG-PRODUCT-BRIEF-STRUCTURE](QG-PRODUCT-BRIEF-STRUCTURE.md). These sources
must already be sponsor-approved; both approval and evidence are external to the command.
Establish brief applicability from the accepted project scope, not from the candidate
plan. If a brief is required for this plan, supply it as the third argument; if it is
missing or lacks the required approval or evidence, report `BLOCKED` instead of running
with two arguments. Omit the third argument only when no brief applies.

## Pass criteria

Use this small Markdown subset, with exact English headings, labels and separators and
prose in the project's language:

- An optional `# Title` comes first. The non-empty `##` sections in order are `Scope & goals`,
  `Test levels`, `Test scenarios`, `Acceptance mapping`, `Environment & data`,
  `Risks & assumptions`, `Entry / exit criteria`. No other headings are allowed except
  the scenario, entry and exit headings below.
- `Test scenarios` contains one or more headings like `### S-01: Start the lesson` with
  unique IDs and non-empty titles. Each heading is followed by exactly these six lines in
  order (excluding blank lines): `Kind: positive|negative|boundary`,
  `Level: unit|component|integration|end-to-end|exploratory|non-functional`,
  `Mode: automated|manual`, `Precondition: ...`, `Stimulus: ...`, `Expected result: ...`.
  Use one listed value for each of the first three labels and non-empty text for the last
  three. No additional lines belong to a scenario record.
- `Acceptance mapping` contains only lines like `- AC-01 -> S-01, S-02`,
  `- B-01 -> S-01` and `- RISK-01 -> S-02`. Each key appears at most once and links to
  one or more distinct declared scenarios. Technical criteria come only from the
  approved requirements' `## Acceptance criteria` records (`- AC-01 [R-01]: ...`).
  Business criteria come only from `pre-release` rows in the supplied brief's
  `## Success criteria` table; post-release and unknown IDs cannot be mapped. Without a
  brief, no `B-` key is valid. Every approved technical criterion and every applicable
  pre-release criterion must be mapped. Every scenario must appear in at least one row.
- Named risks are declared as unique `- RISK-01: ...` records in `Risks & assumptions`.
  Only those risks can be used as mapping keys, and a risk need not be mapped. Other
  prose and simple lists are allowed in that section; `- RISK-` is reserved for records.
  All IDs use two or more ASCII digits after their prefix.
- `Entry / exit criteria` contains exactly `### Entry` then `### Exit`, each with
  non-empty content. Elsewhere use unindented prose or simple lists. Use LF or CRLF.
  Blank lines are allowed. No fences, HTML comments or tags, block quotes, indented
  blocks or link definitions. Titles, field bodies, record bodies and other prose must
  contain text beyond a list marker or checkbox. Common whitespace and punctuation,
  `&nbsp;`, empty links and bare `TBD`, `TODO`, `N/A` or `Unknown` do not count as text.

## Verification method

Set Bash positional arguments to the approved requirements path, candidate plan path and,
only when applicable, approved brief path (for example, `set -- 'requirements.md' 'test-plan.md'`).
Paste the command. Relative paths are prefixed with `./` so AWK treats them as paths, not
options or assignments.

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
  if (( $# < 2 || $# > 3 )); then
    echo 'BLOCKED: supply requirements, plan and, when applicable, product brief paths' >&2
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
  requirements=$1 plan=$2 brief=${3-}
  [[ $requirements == /* ]] || requirements=./$requirements
  [[ $plan == /* ]] || plan=./$plan
  set -- source=requirements "$requirements"
  if [[ -n $brief ]]; then
    [[ $brief == /* ]] || brief=./$brief
    set -- "$@" source=brief "$brief"
  fi
  if ! result=$(awk -v brief_expected="${brief:+1}" '
    function reject(reason, location) {
      if (!location) location = source " line " FNR
      if (source == "plan") {
        if (!error) error = location ": " reason
      } else if (!blocked) blocked = location ": " reason
    }
    function invalid_utf8(s) {
      gsub(multibyte, "", s)
      return s ~ /[\200-\377]/
    }
    function strip_markers(s) {
      while (s ~ /^([*+-]|[0-9]+[.)]|\[[xX ]\])([ \t]+|$)/) {
        if (s ~ /^([*+-]|[0-9]+[.)])(     | *\t)/) return " " s
        sub(/^([*+-]|[0-9]+[.)]|\[[xX ]\])([ \t]+|$)/, "", s)
      }
      return s
    }
    function unsupported_block(s) {
      return s ~ /^([ \t>]|#+([ \t]|$)|\[.*\]:|[-=]+[ \t]*$)/
    }
    function filled(s) {
      if (s ~ /^[ \t]/) return 0
      s = strip_markers(s)
      if (unsupported_block(s)) return 0
      gsub(/&nbsp;|\[[ \t]*\]\([^)]*\)/, "", s)
      gsub(/ | |​|﻿|–|—|…|•|«|»|“|”|‘|’/, "", s)
      sub(/^[[:punct:][:space:]]+/, "", s)
      sub(/[[:punct:][:space:]]+$/, "", s)
      return s ~ /[[:alnum:]\200-\377]/ && tolower(s) !~ /^(tbd|todo|n\/a|unknown)$/
    }
    function read_requirements() {
      if ($0 ~ /^##([ \t]|$)/) {
        in_criteria = ($0 == "## Acceptance criteria")
        if (in_criteria && criteria_heading++) reject("duplicate Acceptance criteria heading")
      } else if (in_criteria) {
        if (!match($0, criterion_record) || !filled(substr($0, RLENGTH + 1))) {
          reject("invalid acceptance criterion record"); return
        }
        if (criterion[$2]++) reject("duplicate acceptance criterion " $2)
        criterion_id[++criteria] = $2
      }
    }
    function read_brief(    cells, i, id, phase) {
      if ($0 ~ /^##([ \t]|$)/) {
        in_table = ($0 == "## Success criteria")
        if (in_table && table_heading++) reject("duplicate Success criteria heading")
        return
      }
      if (!in_table) return
      if (table_gap || !/^\|.*\|$/ || /\\\|/ || split($0, cells, /[|]/) != 10) {
        reject("expected a contiguous eight-column Success criteria table"); return
      }
      table_rows++
      for (i = 2; i <= 9; i++) gsub(/^ +| +$/, "", cells[i])
      if (table_rows <= 2) {
        for (i = 1; i <= 8; i++) {
          if (table_rows == 1 && cells[i + 1] != column[i]) reject("expected column " column[i])
          if (table_rows == 2 && cells[i + 1] !~ /^---+$/) reject("invalid table separator")
        }
        return
      }
      id = cells[2]; phase = cells[3]
      if (id !~ ("^" b_id "$") || id in business_phase) { reject("invalid or duplicate business ID"); return }
      if (phase !~ /^(pre-release|post-release)$/) { reject("invalid business criterion phase"); return }
      business_phase[id] = phase
      if (phase == "pre-release") pre_id[++pre_release] = id
      else post_release++
    }
    function finish_scenario() {
      if (scenario && fields != 6) reject("missing " field[fields + 1] "field for " scenario)
    }
    function finish_section() {
      if (section == 3) finish_scenario()
      if (section == 7 && entry_exit != 2) reject("expected ### Entry followed by ### Exit")
      if (section && !content) reject("empty " (section == 7 ? "### Exit" : heading[section]))
    }
    function read_mapping(    refs, n, i, key, id) {
      if ($0 !~ mapping_record) { reject("invalid mapping record"); return }
      key = $2
      if (mapped[key]++) { reject("duplicate mapping key " key); return }
      mapping_id[++mappings] = key
      n = split(substr($0, index($0, " -> ") + 4), refs, ", ")
      for (i = 1; i <= n; i++) {
        id = refs[i]
        if (mapping_pair[key, id]++) reject("duplicate scenario " id " in mapping for " key)
        if (!(id in known_scenario)) reject("unknown scenario " id " in mapping for " key)
        covered[id] = 1
      }
    }
    function read_plan(    label, value, id) {
      if ($0 ~ /^#/) {
        if ($0 ~ /^# / && !section && !title && filled(substr($0, 3))) { title = 1; return }
        if ($0 ~ /^## /) {
          finish_section()
          if ($0 != heading[++section]) reject("unexpected heading: " $0)
          content = 0
          return
        }
        if (section == 3 && match($0, scenario_heading) && filled(substr($0, RLENGTH + 1))) {
          finish_scenario()
          scenario = substr($2, 1, length($2) - 1)
          if (known_scenario[scenario]++) reject("duplicate scenario ID " scenario)
          scenario_id[++scenarios] = scenario
          fields = 0
          return
        }
        if (section == 7 && $0 == "### Entry" && entry_exit == 0) { entry_exit = 1; return }
        if (section == 7 && $0 == "### Exit" && entry_exit == 1) {
          if (!content) reject("empty ### Entry")
          entry_exit = 2
          content = 0
          return
        }
        reject("unexpected or malformed heading: " $0); return
      }
      if (!section || (section == 7 && !entry_exit)) { reject("expected a heading"); return }
      if (section == 3) {
        if (!scenario) { reject("expected a scenario heading"); return }
        if (fields == 6) { reject("unexpected text after Expected result: in " scenario); return }
        label = field[++fields]
        value = substr($0, length(label) + 1)
        if (index($0, label) != 1 || (fields <= 3 ? value !~ choices[fields] : !filled(value))) {
          reject("invalid or missing " label "field for " scenario); return
        }
      } else if (section == 4) {
        read_mapping()
      } else if (section == 6 && /^- RISK-/) {
        if (!match($0, risk_record) || !filled(substr($0, RLENGTH + 1))) { reject("invalid risk record"); return }
        id = substr($2, 1, length($2) - 1)
        if (risk[id]++) reject("duplicate risk ID " id)
        risks++
      } else if (!filled($0)) { reject("empty text"); return }
      content = 1
    }
    function check_mapping(    i, id) {
      for (i = 1; i <= mappings; i++) {
        id = mapping_id[i]
        if (id ~ /^AC-/ && !(id in criterion)) reject("unknown acceptance criterion " id, "plan mapping")
        if (id ~ /^B-/ && business_phase[id] != "pre-release")
          reject("business criterion is not approved pre-release: " id, "plan mapping")
        if (id ~ /^RISK-/ && !(id in risk)) reject("unknown risk " id, "plan mapping")
      }
      for (i = 1; i <= criteria; i++)
        if (!(criterion_id[i] in mapped)) reject("unmapped acceptance criterion " criterion_id[i], "plan mapping")
      for (i = 1; i <= pre_release; i++)
        if (!(pre_id[i] in mapped)) reject("unmapped pre-release business criterion " pre_id[i], "plan mapping")
      for (i = 1; i <= scenarios; i++)
        if (!(scenario_id[i] in covered)) reject("unmapped scenario " scenario_id[i], "plan mapping")
    }
    BEGIN {
      # Complete UTF-8 sequences of two, three or four bytes in the byte locale.
      multibyte = "[\302-\337][\200-\277]|" \
                  "(\340[\240-\277]|[\341-\354\356-\357][\200-\277]|\355[\200-\237])[\200-\277]|" \
                  "(\360[\220-\277]|[\361-\363][\200-\277]|\364[\200-\217])[\200-\277][\200-\277]"
      sections = split("## Scope & goals|## Test levels|## Test scenarios|## Acceptance mapping|" \
                       "## Environment & data|## Risks & assumptions|## Entry / exit criteria", heading, /[|]/)
      split("Kind: |Level: |Mode: |Precondition: |Stimulus: |Expected result: ", field, /[|]/)
      choices[1] = "^(positive|negative|boundary)$"
      choices[2] = "^(unit|component|integration|end-to-end|exploratory|non-functional)$"
      choices[3] = "^(automated|manual)$"
      split("ID|Phase|Population|Measure|Baseline|Threshold|Window|Evidence source", column, /[|]/)
      digits = "-[0-9][0-9]+"
      ac_id = "AC" digits; b_id = "B" digits; s_id = "S" digits; risk_id = "RISK" digits
      criterion_record = "^- " ac_id " \\[R" digits "\\]: "
      scenario_heading = "^### " s_id ": "
      risk_record = "^- " risk_id ": "
      mapping_record = "^- (" ac_id "|" b_id "|" risk_id ") -> " s_id "(, " s_id ")*$"
    }
    invalid_utf8($0) { blocked = source " line " FNR ": invalid UTF-8"; exit }
    { sub(/\r$/, "") }
    /^[ \t]*$/ {
      if (source == "brief" && in_table && table_rows) table_gap = 1
      next
    }
    /^[ \t>]|```|~~~|<[!\/?a-zA-Z]|^\[.*\]:|[\001-\010\013-\037\177]/ { reject("unsupported Markdown"); next }
    /^(\*|\+|-|[0-9]+[.)])[ \t]/ && unsupported_block(strip_markers($0)) {
      reject("unsupported Markdown after a list marker"); next
    }
    source == "requirements" { if (!blocked) read_requirements(); next }
    source == "brief" { if (!blocked) read_brief(); next }
    !error && !blocked { read_plan() }
    END {
      if (!blocked && !criteria) blocked = "requirements: missing acceptance criterion records"
      if (!blocked && brief_expected && table_rows < 3) blocked = "brief: missing Success criteria table or data rows"
      if (blocked) { print "BLOCKED: " blocked; exit }
      source = "plan"
      if (!error) {
        finish_section()
        if (section != sections) reject("incomplete plan sections", "plan")
        check_mapping()
      }
      if (error) print "FAILED: " error
      else print "PASSED: sections=" section " criteria=" criteria " pre-release=" pre_release + 0 \
                 " post-release=" post_release + 0 " scenarios=" scenarios " risks=" risks + 0 " mappings=" mappings
    }' "$@" source=plan "$plan"); then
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

Exit **0** means `PASSED`; **1** means `FAILED` (a plan structure or reference violation);
**2** means `BLOCKED` (invalid or unavailable input or verifier). Discard partial output
on verifier error. The command extracts criterion IDs and phases from the authoritative
sections. The verdict uses no language model or human judgement. The command does not
rerun the source gates, infer applicability from the plan or check approval or provenance.
A project-native verifier may substitute only if its evidence shows the same predicates
on the same pinned inputs.

## Required evidence

Record each input's path and revision, the requirements gate result and approval
reference, and either the applicable brief's gate result and approval reference or the
accepted scope that establishes that no brief applies. Record the approved command
version, environment, exit and output per the [common rules](README.md). Include counts
of plan sections, technical criteria, pre- and post-release business criteria, scenarios,
named risks and mapping rows on success, or the diagnostic otherwise.

## On failure

Return plan findings to the QA Planner and recheck the corrected revision. If a source
baseline is inconsistent, notify its author and the sponsor without editing it. For
`BLOCKED`, stop and escalate the missing prerequisite to the sponsor. Apply the
[mandatory gate rules](README.md); the sponsor still decides plan approval.
