# Weave

**One loader for Fabric and NeoForge mods.**

Weave is a Minecraft mod loader that runs Fabric and NeoForge mods in the same
instance. It is a different approach to the problem [Sinytra
Connector](https://github.com/Sinytra/Connector) solves: instead of rewriting
Fabric jars into NeoForge mods ahead of time, Weave owns the runtime that
discovers, resolves and initialises both ecosystems, and exposes one mod API so
a single jar can target everything.

> **Status: early development (milestone M1).**
> The metadata/resolver engine, the installer and the launcher work. Fabric mods
> do **not** run yet — that is M2. See [docs/PROGRESS.md](docs/PROGRESS.md) for
> the exact state and [docs/ROADMAP.md](docs/ROADMAP.md) for the plan.

## What works today

| Piece | State |
| --- | --- |
| Unified metadata for `weave.mod.json`, `fabric.mod.json`, `neoforge.mods.toml` | ✅ tested |
| Version ranges for both dialects (SemVer + Maven) and mixed-pack resolver | ✅ tested |
| Installer: Minecraft manifest → NeoForge → merged launch profile | ✅ tested (real install) |
| Native Weave API surface (`WeaveInitializer`, `WeaveContext`) | ✅ compiles, no runtime yet |
| Fabric mod loading / Fabric API bridge | ❌ M2 |
| Mixin compatibility layer | ❌ M2/M3 |

## How it fits together

```
launcher ── installs ──► Weave instance (Minecraft + NeoForge + weave-runtime)
                                   │
                                   ├── NeoForge mods      (native, FML)
                                   ├── Fabric mods        (Weave Fabric runtime + remap)
                                   └── Weave mods         (native, unified API)
```

Weave hosts **NeoForge/FML** because its module system, access transformers and
launch pipeline are the sturdier foundation. On top of it, Weave adds:

1. **Weave Metadata** — one model and one resolver for all three manifest
   formats, so a mixed pack is resolved as a whole instead of failing twice.
2. **Weave Fabric Runtime** — loads Fabric mods, runs their entrypoints and
   provides the Fabric Loader API surface they expect (M2).
3. **Weave API** — a small loader-neutral API for mods that want to ship one jar
   for Fabric, NeoForge and Weave.

## Repository layout

| Module | Purpose |
| --- | --- |
| `weave-api` | Loader-neutral API for native Weave mods |
| `weave-metadata` | Manifest readers, version ranges, mixed-pack resolver |
| `weave-installer` | CLI: `doctor`, `versions`, `mods`, `install` |
| `docs/` | Research, architecture, roadmap, progress log, decisions |

The Fabric runtime and Mixin layer will land as `weave-runtime` and
`weave-fabric` in M2; they are specified in
[docs/ARCHITECTURE.md](docs/ARCHITECTURE.md).

## Build

Weave is developed on low-spec machines, so the build is deliberately small. It
does **not** decompile Minecraft and does not need a Gradle daemon.

```bash
./gradlew build            # compile + tests
./gradlew :weave-installer:installDist
./weave-installer/build/install/weave/bin/weave doctor
```

Gradle is capped at 2 workers and a 1.2 GB heap in `gradle.properties`. If your
machine is struggling, run `./gradlew --no-daemon build`.

## Install a Weave instance from the CLI

```bash
./weave-installer/build/install/weave/bin/weave install \
  --dir ~/.weave/instances/test \
  --mc 1.21.1 --download
```

This downloads the official NeoForge installer, runs its headless
`--install-client` mode, merges the launch profiles and writes
`weave/weave-profile.json`. The launcher repo drives the same pipeline with a UI.

## Documentation

- [Research](docs/RESEARCH.md) — Fabric, NeoForge, Connector, mappings, licenses, distribution.
- [Architecture](docs/ARCHITECTURE.md) — how the loader will work.
- [Roadmap](docs/ROADMAP.md) — milestones and exit criteria.
- [Progress](docs/PROGRESS.md) — living status log for resuming work.
- [Decisions](docs/DECISIONS.md) — why the big choices were made.
- [Development](docs/DEVELOPMENT.md) — commands, low-RAM rules, conventions.

## License

Weave's own code is MIT (see [LICENSE](LICENSE)). It links against LGPL-2.1
NeoForge/ModLauncher and Apache-2.0 Fabric components; see
[THIRD_PARTY.md](THIRD_PARTY.md). Weave ships no Minecraft code, no Mojang
mappings and no Sinytra code.
