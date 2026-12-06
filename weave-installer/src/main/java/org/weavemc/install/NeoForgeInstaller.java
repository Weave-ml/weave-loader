package org.weavemc.install;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * NeoForge installation.
 *
 * <p>Milestone M1 shells out to the official installer's headless
 * {@code --install-client} mode: it is the same code NeoForge ships, so the
 * patched client is exactly what upstream expects. Re-implementing the
 * installer processors natively is tracked in docs/ROADMAP.md (M3) and removes
 * the extra ~7 MB download plus the second JVM.
 */
public final class NeoForgeInstaller {
    public static final String MAVEN = "https://maven.neoforged.net/releases/net/neoforged/neoforge/";
    private static final Pattern VERSION = Pattern.compile("<version>([^<]+)</version>");

    private NeoForgeInstaller() {
    }

    /** All published NeoForge versions, newest last. */
    public static List<String> versions(MojangClient client) throws IOException, InterruptedException {
        String xml = client.getString(MAVEN + "maven-metadata.xml");
        Matcher matcher = VERSION.matcher(xml);
        List<String> versions = new ArrayList<>();
        while (matcher.find()) {
            String value = matcher.group(1).trim();
            if (value.matches("\\d+\\.\\d+\\.\\d+")) {
                versions.add(value);
            }
        }
        return versions;
    }

    /** Latest NeoForge build for a Minecraft version, e.g. 1.21.1 -> 21.1.x. */
    public static Optional<String> latestFor(List<String> versions, String minecraftVersion) {
        String series = series(minecraftVersion);
        String newest = null;
        for (String version : versions) {
            if (version.startsWith(series + ".")) {
                newest = version;
            }
        }
        return Optional.ofNullable(newest);
    }

    /** 1.21.1 -> 21.1; 1.20.1 -> 20.1; 26.1.2 -> 26.1. */
    public static String series(String minecraftVersion) {
        String[] parts = minecraftVersion.split("\\.");
        if (parts.length >= 2 && parts[0].equals("1")) {
            return parts[1] + "." + parts[2];
        }
        return parts.length >= 2 ? parts[0] + "." + parts[1] : minecraftVersion;
    }

    public static Path downloadInstaller(MojangClient client, String neoForgeVersion, Path cacheDirectory)
            throws IOException, InterruptedException {
        Path target = cacheDirectory.resolve("neoforge-" + neoForgeVersion + "-installer.jar");
        client.download(MAVEN + neoForgeVersion + "/neoforge-" + neoForgeVersion + "-installer.jar", target, null);
        return target;
    }

    public record Result(int exitCode, Path logFile) {
        public boolean success() {
            return exitCode == 0;
        }
    }

    /**
     * Runs {@code java -jar installer --install-client <directory>} and captures
     * its output. The target directory needs a {@code launcher_profiles.json}.
     */
    public static Result installClient(Path java, Path installer, Path target, Path logFile, Path cacheDirectory)
            throws IOException, InterruptedException {
        Files.createDirectories(target);
        writeLauncherProfiles(target);
        return runInstaller(java, installer, target, logFile, cacheDirectory, "--install-client");
    }

    /**
     * Runs {@code java -jar installer --install-server <directory>}. The server
     * profile is produced by the official installer; no client profile is merged.
     */
    public static Result installServer(Path java, Path installer, Path target, Path logFile, Path cacheDirectory)
            throws IOException, InterruptedException {
        Files.createDirectories(target);
        return runInstaller(java, installer, target, logFile, cacheDirectory, "--install-server");
    }

    private static Result runInstaller(Path java, Path installer, Path target, Path logFile,
            Path cacheDirectory, String mode) throws IOException, InterruptedException {
        Files.createDirectories(logFile.getParent());
        List<String> command = List.of(
                java.toString(),
                "-Xmx1G",
                "-Djava.awt.headless=true",
                "-jar", installer.toString(),
                mode, target.toString());

        ProcessBuilder builder = new ProcessBuilder(command)
                .directory(cacheDirectory.toFile())
                .redirectErrorStream(true)
                .redirectOutput(ProcessBuilder.Redirect.to(logFile.toFile()));
        Process process = builder.start();
        if (!process.waitFor(20, TimeUnit.MINUTES)) {
            process.destroyForcibly();
            throw new IOException("NeoForge installer timed out; see " + logFile);
        }
        return new Result(process.exitValue(), logFile);
    }

    private static void writeLauncherProfiles(Path target) throws IOException {
        Path profiles = target.resolve("launcher_profiles.json");
        if (Files.exists(profiles)) {
            return;
        }
        String json = """
                {
                  "profiles": {},
                  "settings": { "enableSnapshots": false },
                  "version": 3
                }
                """;
        Files.writeString(profiles, json, StandardCharsets.UTF_8);
    }

    /** Reads the profile JSON the installer wrote into {@code versions/}. */
    public static Optional<Path> installedProfile(Path target, String neoForgeVersion) {
        Path profile = target.resolve("versions").resolve("neoforge-" + neoForgeVersion)
                .resolve("neoforge-" + neoForgeVersion + ".json");
        return Files.isRegularFile(profile) ? Optional.of(profile) : Optional.empty();
    }
}
