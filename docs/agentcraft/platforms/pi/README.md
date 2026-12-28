# Pi implementation

This is the first and reference implementation of the
[platform contract](../README.md) for [Pi](https://github.com/badlogic/pi-mono) with the
`pi-subagents` extension. It consists of:

- `platforms/pi/agents/<id>.md` — one **frontmatter-only** adapter per core agent (7 files);
- this README — install/update, the `access` mapping, assembly, metrics, limitations and the
  manual clean-up after a v1 installation.

The core contracts in [`agents/`](../../agents/README.md) are never edited for Pi. Everything
Pi-specific is here.

## Install and update

From a local clone of AgentCraft, into a target repository:

```bash
./setup.sh /path/to/target-repo            # first install: additive, never overwrites
./setup.sh --update /path/to/target-repo   # update files AgentCraft installed and you did not modify
```

Or in one command without cloning (downloads AgentCraft, runs `setup.sh`, removes its
temporary files):

```bash
curl -fsSL https://raw.githubusercontent.com/YuryKlimchuk/AgentCraft/refactor/v2/install.sh \
  | bash -s -- --ref refactor/v2 /path/to/target-repo
```

> The one-command download runs a script fetched over HTTPS without verifying a signature;
> treat it as a convenience, not a trust boundary. For a verifiable install, clone the
> repository (or set `AGENTCRAFT_SOURCE` to a local checkout) and run `setup.sh` directly.

What lands in the target repository:

| Target path | Content | Overwrite policy |
|---|---|---|
| `.pi/agents/<id>.md` | assembled Pi agents (see *Assembly*) | managed: updated by `--update` if unchanged since install |
| `.pi/skills/**` | skill directories from `skills/**` for all seven roles | managed |
| `docs/agentcraft/**` | agent contracts, machine gate definitions, workflow scenarios and reference READMEs | managed |
| `openspec/config.yaml`, `openspec/schemas/agentcraft/**` | OpenSpec integration files | only if absent; never overwritten |
| `AGENTS.md` | neutral template | only if absent; never overwritten |
| `.pi/agentcraft-manifest`, `.pi/agentcraft-version` | SHA-256 manifest of managed files and a version stamp | installer metadata |

`--update` replaces an installed file only if its hash still matches the manifest. Modified
or foreign files are left untouched, even if a foreign file happens to match the source.
`setup.sh` refuses symlinks on install paths without removing them, and refuses to install
into its own source directory. Repeated runs preserve unchanged assets. The version stamp
records the most recent successful install time and a source commit when known (`unknown`
for sources such as tarballs that have no Git checkout metadata).

With `pi-subagents` enabled, Pi loads `.pi/agents/*.md`; agents appear under their `name` and can be
invoked directly (e.g. by asking the session to run the `architect` agent on a task).

## `access` → Pi mapping

This table is the **only** place where the abstract `access` level of a contract is mapped
to Pi fields. The validator enforces it for every adapter.

| `access` (core) | `tools` (Pi) | `acceptanceRole` (Pi) |
|---|---|---|
| `read-only` | `read, grep, find, ls, bash` | `read-only` |
| `write-docs` | `read, grep, find, ls, bash, write` | `writer` |
| `write-code` | `read, grep, find, ls, bash, edit, write` | `writer` |

Current assignment:

| Agent | `access` | `tools` | `acceptanceRole` |
|---|---|---|---|
| `analyst` | `write-docs` | `read, grep, find, ls, bash, write` | `writer` |
| `architect` | `write-docs` | `read, grep, find, ls, bash, write` | `writer` |
| `product-owner` | `write-docs` | `read, grep, find, ls, bash, write` | `writer` |
| `qa-planner` | `write-docs` | `read, grep, find, ls, bash, write` | `writer` |
| `developer` | `write-code` | `read, grep, find, ls, bash, edit, write` | `writer` |
| `code-reviewer` | `read-only` | `read, grep, find, ls, bash` | `read-only` |
| `qa-tester` | `read-only` | `read, grep, find, ls, bash` | `read-only` |

Notes on the mapping:

- `write-docs` gets `write` but not `edit`: the role creates or rewrites whole documents;
  it has no business making surgical edits to existing source files. The prohibition on
  touching code remains contractual (`Forbidden Actions`), since `write` can technically
  target any path.
- **`read-only` and `bash`.** Pi has no read-only shell. The restriction is therefore
  **contractual**: `code-reviewer` uses `bash` only for non-mutating inspection such as
  `git diff` and `git log`, never to build or test. `qa-tester` may run verification with
  its contract's restrictions on disposable outputs and test data. `acceptanceRole: read-only`
  configures automatic acceptance inference; it is not a filesystem sandbox or a change
  to tool access.

## Adapter file format

`platforms/pi/agents/<id>.md` contains frontmatter and nothing else:

```yaml
---
name: architect
description: <the core contract's summary, verbatim>
tools: read, grep, find, ls, bash, write
acceptanceRole: writer
thinking: high
systemPromptMode: replace
inheritProjectContext: true
inheritSkills: false
---
```

| Field | Rule |
|---|---|
| `name` | equals the core `id` and the file name |
| `description` | equals the core `summary` character for character — this is what the session sees when choosing an agent |
| `tools` | from the mapping table, by the core `access` |
| `acceptanceRole` | from the mapping table |
| `thinking` | `high` for all roles |
| `systemPromptMode` | `replace` — the contract body **is** the system prompt; Pi's default agent prompt is not prepended (responsibility 1) |
| `inheritProjectContext` | `true` — the agent sees the target repository's `AGENTS.md` and project context |
| `inheritSkills` | `false` — the agent gets only skills listed in `skills:` (responsibility 2) |
| `skills` | optional; one name or a comma-separated list of distinct names, each resolving to a skill under `.pi/skills/`; omit for unassigned roles |

Not used: `advertise` (removed from `pi-subagents`); `contact_supervisor` in `tools` (see
*Escalation*).

## Assembly: how `setup.sh` builds an installed agent

For each core contract `agents/<id>.md`, `setup.sh` produces `.pi/agents/<id>.md` as a
deterministic concatenation — no templating, no generation:

```
<contents of platforms/pi/agents/<id>.md>     # the Pi frontmatter block, as is
<newline>
<body of agents/<id>.md>                       # everything after the core frontmatter
```

The core frontmatter (`id`, `title`, `summary`, `access`) is dropped. The ten sections are
copied without rewriting their content, with a single blank separator before the body.
Logical references in these bodies, such as `skills/README.md` and `quality-gates/README.md`,
refer to their original source paths or to the same paths under `docs/agentcraft/` in the
installed target. The manifest hashes the assembled file, so the usual `--update` rules apply.

Because `systemPromptMode: replace` is set, the agent's system prompt is exactly the contract
body plus whatever `pi-subagents` injects at run time (project context, skill instructions,
and the escalation bridge described next).

## Escalation

The contracts say, neutrally, "escalate to the sponsor through the platform's channel". On
Pi this channel is the `contact_supervisor` tool. It is **not listed in `tools`** in the
adapters: `pi-subagents` injects the escalation instructions into the agent's prompt and
adds `contact_supervisor` to the agent's allowlist when its runtime bridge is active
(`intercomBridge`). If the bridge is unavailable, the agent should stop and report the
blocker in its final response rather than guess or silently proceed.

## Choosing an LLM per role

AgentCraft role contracts do not select an LLM. The shipped Pi adapters omit `model`, so
neither a provider account nor a particular model is an installation requirement. Choose a
model per role in Pi's native settings. Put shared project policy in `.pi/settings.json` in
the target repository, or use `~/.pi/agent/settings.json` for a personal setup. Merge the
example into the existing settings; `setup.sh` neither creates nor edits either file.

Example, not recommended defaults. Replace the model IDs with `provider/model` IDs
available to your session. A deliberate shared default is fine for unlisted roles.

```json
{
  "subagents": {
    "defaultModel": "openai-codex/gpt-6.2-sol",
    "agentOverrides": {
      "product-owner": { "model": "openai-codex/gpt-6.2-sol" },
      "analyst": { "model": "openai-codex/gpt-6.2-sol" },
      "architect": { "model": "openai-codex/gpt-6.3-astra" },
      "qa-planner": { "model": "openai-codex/gpt-6.3-astra" },
      "developer": { "model": "openai-codex/gpt-6.2-sol" },
      "code-reviewer": { "model": "openai-codex/gpt-6.2-sol" },
      "qa-tester": { "model": "openai-codex/gpt-6.2-sol" }
    }
  }
}
```

The keys under `agentOverrides` are the installed role IDs. To change one run without
editing settings, use a per-run model override. For native Pi children, resolution from
highest to lowest priority is: per-run override, provider-scoped role override for the
parent provider, ordinary role override, agent frontmatter, subagent default, and parent
session model. Trusted project settings take priority over user settings. See the
[pi-subagents model documentation](https://github.com/nicobailon/pi-subagents/blob/main/docs/models.md)
for the exact controls and provider scopes. Check the **resolved** model in the first
run's record rather than assuming that a settings entry was applied.

## Metrics: where the `Completion report` numbers come from

Responsibility (7) of the platform contract calls for per-agent-run measurements. In
`pi-subagents` 0.91, for a single-agent asynchronous launch, read the finished run's
`status.json` in the run's async directory (see the extension's
[observability documentation](https://github.com/nicobailon/pi-subagents/blob/main/docs/observability.md)).
Record the source `runId` and read the measured values from `steps[0]`, not the top-level
aggregate. For a manually supervised pilot, one single-agent launch per attempt keeps
this mapping unambiguous. For a native Pi workflow, use each child's own record; never
add the parent aggregate on top of its children.

| `Completion report` column | Field in `steps[0]` | Unit / note |
|---|---|---|
| Duration | `durationMs` | milliseconds; convert to `mm:ss` |
| Tokens | `tokens.total` | input + output; `tokens.input` and `tokens.output` provide the split |
| Estimated LLM cost | `totalCost.costUsd` | USD reported by the extension; not an invoice amount |
| Tool calls | `toolCount` | number of tool invocations |
| Turns | `turnCount` | number of assistant turns |
| Model | `model` | resolved model; do not substitute `requestedModel` |

Foreground tool results use a different shape: each `details.results` entry has `model`
and `usage` (`input`, `output`, `cacheRead`, `cacheWrite`, `cost`, `turns`). Do not treat
foreground `details.totalCost` as a child-level figure. Use the async source when all six
metrics are needed. Record the reported model separately from the requested model when
they differ. Keep failed, interrupted and repeated attempts that consumed usage; record
`n/a` for unavailable measurements and explain if a subtotal is incomplete. Do not
replace unknown with zero, round before summing, or infer actual provider charges from
model usage. In particular, a subscription can show a non-zero USD estimate without a
separate charge for that run. Use the provider's billing statement for actual spend
and report it separately when it can be attributed. Scope these totals to child-agent
runs; the parent session, CI and other external charges are excluded. Copy values from
completed records while they are available; AgentCraft does not collect or persist them.

Example: if two QA Planner attempts report USD 0.18 and USD 0.07, report USD 0.25 for
that role. If a third attempt consumed tokens but has no cost record, keep its row as
`n/a` and label USD 0.25 a partial estimate (two of three attempts measured).

## Machine gates

`setup.sh` installs the gate definitions under `docs/agentcraft/quality-gates/` as
managed reference documents. Pi does not execute them. Apply the project's regular tools
or existing CI to the candidate. Validate the product brief, requirements, design and test
plan before sponsor review, and implementation before independent review and QA. After QA,
the caller can use a temporary copy of the QA Tester's final response for the QA report
structure check.

## Starting a workflow

1. In the target repository, open [the installed scenario index](../../workflows/README.md)
   (`docs/agentcraft/workflows/README.md` in an installation). Pick a scenario by its scope;
   agree the scenario inputs, artifact locations and sponsor before starting.
2. In the parent session, request one installed role by its agent ID and supply the step's
   exact inputs. The parent records machine evidence and obtains each human decision
   before proceeding. On failure, return to the owner named in the scenario or escalate
   an unmet prerequisite. Human-only work is not a subagent run.
3. Record the outcome and per-attempt metrics in the scenario's completion report.
   AgentCraft does not start, chain or schedule any of these steps.

## Skills on Pi

- `setup.sh` copies `skills/**` to `.pi/skills/**` preserving the group directories. Pi
  discovers `SKILL.md` recursively at any depth, so grouping has no effect on discovery.
- Assignment is by name in the adapter's `skills:` list with `inheritSkills: false`, so an
  agent gets exactly the listed skills and nothing from the target repository's own
  `.pi/skills/`.
- Skill names must be unique across **all** of `.pi/skills/` — including skills the target
  repository already had. A name clash resolves unpredictably; this is why the v1 clean-up
  below matters.
- All seven adapters list skills. See the [skill catalogue](../../skills/README.md).

## Upgrading from v1

`setup.sh` adds and updates; it does not delete. A repository that had AgentCraft v1
installed keeps the v1 files after a v2 `--update`. Remove them manually; each item says
why it matters.

| Remove | Why |
|---|---|
| `.pi/agents/dev-*.md` — the two v1 agent files whose names start with `dev-` (the v1 implementer and reviewer roles) | they are replaced by `developer` and `code-reviewer`; left in place they appear as extra agents with the v1 prompts and v1 process instructions |
| other obsolete `.pi/agents/*.md` that you can identify as v1-installed | `--update` refreshes a file only with a matching manifest record and unchanged content. If no record exists, use a fresh target or manually reconcile the old file before installing |
| `.pi/skills/<name>/` for every one of the 16 v1 skills (`code-review`, `codebase-design`, `diagnosing-bugs`, `domain-driven-design`, `domain-modeling`, `grill-me`, `hexagonal-architecture`, `java-code-style`, `openspec`, `rest-api-conventions`, `spring-data-jpa`, `spring-explore`, `spring-modulith-module`, `tdd`, `testing-pyramid`, `transactional-patterns`) — unless your repository uses them independently of AgentCraft | not migrated verbatim; the current profile uses distinct names and does not assign the old copies |
| `docs/agentcraft/*.md` files that v2 does not install — v2 installs only `README.md` and the seven `<id>.md` from `agents/`, plus `skills/README.md`, the `quality-gates/` Markdown definitions and model, the workflow model and scenarios under `workflows/`, `integrations/openspec/README.md`, `platforms/README.md` and `platforms/pi/README.md` (under their directory names). Identify obsolete v1 files before removing anything; other files may be user-owned | they describe a fixed multi-stage process, a state file and stage-numbered gates that no longer exist; agents with `inheritProjectContext: true` may read them and follow obsolete rules |
| the v1 workflow state file in the repository root, if present | v2 has no state file; a stale one misleads anyone reading it |
| your `AGENTS.md` **if** it is the unmodified v1 template | the v1 template prescribed the stage process and gate table; v2 ships a neutral template that `setup.sh` installs only when `AGENTS.md` is absent. If you customised `AGENTS.md`, keep it and delete the v1 process sections by hand |
| `openspec/config.yaml` **if** it is the unmodified v1 file | the v1 config carried process rules; the v2 integration uses `schema: agentcraft`. `setup.sh` never overwrites this file, so replace it manually, then re-run `setup.sh` to install the schema |

After clean-up, run `./setup.sh --update /path/to/target-repo` once more and check the
installed agents and any skip messages. The installer does not prune old files.
