# Weave architecture

Status: design for M1–M3. Everything marked *(M1)* is implemented in this
repository today.

## 1. Shape of a Weave instance

```
~/.weave/instances/<name>/
├── versions/1.21.1/1.21.1.jar          vanilla client (Mojang)
├── libraries/                          Mojang + NeoForge + Weave jars
├── assets/                             asset index + objects
├── natives/                            extracted native libraries
├── mods/                               Fabric, NeoForge and Weave jars
├── config/  saves/  logs/
├── weave/
│   ├── weave-profile.json              merged launch profile (M1)
│   ├── cache/                          remapped jars, download cache
│   └── reports/                        resolution + crash reports
└── launcher_profiles.json              for the NeoForge installer
```

A Weave instance is **a normal Minecraft version profile**. Any launcher that
can run a custom version JSON can run Weave; our launcher is a convenience, not
a lock-in.

## 2. Layers

```
┌────────────────────────────────────────────────────────────┐
│ weave-launcher (Node + React)                              │
│  accounts · instances · mod management · progress · logs   │
└───────────────┬────────────────────────────────────────────┘
                │ installs, writes profile, spawns java
┌───────────────▼────────────────────────────────────────────┐
│ Weave instance                                             │
│                                                            │
│  BootstrapLauncher (NeoForge)                              │
│    └── ModLauncher + securejarhandler module layer         │
│          ├── FML transformation service   (NeoForge mods)  │
│          └── Weave transformation service (M2)             │
│                ├── Weave Fabric Runtime                    │
│                │     ├── Fabric mod discovery              │
│                │     ├── remap intermediary → official    │
│                │     ├── entrypoint invocation             │
│                │     └── Fabric Loader API shim            │
│                ├── Weave Fabric API bridge                 │
│                └── Weave native mods (weave.mod.json)      │
└────────────────────────────────────────────────────────────┘
```

### Why NeoForge is the host

FML already provides a hardened module layer, access transformers, JarJar,
mod-file discovery services and a launch target. Reusing it means Weave only has
to own the Fabric side. The alternative (hosting Fabric and emulating FML) would
require reimplementing the module system, which is both harder and more fragile.

### Public seams we rely on

- `net.neoforged.neoforgespi.locating.IModFileCandidateLocator` — add jars.
- `net.neoforged.neoforgespi.locating.IModFileReader` — create mod files.
- `cpw.mods.modlauncher.api.ITransformationService` — register transformers.
- `ITransformer` / `ILaunchPluginService` — transform classes and launch plugins.
- ModLauncher's `--launchTarget` and `-DlegacyClassPath` contract.

These are stable public APIs. We do not patch NeoForge internals.

## 3. Launch pipeline

*(M1 implemented in `weave-installer`.)*

1. Read Mojang `version_manifest_v2.json`, select the game version.
2. Read the version JSON: libraries, arguments, asset index, Java requirement.
3. Resolve the NeoForge build for that game version (Maven metadata, series
   `1.21.1 → 21.1.x`).
4. Download the official NeoForge installer and run
   `java -jar installer.jar --install-client <instance>` (headless).
5. Read `versions/neoforge-<v>/neoforge-<v>.json` and merge it over the vanilla
   profile (`VersionMerger`).
6. Download the client jar, libraries (Mojang, NeoForge, Fabric repositories),
   asset index/objects, and extract natives.
7. Build the command line: evaluate rules, substitute placeholders, cap heap.
8. Pre-flight the mods folder (`weave-metadata`), write a report, then launch.

Later (M3) step 4 is replaced by a native processor runner: the installer
profile lists processor JVMs (`installertools`, `jarsplitter`, binpatches). Doing
it ourselves removes a download and a JVM start and gives better progress
reporting.

## 4. Metadata and resolution *(M1)*

`weave-metadata` normalises all three manifests into one `ModInfo`:

- ecosystem (WEAVE / FABRIC / NEOFORGE)
- id, version, name, environment
- dependencies with a **normalised kind** (required, optional, recommends,
  suggests, breaks, conflicts)
- entrypoints, mixin configs, license, loader version, source jar

`VersionRange` parses both dialects:

- Fabric/SemVer: `*`, `>=1.0 <2.0`, `~1.2.3`, `^1.2.3`, `1.20.x`, `a || b`
- Maven: `[1.0,2.0)`, `[1.0,)`, `(,1.0]`, `[1.0]`, soft `1.0` (= `>=1.0`)

`ModResolver` answers the mixed-pack questions:

- duplicate mod ids across ecosystems,
- missing required dependencies (with a Fabric API hint),
- version mismatches against platform-provided ids (minecraft, neoforge,
  fabricloader, java, weave),
- declared incompatibilities,
- side-excluded mods.

The resolver is advisory: it never mutates the pack, it produces a report the
launcher and the loader can show before the game starts. The same report is the
basis for the launcher's mod screen.

## 5. Fabric runtime (M2)

