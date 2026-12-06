package org.weavemc.metadata;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** Normalised metadata for one mod jar, whatever ecosystem it came from. */
public record ModInfo(
        ModEcosystem ecosystem,
        String modId,
        String version,
        String name,
        String description,
        ModEnvironment environment,
        Path source,
        List<Dependency> dependencies,
        Map<String, List<String>> entrypoints,
        List<String> mixinConfigs,
        String license,
        String loaderVersion
) {
    public ModInfo {
        Objects.requireNonNull(ecosystem, "ecosystem");
        Objects.requireNonNull(modId, "modId");
        version = version == null || version.isBlank() ? "0.0.0" : version;
        name = name == null || name.isBlank() ? modId : name;
        description = description == null ? "" : description;
        environment = environment == null ? ModEnvironment.UNIVERSAL : environment;
        dependencies = List.copyOf(dependencies == null ? List.of() : dependencies);
        entrypoints = Map.copyOf(entrypoints == null ? Map.of() : entrypoints);
        mixinConfigs = List.copyOf(mixinConfigs == null ? List.of() : mixinConfigs);
        license = license == null ? "" : license;
        loaderVersion = loaderVersion == null ? "" : loaderVersion;
    }

    public List<Dependency> dependencies(DependencyKind kind) {
        return dependencies.stream().filter(dep -> dep.kind() == kind).toList();
    }

    public boolean runsOn(boolean client) {
        return environment.runsOn(client);
    }

    public String fileName() {
        return source == null ? modId : source.getFileName().toString();
    }

    /** Returns the same metadata with a different owning jar (nested mods). */
    public ModInfo withSource(Path newSource) {
        return new ModInfo(ecosystem, modId, version, name, description, environment, newSource,
                dependencies, entrypoints, mixinConfigs, license, loaderVersion);
    }

    public static Builder builder(ModEcosystem ecosystem, String modId) {
        return new Builder(ecosystem, modId);
    }

    /** Small builder so readers stay readable despite the field count. */
    public static final class Builder {
        private final ModEcosystem ecosystem;
        private final String modId;
        private String version = "0.0.0";
        private String name;
        private String description = "";
        private ModEnvironment environment = ModEnvironment.UNIVERSAL;
        private Path source;
        private final List<Dependency> dependencies = new ArrayList<>();
        private final Map<String, List<String>> entrypoints = new LinkedHashMap<>();
        private final List<String> mixinConfigs = new ArrayList<>();
        private String license = "";
        private String loaderVersion = "";

        private Builder(ModEcosystem ecosystem, String modId) {
            this.ecosystem = ecosystem;
            this.modId = modId;
        }

        public Builder version(String value) {
            this.version = value;
            return this;
        }

        public Builder name(String value) {
            this.name = value;
            return this;
        }

        public Builder description(String value) {
            this.description = value;
            return this;
        }

        public Builder environment(ModEnvironment value) {
            this.environment = value;
            return this;
        }

        public Builder source(Path value) {
            this.source = value;
            return this;
        }

        public Builder dependency(Dependency value) {
            this.dependencies.add(value);
            return this;
        }

        public Builder entrypoint(String key, String value) {
            this.entrypoints.computeIfAbsent(key, ignored -> new ArrayList<>()).add(value);
            return this;
        }

        public Builder mixin(String config) {
            this.mixinConfigs.add(config);
            return this;
        }

        public Builder license(String value) {
            this.license = value;
            return this;
        }

        public Builder loaderVersion(String value) {
            this.loaderVersion = value;
            return this;
        }

        public ModInfo build() {
            return new ModInfo(ecosystem, modId, version, name, description, environment, source,
                    dependencies, entrypoints, mixinConfigs, license, loaderVersion);
        }
    }
}
