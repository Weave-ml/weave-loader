package org.weavemc.install;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Turns a merged version profile plus an account/instance into a command line. */
public final class LaunchPlan {
    private LaunchPlan() {
    }

    public record Options(
            Path gameDirectory,
            Path assetsDirectory,
            Path libraryDirectory,
            Path nativesDirectory,
            String versionName,
            String playerName,
            String playerUuid,
            String accessToken,
            String userType,
            String launcherName,
            String launcherVersion,
            List<String> extraJvmArgs,
            List<String> extraGameArgs,
            RuleEvaluator.Environment environment
    ) {
        public Options {
            extraJvmArgs = List.copyOf(extraJvmArgs == null ? List.of() : extraJvmArgs);
            extraGameArgs = List.copyOf(extraGameArgs == null ? List.of() : extraGameArgs);
        }
    }

    public record Command(List<String> jvmArgs, String mainClass, List<String> gameArgs, List<Path> classpath) {
        public List<String> toCommandLine(Path java) {
            List<String> command = new ArrayList<>();
            command.add(java.toString());
            command.addAll(jvmArgs);
            command.add(mainClass);
            command.addAll(gameArgs);
            return command;
        }
    }

    public static Command build(VersionJson version, Options options) {
        return build(version, options, List.of());
    }

    /**
     * @param extraClasspath entries the loader needs on the game classpath but
     *        that are not in the version JSON (for NeoForge, the game jar named
     *        after the loader version)
     */
    public static Command build(VersionJson version, Options options, List<Path> extraClasspath) {
        RuleEvaluator.Environment environment = options.environment() == null
                ? RuleEvaluator.Environment.current() : options.environment();

        List<Path> classpath = new ArrayList<>();
        List<Path> nativeJars = new ArrayList<>();
        for (VersionJson.Library library : version.libraries()) {
            if (!RuleEvaluator.allows(library.rules(), environment)) {
                continue;
            }
            Path path = options.libraryDirectory().resolve(library.path());
            if (library.isNative()) {
                nativeJars.add(path);
                // Modern native jars are also ordinary classpath entries; the
                // launcher keeps them there so LWJGL can find its loaders.
                if (library.artifact() != null) {
                    classpath.add(path);
                }
            } else {
                classpath.add(path);
            }
        }
        classpath.addAll(extraClasspath);
        // NeoForge overlays sometimes repeat a base library (for example Gson);
        // BootstrapLauncher treats a repeated jar as a fatal duplicate.
        classpath = classpath.stream().distinct().toList();

        Map<String, String> placeholders = placeholders(version, options, classpath);
        List<String> jvm = flatten(version, version.arguments() == null ? List.of() : version.arguments().jvm(),
                environment, placeholders);
        List<String> game = flatten(version, version.arguments() == null ? List.of() : version.arguments().game(),
                environment, placeholders);

        if (version.minecraftArguments() != null && game.isEmpty()) {
            for (String token : version.minecraftArguments().split(" ")) {
                game.add(substitute(token, placeholders));
            }
        }

        jvm.addAll(options.extraJvmArgs());
        game.addAll(options.extraGameArgs());

        return new Command(List.copyOf(jvm), version.mainClass(), List.copyOf(game), List.copyOf(classpath));
    }

    private static Map<String, String> placeholders(VersionJson version, Options options, List<Path> classpath) {
        Map<String, String> values = new HashMap<>();
        values.put("auth_player_name", options.playerName());
        values.put("version_name", options.versionName());
        values.put("game_directory", options.gameDirectory().toString());
        values.put("assets_root", options.assetsDirectory().toString());
        values.put("assets_index_name", version.assets() == null ? "legacy" : version.assets());
        values.put("auth_uuid", options.playerUuid());
        values.put("auth_access_token", options.accessToken());
        values.put("user_type", options.userType());
        values.put("version_type", version.type() == null ? "release" : version.type());
        values.put("natives_directory", options.nativesDirectory().toString());
        values.put("launcher_name", options.launcherName());
        values.put("launcher_version", options.launcherVersion());
        values.put("library_directory", options.libraryDirectory().toString());
        values.put("classpath_separator", java.io.File.pathSeparator);
        values.put("classpath", String.join(java.io.File.pathSeparator,
                classpath.stream().map(Path::toString).toList()));
        return values;
    }

    private static List<String> flatten(VersionJson version, List<VersionJson.Argument> arguments,
                                        RuleEvaluator.Environment environment, Map<String, String> placeholders) {
        List<String> out = new ArrayList<>();
        for (VersionJson.Argument argument : arguments) {
            if (!RuleEvaluator.allows(argument.rules(), environment)) {
                continue;
            }
            for (String value : argument.values()) {
                out.add(substitute(value, placeholders));
            }
        }
        return out;
    }

    static String substitute(String input, Map<String, String> placeholders) {
        String result = input;
        for (Map.Entry<String, String> entry : new LinkedHashMap<>(placeholders).entrySet()) {
            result = result.replace("${" + entry.getKey() + "}", entry.getValue() == null ? "" : entry.getValue());
        }
        return result;
    }
}
