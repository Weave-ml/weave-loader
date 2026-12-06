package org.weavemc.install;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Downloads the asset index and its objects.
 *
 * <p>Minecraft tolerates a few missing assets at boot but crashes or renders
 * badly without the index, fonts and sounds, so a client instance needs the
 * whole set. Objects are content-addressed and shared by version, which makes
 * re-running this cheap.
 */
public final class Assets {
    private static final String OBJECTS = "https://resources.download.minecraft.net/";

    private Assets() {
    }

    public static void download(MojangClient client, VersionJson version, Path instance) throws Exception {
        VersionJson.AssetIndex index = version.assetIndex();
        if (index == null || index.url() == null || index.id() == null) {
            System.out.println("No asset index in the version profile; skipping assets.");
            return;
        }
        Path indexes = instance.resolve("assets").resolve("indexes");
        Files.createDirectories(indexes);
        Path indexFile = indexes.resolve(index.id() + ".json");
        client.download(index.url(), indexFile, index.sha1());

        JsonObject root = JsonParser.parseString(Files.readString(indexFile, StandardCharsets.UTF_8))
                .getAsJsonObject();
        JsonObject objects = root.has("objects") && root.get("objects").isJsonObject()
                ? root.getAsJsonObject("objects") : new JsonObject();
        List<Map.Entry<String, JsonElement>> entries = new ArrayList<>(objects.entrySet());
        System.out.println("Downloading " + entries.size() + " asset objects (this can take a while)...");

        Path objectsDirectory = instance.resolve("assets").resolve("objects");
        int threads = Math.max(2, Math.min(6, Runtime.getRuntime().availableProcessors()));
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        AtomicInteger done = new AtomicInteger();
        AtomicInteger failed = new AtomicInteger();
        List<Future<?>> tasks = new ArrayList<>();
        for (Map.Entry<String, JsonElement> entry : entries) {
            if (!entry.getValue().isJsonObject()) {
                continue;
            }
            JsonObject object = entry.getValue().getAsJsonObject();
            String hash = object.has("hash") ? object.get("hash").getAsString() : "";
            if (hash.length() < 2) {
                continue;
            }
            Path target = objectsDirectory.resolve(hash.substring(0, 2)).resolve(hash);
            tasks.add(pool.submit(() -> {
                try {
                    client.download(OBJECTS + hash.substring(0, 2) + "/" + hash, target, hash);
                } catch (Exception error) {
                    if (failed.incrementAndGet() <= 5) {
                        System.out.println("  ! asset " + hash + ": " + error.getMessage());
                    }
                } finally {
                    int count = done.incrementAndGet();
                    if (count % 500 == 0) {
                        System.out.println("  assets " + count + "/" + entries.size());
                    }
                }
            }));
        }
        for (Future<?> task : tasks) {
            task.get();
        }
        pool.shutdown();
        System.out.println("Assets: " + done.get() + " objects, " + failed.get() + " failed.");
        if (failed.get() > 0) {
            throw new IllegalStateException(failed.get() + " assets failed to download; rerun to retry");
        }
    }
}
