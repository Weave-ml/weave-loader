package org.weavemc.metadata;

/** Mod ecosystem a jar was built for. */
public enum ModEcosystem {
    /** Native Weave mod ({@code weave.mod.json}). */
    WEAVE,
    /** Fabric mod ({@code fabric.mod.json}). */
    FABRIC,
    /** NeoForge mod ({@code META-INF/neoforge.mods.toml}). */
    NEOFORGE,
    UNKNOWN;

    public String displayName() {
        return switch (this) {
            case WEAVE -> "Weave";
            case FABRIC -> "Fabric";
            case NEOFORGE -> "NeoForge";
            case UNKNOWN -> "Unknown";
        };
    }
}
