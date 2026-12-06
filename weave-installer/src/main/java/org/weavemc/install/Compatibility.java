package org.weavemc.install;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Installs the Fabric compatibility layer used by Weave instances.
 *
 * <p>Weave hosts NeoForge and loads Fabric mods through two unmodified,
 * separately downloaded components:
 *
 * <ul>
 *   <li><b>Sinytra Connector</b> (MIT) — remaps Fabric jars, provides the Fabric
 *       loader runtime and Mixin support on top of NeoForge.</li>
 *   <li><b>Forgified Fabric API</b> (Apache-2.0) — Fabric API implemented on
 *       NeoForge, required by Connector on 1.21.1.</li>
 * </ul>
 *
 * <p>Nothing is bundled with Weave: both jars are fetched from Modrinth at
 * install time, verified by SHA-1, and kept in {@code mods/}. The launcher shows
 * them as bridge components, and a later Weave milestone can replace Connector
 * with Weave's own runtime without changing the instance layout.
 */
public final class Compatibility {
    private static final String API = "https://api.modrinth.com/v2/project/";
    private static final String USER_AGENT = "Weave/0.1 (https://github.com/Weave-ml/weave-loader)";

    public record Component(String name, String version, String fileName, String url, String sha1) {
    }

    private Compatibility() {
    }

    /**
     * Resolves and downloads the bridge into {@code mods/}.
     *
     * @return the installed jars, Connector first
     */
    public static List<Path> install(MojangClient client, String minecraft, Path modsDirectory)
            throws IOException, InterruptedException {
        Files.createDirectories(modsDirectory);
        List<Path> installed = new ArrayList<>();
        List<Component> components = new ArrayList<>();

        Optional<Component> connector = resolve(client, "connector", minecraft);
        if (connector.isEmpty()) {
            throw new IOException("No Connector build for Minecraft " + minecraft);
        }
        components.add(connector.get());

        Optional<Component> fabricApi = resolve(client, "forgified-fabric-api", minecraft);
        if (fabricApi.isEmpty()) {
            throw new IOException("No Forgified Fabric API build for Minecraft " + minecraft);
        }
        components.add(fabricApi.get());

        for (Component component : components) {
            Path target = modsDirectory.resolve(component.fileName());
            client.download(component.url(), target, component.sha1());
            installed.add(target);
            System.out.println("  " + component.name() + " " + component.version()
                    + " -> " + target.getFileName());
        }

        Path manifest = modsDirectory.getParent().resolve("weave").resolve("bridge.json");
        Files.createDirectories(manifest.getParent());
        StringBuilder json = new StringBuilder("{\n  \"minecraft\": \"").append(minecraft)
                .append("\",\n  \"components\": [\n");
        for (int i = 0; i < components.size(); i++) {
            Component component = components.get(i);
            json.append("    {\"name\": \"").append(component.name())
                    .append("\", \"version\": \"").append(component.version())
                    .append("\", \"file\": \"").append(component.fileName())
                    .append("\", \"sha1\": \"").append(component.sha1()).append("\"}");
            json.append(i + 1 < components.size() ? ",\n" : "\n");
        }
        json.append("  ]\n}\n");
        Files.writeString(manifest, json.toString(), StandardCharsets.UTF_8);
        return installed;
    }

    /** Newest listed build of a Modrinth project for this game version and NeoForge. */
    static Optional<Component> resolve(MojangClient client, String project, String minecraft)
            throws IOException, InterruptedException {
        String versions = URLEncoder.encode("[\"" + minecraft + "\"]", StandardCharsets.UTF_8);
        String loaders = URLEncoder.encode("[\"neoforge\"]", StandardCharsets.UTF_8);
        String url = API + project + "/version?game_versions=" + versions + "&loaders=" + loaders;
        return parse(client.getString(url), project);
    }

    /** Parses a Modrinth version list; package-private for tests. */
    static Optional<Component> parse(String json, String project) {
        JsonElement root = JsonParser.parseString(json);
        if (!root.isJsonArray()) {
            return Optional.empty();
        }
        JsonArray versions = root.getAsJsonArray();
        for (JsonElement element : versions) {
            if (!element.isJsonObject()) {
                continue;
            }
            JsonObject version = element.getAsJsonObject();
            if (version.has("status") && !"listed".equals(version.get("status").getAsString())) {
                continue;
            }
            if (!version.has("files") || !version.get("files").isJsonArray()) {
                continue;
            }
            for (JsonElement fileElement : version.getAsJsonArray("files")) {
                if (!fileElement.isJsonObject()) {
                    continue;
                }
                JsonObject file = fileElement.getAsJsonObject();
                String name = file.has("filename") ? file.get("filename").getAsString() : "";
                if (!name.endsWith(".jar") || name.contains("-sources") || name.contains("-javadoc")) {
                    continue;
                }
                boolean primary = file.has("primary") && file.get("primary").getAsBoolean();
                if (!primary && version.getAsJsonArray("files").size() > 1) {
                    continue;
                }
                JsonObject hashes = file.has("hashes") && file.get("hashes").isJsonObject()
                        ? file.getAsJsonObject("hashes") : new JsonObject();
                String sha1 = hashes.has("sha1") ? hashes.get("sha1").getAsString() : null;
                String download = file.has("url") ? file.get("url").getAsString() : null;
                if (sha1 == null || download == null) {
                    continue;
                }
                String versionNumber = version.has("version_number")
                        ? version.get("version_number").getAsString() : "unknown";
                return Optional.of(new Component(project, versionNumber, name, download, sha1));
            }
        }
        return Optional.empty();
    }

    public static String userAgent() {
        return USER_AGENT;
    }
}
