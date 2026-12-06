# Weave research

Research snapshot: 2026-12-06. Target for the first release: **Minecraft 1.21.1**,
Java 21, NeoForge 21.1.x, Fabric Loader 0.16.x.

This document records what the two ecosystems actually are, how Sinytra
Connector solves the problem, which approaches Weave rejected, and the legal
constraints that shape distribution. It is the reference for every design
decision in [ARCHITECTURE.md](ARCHITECTURE.md).

---

## 1. What "bridging the ecosystems" means

A Minecraft "mod loader" is really four things:

1. **Discovery** — find jars and read metadata.
2. **Resolution** — satisfy dependencies, detect conflicts, choose versions.
3. **Launch/class loading** — build a class path, transform bytecode, apply
   mixins and access wideners/transformers.
4. **Runtime API** — registries, events, networking, resources, config.

Fabric and NeoForge disagree on all four. The deepest disagreements are not the
mod metadata (that is easy to translate) but **mappings** and **the API surface
mods compile against**.

### Fabric, precisely

- Mods are jars with `fabric.mod.json` at the root.
- Metadata: `id`, `version`, `environment` (`*`/`client`/`server`), `entrypoints`
  (`main` → `ModInitializer`, `client` → `ClientModInitializer`, `server` →
  `DedicatedServerModInitializer`, plus mod-defined keys), `mixins`, `depends`/
  `recommends`/`suggests`/`breaks`/`conflicts`, `jars` (nested jars), `accessWidener`,
  `classTweaker`.
- **Mappings:** published mods are compiled against **intermediary** names
  (`net/minecraft/class_310`). Fabric Loader does not remap at runtime in
  production; the game itself is remapped to intermediary, so mods and game
  agree.
