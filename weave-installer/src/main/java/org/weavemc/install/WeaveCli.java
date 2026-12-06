package org.weavemc.install;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.weavemc.metadata.ModInfo;
import org.weavemc.metadata.ModResolver;
import org.weavemc.metadata.ModScanner;
import org.weavemc.metadata.Platform;
import org.weavemc.metadata.ResolutionIssue;
import org.weavemc.metadata.ResolutionReport;
import org.weavemc.metadata.Severity;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Command line entry point: {@code java -jar weave-installer.jar <command>}. */
public final class WeaveCli {
    private static final String VERSION = "0.1.0-SNAPSHOT";

    private WeaveCli() {
    }

    public static void main(String[] args) throws Exception {
        if (args.length == 0) {
            help();
            return;
        }
        switch (args[0]) {
            case "doctor" -> doctor();
            case "versions" -> versions(args);
            case "mods" -> mods(args);
            case "install" -> install(args);
            case "bridge" -> bridge(args);
            case "help", "--help", "-h" -> help();
            default -> {
                System.err.println("Unknown command: " + args[0]);
                help();
                System.exit(2);
            }
        }
    }

    private static void help() {
        System.out.println("""
                Weave installer %s

                Usage: weave <command> [options]

                  doctor                       Check Java, memory and paths
                  versions [--mc 1.21.1]       Show available NeoForge builds
                  mods <dir>                   Scan a mods folder and resolve Fabric + NeoForge mods
                  install --dir <instance>     Install Minecraft + NeoForge into a Weave instance
                          [--mc 1.21.1]
                          [--neoforge 21.1.268]
                          [--download]         Also download the client jar and libraries
                          [--assets]           Also download the asset index and objects
                          [--server]           Install a dedicated server instead of a client
                          [--no-bridge]        Skip Connector + Forgified Fabric API
                  bridge --dir <instance>      (Re)install the Fabric compatibility layer
                          [--mc 1.21.1]

                The Fabric bridge is downloaded unmodified from Modrinth:
                Sinytra Connector (MIT) and Forgified Fabric API (Apache-2.0).
                """.formatted(VERSION));
    }

    private static void doctor() {
        System.out.println("Weave " + VERSION);
        System.out.println("OS:       " + System.getProperty("os.name") + " " + System.getProperty("os.version")
                + " (" + System.getProperty("os.arch") + ")");
        System.out.println("CPUs:     " + Runtime.getRuntime().availableProcessors());
        System.out.println("Max heap: " + (Runtime.getRuntime().maxMemory() / (1024 * 1024)) + " MB");
        Optional<Path> java = JavaRuntime.locate();
        if (java.isEmpty()) {
            System.out.println("Java:     NOT FOUND (Minecraft 1.21.1 requires Java 21)");
            return;
        }
        int major = JavaRuntime.majorVersion(java.get());
        System.out.println("Java:     " + java.get() + " (major " + major + ")");
        if (major >= 0 && major < 21) {
            System.out.println("WARNING:  Minecraft 1.21.1 needs Java 21 or newer.");
        }
    }

    private static void versions(String[] args) throws Exception {
        Map<String, String> flags = flags(args, 1);
        String mc = flags.getOrDefault("mc", "1.21.1");
        MojangClient client = new MojangClient();
        List<String> neo = NeoForgeInstaller.versions(client);
        System.out.println("NeoForge series for Minecraft " + mc + ": " + NeoForgeInstaller.series(mc));
        neo.stream().filter(v -> v.startsWith(NeoForgeInstaller.series(mc) + "."))
                .skip(Math.max(0, neo.size() - 10))
                .forEach(System.out::println);
        System.out.println("Latest for " + mc + ": "
                + NeoForgeInstaller.latestFor(neo, mc).orElse("none"));
    }

