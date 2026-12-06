package org.weavemc.install;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LaunchPlanTest {
    @TempDir
    Path temp;

    private static VersionJson parse(String json) {
        return VersionJson.parse(JsonParser.parseString(json).getAsJsonObject());
    }

    private static final String VANILLA = """
            {
              "id": "1.21.1",
              "mainClass": "net.minecraft.client.main.Main",
              "assets": "17",
              "type": "release",
              "libraries": [
                { "name": "com.example:plain:1.0", "downloads": { "artifact": { "path": "com/example/plain/1.0/plain-1.0.jar", "url": "https://example.invalid/plain.jar", "sha1": "aa" } } },
                { "name": "org.lwjgl:lwjgl:3.3.3:natives-linux", "downloads": { "artifact": { "path": "org/lwjgl/lwjgl/3.3.3/lwjgl-3.3.3-natives-linux.jar", "url": "https://example.invalid/natives.jar", "sha1": "bb" } } },
                { "name": "com.example:windows-only:1.0", "rules": [ { "action": "allow", "os": { "name": "windows" } } ] }
              ],
              "arguments": {
                "jvm": [
                  "-Djava.library.path=${natives_directory}",
                  "-cp", "${classpath}"
                ],
                "game": [
                  "--username", "${auth_player_name}",
                  { "rules": [ { "action": "allow", "os": { "name": "windows" } } ], "value": ["--win-only"] }
                ]
              }
            }
            """;

    @Test
    void buildsLinuxCommandWithCorrectClasspath() {
        LaunchPlan.Options options = new LaunchPlan.Options(
                temp, temp.resolve("assets"), temp.resolve("libraries"), temp.resolve("natives"),
                "1.21.1", "Steve", "uuid", "token", "msa", "weave", "0.1",
                List.of("-Xmx2G"), List.of(),
                new RuleEvaluator.Environment("linux", "x64", "6.8", Map.of()));

        LaunchPlan.Command command = LaunchPlan.build(parse(VANILLA), options);

        assertEquals("net.minecraft.client.main.Main", command.mainClass());
        assertEquals(2, command.classpath().size());
        assertTrue(command.classpath().get(0).toString().endsWith("plain-1.0.jar"));
        assertTrue(command.classpath().get(1).toString().endsWith("lwjgl-3.3.3-natives-linux.jar"));
        assertFalse(command.jvmArgs().stream().anyMatch(arg -> arg.contains("${")));
        assertTrue(command.jvmArgs().contains("-Xmx2G"));
        assertTrue(command.gameArgs().contains("Steve"));
        assertFalse(command.gameArgs().contains("--win-only"));
    }

    @Test
    void windowsArgumentsAppearOnWindows() {
        LaunchPlan.Options options = new LaunchPlan.Options(
                temp, temp.resolve("assets"), temp.resolve("libraries"), temp.resolve("natives"),
                "1.21.1", "Alex", "uuid", "token", "msa", "weave", "0.1",
                List.of(), List.of(),
                new RuleEvaluator.Environment("windows", "x64", "10.0", Map.of()));

        LaunchPlan.Command command = LaunchPlan.build(parse(VANILLA), options);

        assertTrue(command.gameArgs().contains("--win-only"));
        assertEquals(3, command.classpath().size());
    }

    @Test
    void childProfileOverridesMainClassAndAppendsArguments() {
        VersionJson parent = parse(VANILLA);
        VersionJson child = parse("""
                {
                  "id": "neoforge-21.1.268",
                  "mainClass": "cpw.mods.bootstraplauncher.BootstrapLauncher",
                  "libraries": [ { "name": "net.neoforged:neoforge:21.1.268" } ],
                  "arguments": {
                    "jvm": ["-p", "modules"],
                    "game": ["--launchTarget", "forgeclient"]
                  }
                }
                """);

        VersionJson merged = VersionMerger.merge(parent, child);

        assertEquals("cpw.mods.bootstraplauncher.BootstrapLauncher", merged.mainClass());
        assertEquals(4, merged.libraries().size());
        assertTrue(merged.arguments().jvm().stream()
                .flatMap(argument -> argument.values().stream())
                .anyMatch(value -> value.equals("modules")));
        assertTrue(merged.arguments().game().stream()
                .flatMap(argument -> argument.values().stream())
                .anyMatch(value -> value.equals("forgeclient")));
        assertTrue(merged.arguments().jvm().stream()
                .flatMap(argument -> argument.values().stream())
                .anyMatch(value -> value.equals("${classpath}")));
    }

    @Test
    void repeatedLibrariesAppearOnceOnTheClasspath() {
        VersionJson duplicate = parse("""
                {
                  "id": "1.21.1",
                  "mainClass": "net.minecraft.client.main.Main",
                  "libraries": [
                    { "name": "com.google.code.gson:gson:2.10.1" },
                    { "name": "com.google.code.gson:gson:2.10.1" }
                  ]
                }
                """);
        LaunchPlan.Options options = new LaunchPlan.Options(
                temp, temp.resolve("assets"), temp.resolve("libraries"), temp.resolve("natives"),
                "1.21.1", "Steve", "uuid", "token", "msa", "weave", "0.1",
                List.of(), List.of(),
                new RuleEvaluator.Environment("linux", "x64", "6.8", Map.of()));

        LaunchPlan.Command command = LaunchPlan.build(duplicate, options);

        assertEquals(1, command.classpath().size());
    }

    @Test
    void appendsTheLoaderGameJarToTheClasspath() {
        LaunchPlan.Options options = new LaunchPlan.Options(
                temp, temp.resolve("assets"), temp.resolve("libraries"), temp.resolve("natives"),
                "1.21.1", "Steve", "uuid", "token", "msa", "weave", "0.1",
                List.of(), List.of(),
                new RuleEvaluator.Environment("linux", "x64", "6.8", Map.of()));
        Path gameJar = temp.resolve("versions/neoforge-21.1.268/neoforge-21.1.268.jar");

        LaunchPlan.Command command = LaunchPlan.build(parse(VANILLA), options, List.of(gameJar));

        assertEquals(gameJar, command.classpath().getLast());
        assertTrue(command.jvmArgs().stream().anyMatch(arg -> arg.contains(gameJar.toString())));
    }

    @Test
    void substitutesPlaceholdersWithoutLeavingBraces() {
        assertEquals("abc-1.21.1", LaunchPlan.substitute("${name}-${version}",
                Map.of("name", "abc", "version", "1.21.1")));
    }
}
