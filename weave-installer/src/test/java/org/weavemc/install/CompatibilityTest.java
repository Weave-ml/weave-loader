package org.weavemc.install;

import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CompatibilityTest {
    @Test
    void picksThePrimaryJarFromTheNewestListedVersion() {
        String json = """
                [
                  {
                    "status": "listed",
                    "version_number": "2.0.0-beta.17+1.21.1",
                    "files": [
                      {
                        "filename": "connector-2.0.0-beta.17+1.21.1-full.jar",
                        "url": "https://cdn.example/connector.jar",
                        "primary": true,
                        "hashes": { "sha1": "abc123" }
                      }
                    ]
                  }
                ]
                """;
        Optional<Compatibility.Component> component = Compatibility.parse(json, "connector");
        assertTrue(component.isPresent());
        assertEquals("connector-2.0.0-beta.17+1.21.1-full.jar", component.get().fileName());
        assertEquals("abc123", component.get().sha1());
        assertEquals("https://cdn.example/connector.jar", component.get().url());
    }

    @Test
    void skipsUnlistedBuildsAndNonPrimaryFiles() {
        String json = """
                [
                  {
                    "status": "archived",
                    "version_number": "old",
                    "files": [
                      { "filename": "old.jar", "url": "https://cdn.example/old.jar",
                        "primary": true, "hashes": { "sha1": "old" } }
                    ]
                  },
                  {
                    "status": "listed",
                    "version_number": "new",
                    "files": [
                      { "filename": "sources.jar", "url": "https://cdn.example/sources.jar",
                        "primary": false, "hashes": { "sha1": "src" } },
                      { "filename": "new.jar", "url": "https://cdn.example/new.jar",
                        "primary": true, "hashes": { "sha1": "new" } }
                    ]
                  }
                ]
                """;
        Optional<Compatibility.Component> component = Compatibility.parse(json, "connector");
        assertTrue(component.isPresent());
        assertEquals("new.jar", component.get().fileName());
    }

    @Test
    void missingHashesAreRejected() {
        String json = """
                [ { "status": "listed", "version_number": "1", "files": [
                    { "filename": "x.jar", "url": "https://cdn.example/x.jar", "primary": true,
                      "hashes": {} } ] } ]
                """;
        assertFalse(Compatibility.parse(json, "x").isPresent());
    }
}
