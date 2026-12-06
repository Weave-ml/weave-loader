# Third-party components

Weave's own code is MIT (see `LICENSE`). This file lists what Weave compiles
against, downloads, or links at runtime, and the obligations that follow.

## Build and library dependencies

| Component | Version | License | Use |
| --- | --- | --- | --- |
| Gson | 2.11.0 | Apache-2.0 | JSON parsing |
| tomlj | 1.1.1 | Apache-2.0 | TOML parsing (`neoforge.mods.toml`) |
| ANTLR runtime (tomlj dependency) | 4.13.1 | BSD-3-Clause | TOML grammar runtime |
| JUnit Jupiter | 5.11.3 | EPL-2.0 | Tests only |
| Gradle | 8.14.3 | Apache-2.0 | Build tool |

## Runtime platform (not bundled in Weave jars)

| Component | License | Notes |
| --- | --- | --- |
| NeoForge | LGPL-2.1 | Separate jars, downloaded by the installer. Must remain replaceable. |
| ModLauncher | LGPL-2.1 | Same. |
| FancyModLoader (FML) | LGPL-2.1 | Same. |
| SecureJarHandler | LGPL-2.1 | Same. |
| Bootstraplauncher | LGPL-2.1 | Same. |
| **Sinytra Connector** | **MIT** | **Used as the Fabric compatibility engine for 1.21.1.** Downloaded unmodified from Modrinth by `Compatibility` / `bridge.rs`, SHA-1 verified, kept in `mods/`. Source: https://github.com/Sinytra/Connector |
| **Forgified Fabric API** | **Apache-2.0** | Required by Connector on 1.21.1; downloaded the same way. Source: https://github.com/Sinytra/ForgifiedFabricAPI |
| Fabric Loader | Apache-2.0 | Supplied by Connector at runtime; we do not bundle it. |
| Fabric API | Apache-2.0 | Provided by Forgified Fabric API on NeoForge. |
| SpongePowered Mixin | MIT | Supplied by the NeoForge/Connector stack at runtime. |
| Minecraft client/server | Proprietary (Mojang EULA) | Never redistributed. Downloaded from Mojang. |
| Mojang mappings | Mojang license | Never redistributed. Downloaded at install/build time. |

The bridge jars are separate, unmodified downloads. Weave does not copy
Connector or Forgified Fabric API code; a later milestone replaces Connector
with Weave's own runtime without changing the instance layout.

## Reference projects (no code copied)

| Project | License | Use |
| --- | --- | --- |
| Sinytra Adapter | MIT | Reference for mixin conflict patterns. |
| Sinytra Forgified Fabric Loader | Apache-2.0 | Reference for the Fabric Loader API surface on FML. |
| Sinytra Launchpad | GPL-3.0 | **Not used.** GPL would encumber the distribution. |
| NoRiskClient launcher | GPL-3.0 | **Not used.** Weave's launcher is original. |

## Obligations

1. Keep LGPL components as separate, unmodified jars with a link to their source.
2. Do not ship Minecraft, assets, mappings, or mods.
3. Add attribution here and in the launcher's about screen for every new
   dependency.
4. A legal review is required before a public 1.0 release.
