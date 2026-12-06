package org.weavemc.install;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;

/** Minimal client for the public Minecraft metadata endpoints. */
public final class MojangClient {
    public static final String VERSION_MANIFEST =
            "https://piston-meta.mojang.com/mc/game/version_manifest_v2.json";
    public static final String ASSET_BASE = "https://resources.download.minecraft.net/";

    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(15))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();
    private final Gson gson = new Gson();

    public record VersionEntry(String id, String type, String url, String sha1, String releaseTime) {
    }

    public List<VersionEntry> versions() throws IOException, InterruptedException {
        JsonObject root = getJson(VERSION_MANIFEST);
        List<VersionEntry> entries = new ArrayList<>();
        for (var element : root.getAsJsonArray("versions")) {
            JsonObject version = element.getAsJsonObject();
            entries.add(new VersionEntry(
                    VersionJson.string(version, "id"),
                    VersionJson.string(version, "type"),
                    VersionJson.string(version, "url"),
                    VersionJson.string(version, "sha1"),
                    VersionJson.string(version, "releaseTime")));
        }
        return entries;
    }

    public VersionJson version(String id) throws IOException, InterruptedException {
        for (VersionEntry entry : versions()) {
            if (entry.id().equals(id)) {
                return versionFromUrl(entry.url());
            }
        }
        throw new IOException("Unknown Minecraft version: " + id);
    }

    public VersionJson versionFromUrl(String url) throws IOException, InterruptedException {
        return VersionJson.parse(getJson(url));
    }

    public JsonObject getJson(String url) throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofSeconds(60))
                .header("User-Agent", "Weave/0.1 (https://github.com/Weave-ml/weave-loader)")
                .GET()
                .build();
        HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() != 200) {
            throw new IOException("HTTP " + response.statusCode() + " for " + url);
        }
        return JsonParser.parseString(response.body()).getAsJsonObject();
    }

    public String getString(String url) throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofSeconds(60))
                .header("User-Agent", "Weave/0.1 (https://github.com/Weave-ml/weave-loader)")
                .GET()
                .build();
        HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() != 200) {
            throw new IOException("HTTP " + response.statusCode() + " for " + url);
        }
        return response.body();
    }

    /** Downloads a file, verifying SHA-1 when one is known. Existing good files are kept. */
    public void download(String url, Path target, String sha1) throws IOException, InterruptedException {
        if (Files.isRegularFile(target) && sha1 != null && sha1.equalsIgnoreCase(sha1(target))) {
            return;
        }
        Files.createDirectories(target.getParent());
        Path temporary = target.resolveSibling(target.getFileName() + ".part");
        HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofMinutes(5))
                .header("User-Agent", "Weave/0.1 (https://github.com/Weave-ml/weave-loader)")
                .GET()
                .build();
        HttpResponse<InputStream> response = http.send(request, HttpResponse.BodyHandlers.ofInputStream());
        if (response.statusCode() != 200) {
            throw new IOException("HTTP " + response.statusCode() + " for " + url);
        }
        try (InputStream in = response.body()) {
            Files.copy(in, temporary, StandardCopyOption.REPLACE_EXISTING);
        }
        if (sha1 != null && !sha1.equalsIgnoreCase(sha1(temporary))) {
            Files.deleteIfExists(temporary);
            throw new IOException("SHA-1 mismatch for " + url);
        }
        Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING);
    }

    public static String sha1(Path file) throws IOException {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-1");
            try (InputStream in = Files.newInputStream(file)) {
                byte[] buffer = new byte[8192];
                int read;
                while ((read = in.read(buffer)) > 0) {
                    digest.update(buffer, 0, read);
                }
            }
            return HexFormat.of().formatHex(digest.digest());
        } catch (NoSuchAlgorithmException error) {
            throw new IllegalStateException("SHA-1 unavailable", error);
        }
    }

    public Gson gson() {
        return gson;
    }
}
