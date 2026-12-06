# Crash reporting

**Report crashes to Weave, not to the mod author.**

Weave changes how mods are loaded: it hosts NeoForge and runs Fabric mods
through a compatibility bridge. A crash in a Weave pack is therefore usually
caused by Weave, the bridge, or an interaction between mods — not by a mod
running on its intended loader. The mod author cannot reproduce it without
Weave, and sending it there wastes their time and yours.

## Where to report

<https://github.com/Weave-ml/weave-loader/issues/new?template=crash-report.yml>

The launcher's crash dialog has an **Open a Weave crash report** button and the
copied report ends with this notice, so users do not have to remember it.

## What to include

1. `logs/latest.log` (or the launcher's crash log / an mclo.gs link).
2. The full mod list, with file names and versions.
3. Weave version, launcher version, Minecraft version, NeoForge version.
4. Whether the crash happens with a **vanilla NeoForge** instance too.

## When it is the mod's bug

Test the same pack without Weave first:

- For a NeoForge mod: run it on plain NeoForge.
- For a Fabric mod: run it on plain Fabric.
- For the combination: remove the Fabric mods and retry.

If the crash reproduces without Weave, note that in the Weave issue. We will
forward confirmed upstream bugs to the right author; please do not open a mod
issue before that test.

## What Weave adds to reports

- The resolved mod list with each mod's ecosystem (Fabric / NeoForge / Weave).
- The bridge versions (`weave/bridge.json`).
- The loader/mapping set and the last transformation errors.
- Crash classification (mapping, mixin, missing Fabric API module, mod conflict)
  where the cause is known.

Until that classification lands, include the full log: the first `Caused by:`
line and the last mod named in the stack trace are the most useful parts.
