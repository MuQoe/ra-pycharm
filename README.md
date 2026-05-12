# ra-pycharm

PyCharm plugin for [Research Assistant (RA)](https://github.com/MuQoe/research-assistant) — a control panel surface for the RA Claude Code plugin.

## What this does

`ra-pycharm` exposes the running RA agent inside PyCharm. Skills like `ra:research-loop`, `ra:auto`, `ra:ideate`, `ra:milestone`, and `ra:run` launch from a tool window, the active mission and experiment state pulled from `.omc/state/` show up in the IDE, and PRDs / milestone specs render in a JCEF webview. Process output streams into a console attached to the running `claude` CLI subprocess.

## What this is NOT

This plugin does NOT reimplement the RA agent. The actual agent (Claude + RA skills) runs as a `claude` CLI subprocess. The plugin is a thin IDE-side control panel — no model calls, no rule engine, no copy of `.omc/`-aware skills. If the CLI plugin updates, this plugin keeps working.

## Architecture

```
+-----------------+   spawn   +----------------+
|  ra-pycharm     |---------->|  claude CLI    |
|  (this plugin)  |  stdout   |  (RA skills)   |
|                 |<----------|                |
+-----------------+           +----------------+
        |                              |
        | VFS listener                 | edits files in
        v                              v
+--------------------------+   +---------------+
| RA Notifications balloon |   | working tree  |
|  -> Alt+0 Local Changes  |   |  + .omc/      |
+--------------------------+   +---------------+
```

The plugin reads (never writes) `.omc/state/sessions/*-state.json`, `.omc/state/mission-state.json`, and `.omc/ra/experiments/*.json` to render dashboards. Agent state is owned by the CLI; the IDE is a window onto it.

## Tool window tabs (right side of IDE)

1. **Dashboard** — Active mode status, quick-start grid for 9 common skills (`research-loop`, `auto`, `ideate`, `milestone`, `run`, `debug`, `verify`, `report`, `cancel`), mission HUD list, experiment queue. Double-click any mission or experiment row to open its underlying state JSON.
2. **PRD / Spec** — Markdown rendering of `prd.json`, milestone specs at `.omc/ra/milestones/*/m*/spec/spec.md`, ideate verdicts at `.omc/ra/ideate/*/verdict/approved.md`, and `.omc/ra/specs/*/{requirements,design,tasks}.md`. Uses JCEF webview when available, falls back to a styled `JEditorPane` otherwise. Theme-aware via `UIUtil.getLabelForeground()` / `UIUtil.getPanelBackground()`.
3. **Agent Log** — Live stdout/stderr of the running `claude` subprocess via a `ConsoleView`. Toolbar: Clear, Stop Process, Resume Last Session (lists recent session ids from `~/.claude/projects/<projectName>/*.jsonl`).
4. **Files** — Tree navigator rooted at `.omc/ra/`. Double-click any file to open in the IDE editor. Right-click for Open / Copy Path. Skips `node_modules`, `.git`, `__pycache__`.

Plus a status bar widget that polls every 5 seconds: shows `RA · <mode> · <phase>` when active, `RA · idle` otherwise. Click to focus the tool window.

## File diff viewing

This plugin does NOT have its own diff viewer. It uses PyCharm's built-in Local Changes tool window (`Alt+0`). When the agent writes files, an `RA Notifications` balloon points there. Rationale: the IDE's diff viewer is decades-mature with git integration, ignore-whitespace, line-by-line accept, and search — there is no reason to reinvent it.

The VFS listener filters: only project-root paths, only writes/creates, only when an RA subprocess is registered as running. User-driven edits do not produce notifications.

## Build & run

Prerequisites: JDK 21 (the project targets PyCharm 2025.2 which requires JDK 21).

```
./gradlew runIde
```

This launches a sandboxed PyCharm with the plugin installed.

Other useful tasks:

```
./gradlew buildPlugin      # produces a distributable zip
./gradlew test             # runs the smoke tests
./gradlew verifyPlugin     # IntelliJ Plugin Verifier
```

## Installation (from JetBrains Marketplace)

Not yet published. For now build locally:

```
./gradlew buildPlugin
```

Then install the produced zip via PyCharm Settings → Plugins → gear icon → "Install Plugin from Disk".

## Project layout

```
src/main/kotlin/com/muqoe/rapycharm/
├── RaToolWindowFactory.kt    — entry point, builds 4-tab tool window
├── RaBundle.kt               — i18n helper (DynamicBundle wrapper)
├── dashboard/                — Tab 1 (skill grid, state card, mission HUD, exp queue)
├── prd/                      — Tab 2 (markdown viewer via JCEF, commonmark-java)
├── log/                      — Tab 3 (ConsoleView attached to subprocess)
├── files/                    — Tab 4 (.omc/ra/ tree navigator)
├── subprocess/               — claude CLI process lifecycle (project service)
├── vfs/                      — file change listener
├── state/                    — reads .omc/state/sessions/*-state.json + missions + experiments
└── statusbar/                — status bar widget
```

## Roadmap (post-MVP)

- (a) AskUserQuestion interception (parse NDJSON stream → show native PyCharm dialog).
- (b) Inline mini diff card on Dashboard for quick scan without `Alt+0`.
- (c) ACP (Agent Client Protocol) variant — for cross-IDE / Zed compatibility.
- (d) Session-id capture from `stream-json` output so Resume populates automatically.
- (e) Configurable poll interval and opt-out for the status bar widget.

## License

Apache 2.0 (inherited from template). See `LICENSE`.
