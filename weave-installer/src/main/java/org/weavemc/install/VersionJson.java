package org.weavemc.install;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** The version manifest format shared by Mojang, Fabric and NeoForge. */
public record VersionJson(
        String id,
        String inheritsFrom,
        String mainClass,
        String type,
        String assets,
        AssetIndex assetIndex,
        Map<String, DownloadInfo> downloads,
        List<Library> libraries,
        Arguments arguments,
        String minecraftArguments,
        JavaVersion javaVersion
) {
    public VersionJson {
        libraries = List.copyOf(libraries == null ? List.of() : libraries);
        downloads = Map.copyOf(downloads == null ? Map.of() : downloads);
    }

    public static VersionJson parse(JsonObject root) {
        Map<String, DownloadInfo> downloads = new LinkedHashMap<>();
        JsonObject downloadsJson = object(root, "downloads");
        if (downloadsJson != null) {
            for (String key : downloadsJson.keySet()) {
                JsonObject entry = object(downloadsJson, key);
                if (entry != null) {
                    downloads.put(key, DownloadInfo.parse(entry));
                }
            }
        }

        List<Library> libraries = new ArrayList<>();
        JsonArray libraryArray = array(root, "libraries");
        if (libraryArray != null) {
            for (JsonElement element : libraryArray) {
                if (element.isJsonObject()) {
                    libraries.add(Library.parse(element.getAsJsonObject()));
                }
            }
        }

        return new VersionJson(
                string(root, "id"),
                string(root, "inheritsFrom"),
                string(root, "mainClass"),
                string(root, "type"),
                string(root, "assets"),
                AssetIndex.parse(object(root, "assetIndex")),
                downloads,
                libraries,
                Arguments.parse(object(root, "arguments")),
                string(root, "minecraftArguments"),
                JavaVersion.parse(object(root, "javaVersion")));
    }

    public record AssetIndex(String id, String url, String sha1, long size, long totalSize) {
        static AssetIndex parse(JsonObject object) {
            if (object == null) {
                return null;
            }
            return new AssetIndex(string(object, "id"), string(object, "url"), string(object, "sha1"),
                    number(object, "size"), number(object, "totalSize"));
        }
    }

    public record DownloadInfo(String path, String url, String sha1, long size) {
        static DownloadInfo parse(JsonObject object) {
            if (object == null) {
                return null;
            }
            return new DownloadInfo(string(object, "path"), string(object, "url"),
                    string(object, "sha1"), number(object, "size"));
        }
    }

    public record JavaVersion(String component, int majorVersion) {
        static JavaVersion parse(JsonObject object) {
            if (object == null) {
                return null;
            }
            return new JavaVersion(string(object, "component"), (int) number(object, "majorVersion"));
        }
    }

    public record Arguments(List<Argument> jvm, List<Argument> game) {
        public static Arguments parse(JsonObject object) {
            if (object == null) {
                return new Arguments(List.of(), List.of());
            }
            return new Arguments(Argument.parseList(array(object, "jvm")), Argument.parseList(array(object, "game")));
        }
    }

    public record Argument(List<Rule> rules, List<String> values) {
        static List<Argument> parseList(JsonArray array) {
            List<Argument> out = new ArrayList<>();
            if (array == null) {
                return out;
            }
            for (JsonElement element : array) {
                if (element.isJsonPrimitive()) {
                    out.add(new Argument(List.of(), List.of(element.getAsString())));
                } else if (element.isJsonObject()) {
                    JsonObject object = element.getAsJsonObject();
                    List<String> values = new ArrayList<>();
                    JsonElement value = object.get("value");
                    if (value != null) {
                        if (value.isJsonArray()) {
                            value.getAsJsonArray().forEach(v -> values.add(v.getAsString()));
                        } else {
                            values.add(value.getAsString());
                        }
                    }
                    out.add(new Argument(Rule.parseList(array(object, "rules")), List.copyOf(values)));
                }
            }
            return out;
        }
    }

    public record Rule(String action, OperatingSystem os, Map<String, Boolean> features) {
        static List<Rule> parseList(JsonArray array) {
            List<Rule> out = new ArrayList<>();
            if (array == null) {
                return out;
            }
            for (JsonElement element : array) {
                if (!element.isJsonObject()) {
                    continue;
                }
                JsonObject object = element.getAsJsonObject();
                JsonObject os = object(object, "os");
                Map<String, Boolean> features = new LinkedHashMap<>();
                JsonObject featureJson = object(object, "features");
                if (featureJson != null) {
                    for (String key : featureJson.keySet()) {
                        features.put(key, featureJson.get(key).getAsBoolean());
                    }
                }
                out.add(new Rule(string(object, "action"),
                        os == null ? null : new OperatingSystem(string(os, "name"), string(os, "arch"), string(os, "version")),
                        Map.copyOf(features)));
            }
            return out;
        }
    }

    public record OperatingSystem(String name, String arch, String version) {
    }

    /**
     * One library entry. Modern Minecraft lists natives as separate
     * {@code :natives-linux} classified artifacts instead of a {@code natives} map;
     * both shapes are handled.
     */
    public record Library(
            String name,
            String url,
            DownloadInfo artifact,
            Map<String, DownloadInfo> classifiers,
            Map<String, String> natives,
            List<Rule> rules
    ) {
        public Library {
            classifiers = Map.copyOf(classifiers == null ? Map.of() : classifiers);
            natives = Map.copyOf(natives == null ? Map.of() : natives);
            rules = List.copyOf(rules == null ? List.of() : rules);
        }

        static Library parse(JsonObject object) {
            Map<String, DownloadInfo> classifiers = new LinkedHashMap<>();
            JsonObject downloads = object(object, "downloads");
            JsonObject classifierJson = downloads == null ? null : object(downloads, "classifiers");
            if (classifierJson != null) {
                for (String key : classifierJson.keySet()) {
                    classifiers.put(key, DownloadInfo.parse(object(classifierJson, key)));
                }
            }
            Map<String, String> natives = new LinkedHashMap<>();
            JsonObject nativesJson = object(object, "natives");
            if (nativesJson != null) {
                for (String key : nativesJson.keySet()) {
                    natives.put(key, nativesJson.get(key).getAsString());
                }
            }
            return new Library(
                    string(object, "name"),
                    string(object, "url"),
                    downloads == null ? null : DownloadInfo.parse(object(downloads, "artifact")),
                    classifiers,
                    natives,
                    Rule.parseList(array(object, "rules")));
        }

        public String group() {
            return part(0);
        }

        public String artifactId() {
            return part(1);
        }

        public String version() {
            return part(2);
        }

        public String classifier() {
            return part(3);
        }

        public String extension() {
            String raw = name == null ? "" : name;
            int at = raw.indexOf('@');
            return at >= 0 ? raw.substring(at + 1) : "jar";
        }

        private String part(int index) {
            if (name == null) {
                return null;
            }
            String[] parts = name.split(":");
            return index < parts.length ? parts[index] : null;
        }

        public boolean isNative() {
            String classifier = classifier();
            return !natives.isEmpty() || (classifier != null && classifier.startsWith("natives-"));
        }

        /** Maven path relative to the libraries directory. */
        public String path() {
            if (artifact != null && artifact.path() != null) {
                return artifact.path();
            }
            String classifier = classifier();
            String fileName = artifactId() + "-" + version()
                    + (classifier == null ? "" : "-" + classifier) + "." + extension();
            return String.join("/", group().replace('.', '/'), artifactId(), version(), fileName);
        }

        public String downloadUrl() {
            if (artifact != null && artifact.url() != null) {
                return artifact.url();
            }
            String base = url == null ? defaultRepository(group()) : url;
            if (!base.endsWith("/")) {
                base = base + "/";
            }
            return base + path();
        }

        private static String defaultRepository(String group) {
            String value = group == null ? "" : group;
            if (value.startsWith("net.neoforged") || value.startsWith("cpw.mods")
                    || value.startsWith("net.minecraftforge")) {
                return "https://maven.neoforged.net/releases/";
            }
            if (value.startsWith("net.fabricmc")) {
                return "https://maven.fabricmc.net/";
            }
            return "https://libraries.minecraft.net/";
        }

        public String sha1() {
            return artifact == null ? null : artifact.sha1();
        }
    }

    static String string(JsonObject object, String key) {
        JsonElement element = object == null ? null : object.get(key);
        return element != null && element.isJsonPrimitive() ? element.getAsString() : null;
    }

    static JsonObject object(JsonObject object, String key) {
        JsonElement element = object == null ? null : object.get(key);
        return element != null && element.isJsonObject() ? element.getAsJsonObject() : null;
    }

    static JsonArray array(JsonObject object, String key) {
        JsonElement element = object == null ? null : object.get(key);
        return element != null && element.isJsonArray() ? element.getAsJsonArray() : null;
    }

    static long number(JsonObject object, String key) {
        JsonElement element = object == null ? null : object.get(key);
        return element != null && element.isJsonPrimitive() ? element.getAsLong() : 0L;
    }
}
