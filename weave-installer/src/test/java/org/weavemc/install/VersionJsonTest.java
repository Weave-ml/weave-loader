package org.weavemc.install;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class VersionJsonTest {
    @Test
    void derivesMavenPathsWhenNoArtifactIsGiven() {
        VersionJson.Library library = VersionJson.Library.parse(JsonParser.parseString("""
                { "name": "net.neoforged:neoforge:21.1.268" }
                """).getAsJsonObject());

        assertEquals("net/neoforged/neoforge/21.1.268/neoforge-21.1.268.jar", library.path());
        assertEquals("https://maven.neoforged.net/releases/net/neoforged/neoforge/21.1.268/neoforge-21.1.268.jar",
                library.downloadUrl());
        assertFalse(library.isNative());
    }

    @Test
    void recognisesModernNativeClassifiers() {
        VersionJson.Library library = VersionJson.Library.parse(JsonParser.parseString("""
                { "name": "org.lwjgl:lwjgl:3.3.3:natives-linux" }
                """).getAsJsonObject());

        assertTrue(library.isNative());
        assertEquals("natives-linux", library.classifier());
        assertEquals("org/lwjgl/lwjgl/3.3.3/lwjgl-3.3.3-natives-linux.jar", library.path());
    }

    @Test
    void recognisesLegacyNativesMap() {
        VersionJson.Library library = VersionJson.Library.parse(JsonParser.parseString("""
                { "name": "org.lwjgl:lwjgl:2.9.4", "natives": { "linux": "natives-linux" } }
                """).getAsJsonObject());

        assertTrue(library.isNative());
    }

    @Test
    void respectsRepositoryBaseUrl() {
        VersionJson.Library library = VersionJson.Library.parse(JsonParser.parseString("""
                { "name": "net.fabricmc:fabric-loader:0.16.14", "url": "https://maven.fabricmc.net/" }
                """).getAsJsonObject());

        assertEquals("https://maven.fabricmc.net/net/fabricmc/fabric-loader/0.16.14/fabric-loader-0.16.14.jar",
                library.downloadUrl());
    }
}
