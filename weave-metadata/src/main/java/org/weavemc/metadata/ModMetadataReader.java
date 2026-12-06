package org.weavemc.metadata;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.tomlj.Toml;
import org.tomlj.TomlArray;
import org.tomlj.TomlParseResult;
import org.tomlj.TomlTable;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.jar.Manifest;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Reads a mod jar in any supported ecosystem and returns one normalised view.
 *
 * <p>Precedence is Weave &gt; Fabric &gt; NeoForge: a jar that ships both
 * {@code weave.mod.json} and {@code fabric.mod.json} is treated as a native
 * Weave mod. Hybrid jars are legal; the native manifest wins.
 */
public final class ModMetadataReader {
    private static final String MANIFEST = "META-INF/MANIFEST.MF";
    private static final String WEAVE_MANIFEST = "weave.mod.json";
    private static final String FABRIC_MANIFEST = "fabric.mod.json";
    private static final String NEOFORGE_MANIFEST = "META-INF/neoforge.mods.toml";
    private static final String FORGE_MANIFEST = "META-INF/mods.toml";

    private ModMetadataReader() {
    }

    public static Optional<ModInfo> read(Path jar) throws IOException {
        if (!Files.isRegularFile(jar)) {
            return Optional.empty();
        }
        try (ZipFile zip = new ZipFile(jar.toFile())) {
            String manifestVersion = readManifestVersion(zip);

            ZipEntry entry = zip.getEntry(WEAVE_MANIFEST);
            if (entry != null) {
                return Optional.of(parseJson(jar, readText(zip, entry), ModEcosystem.WEAVE, manifestVersion));
            }
            entry = zip.getEntry(FABRIC_MANIFEST);
            if (entry != null) {
                return Optional.of(parseJson(jar, readText(zip, entry), ModEcosystem.FABRIC, manifestVersion));
            }
            entry = zip.getEntry(NEOFORGE_MANIFEST);
            if (entry != null) {
                return Optional.of(parseNeoForgeToml(jar, readText(zip, entry)));
            }
            entry = zip.getEntry(FORGE_MANIFEST);
            if (entry != null) {
                return Optional.of(parseNeoForgeToml(jar, readText(zip, entry)));
            }
            return Optional.empty();
        }
    }

