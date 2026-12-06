# Development

## Machine constraints

Weave is developed on a machine that freezes when RAM or CPU is exhausted. Every
tool in this repo is configured for that:

- Gradle: `org.gradle.workers.max=2`, `org.gradle.parallel=false`,
  `org.gradle.daemon=false`, 1.2 GB heap, 512 MB metaspace.
- Tests: 512 MB heap, 256 MB metaspace.
- No Minecraft decompilation in the default build.
- Never start more than one Gradle build at a time.
- Minecraft installs and test launches go in `/tmp` or a dedicated instance dir,
  not in the repo.

If you need more memory, raise one setting at a time and watch the machine.

## Commands

```bash
# build + tests
./gradlew build

# one module
./gradlew :weave-metadata:test

# CLI
./gradlew :weave-installer:installDist
./weave-installer/build/install/weave/bin/weave doctor
./weave-installer/build/install/weave/bin/weave versions --mc 1.21.1
./weave-installer/build/install/weave/bin/weave mods /path/to/mods

# install a test instance (~200 MB, downloads NeoForge and libraries)
./weave-installer/build/install/weave/bin/weave install \
  --dir /tmp/weave-test --mc 1.21.1 --download
```

## Conventions

- Java 21, no wildcard imports, one public top-level type per file unless the
  types are small records that belong together (see `VersionJson`).
- Records for data, small final classes for behaviour.
- No Minecraft classes in `weave-metadata` or `weave-api`; those must be testable
  without a game.
- Errors that a player can act on must be phrases, not exception class names.
- Every behaviour change gets a test. Compatibility claims need a fixture jar.
- Keep `docs/PROGRESS.md` current; it is the handoff mechanism.

## Package layout

```
org.weavemc.api          public API for native mods
org.weavemc.metadata     manifests, versions, resolution
org.weavemc.install      manifests, installer, launch plan, CLI
org.weavemc.runtime       (M1) FML service, mod discovery
org.weavemc.fabric        (M2) Fabric loader shim and API bridge
```

## Adding a Fabric API bridge module (M2)

1. Copy the upstream module's public classes into `weave-fabric/api/<module>`.
2. Implement them over NeoForge events/registries; do not call Fabric Loader
   internals.
3. Add a fixture mod that exercises the module and a test that loads it.
4. Record the module's status in `docs/COMPAT.md`.

## Git

- `main` is the integration branch. Work in small commits with a clear subject.
- Do not commit build outputs, `.gradle`, `run/`, instance directories, or downloaded
  Minecraft/NeoForge artifacts.
- Do not commit secrets or tokens.
