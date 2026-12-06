# Progress log

Living document. Update at the end of every working session, newest first.
A fresh chat should be able to resume from this file plus
[DECISIONS.md](DECISIONS.md) alone.

---

## 2026-12-06 — User-verified client; same pack runs on a dedicated server

### Verified (by the user)

- Mods load, boss structures spawn, Awakening abilities work, items work.
- Remaining observed quirk: BOMD's **Table of Elevation** does not allow flight
  in the player's area. BOMD's source only sets `allowFlying` inside the
  configured column (`tableOfElevationRadius` = 3, i.e. 7×7) and documents that
  it fails with mods that rewrite flight every tick. This is a mod interaction
  to investigate with BOMD/Awakening, not a Weave launch failure.

### Server result

- Fresh CLI install: `weave install --server --dir /tmp/weave-server-awakening`
  (NeoForge 21.1.268 + Connector + FFAPI), same 10 mod jars as the verified
  client, EULA accepted, `-Xms512M -Xmx2G`.
- Log: `Done (22.312s)!`, Mod List contains **Awakened 1.25.5** and **Bosses of
  Mass Destruction 1.10.2** (plus CCA, Cloth Config, Curios, FLK 1.13.14,
  FFAPI, GeckoLib, Player Animation Library), listener on `*:25565`, no crash
  reports, no mixin/dependency errors. Server was stopped after verification.
- Added `weave mods <dir> --server` so the same pack can be validated for the
  server side (client-only mods are skipped).

---

## 2026-12-06 — Client launch works (The Awakening + BOMD)

### Built

- CLI client launch: `install --download` now copies the vanilla client jar to
  the NeoForge version id, extracts native libraries, and accepts `--assets`.
- New `weave assets --dir` command downloads the 1.21.1 asset index and its
  objects with six workers and resumes on rerun; `weave launch` reads
  `weave/weave-profile.json`, applies `--username`/`--memory`, and starts Java.
- Fixed the launch profile to use **`neoforge-<version>` as `version_name`**, so
  NeoForge's `-DignoreList` excludes the game jar instead of a non-existent
  `1.21.1.jar`. Without this, BootstrapLauncher created two game modules and
  failed with a split-package error.
- Deduplicated the classpath: NeoForge overlays repeat some base libraries
  (Gson), which BootstrapLauncher rejects as a duplicate module key.
- Scanner: reads bundled `META-INF/jars` modules (Cardinal Components, Fabric
  API), compares Fabric hyphen ids with NeoForge underscore ids, treats the
  platform bridge as providing `fabric-api`, and does not fail on unresolved
  `${file.jarVersion}` placeholders.

### Verified (actually observed)

- Client launched from `/tmp/weave-client` with NeoForge 21.1.268, Connector
  2.0.0-beta.17, FFAPI 0.116.15, **The Awakening 1.25.5** (NeoForge) and
  **Bosses of Mass Destruction 1.10.2** (Fabric, via Connector). Resource
  manager listed both `mod/awakened` and `mod/bosses_of_mass_destruction`;
  sound engine and texture atlases started; process stayed alive at the main
  menu. Heap was capped at 3 GB.
- `weave mods` on that pack: `Resolution: no problems found.`
- Compatibility swaps required for this pack: FLK **1.13.14** (1.14.4 fails on
  a mapped kotlinx-serialization module), **GeckoLib NeoForge** and **Cloth
  Config NeoForge** (Fabric builds fail Connector mixin remapping).

### Not verified

- Clicking through gameplay, creating a world, or joining a server from this
  client (the user will test that).
- Other Fabric mods; Connector compatibility still varies per mod.

### Next actions

1. Have the launcher's Modrinth resolver prefer NeoForge builds of shared
   libraries on Weave profiles (GeckoLib, Cloth Config) and cap FLK at 1.13.x.
2. Add the new launch path to the launcher where it still uses its own Rust
   installer; keep both paths producing identical profiles.
3. Continue replacing Connector with `weave-runtime`.

---

## 2026-12-06 — Mixed packs work on a dedicated server (bridge)

### Built

- `weave-installer` now installs a **dedicated server**
  (`install --server`, official NeoForge `--install-server`) and a client.
- `Compatibility.java` downloads **Sinytra Connector 2.0.0-beta.17+1.21.1**
  (MIT) and **Forgified Fabric API 0.116.15+2.3.6+1.21.1** (Apache-2.0) from
  Modrinth, verifies SHA-1, writes `weave/bridge.json` and keeps both jars in
  `mods/`. Nothing is bundled; `--no-bridge` skips it and `weave bridge`
  repairs it.
- Launcher: `bridge.rs` does the same for Weave profiles, and mod resolution now
  accepts **both Fabric and NeoForge** builds (Modrinth facets/versions, CurseForge
  loader filter, MCP checks).
- Crash policy: README + `docs/CRASH_REPORTING.md` + GitHub crash template, and
  a launcher crash-dialog notice that sends reports to Weave, not mod authors.

### Verified (actually observed)

- `./gradlew :weave-installer:build` green.
- Installed a server: NeoForge **21.1.268**, Connector + FFAPI in `mods/`,
  plus a hand-built Fabric entrypoint mod and the real Fabric mod **Comforts
  9.0.5** (with Cardinal Components). Server log: Comforts remapped and in the
  Mod List, `[WeaveTest] FABRIC MOD LOADED`, `Done (4.300s)!`, world created.
  Run used `-Xmx1200M`, no client was started.

### Not verified

- Client-side Weave launch, rendering mods, or joining a server.
- Broad compatibility: only one real Fabric content mod was smoke-tested.
- Weave's own Fabric runtime: Connector is still the engine.

### Next actions

1. Client-side smoke test (user will do it): create a Weave profile with a
   Fabric + NeoForge pack, launch, check the bridge appears in `mods/`.
2. Replace Connector with `weave-runtime` (ModLauncher service, remap, Mixin)
   one component at a time; keep the bridge as a fallback.
3. Crash classification (mapping / mixin / missing API) in the launcher dialog.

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
- Any Fabric mod loading. (Superseded by the bridge entry above; Weave's own
  runtime still does not exist.)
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
