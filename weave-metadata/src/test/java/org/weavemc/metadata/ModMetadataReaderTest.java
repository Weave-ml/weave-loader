package org.weavemc.metadata;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ModMetadataReaderTest {
    @TempDir
    Path temp;

    @Test
    void readsFabricMetadata() throws Exception {
        Path jar = TestJars.write(temp, "sodium.jar", Map.of("fabric.mod.json", """
                {
                  "schemaVersion": 1,
                  "id": "sodium",
                  "version": "0.5.11",
                  "name": "Sodium",
                  "environment": "client",
                  "entrypoints": { "main": ["net.caffeinemc.sodium.SodiumMod"] },
                  "mixins": [{ "config": "sodium.mixins.json" }],
                  "depends": { "fabricloader": ">=0.15.0", "minecraft": "1.21.x", "fabric-api": "*" },
                  "license": "PolyForm Shield License 1.0.0"
                }
                """));
        ModInfo mod = ModMetadataReader.read(jar).orElseThrow();
        assertEquals(ModEcosystem.FABRIC, mod.ecosystem());
        assertEquals("sodium", mod.modId());
        assertEquals("0.5.11", mod.version());
        assertEquals(ModEnvironment.CLIENT, mod.environment());
        assertEquals(3, mod.dependencies().size());
        assertEquals(3, mod.dependencies(DependencyKind.REQUIRED).size());
        assertEquals(Map.of("main", java.util.List.of("net.caffeinemc.sodium.SodiumMod")), mod.entrypoints());
        assertEquals(java.util.List.of("sodium.mixins.json"), mod.mixinConfigs());
    }

    @Test
    void readsNeoForgeMetadata() throws Exception {
        Path jar = TestJars.write(temp, "example.jar", Map.of("META-INF/neoforge.mods.toml", """
                modLoader = "javafml"
                loaderVersion = "[4,)"
                license = "MIT"

                [[mods]]
                modId = "examplemod"
                version = "1.2.3"
                displayName = "Example Mod"
                description = "A test mod"

                [[dependencies.examplemod]]
                modId = "neoforge"
                type = "required"
                versionRange = "[21.1,22)"
                ordering = "NONE"
                side = "BOTH"

                [[dependencies.examplemod]]
                modId = "jei"
                type = "optional"
                versionRange = "[18,)"
                ordering = "AFTER"
                side = "BOTH"
                """));
        ModInfo mod = ModMetadataReader.read(jar).orElseThrow();
        assertEquals(ModEcosystem.NEOFORGE, mod.ecosystem());
        assertEquals("examplemod", mod.modId());
        assertEquals("[4,)", mod.loaderVersion());
        assertEquals(2, mod.dependencies().size());
        Dependency jei = mod.dependencies(DependencyKind.OPTIONAL).getFirst();
        assertEquals("jei", jei.modId());
        assertTrue(jei.predicate().test("18.2.0"));
    }

    @Test
    void resolvesManifestVersionPlaceholder() throws Exception {
        Path jar = TestJars.write(temp, "weaved.jar", Map.of(
                "META-INF/MANIFEST.MF", "Manifest-Version: 1.0\r\nImplementation-Version: 2.0.0\r\n\r\n",
                "weave.mod.json", """
                        {
                          "schemaVersion": 1,
                          "id": "weaved",
                          "version": "${file.jarVersion}",
                          "entrypoints": { "main": ["com.example.Weaved"] },
                          "depends": { "weave": ">=0.1.0" }
                        }
                        """));
        ModInfo mod = ModMetadataReader.read(jar).orElseThrow();
        assertEquals(ModEcosystem.WEAVE, mod.ecosystem());
        assertEquals("2.0.0", mod.version());
    }

    @Test
    void weaveManifestWinsOverFabricManifest() throws Exception {
        Path jar = TestJars.write(temp, "hybrid.jar", Map.of(
                "fabric.mod.json", "{\"schemaVersion\":1,\"id\":\"hybrid\",\"version\":\"1.0.0\"}",
                "weave.mod.json", "{\"schemaVersion\":1,\"id\":\"hybrid\",\"version\":\"2.0.0\"}"));
        ModInfo mod = ModMetadataReader.read(jar).orElseThrow();
        assertEquals(ModEcosystem.WEAVE, mod.ecosystem());
        assertEquals("2.0.0", mod.version());
    }
}
