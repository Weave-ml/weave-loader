# Roadmap

Target: **Minecraft 1.21.1**, Java 21, NeoForge 21.1.x, Fabric Loader 0.16.x.

Effort is expressed in focused working sessions, not calendar time. Exit
criteria are binary and testable; a milestone is not done because the code
exists, but because the criterion was observed.

---

## M0 — Foundation *(done, 2026-12-06)*

Scope: research, repositories, metadata engine, installer, desktop launcher,
progress tracking.

Exit criteria:

- [x] Research document covering both loaders, Connector, licenses, distribution.
- [x] Architecture document with a chosen approach and rejected alternatives.
- [x] `weave-metadata` reads all three manifests and resolves a mixed pack (tests).
- [x] `weave-installer` installs Minecraft 1.21.1 + NeoForge 21.1.268 headlessly
      and writes a merged launch profile (observed, 144 libraries, 195 MB).
- [x] Launcher repository builds, installs and shows a UI.
- [x] Progress log that a fresh chat can resume from.

## M1 — A Weave instance that boots

Scope: make the installed instance launch reliably; first native Weave mod loads.

- [ ] Add `-Dweave.instance=true` and a Weave version stamp to the launch args.
- [ ] Native processors for the NeoForge install profile (drop the official
      installer; verify patched client SHA against the profile).
- [ ] Asset download + natives extraction in the launcher, with progress and
      resume.
- [ ] `weave-runtime` skeleton: a ModLauncher `ITransformationService` registered
      by service file, logging its phase and mod list.
- [ ] A `weave.mod.json` test mod whose `WeaveInitializer` prints a banner.
- [ ] Launcher can launch and stream the log; heap capped by settings.
- [ ] Crash: write `weave/reports/last-launch.json` with profile + mod list.

**Exit:** instance starts, main menu appears, the test mod's banner is in the log,
and the launcher shows the log live.

## M2 — Fabric mods load

Scope: the first real bridge. Not "all mods work"; "simple mods work".

> **Delivered 2026-12-06 through the Connector bridge** (server verified).
> Fabric mods now load next to NeoForge mods on 1.21.1. The checkboxes below
> describe Weave's own clean-room runtime, which replaces the bridge later.

- [x] Fabric mods load next to NeoForge mods on a dedicated server (bridge).
- [x] Dedicated-server install path (`weave install --server`).
- [x] Client and server mod resolution accepting both ecosystems.

- [ ] `IModFileCandidateLocator` + `IModFileReader` for `fabric.mod.json` jars.
- [ ] Synthetic FML mod file with environment, deps and mixin configs.
- [ ] Fabric Loader API shim: `FabricLoader`, `ModContainer`, `ObjectShare`,
      entrypoints, side checks.
- [ ] Entrypoint invocation at the correct FML phase.
- [ ] Remap pipeline: intermediary → official, tiny-remapper, cache by hash.
- [ ] Mixin: isolated Fabric fork, config registration, refmap remap.
- [ ] Access widener → access transformer conversion.
- [ ] Bridge modules: `fabric-api-base`, keybinds, commands, networking
      (play payloads), resource loader, registry adapters.
- [ ] Compatibility fixtures: 5 Fabric mods that load and one that is known-bad,
      with a report explaining why.

**Exit:** a curated set of 5 Fabric mods (including Fabric API and one content
mod) loads alongside NeoForge mods, and the pre-flight report matches reality.

## M3 — Compatibility and robustness

Scope: turn a demo into something players can use.

- [ ] Compatibility matrix (`docs/COMPAT.md`), generated from test runs.
- [ ] Mixin patch framework with fixtures (field type changes, added parameters,
      redirects, Forge-rewritten methods).
- [ ] Native installer processors (no second JVM, full progress, hash checks).
- [ ] Remap cache integrity + eviction; measure cold/warm launch times.
- [ ] Crash diagnostics: classify common failures (mapping, mixin, missing API)
      and explain them in the launcher.
- [ ] Nested jar (JiJ) support for both ecosystems.
- [ ] Launcher: mod browser (Modrinth API), dependency install, pack import.

**Exit:** 50-mod mixed pack installs and launches from the launcher; top 5 known
failures are documented with causes.

## M4 — One API for mod authors

Scope: make Weave the easiest target, not just a compatibility layer.

- [ ] `weave-api` grows: events, registry helpers, networking, config, side
      abstractions, all implemented over both platforms.
- [ ] Gradle plugin `org.weavemc.gradle` producing a universal jar from one source
      set, with `weave.mod.json` generation.
- [ ] Template mod + `weave dev` run configuration (no manual Gradle setup).
- [ ] Documentation site: "write once, run on Fabric, NeoForge and Weave".
- [ ] Migration guide from `fabric.mod.json` and `neoforge.mods.toml`.

**Exit:** a new mod created from the template runs unmodified on Fabric,
NeoForge and Weave.

## M5 — Distribution

- [x] Launcher desktop shell (Tauri 2 app for Linux).
- [ ] Launcher auto-update and signed builds.
- [x] Weave pack format + importer/exporter; Modrinth `.mrpack` import.
- [ ] Microsoft auth (requires Mojang app approval; offline until then).
- [ ] Server support (`weave-server` installer, headless).
- [ ] Telemetry-free crash reporting (opt-in, local by default).
- [ ] Legal review of bundled licenses and EULA compliance.

**Exit:** a player can download the launcher, sign in, install a mixed pack and
join a Weave server without touching a terminal.

## Backlog / ideas

- Automatic mixin conflict patching from crash reports (evidence-based, opt-in).
- Per-mod isolation levels (which mods are known-good on which tier).
- "Weave Doctor" website that analyses a pack's jars without running the game.
- Loader-agnostic mod metadata endpoint for pack authors.
- Quilt support (probably free once Fabric works; verify).

## Non-goals

- Mobile/console launchers, piracy, offline-mode authentication servers.
- Bundling Minecraft, assets or mods.
- Reimplementing OptiFine.
