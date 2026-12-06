# AGENTS.md — weave-loader

## Read this first

1. `docs/PROGRESS.md` — what is done, what is next, what is broken.
2. `docs/DECISIONS.md` — why the architecture is what it is.
3. `docs/ROADMAP.md` — the milestone you are probably working on.
4. `docs/ARCHITECTURE.md` — the design.

## Hard constraints

- **The dev machine is low-spec.** It freezes when RAM/CPU is exhausted. The
  Gradle settings in `gradle.properties` exist for that reason: 2 workers, no
  parallel builds, no daemon, 1.2 GB heap. Do not raise them without being asked.
- Never decompile Minecraft in the default build or CI. Use published artifacts.
- Never run two Gradle builds at once. Do not start JVM-heavy tools in parallel.
- Do not add dependencies without checking their license and adding them to
  `THIRD_PARTY.md`.
- Do not copy code from GPL projects (notably Sinytra Launchpad). Connector is
  MIT but is a reference only.

## What this project is

Weave runs Fabric and NeoForge mods in one instance on Minecraft 1.21.1. NeoForge
is the host; Weave implements the Fabric runtime, mapping/remap pipeline and API
bridge. See `docs/ARCHITECTURE.md`.

## Conventions

- Java 21, records for data, one top-level public type per file except small
  grouped records.
- Keep `weave-metadata` and `weave-api` free of Minecraft/NeoForge classes so
  they can be tested without a game.
- Every behaviour change gets a test. Compatibility claims need a fixture mod.
- Player-facing errors are phrases a player can act on.
- Update `docs/PROGRESS.md` at the end of a session.

## Commands

```bash
./gradlew build
./gradlew :weave-metadata:test
./gradlew :weave-installer:installDist
./weave-installer/build/install/weave/bin/weave doctor
```

## Version pinning

Target versions live in the installer (`WeaveCli` defaults) and in the launcher
config. Do not scatter literals; when bumping, update docs too.

## Git

Commit in small, focused changes with a clear subject. Do not commit build
outputs, `.gradle`, instance directories, or downloaded game artifacts.
