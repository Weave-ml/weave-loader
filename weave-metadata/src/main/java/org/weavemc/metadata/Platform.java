package org.weavemc.metadata;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/** Versions supplied by the platform rather than by jars in the mods folder. */
public record Platform(String minecraftVersion, String weaveVersion, Map<String, String> provided) {
    public Platform {
        provided = Map.copyOf(provided);
    }

    public static Platform of(String minecraftVersion, String weaveVersion, String fabricLoader, String neoForge) {
        Map<String, String> ids = new HashMap<>();
        ids.put("minecraft", minecraftVersion);
        ids.put("weave", weaveVersion);
        ids.put("java", String.valueOf(Runtime.version().feature()));
        if (fabricLoader != null && !fabricLoader.isBlank()) {
            ids.put("fabricloader", fabricLoader);
            ids.put("fabric-loader", fabricLoader);
        }
        if (neoForge != null && !neoForge.isBlank()) {
            ids.put("neoforge", neoForge);
            ids.put("forge", neoForge);
        }
        return new Platform(minecraftVersion, weaveVersion, ids);
    }

    public Optional<String> versionOf(String modId) {
        if (modId == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(provided.get(modId.toLowerCase(java.util.Locale.ROOT)));
    }
}