> **Current implementation (2026-12-06).** M2 ships with Sinytra Connector
> (MIT) + Forgified Fabric API (Apache-2.0) as separate, downloaded jars. Weave
> owns discovery, resolution, installation and launch; the bridge owns the
> Fabric runtime, remapping and Mixin. The clean-room runtime below is the
> replacement plan and remains the target, not what runs today.

### 5.1 Discovery

1. Scan `mods/` for jars with `fabric.mod.json`.
2. Read metadata via `weave-metadata`; classify environment; resolve nested jars
   (`jars` entries).
3. Present each Fabric jar to FML as a **Weave mod file** through an
   `IModFileCandidateLocator` + `IModFileReader`. The file is not rewritten on
   disk; a synthetic `neoforge.mods.toml` is generated in memory so FML can
   manage it, with the real jar as its source.
4. Register mixin configs and (later) access wideners with the Weave
   transformation service.

### 5.2 Class loading and remapping

- Fabric mod classes reference intermediary names. Before definition, remap each
  class from intermediary → official using tiny-remapper and the mapping set
  recorded for the instance.
- Remap mixin configs (`target`, `refmap`) with the same mappings.
- Cache by input SHA-1 + mappings hash + transformer version; verify before use.
- Convert access wideners to access transformers (or apply the same widening in
  our transformer).

### 5.3 Mixin

- Load Fabric's Mixin fork relocated (separate package namespace, isolated class
  loader) and register it as a ModLauncher launch plugin that runs before FML's
  transformer.
- Never mix Fabric and NeoForge mixin classes in one loader.
- Start with the common, testable cases and grow a patch framework: every patch
  must ship a fixture mod and a regression test.

### 5.4 Entrypoints and loader API

Implement the Fabric Loader API surface mods actually call:

- `FabricLoader.getInstance()` (loading state, mod list, config dir, game dir),
- `ModContainer`/`ModMetadata` views backed by `ModInfo`,
- `ModInitializer`, `ClientModInitializer`, `DedicatedServerModInitializer`,
- `ObjectShare`, entrypoint access for mod-defined keys,
- `FabricLoader.isModLoaded`, `getModContainer`,
- environment/side checks.

Entrypoints run at the FML phase that matches Fabric's semantics (common
initialisation before registry freeze; client initialisation on the client).

## 6. Fabric API bridge (M2)

The bridge is a set of Weave modules implementing Fabric API's public classes on
top of NeoForge:

```
fabric-api-base            → lifecycle + event shims
fabric-key-binding-api-v1  → RegisterKeyMappingsEvent
fabric-command-api-v2      → RegisterCommandsEvent
fabric-networking-api-v1   → payload registration + handlers
fabric-registry-sync-v0    → DeferredRegister adapters
fabric-resource-loader-v0  → pack finders
...
```

Rules:

- One bridge module per Fabric API module, with a compatibility note.
- Unsupported modules fail loudly and early with a clear message, not with a
  `NoClassDefFoundError` deep in a mixin.
- Track coverage as a matrix in `docs/COMPAT.md` (M3).

## 7. Native Weave mods *(M1 API only)*

`weave.mod.json` is a superset of `fabric.mod.json`:

```json
{
  "schemaVersion": 1,
  "id": "example",
  "version": "1.0.0",
  "name": "Example",
  "environment": "*",
  "entrypoints": { "main": ["com.example.ExampleMod"] },
  "depends": { "weave": ">=0.1.0", "minecraft": "1.21.x" },
  "platforms": ["fabric", "neoforge", "weave"]
}
```

Native mods implement `WeaveInitializer` and use `WeaveContext`. The API is
deliberately tiny and platform-neutral; it is versioned with the loader and
frozen per minor release.

## 8. Launcher integration

The launcher owns UX and orchestration; it does not reimplement mod semantics.

- Install: resolve versions → download → run installer → write profile.
- Mods: scan via the same rules as `weave-metadata`, show ecosystem badges,
  resolution problems, enable/disable.
- Launch: build the command, cap heap (default 2 GB, max 50% of RAM), stream
  logs, surface crash reports.
- Accounts: offline for development; Microsoft device-code flow when the Azure
  app is approved (see RESEARCH §9).

Duplication note: the Node launcher and the Java installer both implement the
version-JSON pipeline today. They are two implementations of one documented
spec; M3 consolidates the launcher onto the loader's installer core, or the
loader exposes a small HTTP/CLI contract the launcher calls.

## 9. Diagnostics

- Pre-flight report: what will load, what is missing, what is risky.
- Every transformed jar records its source hash and mapping set in a manifest.
- Crash reports include the Weave report, the mod list with ecosystems, and the
  last transformation decisions.
- `weave doctor` checks Java, memory, paths and known-bad combinations.

## 10. Performance constraints

Weave targets machines like the one it is developed on (8 cores, 15 GB RAM,
integrated graphics).

- No Minecraft decompilation in the default build or CI.
- Gradle capped at 2 workers, 1.2 GB heap, no daemon by default.
- Remap cache to avoid repeated work; lazy per-class transformation.
- Launcher default heap 2 GB; never exceeds 50% of physical RAM.
- Install work is streamed with bounded concurrency (4 downloads) and SHA-1
  verification.
