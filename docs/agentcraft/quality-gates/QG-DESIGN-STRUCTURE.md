---
id: QG-DESIGN-STRUCTURE
title: Design has traceable requirement coverage and implementation breakdown
category: agent-specific
scope: One required design submitted for sponsor approval, checked against its approved requirements
owner: architect
verification: executable
verifier: executable-command
independent: true
not-applicable-allowed: false
mandatory: true
---

## Purpose

Catch incomplete design sections and broken references from approved acceptance criteria to
implementation work. The check cannot judge whether a mechanism satisfies a requirement,
a decision is sound, a task is implementable or a risk is adequately described. It does not
approve the design.

## Applies to

Every required [Architect](../agents/architect.md) design, including revisions. The only
inputs are the approved requirements and the candidate design. No product brief or test plan
is needed.

## Conditions

Pin both artifact revisions and their exact paths under the [common rules](README.md). Each
path must reach a readable regular UTF-8 text file without traversing a symlink. Use Bash
and AWK. Before running the command, confirm that the pinned requirements passed
[QG-REQUIREMENTS-STRUCTURE](QG-REQUIREMENTS-STRUCTURE.md) and are sponsor-approved. This is
an existing prerequisite, not a second approval or an input to the command. If the pinned
inputs, provenance or verifier cannot be established, report `BLOCKED`.

## Pass criteria

Use this small Markdown subset, with exact English headings, labels and separators and
prose in the project's language:

- An optional `# Title` comes first. The non-empty `##` sections in order are `Context`,
  `Design`, `Requirement coverage`, `Decisions`, `Implementation breakdown`,
  `Risks and constraints for testing`, `Open points`. No other headings are allowed except
  the element and breakdown headings below.
- `Design` contains one or more `### D-01: Resume or initialise a lesson` headings, each
  with a unique ID, a title and at least one body line. IDs use two or more ASCII digits
  after their prefix, as in the requirements format.
- `Requirement coverage` contains only lines like
  `- R-01 [AC-01] -> D-01: Initialise the lesson when none is active.` Every approved
  pair must occur. The authoritative IDs come only from the requirements document's
  `## Requirements` records (`- R-01: ...`) and `## Acceptance criteria` records
  (`- AC-01 [R-01]: ...`). Prose elsewhere does not create IDs. A criterion paired with
  any requirement other than its recorded one fails, as do unknown IDs and duplicate
  `(R, AC, D)` tuples. A pair may link to more than one element. Every design element
  must appear in coverage and in the breakdown.
- `Implementation breakdown` contains one or more headings like
  `### T-01 [D-01, D-02]: Update the lesson entry point`. Each task has a unique ID,
  an action and a comma-space-separated list of one or more distinct design IDs. Each
  heading is followed by exactly three non-empty lines in this order: `Target: ...`,
  `Depends on: ...`, and `Done: ...`. Dependencies are exactly `none` or a comma-space-
  separated list of distinct task IDs declared earlier in the document.
- Use LF or CRLF. Blank lines are allowed. Use unindented prose or simple lists outside
  the record formats above. No fences, HTML comments or tags, block quotes, indented
  blocks or link definitions. Titles, bodies, mechanisms, targets, done conditions and
  other prose must contain text beyond a list marker or checkbox. Common whitespace and
  punctuation, `&nbsp;`, empty links and bare `TBD`, `TODO`, `N/A` or `Unknown` do not count
  as text. Use an explicit statement if there are no open points.

## Verification method