    private static void mods(String[] args) throws Exception {
        if (args.length < 2) {
            System.err.println("Usage: weave mods <mods directory>");
            System.exit(2);
        }
        Path directory = Path.of(args[1]);
        ModScanner.ScanResult scan = ModScanner.scan(directory);
        System.out.println("Scanned " + scan.mods().size() + " mods in " + directory.toAbsolutePath());
        System.out.printf("%-28s %-12s %-10s %s%n", "NAME", "VERSION", "LOADER", "FILE");
        for (ModInfo mod : scan.mods()) {
            System.out.printf("%-28s %-12s %-10s %s%n",
                    truncate(mod.name(), 28), truncate(mod.version(), 12),
                    mod.ecosystem().displayName(), mod.fileName());
        }
        for (String problem : scan.problems()) {
            System.out.println("  ! " + problem);
        }

        ResolutionReport report = ModResolver.resolve(scan.mods(), true,
                Platform.of("1.21.1", VERSION, "0.16.14", "21.1.268"));
        if (report.issues().isEmpty()) {
            System.out.println("Resolution: no problems found.");
            return;
        }
        System.out.println("Resolution:");
        for (ResolutionIssue issue : report.issues()) {
            System.out.printf("  [%s] %s%n", issue.severity(), issue.message());
        }
        if (report.hasErrors()) {
            System.exit(1);
        }
    }

    private static void install(String[] args) throws Exception {
        Map<String, String> flags = flags(args, 1);
        String mcVersion = flags.getOrDefault("mc", "1.21.1");
        Path instance = Path.of(flags.getOrDefault("dir", ".")).toAbsolutePath().normalize();
        Files.createDirectories(instance);
        Path cache = instance.resolve(".weave").resolve("cache");
        boolean server = flags.containsKey("server");
        boolean bridge = !flags.containsKey("no-bridge");

        MojangClient client = new MojangClient();
        System.out.println("[1/4] Reading Minecraft " + mcVersion + " manifest");
        VersionJson minecraft = client.version(mcVersion);

        List<String> neoForgeVersions = NeoForgeInstaller.versions(client);
        String neoForge = flags.get("neoforge");
        if (neoForge == null) {
            neoForge = NeoForgeInstaller.latestFor(neoForgeVersions, mcVersion)
                    .orElseThrow(() -> new IllegalStateException("No NeoForge build for " + mcVersion));
        }
        System.out.println("[2/4] NeoForge " + neoForge + " -> " + instance);

        Path java = JavaRuntime.locate().orElseThrow(() -> new IllegalStateException(
                "No Java found. Install Java 21 and set JAVA_HOME."));
        Path installer = NeoForgeInstaller.downloadInstaller(client, neoForge, cache);
        NeoForgeInstaller.Result result = server
                ? NeoForgeInstaller.installServer(java, installer, instance, cache.resolve("installer.log"), cache)
                : NeoForgeInstaller.installClient(java, installer, instance, cache.resolve("installer.log"), cache);
        if (!result.success()) {
            System.err.println("NeoForge installer failed (exit " + result.exitCode() + "). Log: " + result.logFile());
            List<String> lines = Files.readAllLines(result.logFile());
            lines.subList(Math.max(0, lines.size() - 20), lines.size()).forEach(System.err::println);
            System.exit(1);
        }

        if (server) {
            System.out.println("[3/3] Installing the Fabric compatibility layer");
            if (bridge) {
                Compatibility.install(client, mcVersion, instance.resolve("mods"));
            }
            System.out.println("Server ready: " + instance);
            System.out.println("  1. Accept the EULA in " + instance.resolve("eula.txt"));
            System.out.println("  2. Run: cd " + instance + " && ./run.sh --nogui");
            return;
        }

        System.out.println("[3/4] Merging launch profiles");
        Path profilePath = NeoForgeInstaller.installedProfile(instance, neoForge).orElseThrow(
                () -> new IllegalStateException("NeoForge did not write a profile; see " + result.logFile()));
        VersionJson neoProfile = VersionJson.parse(
                JsonParser.parseString(Files.readString(profilePath, StandardCharsets.UTF_8)).getAsJsonObject());
        VersionJson merged = VersionMerger.merge(minecraft, neoProfile);

        Path libraries = instance.resolve("libraries");
        Path natives = instance.resolve("natives");
        LaunchPlan.Options options = new LaunchPlan.Options(
                instance, instance.resolve("assets"), libraries, natives,
                mcVersion, "Player", "00000000000000000000000000000000",
                "0", "legacy", "weave", VERSION,
                List.of("-Xmx2G", "-Xms512M"), List.of(),
                RuleEvaluator.Environment.current());
        LaunchPlan.Command command = LaunchPlan.build(merged, options);

        JsonObject profile = new JsonObject();
        profile.addProperty("spec", 1);
        profile.addProperty("minecraft", mcVersion);
        profile.addProperty("neoforge", neoForge);
        profile.addProperty("weave", VERSION);
        profile.addProperty("mainClass", command.mainClass());
        profile.add("jvmArgs", new GsonBuilder().create().toJsonTree(command.jvmArgs()));
        profile.add("gameArgs", new GsonBuilder().create().toJsonTree(command.gameArgs()));
        profile.add("classpath", new GsonBuilder().create().toJsonTree(
                command.classpath().stream().map(Path::toString).toList()));
        Path profileOut = instance.resolve("weave").resolve("weave-profile.json");
        Files.createDirectories(profileOut.getParent());
        Files.writeString(profileOut, new GsonBuilder().setPrettyPrinting().create().toJson(profile),
                StandardCharsets.UTF_8);

        if (bridge) {
            System.out.println("[4/4] Installing the Fabric compatibility layer");
            Compatibility.install(client, mcVersion, instance.resolve("mods"));
        }
        System.out.println("[4/4] Wrote " + profileOut);
        System.out.println("      mainClass:  " + command.mainClass());
        System.out.println("      classpath:  " + command.classpath().size() + " entries");
        System.out.println("      jvm args:   " + command.jvmArgs().size());
        System.out.println("Next: put Fabric/NeoForge jars into " + instance.resolve("mods")
                + " and scan them with 'weave mods " + instance.resolve("mods") + "'.");

        if (flags.containsKey("download")) {
            downloadRuntime(client, minecraft, merged, instance);
        }
    }