- Launch: `net.fabricmc.loader.impl.launch.knot.KnotClient` builds a class
  loader, applies mixins (Fabric's Mixin fork), runs entrypoints.
- **Fabric API** is a separate mod (Apache-2.0) with ~100 modules. It is not part
  of the loader, but almost every Fabric mod depends on it. It is itself built
  on Fabric Loader's hooks and mixins, not on a stable platform API.
- Access wideners and class tweakers are Fabric-specific transformation
  mechanisms with no NeoForge equivalent.

### NeoForge, precisely

- Mods are jars with `META-INF/neoforge.mods.toml` (Forge 1.20.1 used
  `META-INF/mods.toml`).
- Metadata: `modLoader = "javafml"`, `loaderVersion`, `license`, `[[mods]]`
  (`modId`, `version`, `displayName`, `description`), `[[dependencies.<modid>]]`
  (`modId`, `type` = required/optional/incompatible/discouraged, `versionRange`
  in **Maven range** syntax, `ordering`, `side`), `[[mixins]]`.
- **Mappings:** at runtime NeoForge uses **official (Mojang) names**. Mods are
  compiled against those names.
- Launch: `cpw.mods.bootstraplauncher.BootstrapLauncher` → `ModLauncher` with
  `securejarhandler` module layers → FML `ITransformationService` →
  `--launchTarget forgeclient`. Mod files are discovered by
  `IModFileCandidateLocator`/`IModFileReader` services (`neoforgespi`), which is
  the extension point Connector uses.
- **Access transformers** rewrite member visibility at load time; **JarJar**
  nests dependency jars; **DeferredRegister** and the NeoForge event bus define
  the mod API.

### The consequences

| Difference | Consequence for a bridge |
| --- | --- |
| intermediary vs official names | Every Fabric class reference, mixin target and refmap must be remapped. |
| Fabric API is a mod, not a platform | A bridge must implement (or port) dozens of API modules. |
| Mixin forks differ | Fabric's Mixin has features Forge's does not; need Fabric's fork isolated from ModLauncher's. |
| Access wideners vs ATs | AWs must be converted or the classes remain inaccessible. |
| Different registry/event models | API calls must be translated, not just class-renamed. |
| Both loaders transform vanilla classes | Two transformation pipelines must be ordered deterministically. |

---

## 2. Sinytra Connector: prior art

Connector (MIT, © Su5eD) is the reference implementation for "Fabric mods on
NeoForge". Its architecture, from its documentation and source:

1. **`ConnectorLocator`** implements FML's `IDependencyLocator`. It scans the
   mods folder, classpath and configured locations for `fabric.mod.json`, and
   turns each Fabric jar into a **stub NeoForge mod file** so FML will load it.
2. **Discovery** recursively handles nested jars, deduplicates, and resolves
   Fabric dependencies against a synthetic Fabric mod list.
3. **`JarTransformer`** rewrites each Fabric jar: remaps intermediary → runtime
   names, rewrites `fabric.mod.json` into `neoforge.mods.toml`, adjusts mixin
   configs and refmaps, and applies patches.
4. **`ConnectorLoaderService`** registers ModLauncher launch plugins and reorders
   them so Mixin runs first; **`FabricMixinBootstrap`** wires Fabric's Mixin
   configs into the launch.
5. **Fabric's Mixin fork** is relocated and loaded independently of Forge's
   Mixin (`MixinTransmogrifier`), so the two never collide.
6. **`MixinPatchTransformer` / Adapter** detect common incompatibilities between
   Fabric mixins and Forge-patched vanilla code (changed field types, extra
   parameters, redirects) and patch them dynamically. Adapter replaced a large
   hardcoded patch list with pattern-based transformers and has tests.
7. It requires **Forgified Fabric Loader** (Apache-2.0, a reimplementation of
   Fabric Loader's API on FML) and **Forgified Fabric API** (Apache-2.0, Fabric
   API ported to NeoForge).

### Lessons

- The FML `IModFileCandidateLocator`/`IModFileReader` service layer is the right
  seam; it is public API and survives NeoForge updates.
- Mixin isolation is non-negotiable. Two mixin implementations in one JVM fight
  over `org.spongepowered.asm`.
- Remapping is the single largest correctness risk. Every Fabric jar needs a
  deterministic, cached, hash-verified remap.
- Fabric API coverage, not loader plumbing, determines how many mods actually
  work. Connector's compatibility list is dominated by API gaps and deep mixin
  conflicts, not by entrypoint handling.
- Install burden matters: Connector needs Connector + FFAPI + Launchpad (+
  Extras), all version-matched. Weave must ship one thing.

### What Weave does differently

- **One runtime, not a jar rewriter.** Weave intercepts discovery and runs
  Fabric entrypoints itself, keeping the original jar intact and transforming
  classes in memory where possible. This makes caching, diagnostics and updates
  simpler, and avoids "rewritten jar on disk" integrity problems.
- **One metadata model.** Weave resolves the mixed pack before launch; Connector
  resolves after translating each jar.
- **Unified API.** Weave mods target one API; Connector only bridges the other
  platform's API.
- **One download.** The launcher installs and updates the whole stack.

Connector remains the compatibility benchmark and, being MIT, a legal reference
for behaviour. Weave is a clean-room implementation and does not copy its code.

**Reported compatibility (secondary source, unverified):** a community research
document reports roughly 354 of 400 tested mods working on Connector 26.1.2.
Treat this as an order of magnitude, not a guarantee.

---

## 3. Approaches evaluated

| Approach | Verdict |
| --- | --- |
| **A. NeoForge host + Weave Fabric runtime** (chosen) | FML's module system and launch pipeline are stable and public; the Fabric side is the part we can own. |
| B. Fabric host + NeoForge shim | Rejected. NeoForge mods assume Forge's module layer, ATs, `DeferredRegister` and event bus; emulating FML on Knot is far harder than the reverse. |
| C. Two JVMs / IPC bridge | Rejected. Worlds, registries and client state cannot be shared across processes. |
| D. Rewrite both loaders from scratch | Rejected. Years of work, and mods are compiled against the existing APIs. |
| E. Fork Connector | Rejected. MIT permits it, but the goal is a different design, and Connector's stack pulls in GPL-3.0 Launchpad. |
| F. Patch vanilla and run both loaders sequentially | Rejected. Both transform the same classes; no deterministic order exists. |

---

## 4. Mappings and remapping

- Fabric production mods: **intermediary** (`net.minecraft.class_310`).
- NeoForge 1.21.1 runtime: **official/Mojang** names (`net.minecraft.client.Minecraft`).
- Therefore every Fabric jar must be remapped intermediary → official before its
  classes are defined. Mixin configs also contain intermediary targets and
  refmaps; they need the same treatment.

Implementation plan:

- Use **tiny-remapper** (Apache-2.0) with the intermediary and Mojang mapping
  files. NeoForge publishes the mappings it uses; Fabric publishes intermediary.
- Cache remapped output by SHA-1 of the input jar + mapping set version +
  transformer version. Verify the cache before reuse.
- Remap lazily per class where possible (faster first launch, less disk).
- Convert **access wideners** into access transformers (or apply AW semantics
  directly in our transformer) — required for mods that touch private members.
- Do **not** redistribute Mojang mappings; download them during install/build.

Open question: whether remapping every class up front or transforming on demand
is faster on low-end machines. Measure in M3.

---

## 5. Mixin plan

- Fabric mods use Fabric's Mixin fork (`net.fabricmc:sponge-mixin`). NeoForge
  uses its own Mixin through ModLauncher.
- Plan: relocate and load Fabric's Mixin fork in an isolated class loader /
  package namespace, register its configs through a Weave launch plugin that
  runs before FML's transformer, and remap targets/refmaps during discovery.
- Conflicts to expect: `@Redirect`/`@ModifyVariable` on methods Forge rewrote,
  `@Shadow` fields whose types changed, mixins into classes Forge replaced.
  Weave needs a patch framework with tests, like Adapter, but scoped to the
  patches we can justify.
- Never claim compatibility we have not tested: every patch needs a fixture mod.

---

## 6. API bridging (the real work)

Minimum Fabric API modules for a useful M2:

| Fabric API area | NeoForge counterpart | Difficulty |
| --- | --- | --- |
| `fabric-api-base`, lifecycle events | NeoForge event bus + mod loading phases | medium |
| `fabric-registry-sync`, object builders | `DeferredRegister`, registry events | high |
| `fabric-networking-api-v1` | `RegisterPayloadHandlersEvent`, custom payloads | high |
| `fabric-key-binding-api-v1` | `RegisterKeyMappingsEvent` | low |
| `fabric-resource-loader-v0` | resource packs / `AddPackFindersEvent` | medium |
| `fabric-command-api-v2` | Brigadier `RegisterCommandsEvent` | low |
| `fabric-item-api-v1`, `fabric-block-api-v1` | NeoForge item/block extensions | high |
| `fabric-events-interaction-v0`, `fabric-entity-events-v1` | NeoForge events | medium |
| `fabric-screen-api-v1`, `fabric-rendering-v1` | NeoForge client events | high |
| `fabric-data-attachment-api-v1` | NeoForge data attachments | medium |
| `fabric-transfer-api-v1` | NeoForge capabilities/transfer | high |

Non-goals for M2: data generation, gametest, custom dimensions, transfer API,
rendering overhaul.

---

## 7. Licenses and legal constraints

| Component | License | What it means for Weave |
| --- | --- | --- |
| Fabric Loader | Apache-2.0 | Can link and redistribute with notice; patent grant. |
| Fabric API | Apache-2.0 | Same. |
| NeoForge, ModLauncher, FancyModLoader, SecureJarHandler | LGPL-2.1 | Dynamic linking is fine; users must be able to replace these jars. Do not statically embed or modify without publishing source. Ship them as separate jars. |
| SpongePowered Mixin | MIT | Attribution only. |
| Sinytra Connector / Adapter | MIT | Behavioural reference; do not copy code. |
| Forgified Fabric Loader / API | Apache-2.0 | Could be reused with attribution, but Weave writes its own runtime. |
| Sinytra Launchpad | GPL-3.0 | **Do not use.** It would make the combined distribution GPL. |
| NoRiskClient launcher | GPL-3.0 | Not forked; Weave's launcher is original. |
| Minecraft client/server | Proprietary (EULA) | Never redistribute game jars or assets; download from Mojang. |
| Mojang mappings | Mojang license | Do not redistribute mapping files; fetch at install/build time. |

Additional rules Weave follows:

- **No mod redistribution.** The launcher downloads mods from their official
  sources (Modrinth/CurseForge/author URLs) and never bundles them.
- **No assets redistribution.** Asset index and objects come from Mojang's CDN.
- **Attribution.** `THIRD_PARTY.md` lists every bundled dependency and its
  license; the launcher shows the same list.
- **LGPL compliance.** The distributed instance contains NeoForge/FML jars
  unmodified, with links to their source; Weave's own jars remain MIT.

This is engineering guidance, not legal advice. A lawyer should review before a
public 1.0 release.

---

## 8. Distribution reality

- Modrinth and CurseForge only accept known loaders (`fabric`, `forge`,
  `neoforge`, `quilt`, ...). There is no "add my loader" flow. Consequences:
  - Weave instances cannot be published as normal modpacks on those platforms
    until/unless the platforms add support.
  - The launcher must install from a Weave manifest (URL + hashes) or import
    packs.
  - Mod metadata can be sourced from Modrinth's open API (no key) and CurseForge's
    API (key required). Do not scrape.
- Launchers recognise loaders by the version JSON (`id`, `inheritsFrom`,
  `mainClass`, `libraries`). A Weave instance is a normal version profile plus
  our jars, so Prism/MultiMC can run it if given the profile — we are not
  locked into our own launcher.
- `.mrpack` (Modrinth) and CurseForge zip formats can be imported and mapped to
  a Weave instance as long as the loader is known.

---

## 9. Launcher research

Required pieces:

1. **Microsoft auth.** OAuth 2.0 device-code flow against
   `login.microsoftonline.com/consumers/oauth2/v2.0/devicecode`, then XBL
   (`user.auth.xboxlive.com`), XSTS (`xsts.auth.xboxlive.com`, relying party
   `rp://api.minecraftservices.com/`) and `login_with_xbox` at
   `api.minecraftservices.com`, then entitlements and profile.
   **Blocker:** new Azure app registrations are refused by Minecraft's API
   ("Invalid app registration", HTTP 403) until Mojang approves the app. The
   launcher therefore ships offline mode plus a configurable client ID, and the
   project must apply for approval.
2. **Version metadata.** Mojang `version_manifest_v2.json`, version JSON,
   library rules, natives, asset index and objects with SHA-1 verification.
3. **Java runtime.** Detect Java 21+; optionally download a Mojang runtime later.
4. **Loader install.** NeoForge's official installer supports headless
   `--install-client <dir>`. It writes `versions/neoforge-<v>/` and `libraries/`.
   Weave merges that profile with the vanilla one. Re-implementing the installer
   processors natively is a later optimisation (saves ~7 MB and a JVM start).
5. **Launch.** Build the command from merged jvm/game arguments, substitute
   placeholders, set `-Djava.library.path`, extract natives, enforce a memory cap.
6. **Mod management.** Scan/parse jars (shared logic with `weave-metadata`),
   show ecosystem badges and resolution problems, enable/disable mods.

NoRiskClient's launcher is Tauri + React + Rust under GPL-3.0. Forking it would
force GPL on the launcher and adds a Rust toolchain to a low-spec machine, so
Weave builds its own. The UX target is a local web UI served by a small Node
process, later wrapped in a desktop shell.

---

## 10. Known risks

| Risk | Impact | Mitigation |
| --- | --- | --- |
| Mapping/remap bugs | Silent class errors at runtime | Cache + hash, golden-jar tests, crash diagnostics |
| Fabric API surface | Most mods fail without it | Prioritise modules by download data; publish a support matrix |
| Mixin conflicts | Hard crashes, unreadable errors | Isolated mixin fork, patch framework with fixtures, pre-flight warnings |
| NeoForge changes | Breaks hooks each release | Only use public service APIs; pin a supported NeoForge range |
| Performance mods (Sodium et al.) | Deep vanilla mixins, high conflict rate | Dedicated patches; be explicit in the compatibility list |
| Legal (LGPL/GPL/EULA) | Distribution blocked | Keep jars separate, no game files, license audit before release |
| Low-spec dev machines | Slow builds, OOM | No decompilation in the default build, capped Gradle, small test heaps |
| Microsoft app approval | No online accounts in our launcher | Offline mode, configurable client ID, apply early |

---

## 11. Sources

- Fabric loader docs: <https://docs.fabricmc.net/develop/loader/>
- `fabric.mod.json` spec: <https://docs.fabricmc.net/develop/loader/fabric-mod-json>
- Fabric Loader source: <https://github.com/FabricMC/fabric-loader>
- FancyModLoader (service docs): <https://github.com/neoforged/FancyModLoader>
- NeoForge docs, mod files: <https://docs.neoforged.net/docs/1.21.1/gettingstarted/modfiles/>
- ModLauncher plumbing: <https://github.com/MinecraftForge/ModLauncher/blob/master/plumbing.md>
- Sinytra Connector: <https://github.com/Sinytra/Connector>
- Connector architecture write-up: <https://github.com/Sinytra/Connector/discussions/11>
- Connector 1.21 / Adapter notes: <https://github.com/Sinytra/Connector/discussions/1293>
- Forgified Fabric Loader: <https://github.com/Sinytra/ForgifiedFabricLoader>
- Forgified Fabric API: <https://github.com/Sinytra/ForgifiedFabricAPI>
- Minecraft version JSON: <https://minecraft.wiki/w/Client.json>
- Microsoft authentication: <https://minecraft.wiki/w/Microsoft_authentication>
- NeoForge installer format: <http://notes.highlysuspect.agency/neoforge-installer.html>
