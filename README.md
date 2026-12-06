# Weave

**One loader for Fabric and NeoForge mods.**

Weave runs Fabric and NeoForge mods in the same Minecraft instance. It hosts
NeoForge/FML and makes Fabric mods runnable through an installed compatibility
bridge, while Weave itself owns the pack resolution, installation and launch
pipeline.

> **Status: mixed packs work on 1.21.1 (server and client verified).**
> A dedicated NeoForge 21.1.268 server with Weave's bridge loaded a remapped
> Fabric content mod (Comforts + Cardinal Components) and Fabric entrypoints
> alongside NeoForge mods, reached `Done`, and generated a world. The CLI also
> launched a client with NeoForge-only **The Awakening** and Fabric-only
> **Bosses of Mass Destruction** together through the same bridge. Weave's own
> Fabric runtime (replacing the bridge) is still planned.

## Install

Build the CLI:

```bash
./gradlew :weave-installer:installDist
```

### Dedicated server (verified)

```bash
./weave-installer/build/install/weave/bin/weave install \
  --server --dir ~/weave-server --mc 1.21.1
cd ~/weave-server
# accept the EULA in eula.txt, then:
./run.sh --nogui
```

This installs Minecraft 1.21.1 + NeoForge 21.1.x with the official headless
installer and puts the Fabric bridge into `mods/`. Drop Fabric and NeoForge mods
into `mods/` and start the server; Weave's metadata scanner can check the pack
for a server (client-only mods are skipped instead of reported as active):

```bash
./weave-installer/build/install/weave/bin/weave mods ~/weave-server/mods --server
```

### Client instance

```bash
./weave-installer/build/install/weave/bin/weave install \
  --dir ~/.weave/instances/test --mc 1.21.1 --download
./weave-installer/build/install/weave/bin/weave assets --dir ~/.weave/instances/test
./weave-installer/build/install/weave/bin/weave launch \
  --dir ~/.weave/instances/test --username Dev --memory 3G
```

`install --download` fetches the client jar and libraries and extracts natives;
`assets` downloads the asset index and its ~3,900 objects (safe to rerun, it
resumes). Drop Fabric and NeoForge jars into `mods/` before launching. The
[Weave Launcher](https://github.com/Weave-ml/weave-launcher) drives the same
pipeline with a UI.

For packs that use Fabric libraries, prefer the **NeoForge build** of shared
libraries (GeckoLib, Cloth Config) when one exists, and use **Fabric Language
Kotlin 1.13.x** rather than 1.14.x with Connector 2.0.0-beta.17; those two
combinations fail during mixin/module setup.

## How it works

```
Minecraft 1.21.1
└── NeoForge / FML (host: module layer, mod discovery, launch)
    ├── NeoForge mods                     native
    ├── Connector (MIT) + Forgified Fabric API (Apache-2.0)
    │     └── Fabric mods                 remapped to the runtime namespace
    └── Weave metadata + installer + launcher
```

- **Weave Metadata** — one model and resolver for `weave.mod.json`,
  `fabric.mod.json` and `neoforge.mods.toml`, so a mixed pack is checked as a
  whole before launch.
- **Weave Installer** — Minecraft/NeoForge install, server and client profiles,
  bridge download with SHA-1 verification, mod scanning and launch planning.
- **Fabric bridge** — Connector and Forgified Fabric API are downloaded
  unmodified from Modrinth. They are not bundled, and Weave does not copy their
  code. The bridge is a replaceable component; Weave's own Fabric runtime is the
  next loader milestone.

## Crash reporting — please read

**Report crashes to Weave, not to the mod author.**

Weave is the loader running the pack. A crash is usually a Weave/bridge bug or a
mod interaction, and the mod's author cannot reproduce it without Weave. Open an
issue at:

<https://github.com/Weave-ml/weave-loader/issues/new?template=crash-report.yml>

Include the full log, the mod list and the Weave version. Before reporting,
check whether the same pack crashes **without Weave** (a plain NeoForge instance
for the NeoForge mods, or removing the Fabric mods). If it does, say so in the
report; then it may belong to the mod, and we will forward it.

The launcher's crash dialog and the copied report already contain this notice.
See [docs/CRASH_REPORTING.md](docs/CRASH_REPORTING.md) for the full policy.

## What works

| Piece | State |
| --- | --- |
| Unified metadata, version ranges, mixed-pack resolver | ✅ tested |
| Installer: Minecraft → NeoForge → merged profile | ✅ real install |
| Dedicated server install + Fabric bridge | ✅ server reached `Done` |
| Fabric mods running next to NeoForge mods | ✅ via bridge (Comforts, Cardinal Components) |
| Real Fabric content mod (remap + Mixin) | ✅ server-side smoke test |
| Client-side play / rendering mods | ✅ real client reached the main menu |
| Weave's own Fabric runtime (no Connector) | ⬜ planned |
| Mixin isolation, access wideners, full Fabric API coverage | ⬜ planned |

Connector's compatibility limits still apply: not every Fabric mod works, and
client-only rendering mods are the most likely to fail. When a mod fails, Weave
should show a clear report rather than a raw stack trace.

Known mod interaction: Bosses of Mass Destruction's **Table of Elevation** only
grants flight inside its configured column (radius 3 = 7×7 by default, see
`tableOfElevationRadius` in `config/bosses_of_mass_destruction.json5`). Its own
code also notes that it does not cooperate with mods that rewrite flight every
tick. This is a BOMD limitation, not a Weave loader failure.

## Repository layout

| Module | Purpose |
| --- | --- |
| `weave-api` | Loader-neutral API for native Weave mods |
| `weave-metadata` | Manifest readers, version ranges, mixed-pack resolver |
| `weave-installer` | CLI: `doctor`, `versions`, `mods`, `install`, `assets`, `launch`, `bridge` |
| `docs/` | Research, architecture, roadmap, progress, decisions, crash policy |

## Build

Weave is developed on low-spec machines: no Minecraft decompilation, no Gradle
daemon, 2 workers and a 1.2 GB heap (`gradle.properties`). Do not run this and a
launcher build at the same time.

```bash
./gradlew build
```

## Documentation

- [Research](docs/RESEARCH.md) — Fabric, NeoForge, Connector, mappings, licenses.
- [Architecture](docs/ARCHITECTURE.md) — how the loader works.
- [Roadmap](docs/ROADMAP.md) — milestones and exit criteria.
- [Progress](docs/PROGRESS.md) — living status log.
- [Crash reporting](docs/CRASH_REPORTING.md) — who to report to, and what to include.
- [Decisions](docs/DECISIONS.md) — why the big choices were made.
- [Development](docs/DEVELOPMENT.md) — commands, low-RAM rules, conventions.

## License

Weave's own code is MIT (see [LICENSE](LICENSE)). It links against LGPL-2.1
NeoForge/ModLauncher and runs the MIT/Apache-2.0 Fabric bridge as separate,
downloaded jars. Weave ships no Minecraft code and no Mojang mappings. See
[THIRD_PARTY.md](THIRD_PARTY.md).