    private static String readText(ZipFile zip, ZipEntry entry) throws IOException {
        try (InputStream in = zip.getInputStream(entry)) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static String readManifestVersion(ZipFile zip) {
        ZipEntry entry = zip.getEntry(MANIFEST);
        if (entry == null) {
            return null;
        }
        try (InputStream in = zip.getInputStream(entry)) {
            Manifest manifest = new Manifest(in);
            String version = manifest.getMainAttributes().getValue("Implementation-Version");
            return version == null ? null : version.trim();
        } catch (IOException ignored) {
            return null;
        }
    }

    private static String resolveVersion(String declared, String manifestVersion) {
        if (declared == null || declared.isBlank()) {
            return manifestVersion == null ? "0.0.0" : manifestVersion;
        }
        if (declared.startsWith("${")) {
            return manifestVersion == null ? "0.0.0" : manifestVersion;
        }
        return declared.trim();
    }

    private static ModInfo parseJson(Path source, String text, ModEcosystem ecosystem, String manifestVersion)
            throws IOException {
        JsonObject root;
        try {
            root = JsonParser.parseString(text).getAsJsonObject();
        } catch (RuntimeException error) {
            throw new IOException("Invalid JSON in " + ecosystem.displayName() + " manifest of " + source.getFileName(), error);
        }
        String id = string(root, "id");
        if (id == null || id.isBlank()) {
            throw new IOException("Missing mod id in " + source.getFileName());
        }

        ModInfo.Builder builder = ModInfo.builder(ecosystem, id.trim())
                .version(resolveVersion(string(root, "version"), manifestVersion))
                .name(string(root, "name"))
                .description(string(root, "description"))
                .environment(ModEnvironment.parse(string(root, "environment")))
                .source(source)
                .license(string(root, "license"));

        JsonObject entrypoints = object(root, "entrypoints");
        if (entrypoints != null) {
            for (String key : entrypoints.keySet()) {
                JsonElement value = entrypoints.get(key);
                if (value == null || !value.isJsonArray()) {
                    continue;
                }
                for (JsonElement element : value.getAsJsonArray()) {
                    String target = entrypointValue(element);
                    if (target != null && !target.isBlank()) {
                        builder.entrypoint(key, target);
                    }
                }
            }
        }

        JsonElement mixins = root.get("mixins");
        if (mixins != null && mixins.isJsonArray()) {
            for (JsonElement element : mixins.getAsJsonArray()) {
                if (element.isJsonPrimitive()) {
                    builder.mixin(element.getAsString());
                } else if (element.isJsonObject()) {
                    String config = string(element.getAsJsonObject(), "config");
                    if (config != null) {
                        builder.mixin(config);
                    }
                }
            }
        }

        Map<String, DependencyKind> blocks = Map.of(
                "depends", DependencyKind.REQUIRED,
                "recommends", DependencyKind.RECOMMENDS,
                "suggests", DependencyKind.SUGGESTS,
                "breaks", DependencyKind.BREAKS,
                "conflicts", DependencyKind.CONFLICTS);
        for (Map.Entry<String, DependencyKind> block : blocks.entrySet()) {
            JsonObject deps = object(root, block.getKey());
            if (deps == null) {
                continue;
            }
            for (String target : deps.keySet()) {
                JsonElement constraint = deps.get(target);
                if (constraint == null || constraint.isJsonNull()) {
                    builder.dependency(new Dependency(target, "*", block.getValue(), ecosystem));
                } else if (constraint.isJsonArray()) {
                    for (JsonElement element : constraint.getAsJsonArray()) {
                        builder.dependency(new Dependency(target, element.getAsString(), block.getValue(), ecosystem));
                    }
                } else {
                    builder.dependency(new Dependency(target, constraint.getAsString(), block.getValue(), ecosystem));
                }
            }
        }
        return builder.build();
    }

    private static String entrypointValue(JsonElement element) {
        if (element.isJsonPrimitive()) {
            return element.getAsString();
        }
        if (element.isJsonObject()) {
            JsonObject object = element.getAsJsonObject();
            String value = string(object, "value");
            return value != null ? value : string(object, "class");
        }
        return null;
    }

    private static ModInfo parseNeoForgeToml(Path source, String text) throws IOException {
        TomlParseResult result = Toml.parse(text);
        if (result.hasErrors()) {
            throw new IOException("Invalid TOML in " + source.getFileName() + ": "
                    + result.errors().getFirst().toString());
        }
        TomlArray mods = result.getArray("mods");
        if (mods == null || mods.isEmpty()) {
            throw new IOException("Missing [[mods]] in " + source.getFileName());
        }
        Object first = mods.get(0);
        if (!(first instanceof TomlTable mod)) {
            throw new IOException("Malformed [[mods]] in " + source.getFileName());
        }
        String id = mod.getString("modId");
        if (id == null || id.isBlank()) {
            throw new IOException("Missing modId in " + source.getFileName());
        }

        ModInfo.Builder builder = ModInfo.builder(ModEcosystem.NEOFORGE, id.trim())
                .version(mod.getString("version"))
                .name(mod.getString("displayName"))
                .description(mod.getString("description"))
                .source(source)
                .license(result.getString("license"))
                .loaderVersion(result.getString("loaderVersion"));

        TomlTable dependencies = result.getTable("dependencies");
        if (dependencies != null) {
            for (String key : dependencies.keySet()) {
                Object raw = dependencies.get(key);
                if (!(raw instanceof TomlArray array)) {
                    continue;
                }
                for (int i = 0; i < array.size(); i++) {
                    Object element = array.get(i);
                    if (!(element instanceof TomlTable dependency)) {
                        continue;
                    }
                    String target = dependency.getString("modId");
                    if (target == null || target.isBlank()) {
                        continue;
                    }
                    builder.dependency(new Dependency(
                            target.trim(),
                            dependency.getString("versionRange"),
                            tomlDependencyKind(dependency.getString("type")),
                            ModEcosystem.NEOFORGE));
                }
            }
        }

        TomlArray mixins = result.getArray("mixins");
        if (mixins != null) {
            for (int i = 0; i < mixins.size(); i++) {
                Object element = mixins.get(i);
                if (element instanceof TomlTable mixin) {
                    String config = mixin.getString("config");
                    if (config != null) {
                        builder.mixin(config);
                    }
                }
            }
        }
        return builder.build();
    }

    private static DependencyKind tomlDependencyKind(String type) {
        if (type == null) {
            return DependencyKind.REQUIRED;
        }
        return switch (type.toLowerCase(Locale.ROOT)) {
            case "optional" -> DependencyKind.OPTIONAL;
            case "incompatible" -> DependencyKind.BREAKS;
            case "discouraged" -> DependencyKind.CONFLICTS;
            default -> DependencyKind.REQUIRED;
        };
    }

    private static String string(JsonObject object, String key) {
        JsonElement element = object.get(key);
        return element != null && element.isJsonPrimitive() ? element.getAsString() : null;
    }

    private static JsonObject object(JsonObject object, String key) {
        JsonElement element = object.get(key);
        return element != null && element.isJsonObject() ? element.getAsJsonObject() : null;
    }
}
