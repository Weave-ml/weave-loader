package org.weavemc.metadata;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * Resolves a set of mods from both ecosystems into one report.
 *
 * <p>This is the part of Weave that has to be smarter than either loader alone:
 * a mixed pack can contain the same mod id twice (one jar per ecosystem), a
 * Fabric mod can require {@code fabric-api}, and a NeoForge mod can require a
 * Maven-style version range. All of that gets one answer here.
 *
 * <p>Resolution is advisory: it never throws away mods. It reports what would
 * fail so the launcher can show it before the game starts.
 */
public final class ModResolver {
    private static final List<String> PLATFORM_IDS =
            List.of("minecraft", "java", "weave", "fabricloader", "fabric-loader",
                    "fabric", "fabric-api", "fabric_api", "neoforge", "forge");

    private ModResolver() {
    }

    public static ResolutionReport resolve(Collection<ModInfo> mods, boolean client, Platform platform) {
        List<ResolutionIssue> issues = new ArrayList<>();
        Map<String, List<ModInfo>> byId = new LinkedHashMap<>();
        for (ModInfo mod : mods) {
            byId.computeIfAbsent(key(mod.modId()), ignored -> new ArrayList<>()).add(mod);
        }

        List<ModInfo> active = new ArrayList<>();
        for (Map.Entry<String, List<ModInfo>> entry : byId.entrySet()) {
            List<ModInfo> candidates = entry.getValue();
            ModInfo chosen = candidates.get(0);
            if (candidates.size() > 1) {
                issues.add(ResolutionIssue.error("duplicate_mod_id",
                        "Mod id '%s' is declared by %s. Only one can load; remove the duplicate."
                                .formatted(chosen.modId(), String.join(", ", candidates.stream()
                                        .map(ModInfo::fileName).toList())),
                        candidates.stream().map(ModInfo::modId).toArray(String[]::new)));
            }
            if (!chosen.runsOn(client)) {
                issues.add(ResolutionIssue.info("skipped_side",
                        "%s is %s-only and is skipped on this %s."
                                .formatted(chosen.name(), chosen.environment(), client ? "client" : "server"),
                        chosen.modId()));
                continue;
            }
            active.add(chosen);
        }

        Map<String, ModInfo> loaded = new LinkedHashMap<>();
        for (ModInfo mod : active) {
            loaded.putIfAbsent(key(mod.modId()), mod);
        }

        for (ModInfo mod : active) {
            for (Dependency dependency : mod.dependencies()) {
                String target = dependency.modId();
                Optional<String> providedVersion = platform.versionOf(target);
                if (providedVersion.isPresent()) {
                    if (dependency.kind() == DependencyKind.REQUIRED
                            && !dependency.matches(providedVersion.get())) {
                        issues.add(ResolutionIssue.error("platform_version_mismatch",
                                "%s requires %s %s, but the instance provides %s."
                                        .formatted(mod.name(), target, dependency.constraint(), providedVersion.get()),
                                mod.modId()));
                    }
                    continue;
                }

                ModInfo targetMod = loaded.get(key(target));
                switch (dependency.kind()) {
                    case REQUIRED -> {
                        if (targetMod == null) {
                            String hint = target.equalsIgnoreCase("fabric-api")
                                    ? " Fabric API is required by most Fabric mods; Weave ships a Fabric API bridge in milestone M2."
                                    : "";
                            issues.add(ResolutionIssue.error("missing_dependency",
                                    "%s requires %s %s, which is not installed.%s"
                                            .formatted(mod.name(), target, dependency.constraint(), hint),
                                    mod.modId(), target));
                        } else if (knownVersion(targetMod.version()) && !dependency.matches(targetMod.version())) {
                            issues.add(ResolutionIssue.error("version_mismatch",
                                    "%s requires %s %s, but %s is installed."
                                            .formatted(mod.name(), target, dependency.constraint(), targetMod.version()),
                                    mod.modId(), targetMod.modId()));
                        }
                    }
                    case BREAKS, CONFLICTS -> {
                        if (targetMod != null && dependency.matches(targetMod.version())) {
                            issues.add(ResolutionIssue.error("declared_incompatibility",
                                    "%s is marked incompatible with %s %s."
                                            .formatted(mod.name(), target, dependency.constraint()),
                                    mod.modId(), targetMod.modId()));
                        }
                    }
                    case OPTIONAL, RECOMMENDS, SUGGESTS -> {
                        if (targetMod != null && knownVersion(targetMod.version())
                                && !dependency.matches(targetMod.version())) {
                            issues.add(ResolutionIssue.warning("optional_version_mismatch",
                                    "%s knows %s %s, but %s is installed; the integration may be disabled."
                                            .formatted(mod.name(), target, dependency.constraint(), targetMod.version()),
                                    mod.modId(), targetMod.modId()));
                        }
                    }
                }
            }
        }

        if (active.isEmpty() && mods.isEmpty()) {
            issues.add(ResolutionIssue.info("empty_instance", "No mods found. Drop jars into the mods folder."));
        }

        return new ResolutionReport(active, issues);
    }

    /** Loaders substitute ${file.jarVersion}; a scan cannot know it, so do not guess. */
    private static boolean knownVersion(String version) {
        return version != null && !version.isBlank() && !version.contains("${");
    }

    private static String key(String modId) {
        // Fabric ids use hyphens, NeoForge ids use underscores for the same mod
        // (fabric-api-base vs fabric_api_base); compare them canonically.
        return modId.toLowerCase(Locale.ROOT).replace('_', '-');
    }
}
