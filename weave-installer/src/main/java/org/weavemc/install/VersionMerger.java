package org.weavemc.install;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Merges a child version profile over its parent, the way launchers do. */
public final class VersionMerger {
    private VersionMerger() {
    }

    /**
     * NeoForge's profile does not declare {@code inheritsFrom}, so the caller
     * passes the vanilla profile explicitly. A parent is used if present.
     */
    public static VersionJson merge(VersionJson parent, VersionJson child) {
        if (parent == null) {
            return child;
        }
        List<VersionJson.Library> libraries = new ArrayList<>(parent.libraries());
        libraries.addAll(child.libraries());

        Map<String, VersionJson.DownloadInfo> downloads = new LinkedHashMap<>(parent.downloads());
        downloads.putAll(child.downloads());

        VersionJson.Arguments parentArgs = parent.arguments() == null
                ? new VersionJson.Arguments(List.of(), List.of()) : parent.arguments();
        VersionJson.Arguments childArgs = child.arguments() == null
                ? new VersionJson.Arguments(List.of(), List.of()) : child.arguments();
        List<VersionJson.Argument> jvm = new ArrayList<>(parentArgs.jvm());
        jvm.addAll(childArgs.jvm());
        List<VersionJson.Argument> game = new ArrayList<>(parentArgs.game());
        game.addAll(childArgs.game());

        return new VersionJson(
                child.id() != null ? child.id() : parent.id(),
                child.inheritsFrom(),
                child.mainClass() != null ? child.mainClass() : parent.mainClass(),
                child.type() != null ? child.type() : parent.type(),
                child.assets() != null ? child.assets() : parent.assets(),
                child.assetIndex() != null ? child.assetIndex() : parent.assetIndex(),
                downloads,
                libraries,
                new VersionJson.Arguments(List.copyOf(jvm), List.copyOf(game)),
                child.minecraftArguments() != null ? child.minecraftArguments() : parent.minecraftArguments(),
                child.javaVersion() != null ? child.javaVersion() : parent.javaVersion());
    }
}