    private static void downloadRuntime(MojangClient client, VersionJson minecraft, VersionJson merged, Path instance)
            throws Exception {
        System.out.println("Downloading client and libraries (this can take a while)...");
        VersionJson.DownloadInfo clientJar = minecraft.downloads().get("client");
        if (clientJar != null) {
            client.download(clientJar.url(),
                    instance.resolve("versions").resolve(minecraft.id()).resolve(minecraft.id() + ".jar"),
                    clientJar.sha1());
        }
        int downloaded = 0;
        for (VersionJson.Library library : merged.libraries()) {
            try {
                client.download(library.downloadUrl(), instance.resolve("libraries").resolve(library.path()),
                        library.sha1());
                downloaded++;
            } catch (Exception error) {
                System.out.println("  ! " + library.name() + ": " + error.getMessage());
            }
        }
        System.out.println("Downloaded " + downloaded + " libraries.");
    }

    private static void bridge(String[] args) throws Exception {
        Map<String, String> flags = flags(args, 1);
        Path instance = Path.of(flags.getOrDefault("dir", ".")).toAbsolutePath().normalize();
        String mcVersion = flags.getOrDefault("mc", "1.21.1");
        System.out.println("Installing Connector + Forgified Fabric API for " + mcVersion);
        Compatibility.install(new MojangClient(), mcVersion, instance.resolve("mods"));
        System.out.println("Bridge ready in " + instance.resolve("mods"));
    }

    private static Map<String, String> flags(String[] args, int from) {
        Map<String, String> values = new LinkedHashMap<>();
        List<String> booleanFlags = new ArrayList<>(List.of("download", "assets", "server", "no-bridge"));
        for (int i = from; i < args.length; i++) {
            String arg = args[i];
            if (!arg.startsWith("--")) {
                continue;
            }
            String key = arg.substring(2);
            if (booleanFlags.contains(key)) {
                values.put(key, "true");
            } else if (i + 1 < args.length) {
                values.put(key, args[++i]);
            }
        }
        return values;
    }

    private static String truncate(String value, int max) {
        if (value == null) {
            return "";
        }
        return value.length() <= max ? value : value.substring(0, max - 1) + "…";
    }
}