Set Bash positional arguments to the approved requirements path and the design path in
that order (for example, `set -- 'requirements.md' 'design.md'`) and paste the command.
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
  if (( $# != 2 )) || ! regular_input "$1" || ! regular_input "$2"; then
    echo 'BLOCKED: supply readable regular requirements and design files without symlinks' >&2
    exit 2
  fi
  requirements=$1
  design=$2
  [[ $requirements == /* ]] || requirements=./$requirements
  [[ $design == /* ]] || design=./$design
  # Some AWK implementations silently truncate lines at a NUL byte.
  for file in "$requirements" "$design"; do
    if IFS= read -r -d '' bytes < "$file"; then
      echo 'BLOCKED: binary input' >&2
      exit 2
    fi
  done
  if ! result=$(awk '
    function fail(reason, location) {
      if (!error) error = (location ? location : source " line " FNR) ": " reason
    }
    function invalid_utf8(s) {
      gsub(multibyte, "", s)
      return s ~ /[\200-\377]/
    }
    function filled(s) {
      if (s ~ /^[ \t]/) return 0
      sub(/^([*+-]|[0-9]+[.)])([ \t]+|$)/, "", s)
      sub(/^\[[xX ]\]([ \t]+|$)/, "", s)
      gsub(/&nbsp;|\[[ \t]*\]\([^)]*\)/, "", s)
      gsub(/ | |​|﻿|–|—|…|•|«|»|“|”|‘|’/, "", s)
      sub(/^[[:punct:][:space:]]+/, "", s)
      sub(/[[:punct:][:space:]]+$/, "", s)
      return s ~ /[[:alnum:]\200-\377]/ && tolower(s) !~ /^(tbd|todo|n\/a|unknown)$/
    }
    function read_requirements(    id, ref) {
      if ($0 ~ /^##([ \t]|$)/) {
        requirements_section = 0
        if ($0 == "## Requirements") {
          if (requirement_heading++ || criterion_heading) fail("unexpected Requirements heading")
          requirements_section = 1
        } else if ($0 == "## Acceptance criteria") {
          if (criterion_heading++ || !requirement_heading) fail("unexpected Acceptance criteria heading")
          requirements_section = 2
        }
      } else if (requirements_section == 1) {
        if (!match($0, requirement_record) || !filled(substr($0, RLENGTH + 1))) {
          fail("invalid requirement record"); return
        }
        id = substr($2, 1, length($2) - 1)
        if (id in known_requirement) { fail("duplicate requirement " id); return }
        known_requirement[id] = 1
        requirement_id[++requirement_count] = id
      } else if (requirements_section == 2) {
        if (!match($0, criterion_record) || !filled(substr($0, RLENGTH + 1))) {
          fail("invalid acceptance criterion record"); return
        }
        ref = substr($3, 2, length($3) - 3)
        if (!(ref in known_requirement)) { fail("unknown requirement " ref); return }
        if ($2 in criterion_parent) { fail("duplicate acceptance criterion " $2); return }
        criterion_parent[$2] = ref
        requirement_has_criterion[ref] = 1
        criterion_id[++criterion_count] = $2
      }
    }
    function finish_requirements(    i, id) {
      requirements_finished = 1
      if (!requirement_count || !criterion_count) fail("missing requirements or acceptance criterion records", "requirements")
      for (i = 1; i <= requirement_count; i++) {
        id = requirement_id[i]
        if (!(id in requirement_has_criterion)) fail("no acceptance criterion for " id, "requirements")
      }
    }
    function finish_entry() {
      if (section == 2 && element != "" && !element_body) fail("empty body for " element)
      if (section == 5 && task != "" && fields != 3) fail("missing breakdown fields for " task)
    }
    function finish_section() {
      finish_entry()
      if (section && !section_body) fail("empty " heading[section])
    }
    function check_refs(list, kind,    refs, seen, n, i, id) {
      n = split(list, refs, ", ")
      for (i = 1; i <= n; i++) {
        id = refs[i]
        if (seen[id]++) fail("duplicate " kind " reference " id " in " task)
        if (kind == "design") {
          if (!(id in known_element)) fail("unknown design reference " id " in " task)
          tasked_element[id] = 1
        } else if (!(id in task_order) || task_order[id] >= task_count) {
          fail("dependency must name an earlier task: " id " in " task)
        }
      }
    }
    function read_design(    refs, start, label, value, r, ac, d) {
      if ($0 ~ /^#/) {
        if ($0 ~ /^# / && !section && !title && filled(substr($0, 3))) {
          title = 1; return
        }
        if ($0 ~ /^## /) {
          finish_section()
          if ($0 != heading[++section]) fail("unexpected heading: " $0)
          section_body = 0
          element = task = ""
          return
        }
        if (section == 2 && match($0, element_heading) && filled(substr($0, RLENGTH + 1))) {
          finish_entry()
          element = substr($2, 1, length($2) - 1)
          if (element in known_element) fail("duplicate design element " element)
          known_element[element] = 1
          element_id[++element_count] = element
          element_body = 0
          return
        }
        if (section == 5 && match($0, task_heading) && filled(substr($0, RLENGTH + 1))) {
          finish_entry()
          task = $2
          if (task in task_order) fail("duplicate task " task)
          task_order[task] = ++task_count
          start = index($0, "[") + 1
          refs = substr($0, start, index($0, "]") - start)
          check_refs(refs, "design")
          fields = 0
          return
        }
        fail("unexpected or malformed heading: " $0); return
      }
      if (!section) { fail("expected a heading"); return }
      if (section == 2) {
        if (!element) { fail("expected a design element heading"); return }
        if (!filled($0)) { fail("empty text"); return }
        element_body = 1
      } else if (section == 3) {
        if (!match($0, coverage_record) || !filled(substr($0, RLENGTH + 1))) {
          fail("invalid coverage record"); return
        }
        r = $2
        ac = substr($3, 2, length($3) - 2)
        d = substr($5, 1, length($5) - 1)
        if (!(r in known_requirement) || !(ac in criterion_parent) || criterion_parent[ac] != r)
          fail("unknown or mismatched approved pair " r " [" ac "]")
        if (!(d in known_element)) fail("unknown design element " d)
        if (coverage[r, ac, d]++) fail("duplicate coverage tuple")
        covered_criterion[ac] = covered_element[d] = 1
        coverage_count++
      } else if (section == 5) {
        if (!task) { fail("expected a breakdown item heading"); return }
        if (fields == 3) { fail("unexpected text after Done: in " task); return }
        label = field_label[++fields]
        value = substr($0, length(label) + 1)
        if (index($0, label) != 1 || !filled(value)) { fail("expected non-empty " label "for " task); return }
        if (fields == 2 && value != "none") {
          if (value !~ dependencies) { fail("invalid dependency list for " task); return }
          check_refs(value, "dependency")
        }
      } else if (!filled($0)) {
        fail("empty text"); return
      }
      section_body = 1
    }
    BEGIN {
      # Complete UTF-8 sequences of two, three or four bytes in the byte locale.
      multibyte = "[\302-\337][\200-\277]|" \
                  "(\340[\240-\277]|[\341-\354\356-\357][\200-\277]|\355[\200-\237])[\200-\277]|" \
                  "(\360[\220-\277]|[\361-\363][\200-\277]|\364[\200-\217])[\200-\277][\200-\277]"
      section_count = split("## Context|## Design|## Requirement coverage|## Decisions|## Implementation breakdown|" \
                            "## Risks and constraints for testing|## Open points", heading, /[|]/)
      split("Target: |Depends on: |Done: ", field_label, /[|]/)
      digits = "-[0-9][0-9]+"
      r_id = "R" digits; ac_id = "AC" digits; d_id = "D" digits; t_id = "T" digits
      requirement_record = "^- " r_id ": "
      criterion_record = "^- " ac_id " \\[" r_id "\\]: "
      coverage_record = "^- " r_id " \\[" ac_id "\\] -> " d_id ": "
      element_heading = "^### " d_id ": "
      task_heading = "^### " t_id " \\[" d_id "(, " d_id ")*\\]: "
      dependencies = "^" t_id "(, " t_id ")*$"
    }
    invalid_utf8($0) { blocked = source " line " FNR ": invalid UTF-8"; exit }
    source == "design" && !requirements_finished { finish_requirements() }
    { sub(/\r$/, "") }
    error || /^[ \t]*$/ { next }
    /^[ \t>]|```|~~~|<[!\/?a-zA-Z]|^\[.*\]:|[\001-\010\013-\037\177]/ { fail("unsupported Markdown"); next }
    source == "requirements" { read_requirements(); next }
    { read_design() }
    END {
      if (blocked) { print "BLOCKED: " blocked; exit }
      if (!requirements_finished) finish_requirements()
      if (!error) {
        finish_section()
        if (section != section_count) fail("incomplete design sections", "design")
        for (i = 1; i <= criterion_count; i++) {
          id = criterion_id[i]
          if (!(id in covered_criterion)) fail("uncovered approved pair " criterion_parent[id] " [" id "]", "design coverage")
        }
        for (i = 1; i <= element_count; i++) {
          id = element_id[i]
          if (!(id in covered_element)) fail("uncovered design element " id, "design coverage")
          if (!(id in tasked_element)) fail("design element missing from breakdown: " id, "design breakdown")
        }
      }
      if (error) print "FAILED: " error
      else print "PASSED: sections=" section " requirements=" requirement_count " criteria=" criterion_count \
                 " design-elements=" element_count " coverage-records=" coverage_count " breakdown-items=" task_count
    }' source=requirements "$requirements" source=design "$design"); then
    echo 'BLOCKED: unable to read or check requirements and design' >&2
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

Exit **0** means `PASSED`; **1** means `FAILED` (a structural or reference violation);
**2** means `BLOCKED` (missing or invalid input, or unavailable or failing verifier).
Discard partial output on verifier error. The example checks the two authoritative
requirements lists, not the full requirements gate, and does not check approval or input
provenance. A project-native verifier may substitute only if its evidence demonstrates
the same structural predicates on the same pinned inputs.

## Required evidence

Record both paths and their pinned revisions, the requirements gate result and approval
reference for that requirements revision, approved command version, environment, exit and
output per the [common rules](README.md). Include the counts of design sections,
requirements, criteria, design elements, coverage records and breakdown items on success,
or the diagnostic otherwise.

## On failure

Return design findings to the Architect for correction and recheck the revision. If the
verified requirements input is inconsistent, notify the Analyst and sponsor without
editing the approval baseline. For `BLOCKED`, stop and escalate the missing prerequisite
to the sponsor. Apply the [mandatory gate rules](README.md); the sponsor still decides
whether to approve the design.
