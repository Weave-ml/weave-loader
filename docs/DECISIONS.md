# Decisions

Short ADR-style records. Newest last. Each entry: context, decision,
consequences.

---

## ADR-001 — Target Minecraft 1.21.1 first

**Context.** Current Minecraft releases are on a year-based version line
(26.x), but 1.21.1 has the largest stable mod base, a Connector LTS branch, and
NeoForge 21.1.x is mature.

**Decision.** Ship on 1.21.1 / Java 21 / NeoForge 21.1.x / Fabric Loader 0.16.x.

**Consequences.** Best chance of a useful compatibility set early. Porting to a
newer version later is a separate milestone. Do not hardcode versions; they live
in one place in the installer and launcher.

---

## ADR-002 — NeoForge is the host platform

**Context.** A bridge must pick one loader to host. Hosting Fabric and emulating
FML is harder (module layers, ATs, mod-file services); hosting FML and emulating
Fabric Loader's API is tractable and already proven by Connector.

**Decision.** Host NeoForge/FML and implement the Fabric side inside Weave.

**Consequences.** We depend on NeoForge's public service APIs and its release
cadence. Fabric mods are remapped intermediary → official. We can reuse FML's
hardened module layer instead of writing one.

---

## ADR-003 — MIT for Weave's own code

**Context.** We link against LGPL-2.1 NeoForge/ModLauncher and Apache-2.0 Fabric
components. MIT is compatible with both as long as the LGPL jars remain
separate and replaceable.

**Decision.** MIT for all Weave code. Never bundle NeoForge, Minecraft, Mojang
mappings, or Sinytra's GPL Launchpad.

**Consequences.** `THIRD_PARTY.md` must stay accurate. Distribution ships
unmodified dependency jars with source links. A legal review precedes 1.0.

---

## ADR-004 — No code reuse from Connector or Launchpad

**Context.** Connector is MIT, so reuse is legal; Launchpad is GPL-3.0, so reuse
would force GPL on the distribution.

**Decision.** Connector is read for compatibility expectations; Weave does not
copy its code. Launchpad is off-limits entirely. See ADR-010 for the runtime
dependency exception.

**Consequences.** Slower to reach parity, but the design is ours and the license
stays clean. Record Connector behaviours we intentionally match.

---

## ADR-005 — Official NeoForge installer for M1

**Context.** NeoForge's install profile runs processor JVMs (installertools,
jarsplitter, binpatch) to produce the patched client. Reimplementing them is real
work and easy to get subtly wrong.

**Decision.** For M1, download and run the official installer with
`--install-client` in headless mode, then merge its profile. Native processors
are M3.

**Consequences.** Extra ~7 MB download and a second JVM start, but exactly
upstream's patched client. The wrapper is isolated in `NeoForgeInstaller`.

---

## ADR-006 — Resolution is advisory and happens before launch

**Context.** Loaders usually fail mid-boot with stack traces. Mixed packs are
worse because two dependency systems disagree.

**Decision.** `weave-metadata` resolves the whole pack up front and produces a
report. The loader and launcher display it; it never silently removes mods.

**Consequences.** Better errors, more work to keep the resolver honest. The
resolver must be tested against real packs, not only synthetic jars.

---

## ADR-007 — Web-first launcher, desktop shell later

**Context.** The dev machine is low-spec; Tauri needs a Rust toolchain and
Electron adds a large runtime. A local web UI plus a small Node server is
verifiable, light, and wrappable later.

**Decision.** Build the launcher as a Node server + React UI, served on
127.0.0.1. Package a desktop shell in M5.

**Consequences.** Accounts and file access live in the server process, which is
the right boundary for a shell later. Do not expose the server beyond loopback.

**Superseded (2026-12-06):** the launcher is now a Tauri 2 desktop app, ported
from the author's private launcher. The Node prototype was removed.

---

## ADR-008 — Offline account first, Microsoft later

**Context.** Minecraft refuses `login_with_xbox` from unapproved Azure apps
(HTTP 403, "Invalid app registration"). Approval is external and slow.

**Decision.** Ship offline profiles for development and a configurable Azure
client ID; implement the full device-code flow, but do not block the launcher on
approval.

**Consequences.** No online play until approved. The auth code is testable up to
the Minecraft exchange; document the blocker in the UI.

---

## ADR-009 — One installer spec, two implementations (temporary)

**Context.** The Node launcher and the Java installer both implement the version
JSON pipeline. Maintaining two is a bug source.

**Decision.** Keep both for now, with tests on each; consolidate in M3.

**Consequences.** Fixes must be mirrored. The launcher now also owns the bridge
download; keep its SHA-1 logic aligned with `Compatibility.java`.

---

## ADR-010 — Connector is the temporary Fabric compatibility engine

**Context.** A clean-room Fabric runtime (remapping, Mixin, Fabric Loader API,
Fabric API bridge) is the product goal, but it is months of work and cannot run
real content mods yet. Users need mixed packs now, and the mission requires a
working server-side path.

**Decision.** Ship Sinytra Connector (MIT) and Forgified Fabric API
(Apache-2.0) as **separate, unmodified jars downloaded from Modrinth at install
time**, SHA-1 verified. They live in `mods/`; Weave does not bundle, fork or copy
their code. Weave keeps its own metadata, installer, launcher and crash policy.
`weave-runtime` will replace Connector component by component; the bridge stays
as a fallback until the clean-room runtime passes the same fixtures.

**Consequences.**

- Real Fabric mods (including remapping and Mixin) work on 1.21.1 today; the
  server smoke test loads Comforts + Cardinal Components next to NeoForge.
- We inherit Connector's compatibility limits and release cadence; document
  them and test before claiming support.
- `THIRD_PARTY.md`, README and ADR-004 must be read together: no Connector code
  is copied, but the loader depends on its jars at runtime.
- The installer must stay offline-capable enough to explain a failed bridge
  download; `--no-bridge` keeps a pure-NeoForge install possible.
