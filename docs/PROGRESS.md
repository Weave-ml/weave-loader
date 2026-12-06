# Progress log

Living document. Update at the end of every working session, newest first.
A fresh chat should be able to resume from this file plus
[DECISIONS.md](DECISIONS.md) alone.

---

## 2026-12-06 — M0 complete

### Built

- Repository scaffolding for `weave-loader` (Gradle multi-module, Java 21,
  low-memory defaults) and `weave-launcher` (Tauri 2 desktop app: Rust + React).
- `weave-api`: `WeaveInitializer`, `WeaveContext`, `WeaveSide`, `WeaveLogger`,
  `WeavePlatform` (installable, single-assignment).
- `weave-metadata`: three manifest readers, `Version`/`VersionRange` for SemVer
  and Maven ranges, `ModScanner`, `ModResolver` with mixed-pack reports.
- `weave-installer`: version JSON model, rule evaluator, profile merger, launch
  plan builder, Mojang client with SHA-1 verification, NeoForge installer
  wrapper, Java locator, CLI (`doctor`, `versions`, `mods`, `install`).
- Launcher: Tauri desktop app with profiles (Weave/Fabric/NeoForge/Vanilla),
  Modrinth/CurseForge mods, pack import/export, offline and Microsoft accounts,
  instance/log windows and crash diagnosis. No presets are bundled. A `weave`
  profile installs NeoForge 21.1.x on 1.21.1 and resolves NeoForge builds until
  the Fabric runtime exists; non-1.21.1 Weave profiles are rejected.

### Verified (actually observed)

- `./gradlew build` passes; 22 tests green (14 in `weave-metadata`: version/range,
  manifest readers, mixed-pack resolver; 8 in `weave-installer`: launch plan,
  rule evaluation, profile merge, library coordinates).
- Real install into `/tmp/weave-test`: NeoForge 21.1.268 installed through the
  official headless installer; merged profile written with mainClass
  `cpw.mods.bootstraplauncher.BootstrapLauncher`, 95 classpath entries, 25 JVM
  args; 144 libraries downloaded; 195 MB on disk.
- Launcher: `bun run build` (tsc + Vite) passes, and `cargo check --tests`
  passes with `CARGO_BUILD_JOBS=2`. Its install/launch backend is the author's
  proven launcher implementation, ported; a real game launch has not been
  re-observed in this repository yet.

### Not verified

- Launching Minecraft itself (no game window was opened; no account).
- Any Fabric mod loading. The Fabric runtime does not exist yet.
- Mixin, remapping, access wideners.

### Decisions taken

See [DECISIONS.md](DECISIONS.md). Most important: NeoForge host, MIT for Weave's
code, official NeoForge installer for M1, Tauri desktop launcher.

### Next actions (start here)

1. Smoke-test the launcher end to end: create a Weave 1.21.1 profile, install,
   launch, open Mods and Presets. Replace the placeholder launcher icon.
2. `weave-runtime` module: ModLauncher `ITransformationService` + service file.
   It must compile against FML/ModLauncher artifacts (compileOnly) and be loaded
   by the installed instance. Keep Gradle memory capped.
3. Stand up a test instance with a trivial NeoForge mod to prove the runtime is
   in the pipeline before touching Fabric.
4. Then M2 discovery: `IModFileCandidateLocator` for `fabric.mod.json`.

### Open questions

- Does the Weave runtime ship as a mod jar in `mods/` or as a `libraries/` entry
  on the module path? (Leaning: both — a bootstrap jar in libraries, service
  files inside.)
- Remap up front or lazily per class? Measure on the dev machine in M3.
- How much of Fabric API can be covered without forking FFAPI? Prototype the
  registry and networking bridges first.

---

## Template for new entries

```
## YYYY-MM-DD — milestone / focus

### Built
- ...

### Verified
- command + observed result

### Not verified / broken
- ...

### Next
1. ...
```
