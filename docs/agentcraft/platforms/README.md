# Platforms — the platform implementation contract

AgentCraft defines the team; an **agent platform** runs it. A *platform implementation* is
the thin layer that takes the platform-independent core — [agent contracts](../agents/README.md),
[skills](../skills/README.md), [quality gates](../quality-gates/README.md),
[workflows](../workflows/README.md) — and installs it into a repository in the form a specific
platform understands. The core never changes to accommodate a platform; a platform adapts
to the core.

Each implementation lives in `platforms/<name>/` and consists of:

- `README.md` — how to install and update, how `access` maps to the platform's permissions,
  how an agent is assembled, where run metrics come from, platform-specific limitations;
- the adapter files the platform needs (for Pi: one frontmatter-only file per agent);
- the installation logic, or its platform-specific part, if it is not already handled by
  `setup.sh`.

| Implementation | Status |
|---|---|
| [`pi/`](pi/README.md) | first and reference implementation |

## Responsibilities of every implementation

An implementation is complete when it fulfils all seven. Where a responsibility cannot be
met in iteration 1 because the corresponding core entities do not exist yet, it is marked
**N/A (iteration 1)** and the README of the implementation must say so.

| # | Responsibility | Iteration 1 |
|---|---|---|
| 1 | **The agent receives the full text of its contract.** The body of `agents/<id>.md` reaches the agent verbatim — not summarised, not merged with a platform default prompt that contradicts it. If the platform has its own default system prompt, the implementation replaces it rather than appending to it. | required |
| 2 | **The agent receives exactly its assigned skills.** The skills named for the agent are available to it; no other skills are — in particular, none inherited from the target repository or from other agents. Assignment is by skill name; the implementation resolves names to the installed skill files. | required; all seven roles have assigned skills |
| 3 | **Permissions match `access`** (`read-only` / `write-docs` / `write-code`) as closely as the platform allows. Where the platform cannot enforce the distinction (e.g. a shell that can write), the remainder is a contractual prohibition in the contract's `Forbidden Actions`, and the implementation's README documents the gap honestly. | required |
| 4 | **Quality gates and workflows are available as files** in the target repository, so that a human or an agent can read them. | gate and scenario definitions are installed |
| 5 | **There is a way to start a scenario** — a documented entry point (manual instructions, prompt template, command, or equivalent) for starting a workflow. | manual entry point; no automation required |
| 6 | **Installation and update do not destroy user files.** Installing into a repository with existing content adds or updates new files and updates only unchanged AgentCraft-managed assets; it never replaces user-owned assets or follows symlinks on install paths and is safe to run repeatedly. | required |
| 7 | **Every agent run yields execution metrics**: duration, tokens, estimated LLM cost, number of turns, number of tool calls, resolved model. These feed the `Completion report` table of a workflow (see [`workflows/README.md`](../workflows/README.md), section *Completion report*). The implementation's README names the exact fields or API of the platform that provide each value, and states what to do when the platform cannot provide one. | required |

## What an implementation must not do

- It must not modify the core to make the platform work. Platform-specific fields live in
  the adapter files, never in `agents/`, `skills/`, `quality-gates/`, `workflows/` or
  `integrations/`.
- It must not introduce behaviour the contracts do not describe (automatic chaining of
  agents, hidden state, background processes). The platform runs one agent when asked.
- It must not require a fixed LLM for a role from the core. Document where operators
  select models per role on the platform and how to identify the resolved model after launch.
- It must not depend on a methodology integration; `integrations/` are optional for the
  target repository and must stay optional for the platform.

## How to add a new platform

1. Create `platforms/<name>/` with a `README.md` that covers, at minimum: install and
   update procedure; the `access` → permissions mapping as a table; how the contract body
   reaches the agent (responsibility 1); how skills are assigned by name (2); which part of
   `access` is enforced and which is contractual (3); the source of each of the six metrics
   (7); and anything the platform cannot do.
2. Add the adapter files the platform needs — one per agent in `agents/`, named by the
   agent `id`. Keep them minimal: only what the platform requires. Reuse the contract's
   `summary` for any description field verbatim.
3. Extend `setup.sh` (or add a platform-specific installer invoked by it) so that it
   assembles and installs the agents for the new platform without touching the core and
   without breaking the existing platform's installation. Preserve the manifest,
   idempotency and symlink protections.
4. Add validator checks in `tests/validate.mjs` mirroring the Pi layer checks: one adapter
   per core agent, name and description consistency, permissions consistent with `access`,
   skill references resolvable.
5. Add setup regression tests for the new platform's install paths.
6. Document the platform in the top-level README and add it to the table above.

An implementation that requires changing an agent contract is a signal that either the
contract contains something platform-specific (fix the contract) or the platform cannot run
the contract (document the limitation in the implementation's README).
